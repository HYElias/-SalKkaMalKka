package com.example.smartshopping;
import android.app.job.JobParameters;
import android.app.job.JobService;
/** Android system schedules roughly daily; actual price observations are typically weekly. */
public final class OnlinePriceJobService extends JobService {
    @Override public boolean onStartJob(JobParameters params){
        new Thread(()->{OnlinePriceSync.syncBlocking(getApplicationContext());jobFinished(params,false);},"online-price-sync").start();return true;
    }
    @Override public boolean onStopJob(JobParameters params){return true;}
}
