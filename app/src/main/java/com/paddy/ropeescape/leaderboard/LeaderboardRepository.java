package com.paddy.ropeescape.leaderboard;

import android.app.backup.BackupManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.paddy.ropeescape.BuildConfig;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;

/** Application-scoped storage and transport. No Activity or view references. */
public final class LeaderboardRepository {
    private static final String TAG = "RopeLeaderboard";

    private static LeaderboardRepository instance;

    private final Context context;
    private final String endpoint;
    private final PlayerPreferences players;
    private final MutableLiveData<Long> synced = new MutableLiveData<>();
    private final Object remote = new Object();
    private LeaderboardApiService service;
    private long revision;
    final ExecutorService disk = Executors.newSingleThreadExecutor();
    final ExecutorService network = Executors.newSingleThreadExecutor();
    final ExecutorService usernameChecks = Executors.newSingleThreadExecutor();

    public static synchronized LeaderboardRepository get(Context context) {
        if (instance == null) {
            Context app = context.getApplicationContext();
            String url = BuildConfig.LEADERBOARD_URL;
            instance = new LeaderboardRepository(app, url, new PlayerPreferences(app, url), null);
        }
        return instance;
    }

    LeaderboardRepository(Context context, String endpoint, PlayerPreferences players,
                          LeaderboardApiService service) {
        this.context = context;
        this.endpoint = endpoint;
        this.players = players;
        this.service = service;
    }

    boolean configured() {
        return !endpoint.isEmpty();
    }

