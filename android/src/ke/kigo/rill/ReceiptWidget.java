package ke.kigo.rill;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

/** No amount or payee on the launcher. Resolve the most recent payment only when tapped. */
public final class ReceiptWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_receipt);
        views.setOnClickPendingIntent(R.id.last_receipt, ReceiptActivity.pending(context, null));
        manager.updateAppWidget(ids, views);
    }
}
