package ke.kigo.rill;

import android.app.Notification;
import android.app.Person;
import android.content.ComponentName;
import android.net.Uri;
import android.os.BadParcelableException;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Telephony;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * The backup path: reads M-PESA receipts from the SMS app's notifications, for phones where SMS
 * access is off. With SMS access on it still runs, and each M-PESA notification also triggers an
 * inbox check. Either way receipts go through {@link Capture}, so one seen twice is saved once.
 */
public final class ReceiptNotifications extends NotificationListenerService {
    static final String ACTION_CHANGED = "ke.kigo.rill.LEDGER_CHANGED";
    /**
     * How old a message in a notification can be and still be captured. Generous on purpose: the
     * timestamp is often the network's, and phones with a wrong clock or a delayed SMS were losing
     * receipts to a short window. Deleted payments stay deleted, so re-reading old ones is safe.
     */
    private static final long CAPTURE_WINDOW_MS = TimeUnit.DAYS.toMillis(1);
    private static final long CLOCK_SKEW_MS = TimeUnit.MINUTES.toMillis(10);
    /** Messaging apps whose notifications are read even when Android reports no default SMS app. */
    private static final Set<String> MESSAGING = Set.of("com.google.android.apps.messaging", "com.android.messaging",
            "com.samsung.android.messaging", "com.android.mms");

    @Override public void onListenerConnected() {
        Updater.schedule(this);
        PlanAlerts.schedule(this);
        Capture.start(this);
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (RuntimeException notYetBound) {
            return;
        }
        if (active == null) return;
        for (StatusBarNotification notification : active) capture(notification);
    }

    @Override public void onListenerDisconnected() {
        // Android unbinds listeners under memory pressure and doesn't always come back by itself.
        try {
            requestRebind(new ComponentName(this, ReceiptNotifications.class));
        } catch (RuntimeException notAllowed) {
            // Access was withdrawn; the SMS broadcast and the inbox sweep still apply.
        }
    }

    @Override public void onNotificationPosted(StatusBarNotification notification) {
        capture(notification);
    }

    private void capture(StatusBarNotification posted) {
        try {
            if (posted == null || !fromMessagingApp(posted.getPackageName())) return;
            Notification notification = posted.getNotification();
            if (notification == null || notification.extras == null
                    || (notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
                return;
            }
            List<Fact> entries = new ArrayList<>();
            List<Fact> askable = new ArrayList<>();
            extract(notification, posted.getPostTime(), System.currentTimeMillis(), entries, askable);
            if (entries.isEmpty()) return;
            Capture.live(this, entries, askable, null);
            // The notification is also a sign a new SMS is in the inbox: double-check it there.
            Capture.sweep(this, 1500);
        } catch (BadParcelableException | ClassCastException malformedNotification) {
            // Another app's notification Rill can't read.
        } catch (RuntimeException unexpected) {
            // Never let one odd notification take down the listener.
        }
    }

    private boolean fromMessagingApp(String packageName) {
        if (packageName == null) return false;
        String smsPackage = Telephony.Sms.getDefaultSmsPackage(this);
        return packageName.equals(smsPackage) || (smsPackage == null && MESSAGING.contains(packageName));
    }

    private static void extract(Notification notification, long postTime, long now, List<Fact> entries, List<Fact> askable) {
        Bundle extras = notification.extras;
        Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable.class);
        long when = notification.when > 0 ? notification.when : postTime;
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        if (messages != null && messages.length > 0) {
            for (Notification.MessagingStyle.Message message :
                    Notification.MessagingStyle.Message.getMessagesFromBundleArray(messages)) {
                if (message.getText() == null || !within(message.getTimestamp(), now, CAPTURE_WINDOW_MS)) continue;
                String sender = sender(message.getSenderPerson());
                add(SmsSource.facts(sender, message.getText().toString(), message.getTimestamp()),
                        within(message.getTimestamp(), now, Capture.ASK_WINDOW_MS), entries, askable);
            }
        } else if (within(when, now, CAPTURE_WINDOW_MS)) {
            boolean ask = within(when, now, Capture.ASK_WINDOW_MS);
            // In AOSP Messaging the regular text is the latest SMS; expanded text can include history.
            CharSequence latest = extras.getCharSequence(Notification.EXTRA_TEXT);
            // Without a message list the title is the sender's name: M-PESA, or a supported bank's ID.
            String sender = SmsSource.isMpesa(title) ? "MPESA" : title != null && Institutions.from(title.toString()) != null ? title.toString() : "";
            if (latest != null) add(SmsSource.facts(sender, latest.toString(), when), ask, entries, askable);
            CharSequence expanded = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (entries.isEmpty() && expanded != null && !sender.isEmpty()) {
                for (Fact fact : SmsSource.facts(sender, expanded.toString(), when)) {
                    if (within(fact.time(), now, CAPTURE_WINDOW_MS)) {
                        add(List.of(fact), ask && within(fact.time(), now, Capture.ASK_WINDOW_MS), entries, askable);
                    }
                }
            }
        }
    }

    private static void add(List<Fact> parsed, boolean ask, List<Fact> entries, List<Fact> askable) {
        entries.addAll(parsed);
        if (ask) askable.addAll(parsed);
    }

    /** "MPESA" for M-PESA itself, else the sender's number when the app shares it, so forged bank alerts are dropped. */
    private static String sender(Person person) {
        if (isMpesaSender(person)) return "MPESA";
        String uri = person == null ? null : person.getUri();
        int colon = uri == null ? -1 : uri.indexOf(':');
        if (colon > 0) return Uri.decode(uri.substring(colon + 1));
        // No address shared: a supported bank's sender ID shown as the name is the next best thing.
        CharSequence name = person == null ? null : person.getName();
        return name != null && Institutions.from(name.toString()) != null ? name.toString() : "";
    }

    /** A contact named after M-PESA's sender is still a person: the address decides when there is one. */
    private static boolean isMpesaSender(Person sender) {
        if (sender == null) {
            return false;
        }
        CharSequence name = sender.getName();
        String uri = sender.getUri();
        if (uri != null) {
            int colon = uri.indexOf(':');
            if (colon > 0) {
                String scheme = uri.substring(0, colon).toLowerCase(Locale.ROOT);
                if (scheme.equals("tel") || scheme.equals("sms") || scheme.equals("smsto")) {
                    return isMpesa(uri.substring(colon + 1)) && (name == null || isMpesa(name));
                }
            }
        }
        return isMpesa(name);
    }

    private static boolean isMpesa(CharSequence sender) {
        return SmsSource.isMpesa(sender);
    }

    private static boolean within(long time, long now, long window) {
        return time > 0 && time >= now - window && time <= now + CLOCK_SKEW_MS;
    }
}
