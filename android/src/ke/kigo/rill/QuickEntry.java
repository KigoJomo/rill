package ke.kigo.rill;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Shared, explicit destination for the widget and Quick Settings tile. No ledger writes. */
final class QuickEntry {
    static final String ACTION_ADD = "ke.kigo.rill.ADD_TRANSACTION";

    private QuickEntry() { }

    static Intent intent(Context context) {
        return new Intent(context, MainActivity.class).setAction(ACTION_ADD)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    static PendingIntent pendingIntent(Context context) {
        return PendingIntent.getActivity(context, 3, intent(context),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
