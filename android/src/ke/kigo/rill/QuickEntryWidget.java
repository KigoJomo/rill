package ke.kigo.rill;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** A small launcher shortcut that opens the existing Cash-first manual entry sheet. */
public final class QuickEntryWidget extends AppWidgetProvider {
    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new android.content.ComponentName(context, QuickEntryWidget.class));
        if (ids != null && ids.length > 0) new QuickEntryWidget().onUpdate(context, manager, ids);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle options) {
        onUpdate(c, m, new int[]{id});
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        boolean dark = Palette.of(context).dark();
        RemoteViews small = new RemoteViews(context.getPackageName(), dark ? R.layout.widget_quick_entry_mini : R.layout.widget_quick_entry_mini_light);
        RemoteViews wide = new RemoteViews(context.getPackageName(), dark ? R.layout.widget_quick_entry : R.layout.widget_quick_entry_light);
        WidgetArt.apply(context, small, R.id.quick_entry, R.id.quick_art, WidgetArt.Surface.CASH, true);
        WidgetArt.apply(context, wide, R.id.quick_entry, R.id.quick_art, WidgetArt.Surface.CASH, false);
        small.setOnClickPendingIntent(R.id.quick_entry, QuickEntry.pendingIntent(context));
        wide.setOnClickPendingIntent(R.id.quick_entry, QuickEntry.pendingIntent(context));
        RemoteViews views = new RemoteViews(java.util.Map.of(new android.util.SizeF(56, 56), small, new android.util.SizeF(140, 56), wide));
        manager.updateAppWidget(ids, views);
    }
}
