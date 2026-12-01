package ke.kigo.rill;

import android.content.Context;
import android.database.Cursor;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads M-PESA confirmations and bank alerts from the SMS inbox, for the import you ask for and for
 * the automatic sweep that catches anything the live path missed. Message text is parsed on the
 * phone and dropped, exactly like receipts Rill captures live.
 */
final class SmsImport {
    /**
     * What a read found. {@code fresh} are the entries from messages that arrived at or after the
     * {@code freshSince} you passed, so the sweep knows which are new enough to ask about.
     * {@code newest} is the latest message date seen, 0 when there were none.
     */
    /** A message from a supported sender that Rill didn't recognise. */
    record Unread(String source, String body, long time) {}

    record Result(int read, List<Fact> facts, List<Fact> fresh, long newest, List<Unread> unread) {
        /** The movements found, as ledger entries. */
        List<Entry> entries() {
            List<Entry> result = new ArrayList<>();
            for (Fact fact : facts) if (fact.role() == Fact.Role.MOVE) result.add(fact.entry());
            return result;
        }
    }

    private SmsImport() {}

    static Result read(Context context, long since) {
        return read(context, since, Long.MAX_VALUE);
    }

    /** Network-free but slow on big inboxes: call off the main thread. Oldest first. */
    static Result read(Context context, long since, long freshSince) {
        List<Fact> facts = new ArrayList<>();
        List<Fact> fresh = new ArrayList<>();
        int read = 0;
        List<Unread> unread = new ArrayList<>();
        long newest = 0;
        String[] projection = {Telephony.Sms.BODY, Telephony.Sms.ADDRESS, Telephony.Sms.DATE};
        // Only supported institutions' own sender IDs.
        List<String> senders = new ArrayList<>();
        for (Institutions.Institution institution : Institutions.ALL) {
            for (String sender : institution.senders()) {
                String upper = sender.toUpperCase(java.util.Locale.ROOT);
                senders.add(upper);
                // Some phones store M-PESA's ID with a non-breaking or Unicode hyphen.
                if (upper.contains("-")) { senders.add(upper.replace('-', '‑')); senders.add(upper.replace('-', '‐')); }
            }
        }
        String selection = "UPPER(TRIM(" + Telephony.Sms.ADDRESS + ")) IN (" + String.join(",", java.util.Collections.nCopies(senders.size(), "?"))
                + ") AND " + Telephony.Sms.DATE + " >= ?";
        List<String> args = new ArrayList<>(senders);
        args.add(Long.toString(since));
        try (Cursor rows = context.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, projection,
                selection, args.toArray(new String[0]), Telephony.Sms.DATE + " ASC")) {
            if (rows == null) return new Result(0, facts, fresh, 0, unread);
            while (rows.moveToNext()) {
                long date = rows.getLong(2);
                newest = Math.max(newest, date);
                Reading reading = SmsSource.read(rows.getString(1), rows.getString(0), date);
                if (reading == null) continue;
                read++;
                if (!reading.understood()) {
                    Institutions.Institution from = Institutions.from(rows.getString(1));
                    unread.add(new Unread(from == null ? rows.getString(1) : from.name(), rows.getString(0), date));
                }
                facts.addAll(reading.facts());
                if (date >= freshSince) fresh.addAll(reading.facts());
            }
        }
        return new Result(read, facts, fresh, newest, unread);
    }
}
