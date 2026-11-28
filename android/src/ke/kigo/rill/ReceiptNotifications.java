package ke.kigo.rill;

import android.app.Notification;
import android.app.Person;
import android.content.Intent;
import android.os.BadParcelableException;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Telephony;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class ReceiptNotifications extends NotificationListenerService {
    static final String ACTION_CHANGED = "ke.kigo.rill.LEDGER_CHANGED";
    private static final long RECENT_WINDOW_MS = TimeUnit.MINUTES.toMillis(5);
    private static final long CLOCK_SKEW_MS = TimeUnit.SECONDS.toMillis(30);
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    @Override public void onListenerConnected() {
        Updater.schedule(this);
        PlanAlerts.schedule(this);
        StatusBarNotification[] active = getActiveNotifications();
        if (active == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (StatusBarNotification notification : active) {
            if (recent(notification.getPostTime(), now)) {
                capture(notification);
            }
        }
    }

    @Override public void onNotificationPosted(StatusBarNotification notification) {
        capture(notification);
    }

    @Override public void onDestroy() {
        writer.shutdown();
        super.onDestroy();
    }

    private void capture(StatusBarNotification posted) {
        String smsPackage = Telephony.Sms.getDefaultSmsPackage(this);
        if (posted == null || smsPackage == null || !smsPackage.equals(posted.getPackageName())) {
            return;
        }
        Notification notification = posted.getNotification();
        if (notification.extras == null || (notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }
        List<Entry> entries;
        try {
            entries = extract(notification, posted.getPostTime(), System.currentTimeMillis());
        } catch (BadParcelableException malformedNotification) {
            return;
        }
        if (!entries.isEmpty()) {
            writer.execute(() -> save(entries));
        }
    }

    private static List<Entry> extract(Notification notification, long postTime, long now) {
        List<Entry> entries = new ArrayList<>();
        Bundle extras = notification.extras;
        Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable.class);
        if (messages != null && messages.length > 0) {
            for (Notification.MessagingStyle.Message message :
                    Notification.MessagingStyle.Message.getMessagesFromBundleArray(messages)) {
                if (message.getText() == null || !recent(message.getTimestamp(), now)) continue;
                if (isMpesaSender(message.getSenderPerson())) {
                    entries.addAll(ReceiptParser.parse(message.getText().toString()));
                } else {
                    Entry bank = BankParser.parse(message.getText().toString(), message.getTimestamp());
                    if (bank != null) entries.add(bank);
                }
            }
        } else if (!isMpesa(extras.getCharSequence(Notification.EXTRA_TITLE))
                && recent(notification.when > 0 ? notification.when : postTime, now)) {
            CharSequence latest = extras.getCharSequence(Notification.EXTRA_TEXT);
            Entry bank = latest == null ? null : BankParser.parse(latest.toString(), notification.when > 0 ? notification.when : postTime);
            if (bank != null) entries.add(bank);
        } else if (isMpesa(extras.getCharSequence(Notification.EXTRA_TITLE))
                && recent(notification.when > 0 ? notification.when : postTime, now)) {
            // In AOSP Messaging the regular text is the latest SMS; expanded text can include history.
            CharSequence latest = extras.getCharSequence(Notification.EXTRA_TEXT);
            if (latest != null) {
                entries.addAll(ReceiptParser.parse(latest.toString()));
            }
            CharSequence expanded = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (entries.isEmpty() && expanded != null) {
                List<Entry> parsed = ReceiptParser.parse(expanded.toString());
                for (Entry entry : parsed) {
                    if (recent(entry.time(), now)) {
                        entries.add(entry);
                    }
                }
            }
        }
        return entries;
    }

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
        if (sender == null) {
            return false;
        }
        String name = sender.toString().trim().replace('\u2010', '-').replace('\u2011', '-');
        return name.equalsIgnoreCase("MPESA") || name.equalsIgnoreCase("M-PESA");
    }

    private static boolean recent(long time, long now) {
        return time > 0 && time >= now - RECENT_WINDOW_MS && time <= now + CLOCK_SKEW_MS;
    }

    private void save(List<Entry> entries) {
        Ledger ledger = Ledger.open(this);
        boolean changed = false;
        for (Entry entry : entries) {
            if (ledger.add(Collections.singletonList(entry)) > 0) {
                changed = true;
                Entry stored = ledger.find(entry.source(), entry.reference());
                if (stored != null) {
                    ReviewAlerts.show(this, stored);
                }
            }
        }
        if (changed) {
            ledger.markInvestments(Accounts.members(this));
            PlanAlerts.refresh(this);
            sendBroadcast(new Intent(ACTION_CHANGED).setPackage(getPackageName()));
        }
    }
}
