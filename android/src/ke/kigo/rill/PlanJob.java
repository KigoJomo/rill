package ke.kigo.rill;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Re-checks the Etica backlog every few hours so the invest reminder can repeat. */
public final class PlanJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            PlanAlerts.refresh(getApplicationContext());
            BudgetAlerts.check(getApplicationContext());
            jobFinished(params, false);
        }, "plan-reminder").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return true;
    }
}
