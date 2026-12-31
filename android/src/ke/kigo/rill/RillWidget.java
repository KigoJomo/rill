package ke.kigo.rill;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

/** A compact answer or a small dashboard with one clear next action. */
public final class RillWidget extends AppWidgetProvider {
    static final String ACTION_TAG = "ke.kigo.rill.WIDGET_TAG";
    static final String ACTION_INVEST = "ke.kigo.rill.WIDGET_INVEST";
    private static final ZoneId NAIROBI = ZoneId.of("Africa/Nairobi");

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) { refresh(context); }
    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) { refresh(context); }

    @Override public void onDeleted(Context c,int[] ids) { WidgetOptions.remove(c,ids); }

    static void refresh(Context context) {
        MetricWidget.refreshAll(context);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (manager == null) return;
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, RillWidget.class));
        if (ids == null || ids.length == 0) return;
        try { for(int id:ids) manager.updateAppWidget(id, views(new WidgetOptions(context,id))); }
        catch (RuntimeException ignored) { /* A launcher keeps its last successful display. */ }
    }

    static RemoteViews views(Context context) {
        Ledger ledger = Ledger.open(context);
        var entries = ledger.entries();
        var reviewed = ledger.reviewed();
        long now = System.currentTimeMillis();
        long monthStart = LocalDate.now(NAIROBI).withDayOfMonth(1).atStartOfDay(NAIROBI).toInstant().toEpochMilli();
        long amount = 0;
        int toTag = 0;
        for (Entry entry : entries) {
            if (entry.time() >= monthStart && entry.kind().equals("expense")) amount += entry.cents();
            if (!reviewed.contains(entry.source() + ":" + entry.reference()) && ReviewAlerts.needsTag(entry, now)) toTag++;
        }
        String label = "Spent this month";
        String destination = null;
        int days = 0;
        WidgetArt.Surface surface = WidgetArt.Surface.NEUTRAL;
        if (Budgets.on(context)) {
            Budget.Period period = Budgets.cycle(context).at(Budgets.today());
            Budget.Overview look = Budget.overview(Budgets.plan(context, period),
                    Budget.actuals(entries, Budgets.deposits(ledger), period, NAIROBI), period, Budgets.today());
            if (look.planned() > 0) {
                amount = Math.abs(look.left()); days = look.daysLeft();
                label = look.left() >= 0 ? "Left to spend" : "Over budget";
                destination = BudgetAlerts.ACTION_BUDGET;
                surface = look.left() >= 0 ? WidgetArt.Surface.BUDGET : WidgetArt.Surface.OVER;
            }
        }
        SavingPlan plan = SavingPlan.load(context);
        long pending = plan.active() ? plan.pending(entries, ledger.funding()) : 0;
        String detail = plan.active() ? Money.plain(pending - pending % 100) + " in your batch" : "Set up your batch";
        if (days > 0) detail += " · " + days + "d";
        PendingIntent open = open(context, destination, 0);
        String header = label + " · KSh";
        String value = Money.plain(amount - amount % 100);
        RemoteViews compact = WidgetViews.face(context, false, header, value, detail, open, surface, false);
        surface = WidgetOptions.surface(context,surface);
        RemoteViews full = new RemoteViews(context.getPackageName(), R.layout.widget);
        WidgetArt.apply(context, full, android.R.id.background, R.id.widget_art, surface, false);
        full.setTextViewText(R.id.widget_label, header);
        full.setTextViewText(R.id.widget_spent, value);
        full.setTextViewText(R.id.widget_saving, detail);
        if (context.getResources().getConfiguration().fontScale > 1.15f)
            full.setViewVisibility(R.id.widget_saving, android.view.View.GONE);
        full.setTextColor(R.id.widget_label, WidgetArt.label(context, surface));
        full.setTextColor(R.id.widget_spent, WidgetArt.ink(context, surface));
        full.setTextColor(R.id.widget_saving, WidgetArt.label(context, surface));
        full.setTextColor(R.id.widget_action, 0xff182033);
        full.setInt(R.id.widget_action, "setBackgroundResource", R.drawable.widget_action_light);
        if (surface == WidgetArt.Surface.NEUTRAL && !Palette.of(context).dark()) {
            full.setInt(R.id.widget_action, "setBackgroundResource", R.drawable.widget_pill_light);
            full.setTextColor(R.id.widget_action, 0xffffffff);
        }
        full.setOnClickPendingIntent(android.R.id.background, open);
        if (toTag > 0) {
            full.setTextViewText(R.id.widget_action, "Review " + toTag);
            full.setOnClickPendingIntent(R.id.widget_action, open(context, ACTION_TAG, 1));
        } else if (plan.active() && pending >= plan.batch() * 100L && pending >= SavingPlan.ETICA_MINIMUM * 100L) {
            long investing = Math.min(MainActivity.PAYBILL_MAX_CENTS, pending - pending % 100);
            full.setTextViewText(R.id.widget_action, "Move " + Money.format(investing));
            full.setOnClickPendingIntent(R.id.widget_action, open(context, ACTION_INVEST, 2));
        } else {
            full.setTextViewText(R.id.widget_action, "+ Log cash");
            full.setOnClickPendingIntent(R.id.widget_action, QuickEntry.pendingIntent(context));
        }
        full.setContentDescription(android.R.id.background, label + ". " + Money.format(amount) + ". " + detail);
        return new RemoteViews(Map.of(new SizeF(140, 56), compact, new SizeF(140, 128), full));
    }

    static PendingIntent open(Context context, String action, int code) {
        Intent intent = new Intent(context, MainActivity.class).setAction(action == null ? Intent.ACTION_MAIN : action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
