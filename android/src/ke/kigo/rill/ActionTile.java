package ke.kigo.rill;

import android.app.PendingIntent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.util.Log;
import android.widget.Toast;

/** Unlock before opening an action from Quick Settings. */
abstract class ActionTile extends TileService {
    abstract int label();
    abstract android.content.Intent destination();

    @Override public void onStartListening() {
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel(getString(label()));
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
                        .invoke(this, PendingIntent.getActivity(this, 3, destination(), PendingIntent.FLAG_IMMUTABLE));
            } else {
                startActivityAndCollapse(destination());
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w("RillTile", "Could not open tile", failure);
            Toast.makeText(this, "Couldn’t open Rill", Toast.LENGTH_SHORT).show();
        }
    }
}
