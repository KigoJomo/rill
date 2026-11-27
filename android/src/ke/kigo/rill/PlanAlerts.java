package ke.kigo.rill;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;


final class PlanAlerts {
    static final String ACTION_PLAN = "ke.kigo.rill.OPEN_SAVING_PLAN";
    private static final String CHANNEL_ID = "etica_saving_plan";
    private static final String READY_NOTIFIED = "etica_batch_ready_notified";
    private static final int NOTIFICATION_ID = 2;

    private PlanAlerts() {}

    static synchronized void refresh(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null) {
            return;
        }
        SharedPreferences preferences = context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE);
        boolean notified = preferences.getBoolean(READY_NOTIFIED, false);
        SavingPlan plan = SavingPlan.load(context);
        long pending = 0L;
        if (plan.active()) {
            Ledger ledger = Ledger.open(context);
            pending = plan.pending(ledger.entries(), ledger.funding());
        }
        long target = plan.batch() * 100L;
        if (!plan.active() || pending < target) {
            notifications.cancel(NOTIFICATION_ID);
            if (notified) {
                preferences.edit().remove(READY_NOTIFIED).apply();
            }
            return;
        }
        if (notified || !notifications.areNotificationsEnabled()
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Ready to invest", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Reminds you when your planned Etica contribution reaches its batch target");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        NotificationChannel currentChannel = notifications.getNotificationChannel(CHANNEL_ID);
        if (currentChannel == null || currentChannel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
            return;
        }

        Intent planIntent = new Intent(context, MainActivity.class).setAction(ACTION_PLAN)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(context, 0, planIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String amount = Money.format(pending);
        Notification preview = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setContentTitle("Rill savings update")
                .setShowWhen(false)
                .build();
        Notification alert = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setContentTitle(amount + " ready to invest")
                .setContentText("Your Etica batch target is reached. Tap to invest with M-PESA.")
                .setColor(0xff2f7cf6)
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(preview)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build();
        try {
            notifications.notify(NOTIFICATION_ID, alert);
            preferences.edit().putBoolean(READY_NOTIFIED, true).apply();
        } catch (SecurityException permissionChanged) {
            // A later refresh can post the reminder if permission is restored.
        }
    }
}
