package ke.kigo.rill;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Android's installer reports back here: show its confirmation screen, or say why it failed. */
public final class UpdateStatus extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
            if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            Updater.installed(context);
        } else if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
            String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            String why = message == null || message.isBlank() ? "Try again from Settings › Updates." : message;
            // At the top like every other notice; a plain toast only when Rill can't draw there.
            if (CheckInPopup.available(context)) CheckInPopup.note(context, Notices.Level.IMPORTANT, "Couldn’t update Rill", why, true, null);
            else Toast.makeText(context, "Couldn’t update Rill: " + why, Toast.LENGTH_LONG).show();
        }
    }
}
