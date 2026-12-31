package ke.kigo.rill;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.util.List;

/** The "what was that?" prompt after a payment, with one-tap category buttons. */
final class ReviewAlerts {
    static final String ACTION_REVIEW = "ke.kigo.rill.REVIEW_RECEIPT";
    static final String EXTRA_REFERENCE = "review_reference";
    private static final String CHANNEL_ID = "receipt_review";
    private static final String SAVED_CHANNEL_ID = "receipt_saved";
    private static final String MISSED_CHANNEL_ID = "receipt_missed";
    private static final int NOTIFICATION_ID = 1;

    private ReviewAlerts() {}

    static boolean needsPrompt(Entry entry) {
        return ReceiptParser.isAmbiguousTransfer(entry)
                || (entry.kind().equals("expense") && entry.category().equals("Uncategorized"));
    }

    /** How long a bank's transfer gets to meet M-PESA's receipt for it before Rill asks who it was to. */
    static final long PAIRING_GRACE_MS = 30 * 60_000L;

    /**
     * Waiting in the app to be tagged: everything a check-in asks about, plus money a bank sent to a
     * phone or account that turned out not to be yours (no M-PESA receipt for it arrived on this phone).
     * Those don't pop up, as the receipt usually follows within seconds; they wait quietly instead.
     */
    static boolean needsTag(Entry entry, long now) {
        if (needsPrompt(entry)) return true;
        return !Reconcile.isMpesaSide(entry.source()) && !entry.source().equals("Cash") && entry.kind().equals("transfer")
                && entry.category().equals(Categories.UNCATEGORIZED) && entry.time() < now - PAIRING_GRACE_MS;
    }

