package com.paddy.ropeescape.leaderboard;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

public final class PlayerSyncWorker extends Worker {
    private static final String UNIQUE = "leaderboard-player-sync";

    public PlayerSyncWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    // Called only by the repository's serial disk executor. Keep one waiting job
    // even if many wins happen offline. A change during a running job needs a
    // successor in case it lands just after that job's final snapshot.
    static void enqueue(Context context, boolean changed) throws InterruptedException, ExecutionException {
        WorkManager manager = WorkManager.getInstance(context);
        ExistingWorkPolicy policy = ExistingWorkPolicy.KEEP;
        for (WorkInfo work : manager.getWorkInfosForUniqueWork(UNIQUE).get()) {
            if (work.getState() == WorkInfo.State.ENQUEUED
                    || work.getState() == WorkInfo.State.BLOCKED) return;
            if (work.getState() == WorkInfo.State.RUNNING) {
                // Opening the board during a sync does not create a second job.
                if (!changed) return;
                policy = ExistingWorkPolicy.APPEND_OR_REPLACE;
            }
        }
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(PlayerSyncWorker.class)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        manager.enqueueUniqueWork(UNIQUE, policy, request).getResult().get();
    }

    @NonNull
    @Override
    public Result doWork() {
        return sync(LeaderboardRepository.get(getApplicationContext()));
    }

    static Result sync(LeaderboardRepository repository) {
        try {
            if (repository.configured() && repository.synchronizePlayer()) {
                repository.notifySynced();
            }
            return Result.success();
        } catch (ApiFailure failure) {
            repository.detectUsernameAfterSyncFailure();
            return failure.retryable() ? Result.retry() : Result.failure();
        } catch (GeneralSecurityException | IOException | RuntimeException failure) {
            repository.detectUsernameAfterSyncFailure();
            // The encrypted identity and desired changes stay intact for the next attempt.
            return Result.retry();
        }
    }
}