    boolean online() {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        if (manager == null) return false;
        Network active = manager.getActiveNetwork();
        NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    public void start() {
        enqueueIfNeeded(false);
    }

    public void scheduleSync() {
        new BackupManager(context).dataChanged();
        enqueueIfNeeded(true);
    }

    private void enqueueIfNeeded(boolean changed) {
        disk.execute(() -> {
            try {
                if (!profile().needsSync()) return;
            } catch (IOException | GeneralSecurityException | RuntimeException unavailable) {
                // WorkManager can retry a transient storage or Keystore failure too.
            }
            if (!configured()) return;
            try {
                PlayerSyncWorker.enqueue(context, changed);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException | RuntimeException unavailable) {
                // Nothing was acknowledged. Re-enqueue on the next launch, edit or refresh.
            }
        });
    }

    PlayerProfile profile() throws GeneralSecurityException, IOException {
        players.ensureIdentity();
        return players.profile();
    }

    static final class Offline extends IOException {}

    boolean checkUsername(String name) throws GeneralSecurityException, IOException {
        if (!online()) throw new Offline();
        if (!configured()) throw new ApiFailure(ApiFailure.Reason.REJECTED);
        PlayerProfile snapshot = profile();
        String token = players.token();
        if (!snapshot.registered) {
            synchronized (remote) {
                try {
                    registerIfNeeded(token);
                } catch (ApiFailure failure) {
                    // A conflict on the stored name must still allow checking a replacement.
                    if (failure.reason != ApiFailure.Reason.USERNAME_TAKEN) throw failure;
                }
            }
        }
        return api().checkUsername(snapshot.deviceId, name, token);
    }

    PlayerProfile renameOnline(String name) throws GeneralSecurityException, IOException {
        String normalized = Username.normalize(name);
        if (normalized.isEmpty()) throw new IllegalArgumentException("Empty player name");
        synchronized (remote) {
            if (!online()) throw new Offline();
            if (!configured()) throw new ApiFailure(ApiFailure.Reason.REJECTED);
            PlayerProfile snapshot = profile();
            String token = players.token();
            if (!snapshot.registered) {
                // Use the requested name on registration if the previous name is taken.
                PlayerProfile candidate = new PlayerProfile(snapshot.deviceId, normalized,
                        snapshot.levelsCompleted, false, true, snapshot.progressPending);
                register(candidate, token);
                snapshot = players.profile();
            }
            if (!normalized.equals(snapshot.username) || snapshot.namePending) {
                api().updateName(snapshot.deviceId, normalized, token);
                players.confirmedName(normalized);
            }
            return players.profile();
        }
    }

    LeaderboardResponse cached() {
        String json = players.cachedRankings();
        if (json == null) return null;
        try {
            return LeaderboardResponse.parse(LeaderboardApiService.decode(json));
        } catch (ApiFailure corrupt) {
            return null;
        }
    }

    private synchronized LeaderboardApiService api() {
        if (service == null) service = new LeaderboardApiService(endpoint, new OkHttpClient());
        return service;
    }

    private void registerIfNeeded(String token) throws IOException, GeneralSecurityException {
        for (int attempt = 0; attempt < 8; attempt++) {
            PlayerProfile snapshot = players.profile();
            if (snapshot.registered) return;
            try {
                register(snapshot, token);
                return;
            } catch (ApiFailure failure) {
                if (failure.reason != ApiFailure.Reason.USERNAME_TAKEN) throw failure;
                if (attempt == 7 || !players.replaceGeneratedName()) throw failure;
            }
        }
    }

    private void register(PlayerProfile candidate, String token) throws IOException, GeneralSecurityException {
        if (!PlayerProfile.isDeviceId(candidate.deviceId)) throw new IOException("Device identity unavailable");
        if (players.recoveryRequired()) throw new ApiFailure(ApiFailure.Reason.RECOVERY_REQUIRED);
        try {
            players.registered(api().register(candidate, token, players.legacyId()), token);
        } catch (ApiFailure failure) {
            if (failure.reason == ApiFailure.Reason.RECOVERY_REQUIRED) players.requireRecovery();
            throw failure;
        }
    }

    // Foreground refreshes and WorkManager share this lock. Re-read the desired
    // values after each response. An old acknowledgment can never replace an edit.
    boolean synchronizePlayer() throws IOException, GeneralSecurityException {
        synchronized (remote) {
            PlayerProfile snapshot = profile();
            if (!configured() || !snapshot.needsSync()) return false;
            String token = players.token();
            try {
                if (!snapshot.registered) registerIfNeeded(token);
                snapshot = players.profile();
                if (snapshot.namePending) {
                    api().updateName(snapshot.deviceId, snapshot.username, token);
                    players.nameSent(snapshot.username);
                }
                snapshot = players.profile();
                if (snapshot.progressPending) {
                    boolean accepted = api().updateProgress(snapshot, token);
                    players.progressSent(snapshot, accepted);
                }
                return true;
            } catch (ApiFailure failure) {
                if (failure.reason == ApiFailure.Reason.UNKNOWN_PLAYER) {
                    players.forgetRegistration();
                }
                throw failure;
            }
        }
    }

    LeaderboardResponse refresh() throws IOException, GeneralSecurityException {
        synchronized (remote) {
            try {
                synchronizePlayer();
            } catch (IOException | GeneralSecurityException failure) {
                // Pending profile writes can be retried independently of public rankings.
                String reason = failure instanceof ApiFailure
                        ? ((ApiFailure) failure).reason.name()
                        : failure.getClass().getSimpleName();
                Log.w(TAG, "Player sync deferred: " + reason);
            }
            return fetchRankings(players.profile().deviceId);
        }
    }

    private LeaderboardResponse fetchRankings(String deviceId) throws IOException {
        if (!PlayerProfile.isDeviceId(deviceId)) throw new IOException("Device identity unavailable");
        LeaderboardResponse result = api().leaderboard(deviceId, players.friends());
        players.cacheRankings(result.toCache(), deviceId);
        return result;
    }

    void detectUsernameAfterSyncFailure() {
        synchronized (remote) {
            try {
                PlayerProfile snapshot = players.profile();
                if (!configured() || snapshot.registered || !Username.isGenerated(snapshot.username)
                        || snapshot.detectedUsername(cached()) != null) return;

                // The device-scoped rank is public display data. Keep credentials and progress untouched.
                if (snapshot.detectedUsername(fetchRankings(snapshot.deviceId)) != null) notifySynced();
            } catch (IOException | RuntimeException unavailable) {
                // The worker's original failure controls retries.
            }
        }
    }

    Set<String> friends() {
        return players.friends();
    }

    boolean changeFriend(String id, boolean add) {
        return players.changeFriend(id, add);
    }

    LiveData<Long> syncEvents() {
        return synced;
    }

    void notifySynced() {
        synchronized (remote) {
            synced.postValue(++revision);
        }
    }
}
