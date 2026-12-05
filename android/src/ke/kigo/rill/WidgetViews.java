package ke.kigo.rill;
import android.app.PendingIntent;
import android.content.Context;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.util.Map;
/** Android selects the layout for the launcher's actual available space, including rotation. */
final class WidgetViews {
    static RemoteViews metric(Context c, String title, String smallTitle, long cents,
                              String detail, String unit, PendingIntent action, int color) {
        RemoteViews mini = face(c, true, smallTitle, WidgetStats.compact(cents), unit, action, color);
        mini.setContentDescription(R.id.metric_root, title + ". " + Money.format(cents) + ". " + detail);
        return new RemoteViews(Map.of(new SizeF(56, 56), mini,
            new SizeF(140, 56), shortFace(c, title, Money.format(cents - cents % 100), detail, action, color),
            new SizeF(140, 72), face(c, false, title, Money.format(cents - cents % 100), detail, action, color)));
    }
    static RemoteViews shortFace(Context c, String title, String value, String detail, PendingIntent action, int color) {
        RemoteViews views = face(c, false, title, value, detail, action, color);
        views.setViewVisibility(R.id.metric_detail, android.view.View.GONE);
        return views;
    }
    static RemoteViews face(Context c, boolean mini, String title, String value,
                            String detail, PendingIntent action, int color) {
        Palette p = Palette.of(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), mini ? R.layout.widget_metric_mini : R.layout.widget_metric);
        v.setInt(R.id.metric_root, "setBackgroundResource", mini ? (p.dark() ? R.drawable.widget_mini_bg : R.drawable.widget_mini_light_bg) : (p.dark() ? R.drawable.widget_bg : R.drawable.widget_light_bg));
        boolean largeText = c.getResources().getConfiguration().fontScale > 1.15f;
        if (largeText) {
            // Keep the amount intact before secondary context when a small cell cannot fit three lines.
            v.setViewVisibility(R.id.metric_detail, android.view.View.GONE);
            if (mini && detail.equals("KSh")) value = "KSh" + value;
        }
        v.setTextViewText(R.id.metric_label, title); v.setTextViewText(R.id.metric_value, value); v.setTextViewText(R.id.metric_detail, detail);
        v.setTextColor(R.id.metric_label, p.muted()); v.setTextColor(R.id.metric_value, color); v.setTextColor(R.id.metric_detail, p.muted());
        v.setOnClickPendingIntent(R.id.metric_root, action);
        v.setContentDescription(R.id.metric_root, title + ". " + value + ". " + detail);
        return v;
    }
}
