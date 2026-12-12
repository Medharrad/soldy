package dev.med.inwibalance;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

/** Fetches in a job: Android blocks network for background apps, but not for jobs. */
public class RefreshJob extends JobService {
    private static final int NOW = 1, PERIODIC = 2;
    static final long EVERY_MS = 15 * 60 * 1000L;    // Android's minimum period for background jobs
    static final long FLEX_MS = 5 * 60 * 1000L;      // run in the last 5 min of each period: every 10–15 min

    /** Refresh right away (refresh button, sign-in). */
    static void now(Context c) {
        JobInfo.Builder b = new JobInfo.Builder(NOW, new ComponentName(c, RefreshJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
        if (Build.VERSION.SDK_INT >= 31) b.setExpedited(true);
        c.getSystemService(JobScheduler.class).schedule(b.build());
    }

    /** Refresh every 15 minutes while a widget exists; survives reboots. */
    static void startPeriodic(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        JobInfo cur = js.getPendingJob(PERIODIC);
        if (cur != null && cur.getFlexMillis() == FLEX_MS) return;
        js.schedule(new JobInfo.Builder(PERIODIC, new ComponentName(c, RefreshJob.class))
                .setPeriodic(EVERY_MS, FLEX_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build());
    }

    static void stopPeriodic(Context c) { c.getSystemService(JobScheduler.class).cancel(PERIODIC); }

    @Override
    public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            BalanceWidget.runFetch(getApplicationContext());
            try { Updates.checkFromJob(getApplicationContext()); } catch (Throwable ignored) { }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return true; }
}
