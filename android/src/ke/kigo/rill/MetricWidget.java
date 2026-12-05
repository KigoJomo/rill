package ke.kigo.rill;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.widget.RemoteViews;
import java.time.ZoneId;
/** Focused summaries. Taps open screens/forms, never record or move money. */
public abstract class MetricWidget extends AppWidgetProvider {
    public static final class Today extends MetricWidget { @Override int kind() { return 0; } }
    public static final class Pace extends MetricWidget { @Override int kind() { return 1; } }
    public static final class Savings extends MetricWidget { @Override int kind() { return 2; } }
    abstract int kind();
    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        for (MetricWidget p : new MetricWidget[]{new Today(), new Pace(), new Savings()}) {
            int[] ids = m.getAppWidgetIds(new ComponentName(c, p.getClass()));
            if (ids.length > 0) p.onUpdate(c, m, ids);
        }
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        try { m.updateAppWidget(ids, views(c)); }
        catch (RuntimeException refused) { /* Keep the last successful display. */ }
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        onUpdate(c, m, new int[]{id});
    }
    RemoteViews views(Context c) {
        Palette p = Palette.of(c);
        Ledger ledger = Ledger.open(c);
        var entries = ledger.entries();
        if (kind() == 0) {
            long spent = WidgetStats.todaySpent(entries, Budgets.today(), ZoneId.of("Africa/Nairobi"));
            return WidgetViews.metric(c, "Spent today", "Today", spent, "Tap to log cash", "KSh - tap +", QuickEntry.pendingIntent(c), p.ink());
        }
        if (kind() == 1) {
            var open = RillWidget.open(c, BudgetAlerts.ACTION_BUDGET, 21);
            Budget.Period period = Budgets.cycle(c).at(Budgets.today());
            Budget.Overview look = Budget.overview(Budgets.plan(c, period), Budget.actuals(entries, Budgets.deposits(ledger), period,
                ZoneId.of("Africa/Nairobi")), period, Budgets.today());
            if (!Budgets.on(c) || look.planned() <= 0) return empty(c, "Budget pace", "Set a budget", "Tap to plan", open);
            if (look.left() < 0) return WidgetViews.metric(c, "Over budget", "Over budget", -look.left(),
                "Tap to adjust your plan", "KSh over", open, p.danger());
            return WidgetViews.metric(c, "Safe to spend / day", "Per day", look.safePerDay(),
                look.daysLeft() + " days left in this budget", "KSh / day", open, p.accent());
        }
        var open = RillWidget.open(c, PlanAlerts.ACTION_PLAN, 22);
        SavingPlan plan = SavingPlan.load(c);
        if (!plan.active()) return empty(c, "Savings", "Set a rule", "Tap to start", open);
        long pending = plan.pending(entries, ledger.funding());
        long target = plan.batch() * 100L;
        String detail = pending >= target ? "Batch ready - " + Accounts.current(c).name()
            : Money.format(Math.max(0, target - pending)) + " to next batch";
        return WidgetViews.metric(c, "Set aside to invest", "Set aside", pending, detail, "KSh to invest", open, p.positive());
    }
    private RemoteViews empty(Context c, String title, String value, String detail, android.app.PendingIntent action) {
        return new RemoteViews(java.util.Map.of(
            new android.util.SizeF(56, 56), WidgetViews.face(c, true, title, "Set up", "Tap to start", action, Palette.of(c).ink()),
            new android.util.SizeF(140, 56), WidgetViews.face(c, false, title, value, detail, action, Palette.of(c).ink())));
    }
}
