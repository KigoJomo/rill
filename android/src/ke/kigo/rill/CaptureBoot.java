package ke.kigo.rill;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a reboot or an update, puts capture back in place and catches up on what arrived meanwhile. */
public final class CaptureBoot extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        Context app = context.getApplicationContext();
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) Updater.installed(app);
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                Capture.ensure(app);
                Capture.sweepAndWait(app, 8_000);
            } finally {
                pending.finish();
            }
        }, "capture-boot").start();
    }
}