    private static NotificationManager manager(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null || !notifications.areNotificationsEnabled()
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Payment check-ins", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Payment receipts, categories and reversals");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        return notifications;
    }

    /** Asks about a new payment: a popup over the current app when allowed, otherwise a notification. */
    static void show(Context context, Entry entry) {
        if (ReceiptActivity.presenting()) return;
        boolean prompt = needsPrompt(entry);
        if (!prompt && !Notice.shows(context, Notices.Level.NORMAL, false)) return;
        if (CheckInPopup.available(context)) CheckInPopup.show(context, entry);
        else if (prompt) notify(context, entry);
        else notifySaved(context, entry);
    }

    private static boolean addReceipt(Notification.Builder builder, Context context, Entry entry) {
        if (Ledger.open(context).receipt(entry.source(), entry.reference()) == null) return false;
        builder.addAction(new Notification.Action.Builder(null, "Show receipt",
                ReceiptActivity.pending(context, entry)).setAuthenticationRequired(true).build());
        return true;
    }

    static void notifySaved(Context context, Entry entry) {
        String message = Money.format(entry.cents()) + " · " + Names.pretty(entry.merchant());
        String detail = entry.category() + " · Tap to change";
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null || !notifications.areNotificationsEnabled()
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                SAVED_CHANNEL_ID, "Saved payments", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("When a payment is categorized for you");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        Notification.Builder done = new Notification.Builder(context, SAVED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle(message)
                .setContentText(detail)
                .setContentIntent(open(context, entry))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(new Notification.Builder(context, SAVED_CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_rill)
                        .setContentTitle("Payment saved")
                        .build())
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setTimeoutAfter(10_000)
                .setWhen(entry.time());
        addReceipt(done, context, entry);
        try {
            notifications.notify(entry.reference(), NOTIFICATION_ID, done.build());
        } catch (SecurityException permissionChanged) {
            // The payment is saved either way.
        }
    }

    /** Opens the payment in Rill, to tag it or change its category. */
    static PendingIntent open(Context context, Entry entry) {
        Intent review = new Intent(context, MainActivity.class).setAction(ACTION_REVIEW)
                .setData(uri(entry, "open"))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_REFERENCE, entry.reference())
                .putExtra(ReviewActions.EXTRA_SOURCE, entry.source());
        return PendingIntent.getActivity(context, 0, review,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void notify(Context context, Entry entry) { ask(context, entry, CHANNEL_ID); }

    /**
     * The popup asked and went unanswered. The same question waits in the notification shade,
     * without a sound: they've been interrupted for this payment once already.
     */
    static void missed(Context context, Entry entry) {
        Entry current = Ledger.open(context).find(entry.source(), entry.reference());
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (current == null || notifications == null) return;
        NotificationChannel channel = new NotificationChannel(
                MISSED_CHANNEL_ID, "Payments to tag", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Payments whose popup closed before you answered");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        ask(context, current, MISSED_CHANNEL_ID);
    }

    private static void ask(Context context, Entry entry, String channel) {
        if (!needsPrompt(entry)) return;
        NotificationManager notifications = manager(context);
        if (notifications == null) return;

        boolean transfer = ReceiptParser.isAmbiguousTransfer(entry) || Ledger.open(context).isPendingBankSend(entry);
        PendingIntent open = open(context, entry);

        String title = Money.format(entry.cents()) + " · " + Names.pretty(entry.merchant());
        String question = "What was it for?";

        Notification.Builder builder = new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle(title)
                .setContentText(question)
                .setStyle(new Notification.BigTextStyle().bigText(question))
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(new Notification.Builder(context, channel)
                        .setSmallIcon(R.drawable.ic_stat_rill)
                        .setContentTitle("New payment to review")
                        .build())
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setWhen(entry.time());

        int actions = addReceipt(builder, context, entry) ? 2 : 3;
        List<String> quick = Ledger.open(context).topCategories(transfer ? actions - 1 : actions);
        for (String category : quick) builder.addAction(action(context, entry, category, category));
        if (transfer) builder.addAction(action(context, entry, ReviewActions.TRANSFER,
                Ledger.open(context).isPendingBankSend(entry) ? "My account" : "Transfer"));
        try {
            notifications.notify(entry.reference(), NOTIFICATION_ID, builder.build());
        } catch (SecurityException permissionChanged) {
            // A notification permission change does not discard the saved receipt.
        }
    }

    /** Replaces the prompt with a short confirmation after a quick action. */
    static void confirm(Context context, Entry entry, String message) {
        NotificationManager notifications = manager(context);
        if (notifications == null) return;
        Notification.Builder done = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle(message)
                .setContentText(Money.format(entry.cents()) + " · " + Names.pretty(entry.merchant()))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setTimeoutAfter(6000)
                .setContentIntent(open(context, entry));
        addReceipt(done, context, entry);
        try {
            notifications.notify(entry.reference(), NOTIFICATION_ID, done.build());
        } catch (SecurityException permissionChanged) {
            dismiss(context, entry.reference());
        }
    }

    static void reversed(Context context, Entry entry) {
        if (entry.merchant().startsWith("Reversal of ")) {
            dismiss(context, entry.merchant().substring("Reversal of ".length()).trim());
        }
        NotificationManager notifications = manager(context);
        if (notifications == null) return;
        Notification reversal = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setContentTitle("Payment reversed")
                .setContentText("Tap to review")
                .setContentIntent(open(context, entry))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build();
        notifications.notify(entry.reference(), NOTIFICATION_ID, reversal);
    }

    private static Notification.Action action(Context context, Entry entry, String category, String label) {
        Intent intent = new Intent(context, ReviewActions.class).setAction(ReviewActions.ACTION)
                .setData(uri(entry, category))
                .putExtra(ReviewActions.EXTRA_REFERENCE, entry.reference())
                .putExtra(ReviewActions.EXTRA_SOURCE, entry.source())
                .putExtra(ReviewActions.EXTRA_CATEGORY, category);
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, label, pending).build();
    }

    private static Uri uri(Entry entry, String part) {
        return new Uri.Builder().scheme("rill").authority("review")
                .appendPath(entry.source()).appendPath(entry.reference()).appendPath(part).build();
    }

    static void dismiss(Context context, String reference) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications != null) notifications.cancel(reference, NOTIFICATION_ID);
    }
}
