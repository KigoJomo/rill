package ke.kigo.rill;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Every 15 minutes, reads recent M-PESA messages and adds any payment Rill missed. */
public final class CaptureJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            Capture.ensure(getApplicationContext());
            Capture.sweepAndWait(getApplicationContext(), 60_000);
            BudgetAlerts.check(getApplicationContext());
            jobFinished(params, false);
        }, "capture-sweep").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return true;
    }
}
