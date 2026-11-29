package ke.kigo.rill;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * The fast path: Android delivers every incoming SMS here the moment it arrives, before the SMS app
 * shows it, and starts Rill to do so if it isn't running. Only the system can send this broadcast
 * (the manifest requires BROADCAST_SMS), so an app can't feed Rill fake receipts this way.
 */
public final class SmsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        long arrived = System.currentTimeMillis();
        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        List<Entry> entries = new ArrayList<>();
        try {
            SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            List<String> addresses = new ArrayList<>();
            List<String> bodies = new ArrayList<>();
            if (parts != null) {
                for (SmsMessage part : parts) {
                    if (part == null) continue;
                    addresses.add(part.getDisplayOriginatingAddress());
                    bodies.add(part.getDisplayMessageBody());
                }
            }
            for (SmsSource.Message message : SmsSource.join(addresses, bodies)) {
                entries.addAll(SmsSource.parse(message.address(), message.body(), arrived));
            }
        } catch (RuntimeException malformed) {
            // A broken PDU: the inbox sweep reads the message once the SMS app has stored it.
        }
        // Everything it found is brand new, so all of it may be asked about.
        Capture.live(app, entries, entries, () -> {
            try {
                // Cross-check against the inbox once the SMS app has written the message down.
                Capture.ensure(app);
                Capture.sweep(app, 4000);
            } finally {
                pending.finish();
            }
        });
    }
}
