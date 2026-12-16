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
        super(context, "ledger.db", null, 7);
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
        createBudget(db);
        createInstitutions(db);
        createBankSendFlag(db);
        createReceipts(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 1 || newVersion != 7) throw new IllegalStateException("Missing ledger migration from " + oldVersion + " to " + newVersion);
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE funding ADD COLUMN reference TEXT");
            db.execSQL("ALTER TABLE funding ADD COLUMN confirmed INTEGER NOT NULL DEFAULT 1");
            db.execSQL("CREATE UNIQUE INDEX funding_reference ON funding(reference)");
        }
        if (oldVersion < 3) createDismissed(db);
        if (oldVersion < 4) createBudget(db);
        if (oldVersion < 5) createInstitutions(db);
        if (oldVersion < 6) {
            createBankSendFlag(db);
            db.execSQL("UPDATE entries SET bank_send = 1 WHERE sms = 1 AND source IN ('I&M','SBM','Equity','KCB') "
                    + "AND kind = 'transfer' AND category = 'Uncategorized' AND reviewed = 0");
            migrateBankSends(db);
        }
        if (oldVersion < 7) createReceipts(db);
    }

    // Old entries are eligible only after the corresponding message is parsed again. Older
    // databases cannot distinguish all pasted M-PESA text from real inbox messages.
    private static void createReceipts(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE entries ADD COLUMN receipt_payee TEXT");
        db.execSQL("ALTER TABLE entries ADD COLUMN receipt_channel TEXT");
        db.execSQL("ALTER TABLE entries ADD COLUMN receipt_time INTEGER");
        db.execSQL("ALTER TABLE entries ADD COLUMN receipt_received INTEGER");
        db.execSQL("CREATE INDEX receipt_latest ON entries(receipt_time) WHERE receipt_payee IS NOT NULL");
        db.execSQL("CREATE INDEX reversed_payment ON entries(source, merchant, cents) WHERE kind = 'reversal'");
    }

    private static void receiptFields(ContentValues row, PaymentReceipt receipt) {
        row.put("receipt_payee", receipt.recipient());
        row.put("receipt_channel", receipt.channel());
        row.put("receipt_time", receipt.time());
        row.put("receipt_received", receipt.receivedTime() ? 1 : 0);
    }

    PaymentReceipt receipt(String source, String reference) {
        return readReceipt(" AND e.source = ? AND e.reference = ?", new String[]{source, reference});
    }

    PaymentReceipt lastReceipt() {
        return readReceipt("", null);
    }

    private PaymentReceipt readReceipt(String filter, String[] args) {
        // A receipt stays attached to its original payment when tagged. Never fall back to
        // another payment when a specific reference was requested, even after a reversal.
        try (Cursor rows = getReadableDatabase().rawQuery("""
                SELECT e.source, e.reference, e.receipt_time, e.cents, e.receipt_payee, e.receipt_channel, e.receipt_received
                FROM entries e WHERE e.sms = 1 AND e.receipt_payee IS NOT NULL
                AND (e.kind = 'expense' OR (e.kind = 'transfer' AND ((e.reviewed = 1 AND e.bank_send = 0) OR e.category = 'Uncategorized')))
                AND NOT EXISTS (SELECT 1 FROM entries r WHERE r.kind = 'reversal' AND r.source = e.source
                    AND r.merchant = 'Reversal of ' || e.reference AND r.cents = e.cents)
                """ + filter + " ORDER BY e.receipt_time DESC, e.rowid DESC LIMIT 1", args)) {
            if (!rows.moveToFirst()) return null;
            return new PaymentReceipt(rows.getString(0), rows.getString(1), rows.getLong(2), rows.getLong(3),
                    rows.getString(4), rows.getString(5), rows.getInt(6) != 0);
        }
    }

    // Version 5 already settled paired receipts. Recheck any remaining shared references
    // first, then classify standalone sends once per payee, without rereading every group.
    private static void migrateBankSends(SQLiteDatabase db) {
        List<String> shared = new ArrayList<>();
        try (Cursor rows = db.rawQuery("""
                SELECT DISTINCT e.reference FROM entries e WHERE e.bank_send = 1 AND
                (EXISTS (SELECT 1 FROM entries m WHERE m.reference = e.reference AND m.source != e.source)
                 OR EXISTS (SELECT 1 FROM echoes x WHERE x.reference = e.reference))
                """, null)) {
            while (rows.moveToNext()) shared.add(rows.getString(0));
        }
        boolean learned = false;
        for (String reference : shared) learned |= reconcile(db, reference, true);
        if (learned) settleOwnTransfers(db);
        Set<String> names = owners(db);
        Map<String, List<Reconcile.Change>> byPayee = new HashMap<>();
        try (var update = db.compileStatement("UPDATE entries SET kind = ?, category = ?, retro = MAX(retro, ?) "
                + "WHERE source = ? AND reference = ?")) {
            for (Reconcile.Move move : moves(db, "bank_send = 1 AND kind = 'transfer' AND category = 'Uncategorized'", null)) {
                var changes = byPayee.computeIfAbsent(move.source() + ":" + move.merchant(), key ->
                        Reconcile.group(List.of(move), List.of(),
                                payee -> category(db, Categories.key(payee), Categories.guess(payee, "expense")), names).changes());
                if (changes.isEmpty()) continue;
                Reconcile.Change change = changes.get(0);
                update.bindString(1, change.kind());
                update.bindString(2, change.category());
                update.bindLong(3, change.kind().equals("expense") ? 1 : 0);
                update.bindString(4, move.source());
                update.bindString(5, move.reference());
                update.executeUpdateDelete();
            }
        }
    }

    // Preserve the original SMS meaning so late receipts can settle a provisional expense,
    // without turning ordinary card purchases or statement entries into transfers.
    private static void createBankSendFlag(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE entries ADD COLUMN bank_send INTEGER NOT NULL DEFAULT 0");
    }

    /**
     * What bank alerts add to a movement (a card, a foreign amount, an estimate, the balance after),
     * the echoes that link several messages about the same money, and the names learned to be the
     * owner's own, so a transfer to yourself at another bank isn't mistaken for paying someone.
     */
    private static void createInstitutions(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE entries ADD COLUMN account TEXT");
        db.execSQL("ALTER TABLE entries ADD COLUMN original TEXT");
        db.execSQL("ALTER TABLE entries ADD COLUMN estimated INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE entries ADD COLUMN balance INTEGER NOT NULL DEFAULT -1");
        db.execSQL("CREATE INDEX entries_reference ON entries(reference)");
        db.execSQL("CREATE INDEX entries_cents ON entries(cents)");
        // Where an entry came from: 1 = an SMS, 0 = typed in or imported from a statement, 2 = typed in
        // and since matched to a bank SMS (so a second message can't match it again).
        db.execSQL("ALTER TABLE entries ADD COLUMN sms INTEGER NOT NULL DEFAULT 0");
        // Recovered from old messages when Rill learned to read them: the saving rule doesn't charge these.
        db.execSQL("ALTER TABLE entries ADD COLUMN retro INTEGER NOT NULL DEFAULT 0");
        // Until now only M-PESA receipts and bank transfer alerts came from SMS.
        db.execSQL("UPDATE entries SET sms = 1 WHERE source = 'M-PESA' OR merchant = 'To M-PESA'");
        db.execSQL("""
            CREATE TABLE echoes (source TEXT NOT NULL, reference TEXT NOT NULL, echo TEXT NOT NULL, counterparty TEXT,
                cents INTEGER NOT NULL, time INTEGER NOT NULL, account TEXT, balance INTEGER NOT NULL DEFAULT -1,
                PRIMARY KEY (source, reference, echo))
            """);
        db.execSQL("CREATE TABLE owners (name TEXT PRIMARY KEY)");
        // Bank messages matched to an entry you'd already made yourself, so they're never added on top.
        db.execSQL("CREATE TABLE claimed (source TEXT NOT NULL, reference TEXT NOT NULL, PRIMARY KEY (source, reference))");
        db.execSQL("CREATE TABLE unread (source TEXT NOT NULL, template TEXT NOT NULL, count INTEGER NOT NULL, last INTEGER NOT NULL, "
                + "PRIMARY KEY (source, template))");
    }

    /**
     * Budget plans, one snapshot per period start (an epoch day). A period uses the latest snapshot
     * on or before its start, so a plan carries forward until you change it, and changing it later
     * leaves earlier periods as they were planned.
     */
    private static void createBudget(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE budget (period_start INTEGER NOT NULL, line TEXT NOT NULL, cents INTEGER NOT NULL, "
                + "PRIMARY KEY (period_start, line))");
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
        List<Fact> facts = new ArrayList<>();
        for (Entry entry : entries) {
            facts.add(Fact.move(entry.source(), entry.reference(), entry.time(), entry.merchant(), entry.cents(),
                    entry.feeCents(), entry.kind(), entry.category()));
        }
        List<Entry> added = save(facts, automatic != null, false, false);
        if (automatic != null) automatic.addAll(added);
        return added.size();
    }

    /**
     * Saves what messages said: movements become entries, echoes are kept to link messages about the
     * same money, and every reference touched is reconciled, so the books read right whichever message
     * arrived first. Returns the entries that are new. {@code automatic}: found by Rill itself, so
     * payments you deleted stay deleted.
     */
    List<Entry> addFacts(List<Fact> facts) {
        return save(facts, true, true, false);
    }

    /** Like {@link #addFacts}, for an import you asked for: it brings back payments you deleted. */
    List<Entry> addRequested(List<Fact> facts) {
        return save(facts, false, true, false);
    }

    /**
     * Old messages read again after an update taught Rill to read them. They're added like any
     * other, but marked, so the saving rule doesn't suddenly ask you to invest for months-old
     * payments; it applies from the update on.
     */
    List<Entry> addRecovered(List<Fact> facts) {
        return save(facts, true, true, true);
    }

    private List<Entry> save(List<Fact> facts, boolean automatic, boolean fromSms, boolean retro) {
        List<Entry> added = new ArrayList<>();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            boolean learned = false;
            Set<String> touched = new java.util.LinkedHashSet<>();
            List<Fact> moved = new ArrayList<>();
            for (Fact fact : facts) {
                if (fact.holder() != null) learned |= learnOwner(db, fact.holder());
                if (fact.role() == Fact.Role.ECHO) {
                    ContentValues echo = new ContentValues();
                    echo.put("source", fact.source());
                    echo.put("reference", fact.reference());
                    echo.put("echo", fact.echo().name());
                    echo.put("counterparty", fact.counterparty());
                    echo.put("cents", fact.cents());
                    echo.put("time", fact.time());
                    echo.put("account", fact.account());
                    echo.put("balance", fact.balance());
                    db.insertWithOnConflict("echoes", null, echo, SQLiteDatabase.CONFLICT_IGNORE);
                    touched.add(fact.reference());
                    continue;
                }
                Entry entry = fact.entry();
                if (automatic && dismissed(db, entry)) continue;
                // A bank purchase you typed in (or imported from a statement) before Rill could read
                // that bank's messages: yours stays, the message doesn't add it again.
                if (claimed(db, entry)) continue;
                // Only spending and income: a transfer you logged by hand is harmless twice, but claiming
                // the bank's message would stop it pairing with M-PESA's receipt for the same money.
                boolean claimable = entry.kind().equals("expense") || entry.kind().equals("income");
                if (fromSms && claimable && !Reconcile.isMpesaSide(entry.source()) && !known(db, entry) && claimHandmade(db, fact)) {
                    ContentValues claim = new ContentValues();
                    claim.put("source", entry.source());
                    claim.put("reference", entry.reference());
                    db.insertWithOnConflict("claimed", null, claim, SQLiteDatabase.CONFLICT_IGNORE);
                    continue;
                }
                if (!insert(db, fact, entry, fromSms, retro)) {
                    if (fromSms) fixTime(db, entry);
                    if (fromSms && fact.receipt() != null) {
                        ContentValues snapshot = new ContentValues();
                        receiptFields(snapshot, fact.receipt());
                        db.update("entries", snapshot, "source = ? AND reference = ? AND sms = 1 AND cents = ? "
                                + "AND receipt_payee IS NULL AND kind != 'reversal'",
                                new String[]{entry.source(), entry.reference(), Long.toString(entry.cents())});
                    }
                    // Already saved. If a newer reading says it was a different kind (a Ziidi
                    // withdrawal an older version saved as an investment), it wins, unless you tagged it.
                    if (correct(db, entry)) touched.add(entry.reference());
                    continue;
                }
                added.add(entry);
                moved.add(fact);
                touched.add(entry.reference());
                if (entry.kind().equals("reversal")) applyReversal(db, entry);
                else if (fact.receipt() != null) {
                    // Inbox imports and delayed messages can deliver the reversal first.
                    db.execSQL("""
                        UPDATE entries SET kind = 'reversal' WHERE source = ? AND reference = ? AND EXISTS
                        (SELECT 1 FROM entries r WHERE r.kind = 'reversal' AND r.source = ?
                         AND r.merchant = ? AND r.cents = ?)
                        """, new Object[]{entry.source(), entry.reference(), entry.source(),
                                "Reversal of " + entry.reference(), entry.cents()});
                }
            }
            for (Fact fact : moved) {
                if (fact.estimated() && fact.balance() >= 0 && fact.account() != null) exactFromBalance(db, fact);
            }
            for (String reference : touched) learned |= reconcile(db, reference, retro);
            for (Fact fact : moved) learned |= pairTransfers(db, fact.source(), fact.reference());
            if (learned) settleOwnTransfers(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return added;
    }

    private static boolean insert(SQLiteDatabase db, Fact fact, Entry entry, boolean fromSms, boolean retro) {
        String key = Categories.key(entry.merchant());
        ContentValues row = new ContentValues();
        row.put("source", entry.source());
        row.put("reference", entry.reference());
        row.put("time", entry.time());
        row.put("merchant", entry.merchant());
        row.put("merchant_key", key);
        row.put("cents", entry.cents());
        row.put("fee", entry.feeCents());
        row.put("account", fact.account());
        row.put("original", fact.original());
        row.put("estimated", fact.estimated() ? 1 : 0);
        row.put("balance", fact.balance());
        row.put("sms", fromSms ? 1 : 0);
        if (fromSms && fact.receipt() != null) receiptFields(row, fact.receipt());
        row.put("retro", retro ? 1 : 0);
        // A remembered payee wins, including money sent to a person, which otherwise arrives as a
        // transfer waiting to be tagged.
        String remembered = category(db, key, null);
        boolean untagged = entry.kind().equals("transfer") && entry.category().equals(Categories.UNCATEGORIZED);
        if (fromSms && untagged && !Reconcile.isMpesaSide(entry.source())) row.put("bank_send", 1);
        if (remembered != null && (entry.kind().equals("expense") || untagged)) {
            row.put("kind", "expense");
            row.put("category", remembered);
        } else {
            row.put("kind", entry.kind());
            row.put("category", entry.category());
        }
        if (db.insertWithOnConflict("entries", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1) return true;
        // Two messages from one bank about the same money (Equity's "deposited to your account" and
        // "received via Airtel"): the one that knows it was your own money wins over plain income.
        if (entry.kind().equals("transfer") && entry.category().equals(Categories.OTHER)) {
            ContentValues own = new ContentValues();
            own.put("kind", "transfer");
            own.put("category", Categories.OTHER);
            db.update("entries", own, "source = ? AND reference = ? AND kind = 'income' AND reviewed = 0",
                    new String[]{entry.source(), entry.reference()});
        }
        return false;
    }

    private static boolean claimed(SQLiteDatabase db, Entry entry) {
        try (Cursor rows = db.rawQuery("SELECT 1 FROM claimed WHERE source = ? AND reference = ?",
                new String[]{entry.source(), entry.reference()})) {
            return rows.moveToFirst();
        }
    }

    private static boolean known(SQLiteDatabase db, Entry entry) {
        try (Cursor rows = db.rawQuery("SELECT 1 FROM entries WHERE source = ? AND reference = ?",
                new String[]{entry.source(), entry.reference()})) {
            return rows.moveToFirst();
        }
    }

    /**
     * Finds an entry you made yourself for the same bank movement: same bank and kind, within a day
     * and a half, and the same amount (within a few percent, or within 15% when the message's
     * shillings are an estimate from dollars). Marks it matched so it can't match twice.
     */
    private static boolean claimHandmade(SQLiteDatabase db, Fact fact) {
        long slack = fact.estimated() ? fact.cents() * 15 / 100 : Math.max(5_000, fact.cents() * 3 / 100);
        String[] args = {fact.source(), fact.kind(), Long.toString(fact.time() - 129_600_000L), Long.toString(fact.time() + 129_600_000L),
                Long.toString(fact.cents() - slack), Long.toString(fact.cents() + slack), Long.toString(fact.cents())};
        try (Cursor rows = db.rawQuery("SELECT reference FROM entries WHERE sms = 0 AND source = ? AND kind = ? AND time BETWEEN ? AND ? "
                + "AND cents BETWEEN ? AND ? ORDER BY ABS(cents - ?) LIMIT 1", args)) {
            if (!rows.moveToFirst()) return false;
            ContentValues matched = new ContentValues();
            matched.put("sms", 2);
            db.update("entries", matched, "source = ? AND reference = ?", new String[]{fact.source(), rows.getString(0)});
            return true;
        }
    }

    /** Older versions read some times twelve hours out ("1:42 PMWithdraw" as 01:42). The message read again fixes it. */
    private static void fixTime(SQLiteDatabase db, Entry entry) {
        ContentValues row = new ContentValues();
        row.put("time", entry.time());
        db.update("entries", row, "source = ? AND reference = ? AND sms = 1 AND ABS(time - ?) >= 3600000",
                new String[]{entry.source(), entry.reference(), Long.toString(entry.time())});
    }

    /** Entries recovered from old messages, as "source:reference": the saving rule leaves them out. */
    Set<String> recovered() {
        Set<String> keys = new HashSet<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, reference FROM entries WHERE retro = 1", null)) {
            while (rows.moveToNext()) keys.add(rows.getString(0) + ":" + rows.getString(1));
        }
        return keys;
    }

    /**
     * Older versions saved money taken out of Ziidi or Etica as an investment, and didn't know loans
     * or repayments. A newer reading of the same message fixes those kinds, never a payment you tagged.
     */
    private static final Set<String> CORRECTABLE = Set.of("withdrawal", "loan", "repayment", "investment");

    private static boolean correct(SQLiteDatabase db, Entry entry) {
        boolean newKind = CORRECTABLE.contains(entry.kind());
        ContentValues row = new ContentValues();
        row.put("kind", entry.kind());
        row.put("category", entry.category());
        String where = "source = ? AND reference = ? AND reviewed = 0 AND kind != ? AND "
                + (newKind ? "kind IN ('investment', 'income', 'transfer', 'expense')" : "kind = 'investment'");
        return db.update("entries", row, where, new String[]{entry.source(), entry.reference(), entry.kind()}) > 0;
    }

    /** Applies the reconcile rules to everything that shares one reference. Returns true if it learned an owner name. */
    private static boolean reconcile(SQLiteDatabase db, String reference, boolean catchingUp) {
        List<Reconcile.Move> moves = moves(db, "reference = ?", new String[]{reference});
        List<Reconcile.Echo> echoes = new ArrayList<>();
        try (Cursor rows = db.rawQuery("SELECT source, reference, echo, counterparty, cents FROM echoes WHERE reference = ?",
                new String[]{reference})) {
            while (rows.moveToNext()) {
                echoes.add(new Reconcile.Echo(rows.getString(0), rows.getString(1), Fact.Echo.valueOf(rows.getString(2)),
                        rows.getString(3), rows.getLong(4)));
            }
        }
        if (moves.isEmpty()) return false;
        Reconcile.Outcome outcome = Reconcile.group(moves, echoes,
                merchant -> category(db, Categories.key(merchant), Categories.guess(merchant, "expense")), owners(db));
        for (Reconcile.Change change : outcome.changes()) {
            apply(db, change);
            // An old entry a bank's message shows was spending (a till behind "Equity Paybill Account")
            // is history, not a new payment: the saving rule doesn't charge it and it doesn't nag.
            if (catchingUp && "expense".equals(change.kind())) {
                db.execSQL("UPDATE entries SET retro = 1 WHERE source = ? AND reference = ? AND reviewed = 0",
                        new Object[]{change.source(), change.reference()});
            }
        }
        boolean learned = false;
        for (String name : outcome.owners()) learned |= learnOwner(db, name);
        return learned;
    }

    private static List<Reconcile.Move> moves(SQLiteDatabase db, String where, String[] args) {
        List<Reconcile.Move> moves = new ArrayList<>();
        try (Cursor rows = db.rawQuery("SELECT source, reference, kind, category, merchant, cents, time, reviewed, bank_send FROM entries WHERE "
                + where, args)) {
            while (rows.moveToNext()) {
                moves.add(new Reconcile.Move(rows.getString(0), rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getLong(5), rows.getLong(6), rows.getInt(7) != 0, rows.getInt(8) != 0));
            }
        }
        return moves;
    }

    private static void apply(SQLiteDatabase db, Reconcile.Change change) {
        ContentValues row = new ContentValues();
        if (change.kind() != null) row.put("kind", change.kind());
        if (change.category() != null) row.put("category", change.category());
        if (change.merchant() != null) {
            row.put("merchant", change.merchant());
            row.put("merchant_key", Categories.key(change.merchant()));
        }
        if (row.size() == 0) return;
        db.update("entries", row, "source = ? AND reference = ? AND reviewed = 0", new String[]{change.source(), change.reference()});
    }

    /** PesaLink between your own banks: each side has its own reference, so they pair by amount and time. */
    private static boolean pairTransfers(SQLiteDatabase db, String source, String reference) {
        List<Reconcile.Move> anchor = moves(db, "source = ? AND reference = ?", new String[]{source, reference});
        if (anchor.isEmpty()) return false;
        Reconcile.Move move = anchor.get(0);
        List<Reconcile.Move> nearby = moves(db, "cents = ? AND source != ? AND time BETWEEN ? AND ?", new String[]{
                Long.toString(move.cents()), source, Long.toString(move.time() - 86_400_000L), Long.toString(move.time() + 86_400_000L)});
        Reconcile.Move[] pair = Reconcile.pair(move, nearby);
        if (pair == null) return false;
        for (Reconcile.Move side : pair) {
            apply(db, new Reconcile.Change(side.source(), side.reference(), "transfer", Categories.OTHER, null));
        }
        return learnOwner(db, Reconcile.bareName(pair[0].merchant()));
    }

    /** Once an owner name is known, earlier transfers to that name are moves between your own accounts. */
    private static void settleOwnTransfers(SQLiteDatabase db) {
        Set<String> owners = owners(db);
        for (Reconcile.Move move : moves(db, "reviewed = 0 AND ((kind = 'transfer' AND category = 'Uncategorized') "
                + "OR (bank_send = 1 AND kind = 'expense'))", null)) {
            if (Reconcile.ownedBy(move.merchant(), owners)) {
                apply(db, new Reconcile.Change(move.source(), move.reference(), "transfer", Categories.OTHER, null));
            }
        }
    }

    private static Set<String> owners(SQLiteDatabase db) {
        Set<String> names = new HashSet<>();
        try (Cursor rows = db.rawQuery("SELECT name FROM owners", null)) {
            while (rows.moveToNext()) names.add(rows.getString(0));
        }
        return names;
    }

    /** Remembers a name as the owner's. Returns true if it's new. Single words are too loose to trust. */
    private static boolean learnOwner(SQLiteDatabase db, String name) {
        if (!Reconcile.personName(name)) return false;
        ContentValues row = new ContentValues();
        row.put("name", Reconcile.bareName(name));
        return db.insertWithOnConflict("owners", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    /**
     * A card purchase in dollars says only the card's balance after it, in shillings. With the
     * balance before (the previous message about the same card) the exact cost is the difference,
     * which replaces the estimate when the two agree roughly.
     */
    private static void exactFromBalance(SQLiteDatabase db, Fact fact) {
        long before = -1, beforeTime = Long.MIN_VALUE;
        String[] args = {fact.source(), fact.account(), Long.toString(fact.time()), fact.reference()};
        try (Cursor rows = db.rawQuery("SELECT balance, time FROM entries WHERE source = ? AND account = ? AND balance >= 0 "
                + "AND time <= ? AND reference != ? ORDER BY time DESC LIMIT 1", args)) {
            if (rows.moveToFirst()) { before = rows.getLong(0); beforeTime = rows.getLong(1); }
        }
        try (Cursor rows = db.rawQuery("SELECT balance, time FROM echoes WHERE source = ? AND account = ? AND balance >= 0 "
                + "AND time <= ? AND reference != ? ORDER BY time DESC LIMIT 1", args)) {
            if (rows.moveToFirst() && rows.getLong(1) > beforeTime) before = rows.getLong(0);
        }
        long exact = before - fact.balance();
        if (before < 0 || exact <= 0 || Math.abs(exact - fact.cents()) * 10 > fact.cents() * 3) return;
        ContentValues row = new ContentValues();
        row.put("cents", exact);
        row.put("estimated", 0);
        db.update("entries", row, "source = ? AND reference = ?", new String[]{fact.source(), fact.reference()});
    }

    /** What a bank alert added beyond the basics, for showing a card, a foreign amount or an estimate. */
    record Extra(String account, String original, boolean estimated) {}

    Map<String, Extra> extras() {
        Map<String, Extra> result = new HashMap<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, reference, account, original, estimated FROM entries "
                + "WHERE account IS NOT NULL OR original IS NOT NULL OR estimated = 1", null)) {
            while (rows.moveToNext()) {
                result.put(rows.getString(0) + ":" + rows.getString(1), new Extra(rows.getString(2), rows.getString(3), rows.getInt(4) != 0));
            }
        }
        return result;
    }

    /** Reconciles every reference that more than one message mentions, after an update that changed the rules. */
    void reconcileAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            List<String> references = new ArrayList<>();
            try (Cursor rows = db.rawQuery("SELECT reference FROM entries GROUP BY reference HAVING COUNT(*) > 1 "
                    + "UNION SELECT reference FROM echoes", null)) {
                while (rows.moveToNext()) references.add(rows.getString(0));
            }
            for (String reference : references) reconcile(db, reference, true);
            settleOwnTransfers(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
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

    boolean isPendingBankSend(Entry entry) {
        return !moves(getReadableDatabase(), "source = ? AND reference = ? AND bank_send = 1 AND reviewed = 0 "
                + "AND (kind = 'expense' OR (kind = 'transfer' AND category = 'Uncategorized'))",
                new String[]{entry.source(), entry.reference()}).isEmpty();
    }

    Set<String> reviewed() {
        Set<String> keys = new HashSet<>();
        // Payments recovered from old messages after an update don't join the queue to tag once
        // they're a month old: they can still be tagged from Analytics, but they don't nag.
        long month = System.currentTimeMillis() - 30L * 86_400_000L;
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, reference FROM entries WHERE reviewed = 1 OR (retro = 1 AND time < ?)",
                new String[]{Long.toString(month)})) {
            while (rows.moveToNext()) keys.add(rows.getString(0) + ":" + rows.getString(1));
        }
        return keys;
    }

    private static Entry read(Cursor rows) {
        return new Entry(rows.getString(0), rows.getString(1), rows.getLong(2), rows.getString(3),
            rows.getLong(4), rows.getLong(5), rows.getString(6), rows.getString(7));
    }

    /** A reversal cancels the movement it names: both become reversals, so neither counts. */
    private static void applyReversal(SQLiteDatabase db, Entry entry) {
        if (entry.source().equals("M-PESA")) { applyFullReversal(db, entry); return; }
        final String prefix = "Reversal of ";
        if (!entry.merchant().startsWith(prefix)) return;
        ContentValues reversed = new ContentValues();
        reversed.put("kind", "reversal");
        db.update("entries", reversed, "source = ? AND reference = ? AND cents = ? AND kind != 'reversal'",
                new String[]{entry.source(), entry.merchant().substring(prefix.length()).trim(), Long.toString(entry.cents())});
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
        ContentValues snapshot;
        synchronized (removed) { snapshot = removed.remove(entry.source() + ":" + entry.reference()); }
        // Where it came from, its card and any estimate come back too, so a restored bank purchase
        // isn't mistaken for one you typed in.
        if (snapshot != null) {
            for (String column : new String[]{"sms", "retro", "account", "original", "estimated", "balance",
                    "bank_send", "receipt_payee", "receipt_channel", "receipt_time", "receipt_received"}) {
                if (snapshot.containsKey(column)) row.put(column, snapshot.getAsString(column));
            }
        }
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

    /** The last few deleted rows exactly as they were, so Undo restores everything, not just the basics. */
    private final Map<String, ContentValues> removed = new java.util.LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, ContentValues> eldest) { return size() > 20; }
    };

    void remove(Entry entry) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            try (Cursor rows = db.rawQuery("SELECT * FROM entries WHERE source = ? AND reference = ?",
                    new String[]{entry.source(), entry.reference()})) {
                if (rows.moveToFirst()) {
                    ContentValues snapshot = new ContentValues();
                    android.database.DatabaseUtils.cursorRowToContentValues(rows, snapshot);
                    synchronized (removed) { removed.put(entry.source() + ":" + entry.reference(), snapshot); }
                }
            }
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
            // A budget line moves too, adding to the other's amount when both are planned.
            try (Cursor rows = db.rawQuery("SELECT period_start, cents FROM budget WHERE line = ?", new String[]{from})) {
                while (rows.moveToNext()) {
                    String start = Long.toString(rows.getLong(0));
                    db.execSQL("INSERT OR IGNORE INTO budget (period_start, line, cents) VALUES (?, ?, 0)", new Object[]{start, to});
                    db.execSQL("UPDATE budget SET cents = cents + ? WHERE period_start = ? AND line = ?",
                            new Object[]{rows.getLong(1), start, to});
                }
            }
            db.delete("budget", "line = ?", new String[]{from});
            // So do its expected expenses, and its place among another line's.
            List<Object[]> moves = new ArrayList<>();
            try (Cursor rows = db.rawQuery("SELECT period_start, line, cents FROM budget WHERE instr(line, ?) > 0", new String[]{Budget.ITEM})) {
                while (rows.moveToNext()) {
                    String line = rows.getString(1);
                    int split = line.indexOf(Budget.ITEM);
                    String owner = line.substring(0, split), item = line.substring(split + Budget.ITEM.length());
                    String renamed = (owner.equals(from) ? to : owner) + Budget.ITEM + (item.equals(from) ? to : item);
                    if (!renamed.equals(line)) moves.add(new Object[]{rows.getLong(0), line, renamed, rows.getLong(2)});
                }
            }
            for (Object[] move : moves) {
                db.delete("budget", "period_start = ? AND line = ?", new String[]{move[0].toString(), (String) move[1]});
                db.execSQL("INSERT OR IGNORE INTO budget (period_start, line, cents) VALUES (?, ?, 0)", new Object[]{move[0], move[2]});
                db.execSQL("UPDATE budget SET cents = cents + ? WHERE period_start = ? AND line = ?", new Object[]{move[3], move[0], move[2]});
            }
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
        // Older records may have no reference; restoring one keeps it that way.
        if (reference == null) row.putNull("reference");
        else row.put("reference", reference.toUpperCase(Locale.ROOT));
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

    // ---------------------------------------------------------------- budget

    /** The plan rows a period starting on {@code startDay} uses: the latest snapshot on or before it. */
    Map<String, Long> budget(long startDay) {
        Map<String, Long> rows = new java.util.LinkedHashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor snapshot = db.rawQuery("SELECT MAX(period_start) FROM budget WHERE period_start <= ?",
                new String[]{Long.toString(startDay)})) {
            if (!snapshot.moveToFirst() || snapshot.isNull(0)) return rows;
            try (Cursor lines = db.rawQuery("SELECT line, cents FROM budget WHERE period_start = ? ORDER BY rowid",
                    new String[]{Long.toString(snapshot.getLong(0))})) {
                while (lines.moveToNext()) rows.put(lines.getString(0), lines.getLong(1));
            }
        }
        return rows;
    }

    /** True once any budget has been planned. */
    boolean hasBudget() {
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT 1 FROM budget LIMIT 1", null)) {
            return rows.moveToFirst();
        }
    }

    /** Saves the plan for the period starting on {@code startDay}, and for later periods that don't have their own. */
    void saveBudget(long startDay, Map<String, Long> rows) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("budget", "period_start = ?", new String[]{Long.toString(startDay)});
            for (Map.Entry<String, Long> row : rows.entrySet()) {
                ContentValues values = new ContentValues();
                values.put("period_start", startDay);
                values.put("line", row.getKey());
                values.put("cents", row.getValue());
                db.insert("budget", null, values);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---------------------------------------------------------------- supported institutions

    /** How much Rill has read from one institution. */
    record Activity(int movements, int echoes, long last) {}

    /** By source name ("I&M", "M-PESA"), from movements and the echoes that confirmed them. */
    Map<String, Activity> activity() {
        Map<String, Activity> result = new HashMap<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, COUNT(*), MAX(time) FROM entries GROUP BY source", null)) {
            while (rows.moveToNext()) result.put(rows.getString(0), new Activity(rows.getInt(1), 0, rows.getLong(2)));
        }
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, COUNT(*), MAX(time) FROM echoes GROUP BY source", null)) {
            while (rows.moveToNext()) {
                Activity seen = result.getOrDefault(rows.getString(0), new Activity(0, 0, 0));
                result.put(rows.getString(0), new Activity(seen.movements(), rows.getInt(1), Math.max(seen.last(), rows.getLong(2))));
            }
        }
        return result;
    }

    /** A message from a supported institution that Rill couldn't read, with its numbers masked. */
    record Unread(String source, String template, int count, long last) {}

    /**
     * Notes a message Rill didn't recognise, so a new kind of alert is visible rather than silently
     * missed. Numbers are masked: what's kept is the shape of the message, not its amounts or codes.
     * The same message seen again by a later sweep isn't counted twice. Returns whether it was new.
     */
    boolean noteUnread(String source, String body, long time) {
        String template = body.replaceAll("[\\s\\p{Z}]+", " ").trim().replaceAll("\\d", "#");
        if (template.length() > 600) template = template.substring(0, 600);
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("INSERT OR IGNORE INTO unread (source, template, count, last) VALUES (?, ?, 0, 0)", new Object[]{source, template});
        try (android.database.sqlite.SQLiteStatement update = db.compileStatement(
                "UPDATE unread SET count = count + 1, last = ? WHERE source = ? AND template = ? AND last < ?")) {
            update.bindLong(1, time);
            update.bindString(2, source);
            update.bindString(3, template);
            update.bindLong(4, time);
            return update.executeUpdateDelete() > 0;
        }
    }

    List<Unread> unread() {
        List<Unread> result = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT source, template, count, last FROM unread WHERE count > 0 ORDER BY last DESC", null)) {
            while (rows.moveToNext()) result.add(new Unread(rows.getString(0), rows.getString(1), rows.getInt(2), rows.getLong(3)));
        }
        return result;
    }

    void forgetUnread() {
        getWritableDatabase().delete("unread", null, null);
    }
}
