package com.paddy.arrowescape;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.io.IOException;
import java.security.GeneralSecurityException;
import org.json.JSONException;

public final class PlayerSyncWorker extends Worker {
    public PlayerSyncWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull @Override public Result doWork() {
        try {
            return LeaderboardRepository.get(getApplicationContext()).sync() ? Result.success() : Result.retry();
        } catch (IOException failure) {
            return "RECOVERY_REQUIRED".equals(failure.getMessage()) ? Result.failure() : Result.retry();
        } catch (JSONException failure) {
            return Result.retry();
        } catch (GeneralSecurityException unavailableKey) {
            return Result.failure();
        }
    }
}
