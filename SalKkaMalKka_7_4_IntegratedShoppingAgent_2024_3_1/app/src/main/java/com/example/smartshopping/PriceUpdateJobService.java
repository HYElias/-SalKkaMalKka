package com.example.smartshopping;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Android system's periodic job; scheduling is approximate, not an exact alarm. */
public class PriceUpdateJobService extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        new Thread(()->{
            PriceSyncManager.syncBlocking(getApplicationContext());
            jobFinished(params,false);
        },"public-price-update").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){ return true; }
}
