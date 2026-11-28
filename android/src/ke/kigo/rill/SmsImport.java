package ke.kigo.rill;

import android.content.Context;
import android.database.Cursor;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads past M-PESA confirmations from the SMS inbox. Only messages from MPESA are read; their text
 * is parsed on the phone and dropped, exactly like receipts Rill captures live.
 */
final class SmsImport {
    record Result(int read, List<Entry> entries) {}

    private SmsImport() {}

    /** Network-free but slow on big inboxes: call off the main thread. */
    static Result read(Context context, long since) {
        List<Entry> entries = new ArrayList<>();
        int read = 0;
        String[] projection = {Telephony.Sms.BODY, Telephony.Sms.ADDRESS, Telephony.Sms.DATE};
        // M-PESA's own messages, plus bank alerts, which all mention M-PESA.
        String selection = "(UPPER(" + Telephony.Sms.ADDRESS + ") IN ('MPESA', 'M-PESA') OR UPPER(" + Telephony.Sms.BODY
                + ") LIKE '%MPESA%' OR UPPER(" + Telephony.Sms.BODY + ") LIKE '%M-PESA%') AND " + Telephony.Sms.DATE + " >= ?";
        try (Cursor rows = context.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, projection,
                selection, new String[]{Long.toString(since)}, Telephony.Sms.DATE + " DESC")) {
            if (rows == null) return new Result(0, entries);
            while (rows.moveToNext()) {
                String body = rows.getString(0);
                if (body == null || body.length() > 4000) continue;
                String address = rows.getString(1) == null ? "" : rows.getString(1).trim();
                if (address.equalsIgnoreCase("MPESA") || address.equalsIgnoreCase("M-PESA")) {
                    read++;
                    entries.addAll(ReceiptParser.parse(body));
                } else {
                    Entry bank = BankParser.parse(body, rows.getLong(2));
                    if (bank != null) { read++; entries.add(bank); }
                }
            }
        }
        return new Result(read, entries);
    }
}
