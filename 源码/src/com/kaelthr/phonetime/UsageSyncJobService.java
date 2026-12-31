package com.kaelthr.phonetime;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Keeps local day aggregates current while the app is not open. No network is used. */
public final class UsageSyncJobService extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                UsageDatabase db = new UsageDatabase(UsageSyncJobService.this);
                try {
                    UsageSync.sync(UsageSyncJobService.this, db);
                } catch (Exception ignored) {
                } finally {
                    db.close();
                }
                jobFinished(params, false);
            }
        }, "usage-sync-job").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
