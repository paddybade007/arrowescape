package com.paddy.arrowescape;

import android.app.backup.BackupManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

final class LeaderboardRepository {
    record State(LeaderboardResponse rankings, String message, boolean loading) {}

    private static final Constraints CONNECTED = new Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build();
    private static LeaderboardRepository instance;
    private final Context context;
    private final PlayerPreferences preferences;
    private final LeaderboardApiService api;
    private final ExecutorService local = Executors.newSingleThreadExecutor();
    private final ExecutorService reads = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Consumer<State> observer;
    private State lastState;
    private boolean refreshing;
    private boolean refreshAgain;
    private FutureTask<JSONObject> leaderboardRequest;

    static synchronized LeaderboardRepository get(Context context) {
        if (instance == null) instance = new LeaderboardRepository(context.getApplicationContext());
        return instance;
    }

    private LeaderboardRepository(Context context) {
        this.context = context;
        preferences = new PlayerPreferences(context);
        api = new LeaderboardApiService(context);
    }

    void start() {
        local.execute(() -> {
            updateWork();
            // Reconcile changes that arrive just as unique work finishes, including after process death.
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("player-reconcile",
                    ExistingPeriodicWorkPolicy.KEEP,
                    new PeriodicWorkRequest.Builder(PlayerSyncWorker.class, 15, TimeUnit.MINUTES)
                            .setInitialDelay(15, TimeUnit.MINUTES).setConstraints(CONNECTED)
                            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build());
        });
    }

    void progressChanged() {
        new BackupManager(context).dataChanged();
        local.execute(this::updateWork);
    }

    private void updateWork() {
        try {
            PlayerProfile profile = preferences.updateCount();
            if (PlayerPreferences.validDevice(profile.id())
                    && !preferences.recoveryRequired() && pending(profile)) schedule();
        } catch (IOException unavailable) {
            schedule();
        }
    }

    PlayerProfile profile() { return preferences.profile(); }

    void rename(String name, Consumer<String> finished) {
        local.execute(() -> {
            String error = PlayerRules.nameError(name);
            if (error == null) {
                try {
                    if (!online()) {
                        error = "Internet connection required to change your username.";
                    } else {
                        renameOnServer(name);
                    }
                } catch (LeaderboardApiService.Rejected rejected) {
                    error = switch (rejected.code()) {
                        case "usernameTaken" -> "This username is already taken.";
                        case "RECOVERY_REQUIRED" -> "Your original player credential is required.";
                        default -> "Could not save. Try again.";
                    };
                } catch (IOException | GeneralSecurityException | JSONException failure) {
                    error = preferences.recoveryRequired() ? "Your original player credential is required."
                            : "Could not save. Try again.";
                }
            }
            String result = error;
            main.post(() -> finished.accept(result));
        });
    }

    private synchronized void renameOnServer(String name)
            throws IOException, GeneralSecurityException, JSONException {
        if (!profile().registered()) sync();
        PlayerProfile player = profile();
        if (!player.registered()) throw new IOException("RECOVERY_REQUIRED");
        if (name.equals(player.username())) return;
        sendWrite(request("updateName", player.id()).put("playerToken", savedToken())
                .put("username", name));
        preferences.nameConfirmed(name);
        rankingsChanged();
    }

    // Observers and refresh state are owned by the main thread.
    void observe(Consumer<State> callback) {
        observer = callback;
        if (refreshing && lastState != null) callback.accept(lastState);
        refresh();
    }

    void stopObserving(Consumer<State> callback) {
        if (observer == callback) observer = null;
    }

    void refresh() {
        if (refreshing || observer == null) return;
        refreshing = true;
        reads.execute(() -> {
            LeaderboardResponse cached = cached();
            main.post(() -> publish(new State(cached, "Refreshing rankings...", true)));
            State result;
            try {
                String device = preferences.deviceId();
                if (!PlayerPreferences.validDevice(device)) {
                    result = new State(cached, "Device identity unavailable.", false);
                } else {
                    LeaderboardResponse rankings = fetchRankings();
                    String message = rankings.totalPlayers() == 0 ? "No players have registered yet."
                            : preferences.recoveryRequired() ? "Profile restored. Account changes require your original credential." : "";
                    result = new State(rankings, message, false);
                }
            } catch (IOException | JSONException failure) {
                result = new State(cached, cached == null ? "Rankings unavailable. Tap Refresh to retry."
                        : "Refresh failed. Showing saved rankings.", false);
            }
            State state = result;
            main.post(() -> {
                refreshing = false;
                publish(state);
                if (refreshAgain) {
                    refreshAgain = false;
                    refresh();
                }
            });
        });
    }

    private void publish(State state) {
        lastState = state;
        if (observer != null) observer.accept(state);
    }

