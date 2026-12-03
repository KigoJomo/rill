package ke.kigo.rill;

import android.app.PendingIntent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.util.Log;
import android.widget.Toast;

/** Quick Settings action, not an on/off switch. Never logs anything without the entry form. */
public final class QuickEntryTile extends TileService {
    @Override public void onStartListening() {
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel(getString(R.string.quick_entry_label));
            tile.updateTile();
        }
    }

    @Override public void onClick() {
        if (isLocked()) unlockAndRun(this::openEntry);
        else openEntry();
    }

    @SuppressWarnings("deprecation")
    private void openEntry() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                // Public API 34 overload. Reflection keeps the repository's API 33 compile
                // check meaningful without raising the minimum SDK or using the now-forbidden
                // Intent overload on Android 14+.
                TileService.class.getMethod("startActivityAndCollapse", PendingIntent.class)
                        .invoke(this, QuickEntry.pendingIntent(this));
            } else {
                startActivityAndCollapse(QuickEntry.intent(this));
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w("RillQuickEntry", "Could not open manual entry", failure);
            Toast.makeText(this, "Open Rill to add a transaction", Toast.LENGTH_SHORT).show();
        }
    }
}
