package ke.kigo.rill;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;
import java.util.Set;

final class Ledger extends SQLiteOpenHelper {
    private static Ledger instance;

    static synchronized Ledger open(Context context) {
        if (instance == null) instance = new Ledger(context.getApplicationContext());
        return instance;
    }

    private Ledger(Context context) {
        super(context, "ledger.db", null, 3);
        // Live capture, the inbox sweep and the screen all write and read at once; WAL lets reads
        // carry on while a receipt is being saved.
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("""
            CREATE TABLE entries (
                source TEXT NOT NULL, reference TEXT NOT NULL, time INTEGER NOT NULL,
                merchant TEXT NOT NULL, merchant_key TEXT NOT NULL, cents INTEGER NOT NULL,
                fee INTEGER NOT NULL, kind TEXT NOT NULL, category TEXT NOT NULL, reviewed INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (source, reference))
            """);
        db.execSQL("CREATE TABLE category_rules (merchant_key TEXT PRIMARY KEY, category TEXT NOT NULL)");
        db.execSQL("CREATE TABLE funding (id INTEGER PRIMARY KEY, time INTEGER NOT NULL, cents INTEGER NOT NULL, reference TEXT, confirmed INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE UNIQUE INDEX funding_reference ON funding(reference)");
        createDismissed(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 1 || newVersion != 3) throw new IllegalStateException("Missing ledger migration from " + oldVersion + " to " + newVersion);
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE funding ADD COLUMN reference TEXT");
            db.execSQL("ALTER TABLE funding ADD COLUMN confirmed INTEGER NOT NULL DEFAULT 1");
            db.execSQL("CREATE UNIQUE INDEX funding_reference ON funding(reference)");
        }
        if (oldVersion < 3) createDismissed(db);
    }

    /** Payments you deleted. Automatic capture re-reads recent messages, and must not bring these back. */
    private static void createDismissed(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE dismissed (source TEXT NOT NULL, reference TEXT NOT NULL, PRIMARY KEY (source, reference))");
    }

    /** Adds entries you asked for (an import, a paste, a statement), including ones you deleted before. */
    int add(List<Entry> entries) {
        return add(entries, null);
    }

    /**
     * Adds entries Rill found by itself and returns the ones that are new. Payments you deleted stay
     * deleted. Safe to call with the same entries any number of times, from any thread.
     */
    List<Entry> addAutomatic(List<Entry> entries) {
        List<Entry> added = new ArrayList<>();
        add(entries, added);
        return added;
    }

    private int add(List<Entry> entries, List<Entry> automatic) {
        int added = 0;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Entry entry : entries) {
                if (automatic != null && dismissed(db, entry)) continue;
                String key = Categories.key(entry.merchant());
                ContentValues row = new ContentValues();
                row.put("source", entry.source());
                row.put("reference", entry.reference());
                row.put("time", entry.time());
                row.put("merchant", entry.merchant());
                row.put("merchant_key", key);
                row.put("cents", entry.cents());
                row.put("fee", entry.feeCents());
                // A remembered payee wins, including money sent to a person, which otherwise arrives
                // as a transfer waiting to be tagged.
                String remembered = category(db, key, null);
                boolean untagged = ReceiptParser.isAmbiguousTransfer(entry);
                if (remembered != null && (entry.kind().equals("expense") || untagged)) {
                    row.put("kind", "expense");
                    row.put("category", remembered);
                } else {
                    row.put("kind", entry.kind());
                    row.put("category", entry.category());
                }
                if (db.insertWithOnConflict("entries", null, row, SQLiteDatabase.CONFLICT_IGNORE) == -1) continue;
                added++;
                if (automatic != null) automatic.add(entry);
                if (entry.source().equals("M-PESA")) applyFullReversal(db, entry);
            }
            // A bank alert and M-PESA's receipt for the same money share the M-PESA reference: the
            // money moved between your own accounts, so it's a transfer on both sides, not income.
            db.execSQL("UPDATE entries SET kind = 'transfer', category = 'Other' WHERE source = 'M-PESA' AND kind = 'income' "
                    + "AND reference IN (SELECT reference FROM entries WHERE source != 'M-PESA' AND kind = 'transfer')");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return added;
    }

    private static boolean dismissed(SQLiteDatabase db, Entry entry) {
        try (Cursor rows = db.rawQuery("SELECT 1 FROM dismissed WHERE source = ? AND reference = ?",
                new String[]{entry.source(), entry.reference()})) {
            return rows.moveToFirst();
        }
    }

    List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery("""
                SELECT source, reference, time, merchant, cents, fee, kind, category
                FROM entries ORDER BY time DESC, source, reference
                """, null)) {
            while (rows.moveToNext()) {
                entries.add(read(rows));
            }
        }
        return entries;
    }

    Entry find(String source, String reference) {
        try (Cursor rows = getReadableDatabase().rawQuery("""
                SELECT source, reference, time, merchant, cents, fee, kind, category
                FROM entries WHERE source = ? AND reference = ?
                """, new String[]{source, reference})) {
            return rows.moveToFirst() ? read(rows) : null;
        }
    }

    Set<String> reviewed() {
        Set<String> keys = new HashSet<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, reference FROM entries WHERE reviewed = 1", null)) {
            while (rows.moveToNext()) keys.add(rows.getString(0) + ":" + rows.getString(1));
        }
        return keys;
    }

    private static Entry read(Cursor rows) {
        return new Entry(rows.getString(0), rows.getString(1), rows.getLong(2), rows.getString(3),
            rows.getLong(4), rows.getLong(5), rows.getString(6), rows.getString(7));
    }

    private static void applyFullReversal(SQLiteDatabase db, Entry entry) {
        String reference = entry.reference();
        final String prefix = "Reversal of ";
        if (entry.kind().equals("reversal") && entry.merchant().startsWith(prefix)) {
            reference = entry.merchant().substring(prefix.length()).toUpperCase(Locale.ROOT);
            if (reference.equals(entry.reference())) return;
        } else {
            try (Cursor rows = db.rawQuery("""
                    SELECT 1 FROM entries WHERE source = 'M-PESA' AND kind = 'reversal'
                    AND merchant = ? COLLATE NOCASE AND cents = ? AND reference != ? LIMIT 1
                    """, new String[]{prefix + reference, Long.toString(entry.cents()), reference})) {
                if (!rows.moveToFirst()) return;
            }
        }
        ContentValues reversed = new ContentValues();
        reversed.put("kind", "reversal");
        db.update("entries", reversed, "source = 'M-PESA' AND reference = ? AND cents = ?",
            new String[]{reference, Long.toString(entry.cents())});
    }

    boolean edit(Entry entry, String kind, String category, boolean remember) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues row = new ContentValues();
            row.put("kind", kind);
            row.put("category", category);
            row.put("reviewed", 1);
            if (db.update("entries", row, "source = ? AND reference = ? AND kind = ?",
                    new String[]{entry.source(), entry.reference(), entry.kind()}) == 0) return false;
            if (remember && kind.equals("expense")) applyRule(db, Categories.key(entry.merchant()), category);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    /** Adds an entry the user typed in themselves. It counts as reviewed. */
    boolean addManual(Entry entry) {
        ContentValues row = new ContentValues();
        row.put("source", entry.source());
        row.put("reference", entry.reference());
        row.put("time", entry.time());
        row.put("merchant", entry.merchant());
        row.put("merchant_key", Categories.key(entry.merchant()));
        row.put("cents", entry.cents());
        row.put("fee", entry.feeCents());
        row.put("kind", entry.kind());
        row.put("category", entry.category());
        row.put("reviewed", 1);
        return getWritableDatabase().insertWithOnConflict("entries", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    /** Puts back an entry that was deleted, for Undo. */
    void restore(Entry entry, boolean reviewed) {
        getWritableDatabase().delete("dismissed", "source = ? AND reference = ?", new String[]{entry.source(), entry.reference()});
        ContentValues row = new ContentValues();
        row.put("source", entry.source());
        row.put("reference", entry.reference());
        row.put("time", entry.time());
        row.put("merchant", entry.merchant());
        row.put("merchant_key", Categories.key(entry.merchant()));
        row.put("cents", entry.cents());
        row.put("fee", entry.feeCents());
        row.put("kind", entry.kind());
        row.put("category", entry.category());
        row.put("reviewed", reviewed ? 1 : 0);
        getWritableDatabase().insertWithOnConflict("entries", null, row, SQLiteDatabase.CONFLICT_IGNORE);
    }

    /** Sets an entry's type, category and reviewed state back to what they were, for Undo. */
    void restoreTag(Entry original, boolean reviewed) {
        ContentValues row = new ContentValues();
        row.put("kind", original.kind());
        row.put("category", original.category());
        row.put("reviewed", reviewed ? 1 : 0);
        getWritableDatabase().update("entries", row, "source = ? AND reference = ?",
                new String[]{original.source(), original.reference()});
    }

    /** The category a payee is remembered with, or null when it has no rule. */
    String ruleFor(String merchant) {
        return category(getReadableDatabase(), Categories.key(merchant), null);
    }

    /** Remembers a payee's category and gives all its expenses that category now. */
    void remember(String merchant, String category) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            applyRule(db, Categories.key(merchant), category);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void applyRule(SQLiteDatabase db, String key, String category) {
        ContentValues rule = new ContentValues();
        rule.put("merchant_key", key);
        rule.put("category", category);
        db.insertWithOnConflict("category_rules", null, rule, SQLiteDatabase.CONFLICT_REPLACE);
        ContentValues categoryOnly = new ContentValues();
        categoryOnly.put("category", category);
        db.update("entries", categoryOnly, "merchant_key = ? AND kind = 'expense'", new String[]{key});
        // Untagged money sent to this person becomes that category too.
        ContentValues tagged = new ContentValues();
        tagged.put("kind", "expense");
        tagged.put("category", category);
        db.update("entries", tagged, "merchant_key = ? AND source = 'M-PESA' AND kind = 'transfer' "
                + "AND category = 'Uncategorized' AND reviewed = 0", new String[]{key});
    }

    void addRule(String merchantKey, String category) {
        ContentValues rule = new ContentValues();
        rule.put("merchant_key", merchantKey);
        rule.put("category", category);
        getWritableDatabase().insertWithOnConflict("category_rules", null, rule, SQLiteDatabase.CONFLICT_REPLACE);
    }

    void remove(Entry entry) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("entries", "source = ? AND reference = ?", new String[]{entry.source(), entry.reference()});
            ContentValues gone = new ContentValues();
            gone.put("source", entry.source());
            gone.put("reference", entry.reference());
            db.insertWithOnConflict("dismissed", null, gone, SQLiteDatabase.CONFLICT_IGNORE);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static String category(SQLiteDatabase db, String key, String fallback) {
        try (Cursor rows = db.rawQuery("SELECT category FROM category_rules WHERE merchant_key = ?", new String[]{key})) {
            return rows.moveToFirst() ? rows.getString(0) : fallback;
        }
    }

    /** Most used expense categories, padded with sensible defaults, for quick notification actions. */
    /**
     * Fills in categories for expenses that have none yet, from remembered payees first and then the
     * built-in payee rules. Payments you've already reviewed are left alone. Returns how many changed.
     */
    int autoCategorize() {
        SQLiteDatabase db = getWritableDatabase();
        int changed = 0;
        db.beginTransaction();
        try (Cursor rows = db.rawQuery("SELECT source, reference, merchant, merchant_key FROM entries "
                + "WHERE kind = 'expense' AND category = 'Uncategorized' AND reviewed = 0", null)) {
            while (rows.moveToNext()) {
                String guess = category(db, rows.getString(3), Categories.guess(rows.getString(2), "expense"));
                if (guess.equals(Categories.UNCATEGORIZED)) continue;
                ContentValues row = new ContentValues();
                row.put("category", guess);
                changed += db.update("entries", row, "source = ? AND reference = ?",
                        new String[]{rows.getString(0), rows.getString(1)});
            }
            // Money sent to a remembered person takes that person's category.
            try (Cursor people = db.rawQuery("SELECT e.source, e.reference, r.category FROM entries e "
                    + "JOIN category_rules r ON r.merchant_key = e.merchant_key WHERE e.source = 'M-PESA' "
                    + "AND e.kind = 'transfer' AND e.category = 'Uncategorized' AND e.reviewed = 0", null)) {
                while (people.moveToNext()) {
                    ContentValues row = new ContentValues();
                    row.put("kind", "expense");
                    row.put("category", people.getString(2));
                    changed += db.update("entries", row, "source = ? AND reference = ?",
                            new String[]{people.getString(0), people.getString(1)});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return changed;
    }

    /**
     * Payments to an investment platform's PayBill carry your member number as the account, so they
     * read as "<payee> · <member>". Those are investments, not spending. Returns how many changed.
     */
    int markInvestments(List<String> members) {
        int changed = 0;
        for (String member : members) {
            ContentValues row = new ContentValues();
            row.put("kind", "investment");
            row.put("category", "Other");
            row.put("reviewed", 1);
            changed += getWritableDatabase().update("entries", row,
                    "source = 'M-PESA' AND kind IN ('expense', 'transfer') AND (UPPER(merchant) LIKE ? OR UPPER(merchant) = ?)",
                    new String[]{"% · " + member, "ACCOUNT " + member});
        }
        return changed;
    }

        /** How many expenses use each category. */
    Map<String, Integer> categoryUsage() {
        Map<String, Integer> usage = new HashMap<>();
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT category, COUNT(*) FROM entries WHERE kind = 'expense' GROUP BY category", null)) {
            while (rows.moveToNext()) usage.put(rows.getString(0), rows.getInt(1));
        }
        return usage;
    }

    /** Moves every payment and remembered payee from one category to another, for renames and deletes. */
    void moveCategory(String from, String to) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues row = new ContentValues();
            row.put("category", to);
            db.update("entries", row, "category = ?", new String[]{from});
            db.update("category_rules", row, "category = ?", new String[]{from});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    List<String> topCategories(int count) {
        List<String> result = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery("""
                SELECT category FROM entries WHERE kind = 'expense'
                AND category NOT IN ('Uncategorized', 'Other')
                GROUP BY category ORDER BY COUNT(*) DESC LIMIT ?
                """, new String[]{Integer.toString(count)})) {
            while (rows.moveToNext()) result.add(rows.getString(0));
        }
        for (String fallback : new String[]{"Transport", "Dining", "Groceries", "Shopping"}) {
            if (result.size() >= count) break;
            if (!result.contains(fallback)) result.add(fallback);
        }
        return result;
    }

    record Rule(String merchantKey, String category) {}

    List<Rule> rules() {
        List<Rule> result = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT merchant_key, category FROM category_rules ORDER BY merchant_key", null)) {
            while (rows.moveToNext()) result.add(new Rule(rows.getString(0), rows.getString(1)));
        }
        return result;
    }

    void removeRule(String merchantKey) {
        getWritableDatabase().delete("category_rules", "merchant_key = ?", new String[]{merchantKey});
    }

    record Funding(long id, long time, long cents, String reference, boolean confirmed) {}

    boolean fund(long cents, long time, String reference, boolean confirmed) {
        ContentValues row = new ContentValues();
        row.put("cents", cents);
        row.put("time", time);
        row.put("reference", reference.toUpperCase(Locale.ROOT));
        row.put("confirmed", confirmed ? 1 : 0);
        return getWritableDatabase().insertWithOnConflict("funding", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    List<Funding> funding() {
        List<Funding> result = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT id, time, cents, reference, confirmed FROM funding ORDER BY time DESC, id DESC", null)) {
            while (rows.moveToNext()) result.add(new Funding(rows.getLong(0), rows.getLong(1), rows.getLong(2), rows.getString(3), rows.getInt(4) != 0));
        }
        return result;
    }

    void confirmFunding(long id) {
        ContentValues row = new ContentValues();
        row.put("confirmed", 1);
        getWritableDatabase().update("funding", row, "id = ?", new String[]{Long.toString(id)});
    }

    void removeFunding(long id) {
        getWritableDatabase().delete("funding", "id = ?", new String[]{Long.toString(id)});
    }
}
