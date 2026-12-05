package ke.kigo.rill;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** A small launcher shortcut that opens the existing Cash-first manual entry sheet. */
public final class QuickEntryWidget extends AppWidgetProvider {
    @Override public void onDeleted(Context c,int[] ids) { WidgetOptions.remove(c,ids); }
    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new android.content.ComponentName(context, QuickEntryWidget.class));
        if (ids != null && ids.length > 0) new QuickEntryWidget().onUpdate(context, manager, ids);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle options) {
        onUpdate(c, m, new int[]{id});
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for(int id:ids) {
        Context configured = new WidgetOptions(context,id);
        boolean dark = Palette.of(context).dark();
        RemoteViews small = new RemoteViews(context.getPackageName(), dark ? R.layout.widget_quick_entry_mini : R.layout.widget_quick_entry_mini_light);
        RemoteViews wide = new RemoteViews(context.getPackageName(), dark ? R.layout.widget_quick_entry : R.layout.widget_quick_entry_light);
        WidgetArt.apply(configured, small, R.id.quick_entry, R.id.quick_art, WidgetArt.Surface.CASH, true);
        WidgetArt.apply(configured, wide, R.id.quick_entry, R.id.quick_art, WidgetArt.Surface.CASH, false);
        small.setOnClickPendingIntent(R.id.quick_entry, QuickEntry.pendingIntent(context));
        wide.setOnClickPendingIntent(R.id.quick_entry, QuickEntry.pendingIntent(context));
        RemoteViews views = new RemoteViews(java.util.Map.of(new android.util.SizeF(56, 56), small, new android.util.SizeF(140, 56), wide));
        if(WidgetOptions.muted(configured)) {
            int ink=WidgetArt.ink(configured,WidgetArt.Surface.CASH);
            small.setTextColor(R.id.quick_entry_title,ink);wide.setTextColor(R.id.quick_entry_title,ink);
            small.setInt(R.id.quick_icon,"setColorFilter",ink);wide.setInt(R.id.quick_icon,"setColorFilter",ink);
        }
        manager.updateAppWidget(id, views);
        }
    }
}
