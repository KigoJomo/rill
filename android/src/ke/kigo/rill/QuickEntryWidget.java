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

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), Palette.of(context).dark() ? R.layout.widget_quick_entry : R.layout.widget_quick_entry_light);
        views.setOnClickPendingIntent(R.id.quick_entry, QuickEntry.pendingIntent(context));
        manager.updateAppWidget(ids, views);
    }
}
