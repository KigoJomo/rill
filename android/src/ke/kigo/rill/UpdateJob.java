package ke.kigo.rill;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** The periodic background check for a new release. */
public final class UpdateJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        if (!Updater.automatic(this)) return false;
        new Thread(() -> {
            Updater.Outcome outcome = Updater.check(getApplicationContext());
            jobFinished(params, outcome == Updater.Outcome.OFFLINE || outcome == Updater.Outcome.BUSY);
        }, "update-check").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return true;
    }
}
