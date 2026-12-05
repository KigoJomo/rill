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
    @Override public void onDeleted(Context c,int[] ids) { WidgetOptions.remove(c,ids); }
    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        for (MetricWidget p : new MetricWidget[]{new Today(), new Pace(), new Savings()}) {
            int[] ids = m.getAppWidgetIds(new ComponentName(c, p.getClass()));
            if (ids.length > 0) p.onUpdate(c, m, ids);
        }
    }
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        try { for(int id:ids) m.updateAppWidget(id, views(new WidgetOptions(c,id))); }
        catch (RuntimeException refused) { /* Keep the last successful display. */ }
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        onUpdate(c, m, new int[]{id});
    }
    RemoteViews views(Context c) {
        Ledger ledger = Ledger.open(c);
        var entries = ledger.entries();
        if (kind() == 0) {
            long spent = WidgetStats.todaySpent(entries, Budgets.today(), ZoneId.of("Africa/Nairobi"));
            return WidgetViews.metric(c, "Today", "Today", spent, "Includes fees - Tap to log cash", QuickEntry.pendingIntent(c), WidgetArt.Surface.NEUTRAL, true);
        }
        if (kind() == 1) {
            var open = RillWidget.open(c, BudgetAlerts.ACTION_BUDGET, 21);
            Budget.Period period = Budgets.cycle(c).at(Budgets.today());
            Budget.Overview look = Budget.overview(Budgets.plan(c, period), Budget.actuals(entries, Budgets.deposits(ledger), period,
                ZoneId.of("Africa/Nairobi")), period, Budgets.today());
            if (!Budgets.on(c) || look.planned() <= 0) return empty(c, "Budget pace", "Set a budget", "Tap to plan", open);
            if (look.left() < 0) return WidgetViews.metric(c, "Over budget", "Over", -look.left(),
                "Tap to adjust your plan", open, WidgetArt.Surface.OVER, false);
            return WidgetViews.metric(c, "Per day", "Daily", look.safePerDay(),
                look.daysLeft() + " days left this cycle", open, WidgetArt.Surface.BUDGET, false);
        }
        var open = RillWidget.open(c, PlanAlerts.ACTION_PLAN, 22);
        SavingPlan plan = SavingPlan.load(c);
        if (!plan.active()) return empty(c, "Savings", "Set a rule", "Tap to start", open);
        long pending = plan.pending(entries, ledger.funding());
        long target = plan.batch() * 100L;
        String detail = pending >= target ? "Batch ready - " + Accounts.current(c).name()
            : Money.format(Math.max(0, target - pending)) + " to next batch";
        return WidgetViews.metric(c, "To invest", "Invest", pending, detail, open, WidgetArt.Surface.SAVINGS, false);
    }
    private RemoteViews empty(Context c, String title, String value, String detail, android.app.PendingIntent action) {
        return new RemoteViews(java.util.Map.of(
            new android.util.SizeF(56, 56), WidgetViews.face(c, true, title.startsWith("Budget") ? "Budget" : "Savings", "Set up", "Tap to start", action, WidgetArt.Surface.NEUTRAL, false),
            new android.util.SizeF(140, 56), WidgetViews.face(c, false, title, value, detail, action, WidgetArt.Surface.NEUTRAL, false)));
    }
}
