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
    record Result(int read, List<Entry> entries, List<Entry> fresh, long newest) {}

    private SmsImport() {}

    static Result read(Context context, long since) {
        return read(context, since, Long.MAX_VALUE);
    }

    /** Network-free but slow on big inboxes: call off the main thread. Oldest first. */
    static Result read(Context context, long since, long freshSince) {
        List<Entry> entries = new ArrayList<>();
        List<Entry> fresh = new ArrayList<>();
        int read = 0;
        long newest = 0;
        String[] projection = {Telephony.Sms.BODY, Telephony.Sms.ADDRESS, Telephony.Sms.DATE};
        // M-PESA's own messages, plus bank alerts, which all mention M-PESA.
        String selection = "(UPPER(" + Telephony.Sms.ADDRESS + ") IN ('MPESA', 'M-PESA') OR UPPER(" + Telephony.Sms.BODY
                + ") LIKE '%MPESA%' OR UPPER(" + Telephony.Sms.BODY + ") LIKE '%M-PESA%') AND " + Telephony.Sms.DATE + " >= ?";
        try (Cursor rows = context.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, projection,
                selection, new String[]{Long.toString(since)}, Telephony.Sms.DATE + " ASC")) {
            if (rows == null) return new Result(0, entries, fresh, 0);
            while (rows.moveToNext()) {
                long date = rows.getLong(2);
                newest = Math.max(newest, date);
                String address = rows.getString(1);
                List<Entry> parsed = SmsSource.parse(address, rows.getString(0), date);
                if (SmsSource.isMpesa(address) || !parsed.isEmpty()) read++;
                if (parsed.isEmpty()) continue;
                entries.addAll(parsed);
                if (date >= freshSince) fresh.addAll(parsed);
            }
        }
        return new Result(read, entries, fresh, newest);
    }
}
