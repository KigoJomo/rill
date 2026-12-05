package ke.kigo.rill;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

/**
 * The home-screen widget: what you've spent this month, how many payments wait for a tag, and
 * what's ready to invest, with one tap to tag or invest.
 */
public final class RillWidget extends AppWidgetProvider {
    static final String ACTION_TAG = "ke.kigo.rill.WIDGET_TAG";
    static final String ACTION_INVEST = "ke.kigo.rill.WIDGET_INVEST";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle options) { refresh(c); }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        refresh(context);
    }

    /** Redraws every Rill widget. Cheap when there are none. */
    static void refresh(Context context) {
        MetricWidget.refreshAll(context);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, RillWidget.class));
        if (ids == null || ids.length == 0) return;
        try {
            manager.updateAppWidget(ids, views(context));
        } catch (RuntimeException ignored) {
            // A launcher that refuses an update keeps showing the last one.
        }
    }

    static RemoteViews views(Context context) {
        Ledger ledger = Ledger.open(context);
        List<Entry> entries = ledger.entries();
        Set<String> reviewed = ledger.reviewed();
        long monthStart = LocalDate.now(NAIROBI).withDayOfMonth(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        long spent = 0;
        int toTag = 0;
        for (Entry entry : entries) {
            if (entry.time() >= monthStart && entry.kind().equals("expense")) spent += entry.cents();
            if (!reviewed.contains(entry.source() + ":" + entry.reference()) && ReviewAlerts.needsTag(entry, System.currentTimeMillis())) toTag++;
        }
        SavingPlan plan = SavingPlan.load(context);
        long pending = plan.active() ? plan.pending(entries, ledger.funding()) : 0;
        long target = plan.batch() * 100L;

        RemoteViews views = new RemoteViews(context.getPackageName(), Palette.of(context).dark() ? R.layout.widget : R.layout.widget_light);
        String primary = Money.format(spent - spent % 100);
        views.setTextViewText(R.id.widget_spent, primary);
        String label = "Spent in " + LocalDate.now(NAIROBI).getMonth()
                .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH);
        if (Budgets.on(context)) {
            // With a budget, what's left matters more than the month's spending.
            Budget.Period period = Budgets.cycle(context).at(Budgets.today());
            Budget.Plan budget = Budgets.plan(context, period);
            Budget.Overview look = Budget.overview(budget, Budget.actuals(entries, Budgets.deposits(ledger), period, NAIROBI),
                    period, Budgets.today());
            if (look.planned() > 0) {
                primary = Money.format(Math.abs(look.left()) - Math.abs(look.left()) % 100);
                views.setTextViewText(R.id.widget_spent, primary);
                label = look.left() >= 0 ? "Left to spend · " + look.daysLeft() + (look.daysLeft() == 1 ? " day" : " days")
                        : "Over budget";
            }
        }
        views.setTextViewText(R.id.widget_label, label);
        views.setViewVisibility(R.id.widget_tag, toTag > 0 ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.widget_tag, toTag + " to tag");
        boolean investable = plan.active() && pending >= SavingPlan.ETICA_MINIMUM * 100L;
        views.setViewVisibility(R.id.widget_invest, investable ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_actions, toTag > 0 || investable ? View.VISIBLE : View.GONE);
        if (!plan.active()) {
            views.setTextViewText(R.id.widget_saving, "Set a saving rule in Rill");
            views.setTextColor(R.id.widget_saving, Palette.of(context).muted());
        } else if (investable) {
            views.setTextViewText(R.id.widget_saving, Money.format(pending) + " ready for " + Accounts.current(context).name());
            views.setTextColor(R.id.widget_saving, Palette.of(context).positive());
        } else {
            views.setTextViewText(R.id.widget_saving, Money.format(Math.max(0, target - pending)) + " to your next " + Accounts.current(context).name() + " batch");
            views.setTextColor(R.id.widget_saving, Palette.of(context).muted());
        }
        views.setOnClickPendingIntent(android.R.id.background, open(context, null, 0));
        views.setOnClickPendingIntent(R.id.widget_tag, open(context, ACTION_TAG, 1));
        views.setOnClickPendingIntent(R.id.widget_invest, open(context, ACTION_INVEST, 2));
        RemoteViews compact = WidgetViews.shortFace(context, label, primary, "Tap to open Rill", open(context, null, 0), Palette.of(context).ink());
        return new RemoteViews(java.util.Map.of(new android.util.SizeF(140, 56), compact, new android.util.SizeF(140, 128), views));
    }

    static PendingIntent open(Context context, String action, int code) {
        Intent intent = new Intent(context, MainActivity.class).setAction(action == null ? Intent.ACTION_MAIN : action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
