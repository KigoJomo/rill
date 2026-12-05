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
        RemoteViews mini = face(context, true, smallTitle, WidgetStats.compact(cents), detail, action, surface, addCash);
        mini.setContentDescription(R.id.metric_root, title + ". " + Money.format(cents) + ". " + detail);
        RemoteViews wide = face(context, false, title + " · KSh", Money.plain(cents - cents % 100), detail, action, surface, addCash);
        return new RemoteViews(Map.of(new SizeF(56, 56), mini, new SizeF(140, 56), wide));
    }

    static RemoteViews face(Context context, boolean mini, String title, String value, String detail,
                            PendingIntent action, WidgetArt.Surface surface, boolean addCash) {
        RemoteViews views = new RemoteViews(context.getPackageName(), mini ? R.layout.widget_metric_mini : R.layout.widget_metric);
        WidgetArt.apply(context, views, R.id.metric_root, R.id.metric_art, surface, mini);
        views.setTextViewText(R.id.metric_label, title);
        views.setTextViewText(R.id.metric_value, value);
        views.setTextColor(R.id.metric_label, WidgetArt.label(context, surface));
        views.setTextColor(R.id.metric_value, WidgetArt.ink(context, surface));
        views.setViewVisibility(R.id.metric_action, mini ? View.GONE : View.VISIBLE);
        views.setImageViewResource(R.id.metric_action, addCash ? R.drawable.ic_add : R.drawable.ic_chevron_right);
        views.setInt(R.id.metric_action, "setColorFilter", WidgetArt.ink(context, surface));
        views.setOnClickPendingIntent(R.id.metric_root, action);
        views.setContentDescription(R.id.metric_root, title + ". " + value + ". " + detail);
        return views;
    }
}
