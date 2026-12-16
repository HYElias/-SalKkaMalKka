package com.example.smartshopping;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Background analysis with no network permission requirement. */
public class AgentJobService extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        if(!AgentSchedule.enabled(this))return false;
        ShoppingAgentEngine.runAsync(getApplicationContext(),true,result -> jobFinished(params,false));
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        return false;
    }
}
