package com.paddy.ropeescape.leaderboard;

import android.app.backup.BackupManager;
import android.content.Context;
import android.content.SharedPreferences;

import com.paddy.ropeescape.data.GamePreferences;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import android.annotation.SuppressLint;
import android.provider.Settings;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** The desired name and completed level set are the outbox. Acks never edit either. */
final class PlayerPreferences {
    private static final String LEGACY_ID = "player_id";
    private static final String DEVICE = "credential_device";
    private static final String CREDENTIAL = "encrypted_token";
    private static final String NAME = "username";
    private static final String RECOVERY_REQUIRED = "recovery_required";
    private static final String REGISTRATION = "registered_endpoint";
    private static final String SENT_NAME = "confirmed_name";
    private static final String SENT_LEVELS = "confirmed_levels";
    private static final String SENT_SCORE = "confirmed_score";
    private static final String FRIENDS = "ranking_friends";
    static final int MAX_FRIENDS = 30;
    private static final String CACHE = "public_rankings";
    private static final String CACHE_ENDPOINT = "ranking_endpoint";
    private static final String CACHE_DEVICE = "ranking_device";

    private final SharedPreferences prefs;
    private final BackupManager backup;
    private final PlayerTokenStore tokenStore;
    private final GamePreferences game;
    private final String endpoint;
    private final Context context;

    PlayerPreferences(Context context, String endpoint) {
        this(context, endpoint, "rope_player_v1");
    }

    PlayerPreferences(Context context, String endpoint, String file) {
        this.endpoint = endpoint;
        this.context = context;
        backup = new BackupManager(context);
        game = new GamePreferences(context);
        prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        tokenStore = new PlayerTokenStore(file);
    }

