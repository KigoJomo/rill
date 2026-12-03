package ke.kigo.rill;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** A small launcher shortcut that opens the existing Cash-first manual entry sheet. */
public final class QuickEntryWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_quick_entry);
        views.setOnClickPendingIntent(R.id.quick_entry, QuickEntry.pendingIntent(context));
        manager.updateAppWidget(ids, views);
    }
}
