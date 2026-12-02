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
        channel.setDescription("Asks what a new M-PESA payment was for, so it can be categorized and saved");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        return notifications;
    }

    /** Asks about a new payment: a popup over the current app when allowed, otherwise a notification. */
    static void show(Context context, Entry entry) {
        if (!needsPrompt(entry)) return;
        if (CheckInPopup.available(context)) CheckInPopup.show(context, entry);
        else notify(context, entry);
    }

    /**
     * A quick note that a payment was filed without asking, like "KSh 518 for Glovo saved to
     * Dining": a short card over the current app, or a notification that clears itself.
     */
    static void saved(Context context, Entry entry) {
        String message = savedMessage(entry);
        String detail = savedDetail(context, entry);
        if (CheckInPopup.available(context)) CheckInPopup.saved(context, entry, message, detail);
        else if (Notice.shows(context, Notices.Level.NORMAL, false)) notifySaved(context, entry, message, detail);
    }

    static String savedMessage(Entry entry) {
        return Money.format(entry.cents()) + " for " + Names.pretty(entry.merchant()) + " saved to " + entry.category();
    }

    static String savedDetail(Context context, Entry entry) {
        long saving = SavingPlan.load(context).contribution(entry);
        String budget = Budgets.afterPayment(context, entry);
        if (budget != null) return budget + " · Tap to change";
        return (saving > 0 ? Money.format(saving) + " toward " + Accounts.current(context).name() + " · " : "") + "Tap to change";
    }

    static void notifySaved(Context context, Entry entry, String message, String detail) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null || !notifications.areNotificationsEnabled()
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                SAVED_CHANNEL_ID, "Saved payments", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("A quick note when a payment is categorized without asking you");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        Notification done = new Notification.Builder(context, SAVED_CHANNEL_ID)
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
                .setWhen(entry.time())
                .build();
        try {
            notifications.notify(entry.reference(), NOTIFICATION_ID, done);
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

    static void notify(Context context, Entry entry) {
        if (!needsPrompt(entry)) return;
        NotificationManager notifications = manager(context);
        if (notifications == null) return;

        boolean transfer = ReceiptParser.isAmbiguousTransfer(entry);
        PendingIntent open = open(context, entry);

        Entry asExpense = new Entry(entry.source(), entry.reference(), entry.time(), entry.merchant(),
                entry.cents(), entry.feeCents(), "expense", entry.category());
        long saving = SavingPlan.load(context).contribution(asExpense);
        String title = Money.format(entry.cents()) + (transfer ? " to " : " at ") + Names.pretty(entry.merchant());
        String question = saving > 0
                ? "What was it for? Tag it to put " + Money.format(saving) + " toward " + Accounts.current(context).name() + "."
                : "What was it for?";

        Notification.Builder builder = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle(title)
                .setContentText(question)
                .setStyle(new Notification.BigTextStyle().bigText(question))
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(new Notification.Builder(context, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_rill)
                        .setContentTitle("New payment to review")
                        .build())
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setWhen(entry.time());

        List<String> quick = Ledger.open(context).topCategories(transfer ? 2 : 3);
        for (String category : quick) builder.addAction(action(context, entry, category, category));
        if (transfer) builder.addAction(action(context, entry, ReviewActions.TRANSFER, "Transfer"));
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
        Notification done = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle(message)
                .setContentText(Money.format(entry.cents()) + " · " + Names.pretty(entry.merchant()))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setTimeoutAfter(6000)
                .build();
        try {
            notifications.notify(entry.reference(), NOTIFICATION_ID, done);
        } catch (SecurityException permissionChanged) {
            dismiss(context, entry.reference());
        }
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