    @SuppressLint("HardwareIds")
    String deviceId() {
        String value = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    void ensureIdentity() throws GeneralSecurityException, IOException {
        synchronized (prefs) {
            if (prefs.contains(CREDENTIAL)) return;
            String id = deviceId();
            if (!PlayerProfile.isDeviceId(id)) throw new IOException("Device identity unavailable");
            SecureRandom random = new SecureRandom();
            String encrypted = tokenStore.create(id, random);
            if (!prefs.edit().putString(DEVICE, id).putString(CREDENTIAL, encrypted)
                    .putString(NAME, Username.generate(random)).commit()) {
                throw new IOException("Unable to persist player");
            }
        }
    }

    PlayerProfile profile() {
        synchronized (prefs) {
            String id = deviceId();
            String name = prefs.getString(NAME, "");
            GamePreferences.RankingProgress ranking = game.rankingProgress();
            boolean registered = PlayerProfile.isDeviceId(id) && id.equals(prefs.getString(DEVICE, null))
                    && !endpoint.isEmpty() && endpoint.equals(prefs.getString(REGISTRATION, ""))
                    && !prefs.contains(LEGACY_ID);
            boolean hasScore = ranking.bestLevel > ranking.completed
                    || ranking.bestTimeMs > 0 || ranking.weeklyLevel > 0;
            boolean progressPending = ranking.completed > prefs.getInt(SENT_LEVELS, 0)
                    || (hasScore && !ranking.syncKey().equals(prefs.getString(SENT_SCORE, null)));
            return new PlayerProfile(id, name, ranking.completed, registered,
                    !name.equals(prefs.getString(SENT_NAME, null)), progressPending, ranking);
        }
    }

    String legacyId() {
        return prefs.getString(LEGACY_ID, null);
    }

    String credentialId() {
        return prefs.getString(LEGACY_ID, prefs.getString(DEVICE, null));
    }

    String token() throws GeneralSecurityException, IOException {
        synchronized (prefs) {
            String id = credentialId();
            if (id == null) throw new GeneralSecurityException("Player credentials unavailable");
            if (legacyId() == null && !id.equals(deviceId())) {
                throw new ApiFailure(ApiFailure.Reason.RECOVERY_REQUIRED);
            }
            return tokenStore.open(id, prefs.getString(CREDENTIAL, ""));
        }
    }

    void confirmedName(String value) throws IOException {
        String name = Username.normalize(value);
        if (Username.isEmpty(name)) throw new IllegalArgumentException("Invalid player name");
        synchronized (prefs) {
            if (!prefs.edit().putString(NAME, name).putString(SENT_NAME, name).commit()) {
                throw new IOException("Unable to save confirmed player name");
            }
            backup.dataChanged();
        }
    }

    boolean replaceGeneratedName() throws IOException {
        synchronized (prefs) {
            String current = prefs.getString(NAME, "");
            if (prefs.contains(SENT_NAME) || prefs.contains(LEGACY_ID)
                    || !Username.isGenerated(current)) return false;
            SecureRandom random = new SecureRandom();
            String replacement;
            do {
                replacement = Username.generate(random);
            } while (replacement.equals(current));
            if (!prefs.edit().putString(NAME, replacement).commit()) {
                throw new IOException("Unable to save generated player name");
            }
            return true;
        }
    }

    void registered(PlayerProfile confirmed, String token) throws IOException, GeneralSecurityException {
        synchronized (prefs) {
            SharedPreferences.Editor edit = prefs.edit()
                    .putString(REGISTRATION, endpoint)
                    .putString(DEVICE, confirmed.deviceId)
                    .putString(NAME, confirmed.username).putString(SENT_NAME, confirmed.username)
                    .putInt(SENT_LEVELS, confirmed.levelsCompleted)
                    .remove(SENT_SCORE).remove(RECOVERY_REQUIRED).remove(LEGACY_ID);
            if (!confirmed.deviceId.equals(credentialId())) {
                edit.putString(CREDENTIAL, tokenStore.seal(confirmed.deviceId, token));
            }
            game.restoreCompletedLevels(confirmed.levelsCompleted);
            if (!edit.commit()) throw new IOException("Unable to save registration");
            backup.dataChanged();
        }
    }

    boolean recoveryRequired() {
        return endpoint.equals(prefs.getString(RECOVERY_REQUIRED, null));
    }

    void requireRecovery() {
        prefs.edit().putString(RECOVERY_REQUIRED, endpoint).apply();
    }

    PlayerProfile backupProfile() {
        synchronized (prefs) {
            return !recoveryRequired() && (prefs.contains(LEGACY_ID)
                    || prefs.contains(REGISTRATION)) ? profile() : null;
        }
    }

    void restoreIdentity(String id, String token, String name, int levels)
            throws IOException, GeneralSecurityException {
        synchronized (prefs) {
            boolean legacy = PlayerProfile.isLegacyId(id);
            if ((!legacy && !id.equals(deviceId())) || prefs.contains(CREDENTIAL)) return;
            String encrypted = tokenStore.seal(id, token);
            game.restoreCompletedLevels(levels);
            if (!prefs.edit().putString(legacy ? LEGACY_ID : DEVICE, id).putString(CREDENTIAL, encrypted)
                    .putString(NAME, name).commit()) {
                throw new IOException("Unable to restore player credentials");
            }
        }
    }

    void forgetRegistration() {
        synchronized (prefs) {
            prefs.edit().remove(REGISTRATION).remove(SENT_NAME).remove(SENT_LEVELS).remove(SENT_SCORE).apply();
        }
    }

    void nameSent(String submitted) {
        synchronized (prefs) {
            prefs.edit().putString(SENT_NAME, submitted).apply();
        }
    }

    void progressSent(PlayerProfile submitted, boolean scoreAccepted) {
        synchronized (prefs) {
            SharedPreferences.Editor edit = prefs.edit().putInt(SENT_LEVELS,
                    Math.max(submitted.levelsCompleted, prefs.getInt(SENT_LEVELS, 0)));
            if (scoreAccepted) edit.putString(SENT_SCORE, submitted.ranking.syncKey());
            edit.apply();
            backup.dataChanged();
        }
    }

    Set<String> friends() {
        return new TreeSet<>(prefs.getStringSet(FRIENDS, java.util.Collections.emptySet()));
    }

    boolean changeFriend(String id, boolean add) {
        if (id == null || !PlayerProfile.isLegacyId(id)) return false;
        synchronized (prefs) {
            Set<String> updated = new HashSet<>(friends());
            if (add && updated.size() >= MAX_FRIENDS && !updated.contains(id)) return false;
            if (add) updated.add(id);
            else updated.remove(id);
            prefs.edit().putStringSet(FRIENDS, updated).apply();
            return true;
        }
    }

    String cachedRankings() {
        String id = deviceId();
        String cachedDevice = prefs.getString(CACHE_DEVICE, prefs.getString(DEVICE, null));
        return id != null && id.equals(cachedDevice) && endpoint.equals(prefs.getString(CACHE_ENDPOINT, null))
                ? prefs.getString(CACHE, null) : null;
    }

    void cacheRankings(String publicJson, String deviceId) {
        prefs.edit().putString(CACHE_ENDPOINT, endpoint).putString(CACHE_DEVICE, deviceId)
                .putString(CACHE, publicJson).apply();
    }
}
