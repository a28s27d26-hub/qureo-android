package com.qureo.webapp;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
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
