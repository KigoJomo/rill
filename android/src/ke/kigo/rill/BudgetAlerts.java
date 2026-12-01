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

/**
 * Once a budget period ends, one note on how it went and a nudge to look at the next plan. The
 * review is what makes a budget stick: it's the moment to see what worked and adjust.
 */
final class BudgetAlerts {
    static final String ACTION_BUDGET = "ke.kigo.rill.OPEN_BUDGET";
    private static final String CHANNEL_ID = "budget_review";
    private static final String REVIEWED = "budget_reviewed_start";
    private static final int NOTIFICATION_ID = 3;

    private BudgetAlerts() {}

    /** A new way of counting periods starts the clock again, rather than reviewing a period under the old one. */
    static void restart(Context context, Budget.Period current) {
        context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE).edit()
                .putLong(REVIEWED, current.start().toEpochDay()).apply();
    }

    /** Cheap when nothing's changed: it only looks at the money once a new period has started. */
    static synchronized void check(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(SavingPlan.PREFS, Context.MODE_PRIVATE);
            if (!Budgets.on(context)) return;
            Budget.Cycle cycle = Budgets.cycle(context);
            Budget.Period current = cycle.at(Budgets.today());
            long start = current.start().toEpochDay();
            long reviewed = prefs.getLong(REVIEWED, -1);
            if (reviewed == start) return;
            prefs.edit().putLong(REVIEWED, start).apply();
            // The first look after planning or updating only starts the clock.
            if (reviewed == -1 || reviewed > start) return;
            Budget.Period last = cycle.previous(current);
            if (!Budgets.planned(context, last)) return;
            Budget.Plan plan = Budgets.plan(context, last);
            if (plan.spending() <= 0) return;
            Ledger ledger = Ledger.open(context);
            Budget.Review review = Budget.review(plan, Budget.actuals(ledger.entries(), Budgets.deposits(ledger), last, Budgets.NAIROBI), last);
            notify(context, review, current);
        } catch (RuntimeException unavailable) {
            // A missed review note is no loss; the Budget tab shows the same.
        }
    }

    private static void notify(Context context, Budget.Review review, Budget.Period next) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null || !notifications.areNotificationsEnabled()
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Budget review", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("How your budget went when a period ends");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notifications.createNotificationChannel(channel);
        String title = review.period().label() + (review.within()
                ? ": within your plan" : ": " + Money.format(review.spent() - review.planned()) + " over plan");
        StringBuilder text = new StringBuilder();
        text.append(review.lines() == 1 ? "Kept to 1 category" : "Kept to " + review.kept() + " of " + review.lines() + " categories");
        if (review.save() > 0) {
            text.append(review.saved() ? ". Savings goal met" : ". Saved " + Money.format(review.invested()) + " of " + Money.format(review.save()));
        }
        text.append(". Tap to review and check your plan for ").append(next.label()).append('.');
        Intent open = new Intent(context, MainActivity.class).setAction(ACTION_BUDGET)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Notification note = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rill)
                .setColor(0xff2f7cf6)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(context, 3, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(new Notification.Builder(context, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_rill).setContentTitle("Budget review").build())
                .setAutoCancel(true)
                .build();
        try {
            notifications.notify(NOTIFICATION_ID, note);
        } catch (SecurityException permissionChanged) {
            // The Budget tab shows the same review.
        }
    }
}
