package com.example.smartshopping;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

/** Daily local analysis; the OS may defer jobs for power-saving reasons. */
public final class AgentSchedule {
    private static final int JOB_ID=221032;
    private static final long DAY=86400000L;
    public static boolean enabled(Context context) {
        return context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE)
            .getBoolean("agent_automatic",true);
    }
    public static void schedule(Context context) {
        JobScheduler scheduler=(JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(scheduler==null)return;
        if(!enabled(context)){scheduler.cancel(JOB_ID);return;}
        if(scheduler.getPendingJob(JOB_ID)!=null)return;
        JobInfo info=new JobInfo.Builder(JOB_ID,new ComponentName(context,AgentJobService.class))
            .setPeriodic(DAY).setPersisted(true).build();
        scheduler.schedule(info);
    }
    public static void setEnabled(Context context,boolean enabled) {
        context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE).edit()
            .putBoolean("agent_automatic",enabled).apply();
        schedule(context);
    }
    private AgentSchedule(){}
}
