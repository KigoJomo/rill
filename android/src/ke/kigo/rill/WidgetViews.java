package ke.kigo.rill;

import android.app.PendingIntent;
import android.content.Context;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.util.Map;

/** Two-line cards first: one label and one amount, never a shrunk dashboard. */
final class WidgetViews {
    static RemoteViews metric(Context context, String title, String smallTitle, long cents, String detail,
                              PendingIntent action, WidgetArt.Surface surface, boolean addCash) {
        RemoteViews mini = face(context, true, smallTitle, WidgetOptions.exact(context) ? Money.plain(cents-cents%100) : WidgetStats.compact(cents), detail, action, surface, addCash);
        mini.setContentDescription(R.id.metric_root, title + ". " + Money.format(cents) + ". " + detail);
        RemoteViews wide = face(context, false, title + " · KSh", Money.plain(cents - cents % 100), detail, action, surface, addCash);
        RemoteViews tall = face(context, false, title, Money.plain(cents-cents%100), detail, action, surface, addCash, true);
        wide.setContentDescription(R.id.metric_root,title+". "+Money.format(cents)+". "+detail);
        tall.setContentDescription(R.id.metric_root,title+". "+Money.format(cents)+". "+detail);
        return new RemoteViews(Map.of(new SizeF(56,56),mini,new SizeF(140,56),wide,new SizeF(140,140),tall));
    }

    static RemoteViews face(Context context, boolean mini, String title, String value, String detail,
                            PendingIntent action, WidgetArt.Surface surface, boolean addCash) {
        return face(context,mini,title,value,detail,action,surface,addCash,false);
    }
    static RemoteViews face(Context context, boolean mini, String title, String value, String detail,
                            PendingIntent action, WidgetArt.Surface surface, boolean addCash, boolean tall) {
        RemoteViews views = new RemoteViews(context.getPackageName(), tall ? R.layout.widget_metric_tall : mini ? R.layout.widget_metric_mini : R.layout.widget_metric);
        if(tall) {
            views.setTextViewText(R.id.metric_detail, detail.replace(" - Tap to log cash", ""));
            views.setTextColor(R.id.metric_currency,WidgetArt.label(context,surface));
            views.setTextColor(R.id.metric_detail,WidgetArt.label(context,surface));
        }
        if(!mini) {
            int icon=surface==WidgetArt.Surface.SAVINGS?R.drawable.ic_bank:surface==WidgetArt.Surface.BUDGET || surface==WidgetArt.Surface.OVER?R.drawable.ic_calendar:R.drawable.ic_tray;
            views.setImageViewResource(R.id.metric_icon,icon);
            views.setInt(R.id.metric_icon,"setColorFilter",WidgetArt.ink(context,surface));
        }
        WidgetArt.apply(context, views, R.id.metric_root, R.id.metric_art, surface, mini);
        views.setTextViewText(R.id.metric_label, title);
        views.setTextViewText(R.id.metric_value, value);
        views.setTextColor(R.id.metric_label, WidgetArt.label(context, surface));
        views.setTextColor(R.id.metric_value, WidgetArt.ink(context, surface));
        views.setViewVisibility(R.id.metric_action, mini || tall ? View.GONE : View.VISIBLE);
        views.setImageViewResource(R.id.metric_action, addCash ? R.drawable.ic_add : R.drawable.ic_chevron_right);
        views.setInt(R.id.metric_action, "setColorFilter", WidgetArt.ink(context, surface));
        views.setOnClickPendingIntent(R.id.metric_root, action);
        views.setContentDescription(R.id.metric_root, title + ". " + value + ". " + detail);
        return views;
    }
}
