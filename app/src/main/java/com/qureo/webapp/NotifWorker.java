package com.qureo.webapp;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/** Checks for new Qureo notifications while the app is closed, every 15 minutes. */
public class NotifWorker extends Worker {

    private static final String WORK = "qureo-notif-poll";
    private static final String CATCH_UP = "qureo-notif-catchup";
    private static final long INTERVAL_MINUTES = 15L;

    public NotifWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        try {
            if (NotifStore.code(context).isEmpty()) {
                return Result.success();
            }
            NotifPoll.run(context, true);
            return Result.success();
        } catch (Throwable t) {
            return Result.retry();
        }
    }

    /**
     * One check shortly after the app goes to the background, so a new notification does
     * not have to wait for the whole 15 minute period.
     */
    static void scheduleCatchUp(Context context) {
        if (NotifStore.code(context).isEmpty()) {
            return;
        }
        try {
            OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(NotifWorker.class)
                    .setInitialDelay(60, TimeUnit.SECONDS)
                    .setConstraints(new Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build())
                    .build();
            WorkManager.getInstance(context.getApplicationContext())
                    .enqueueUniqueWork(CATCH_UP, ExistingWorkPolicy.REPLACE, request);
        } catch (Throwable t) {
            android.util.Log.i(NotifApi.TAG, "catch-up failed: " + t);
        }
    }

    static void schedule(Context context) {
        if (NotifStore.code(context).isEmpty()) {
            return;
        }
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();
            PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                    NotifWorker.class, INTERVAL_MINUTES, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build();
            WorkManager.getInstance(context.getApplicationContext())
                    .enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request);
        } catch (Throwable t) {
            android.util.Log.i(NotifApi.TAG, "schedule failed: " + t);
        }
    }
}
