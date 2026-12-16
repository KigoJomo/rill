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
    private static final String READY_SINCE = "etica_batch_ready_since";
    private static final String LAST_REMINDED = "etica_last_reminded";
    static final String REMIND_DAYS = "remind_days";
    static final int DEFAULT_REMIND_DAYS = 3;
    private static final int NOTIFICATION_ID = 2;
    private static final int JOB_ID = 42;
    private static final int READY_JOB = 47;
    private static final long QUIET_MS = 5 * 60_000L;

    private PlanAlerts() {}

    /** Days between reminders while money waits to be invested; 0 means only the first alert. */
    static int remindDays(Context context) {
        return context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE).getInt(REMIND_DAYS, DEFAULT_REMIND_DAYS);
    }

    static void setRemindDays(Context context, int days) {
        context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE).edit().putInt(REMIND_DAYS, days).apply();
        schedule(context);
    }

    /** A light check every few hours, so a reminder lands within a few hours of being due. */
    static void schedule(Context context) {
        try {
            android.app.job.JobScheduler jobs = context.getSystemService(android.app.job.JobScheduler.class);
            if (jobs == null) return;
            if (remindDays(context) <= 0) { jobs.cancel(JOB_ID); return; }
            if (jobs.getPendingJob(JOB_ID) != null) return;
            jobs.schedule(new android.app.job.JobInfo.Builder(JOB_ID, new android.content.ComponentName(context, PlanJob.class))
                    .setPeriodic(java.util.concurrent.TimeUnit.HOURS.toMillis(6), java.util.concurrent.TimeUnit.HOURS.toMillis(1))
                    .setPersisted(true)
                    .build());
        } catch (RuntimeException refused) {
            // Reminders are a convenience; the first alert still comes from refresh().
        }
    }

    private static void defer(Context context, long delay) {
        android.app.job.JobScheduler jobs = context.getSystemService(android.app.job.JobScheduler.class);
        try {
            if (jobs == null || jobs.getPendingJob(READY_JOB) != null) return;
            jobs.schedule(new android.app.job.JobInfo.Builder(READY_JOB, new android.content.ComponentName(context, PlanJob.class))
                    .setMinimumLatency(delay).setPersisted(true).build());
        } catch (RuntimeException unavailable) {
            // A later refresh can still deliver the reminder.
        }
    }

    static synchronized void refresh(Context context) {
        RillWidget.refresh(context);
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
            if (preferences.contains(READY_SINCE)) {
                android.app.job.JobScheduler jobs = context.getSystemService(android.app.job.JobScheduler.class);
                if (jobs != null) jobs.cancel(READY_JOB);
            }
            if (notified || preferences.contains(READY_SINCE)) {
                preferences.edit().remove(READY_NOTIFIED).remove(READY_SINCE).remove(LAST_REMINDED).apply();
            }
            return;
        }
        long now = System.currentTimeMillis();
        long since = preferences.getLong(READY_SINCE, 0);
        if (since == 0) {
            since = now;
            preferences.edit().putLong(READY_SINCE, since).apply();
        }
        // A target first reached by this payment gets one later reminder, even when repeats
        // are disabled. The job recomputes the amount, so an intervening deposit cancels it.
        if (!notified && now - since < QUIET_MS) {
            defer(context, Math.min(QUIET_MS, QUIET_MS - (now - since)));
            return;
        }
        int every = remindDays(context);
        long last = preferences.getLong(LAST_REMINDED, 0);
        boolean due = !notified || (every > 0 && now - last >= every * 86_400_000L - 3_600_000L);
        if (!due || !notifications.areNotificationsEnabled()
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        if (ReceiptActivity.presenting()) {
            defer(context, QUIET_MS);
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Ready to invest", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Reminds you when money set aside is ready to invest");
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
        long waiting = (now - since) / 86_400_000L;
        String title = !notified ? amount + " ready to invest" : amount + " is still waiting to be invested";
        String fund = Accounts.current(context).name();
        String text = !notified ? "Your " + fund + " batch target is reached. Tap to invest."
                : "Ready for " + (waiting <= 1 ? "a day" : waiting + " days") + ". Money in " + fund + " earns from the next business day. Tap to invest.";
        Notification preview = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setContentTitle("Rill savings update")
                .setShowWhen(false)
                .build();
        Notification alert = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setColor(0xff2f7cf6)
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(preview)
                .setAutoCancel(true)
                .setShowWhen(false)
                .build();
        try {
            notifications.notify(NOTIFICATION_ID, alert);
            preferences.edit().putBoolean(READY_NOTIFIED, true).putLong(LAST_REMINDED, now).apply();
        } catch (SecurityException permissionChanged) {
            // A later refresh can post the reminder if permission is restored.
        }
    }
}