    private void rankingsChanged() {
        main.post(() -> {
            if (refreshing) refreshAgain = true;
            else refresh();
        });
    }

    private LeaderboardResponse fetchRankings() throws IOException, JSONException {
        // A launch lookup and an open leaderboard can share the same in-flight read.
        FutureTask<JSONObject> call;
        boolean start;
        synchronized (reads) {
            start = leaderboardRequest == null;
            if (start) {
                leaderboardRequest = new FutureTask<>(() -> api.send(
                        request("leaderboard", preferences.deviceId())));
            }
            call = leaderboardRequest;
        }
        try {
            if (start) call.run();
            JSONObject json = call.get();
            LeaderboardResponse result = LeaderboardResponse.parse(json);
            preferences.cache(result.cacheJson().toString());
            api.logRankings(result);
            return result;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Leaderboard lookup interrupted", interrupted);
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof IOException failure) throw failure;
            throw new IOException("Leaderboard lookup failed", failed.getCause());
        } catch (JSONException invalid) {
            api.logJsonError(invalid);
            throw invalid;
        } finally {
            if (start) {
                synchronized (reads) { leaderboardRequest = null; }
            }
        }
    }

    private LeaderboardResponse cached() {
        try {
            return LeaderboardResponse.parse(new JSONObject(preferences.cache()));
        } catch (JSONException invalid) {
            return null;
        }
    }

    private boolean online() {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities network = manager == null ? null : manager.getNetworkCapabilities(manager.getActiveNetwork());
        return network != null && network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void schedule() {
        WorkManager.getInstance(context).enqueueUniqueWork("player-sync", ExistingWorkPolicy.APPEND_OR_REPLACE,
                new OneTimeWorkRequest.Builder(PlayerSyncWorker.class).setConstraints(CONNECTED)
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build());
    }

    private boolean pending(PlayerProfile profile) {
        return !profile.registered() || profile.levelsCompleted() > preferences.syncedCount();
    }

    synchronized boolean sync() throws IOException, JSONException, GeneralSecurityException {
        PlayerProfile profile = preferences.updateCount();
        if (!PlayerPreferences.validDevice(profile.id())) return true;
        if (preferences.recoveryRequired()) {
            LeaderboardPlayer existing = fetchRankings().myRank();
            if (existing != null) preferences.restorePublicProfile(existing);
            return true;
        }
        String device = profile.id();
        if (!profile.registered()) {
            // Find an existing account before generating credentials on a fresh installation.
            LeaderboardPlayer existing = fetchRankings().myRank();
            if (existing != null) preferences.restorePublicProfile(existing);
            if (existing != null && !preferences.hasToken()) {
                preferences.requireRecovery();
                rankingsChanged();
                return true;
            }
            if (!preferences.hasToken()) {
                try {
                    preferences.initialize();
                } catch (IOException failure) {
                    if ("RECOVERY_REQUIRED".equals(failure.getMessage())) preferences.requireRecovery();
                    throw failure;
                }
            }
            String legacyId = preferences.legacyId();
            JSONObject registration = request("register", device)
                    .put("username", preferences.profile().username()).put("playerToken", savedToken());
            if (legacyId != null) registration.put("playerId", legacyId);
            JSONObject confirmed = sendWrite(registration);
            String id = confirmed.optString("deviceId", device);
            String name = confirmed.getString("username");
            int levels = confirmed.getInt("levelsCompleted");
            if (!device.equals(id) || PlayerRules.nameError(name) != null || levels < 0) {
                throw new JSONException("Invalid registration");
            }
            preferences.registered(device, name, levels);
            rankingsChanged();
        }

        profile = preferences.updateCount();
        if (profile.levelsCompleted() > preferences.syncedCount()) {
            int submitted = profile.levelsCompleted();
            sendWrite(request("updateProgress", device).put("playerToken", savedToken())
                    .put("levelsCompleted", submitted));
            preferences.progressSynced(submitted);
            rankingsChanged();
        }
        return !pending(preferences.updateCount());
    }

    private String savedToken() throws IOException {
        try {
            return preferences.token();
        } catch (GeneralSecurityException unavailable) {
            preferences.requireRecovery();
            rankingsChanged();
            throw new IOException("RECOVERY_REQUIRED", unavailable);
        }
    }

    private JSONObject sendWrite(JSONObject request) throws IOException {
        try {
            return api.send(request);
        } catch (LeaderboardApiService.Rejected rejected) {
            if ("RECOVERY_REQUIRED".equals(rejected.code())
                    || "invalidCredentials".equals(rejected.code())) {
                preferences.requireRecovery();
                rankingsChanged();
            }
            throw rejected;
        }
    }

    private static JSONObject request(String action, String device) throws JSONException {
        return new JSONObject().put("sheetName", LeaderboardConfig.SHEET_NAME).put("action", action)
                .put("deviceId", device);
    }
}
