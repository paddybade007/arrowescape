package com.paddy.arrowescape;

import android.annotation.SuppressLint;
import android.app.backup.BackupManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import android.provider.Settings;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class PlayerPreferences {
    private static final String KEY_ALIAS = "arrowescape.leaderboard.player.v1";
    static final String RESTORED_THROUGH = "leaderboard_restored_through";
    private static final String NAME_PREFIX = "RopePlayer";
    private static final int BASE64 = Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String deviceId;
    private final BackupManager backup;
    private final SharedPreferences prefs;
    private final SharedPreferences campaign;

    PlayerPreferences(Context context) {
        deviceId = readDeviceId(context);
        backup = new BackupManager(context);
        prefs = context.getSharedPreferences("leaderboard", Context.MODE_PRIVATE);
        campaign = context.getSharedPreferences("progress", Context.MODE_PRIVATE);
    }

    @SuppressLint("HardwareIds")
    private static String readDeviceId(Context context) {
        String value = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    String deviceId() { return deviceId; }

    static boolean validDevice(String value) {
        return value != null && value.matches("[a-fA-F0-9]{1,16}");
    }

    static boolean legacyIdFormat(String value) {
        return value.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
    }

    synchronized PlayerProfile initialize() throws GeneralSecurityException, IOException {
        String id = deviceId();
        if (!validDevice(id)) throw new IOException("Device identity unavailable");
        if (!prefs.contains("token_ciphertext")) {
            if (hasAccountEvidence()) throw new IOException("RECOVERY_REQUIRED");
            byte[] random = new byte[32];
            RANDOM.nextBytes(random);
            String name = NAME_PREFIX + (10000 + RANDOM.nextInt(90000));
            SharedPreferences.Editor edit = prefs.edit().putString("username", name)
                    .putString("credential_device", id);
            StringBuilder token = new StringBuilder(64);
            for (byte value : random) {
                token.append(Character.forDigit((value & 0xff) >>> 4, 16));
                token.append(Character.forDigit(value & 0xf, 16));
            }
            storeToken(edit, token.toString());
            save(edit);
        }
        return updateCount();
    }

    private void storeToken(SharedPreferences.Editor edit, String token)
            throws GeneralSecurityException, IOException {
        Cipher cipher = cipher();
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.US_ASCII));
        edit.putString("token_ciphertext", Base64.encodeToString(encrypted, BASE64))
                .putString("token_iv", Base64.encodeToString(cipher.getIV(), BASE64));
    }

    synchronized PlayerProfile updateCount() throws IOException {
        int restored = campaign.getInt(RESTORED_THROUGH, 0);
        int recorded = PlayerRules.uniqueClears(campaignSnapshot(), restored,
                campaign.getInt("leaderboard_restored_extras", 0));
        int previous = prefs.getInt("count", 0);
        if (recorded > previous) save(prefs.edit().putInt("count", recorded));
        return profile();
    }

    PlayerProfile profile() {
        String device = deviceId();
        boolean registered = validDevice(device) && prefs.contains("token_ciphertext")
                && LeaderboardConfig.SHEET_NAME.equals(prefs.getString("registered_sheet", null))
                && !recoveryRequired() && device.equals(prefs.getString("credential_device", null))
                && LeaderboardConfig.ENDPOINT.equals(prefs.getString("registered_endpoint", null))
                && !prefs.contains("id");
        return new PlayerProfile(device, prefs.getString("username", ""),
                prefs.getInt("count", 0), registered);
    }

    synchronized String token() throws GeneralSecurityException, IOException {
        if (!hasToken()) throw new IOException("RECOVERY_REQUIRED");
        if (legacyId() == null && !deviceId().equals(prefs.getString("credential_device", null))) {
            throw new IOException("RECOVERY_REQUIRED");
        }
        Cipher cipher = cipher();
        try {
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128,
                    Base64.decode(prefs.getString("token_iv", ""), BASE64)));
            byte[] decoded = cipher.doFinal(Base64.decode(prefs.getString("token_ciphertext", ""), BASE64));
            return new String(decoded, java.nio.charset.StandardCharsets.US_ASCII);
        } catch (IllegalArgumentException invalid) {
            throw new GeneralSecurityException("Invalid stored identity");
        }
    }

    synchronized void nameConfirmed(String name) throws IOException {
        save(prefs.edit().putString("username", name).putString("synced_name", name));
        backup.dataChanged();
    }

    synchronized void registered(String deviceId, String username, int levels) throws IOException {
        restoreProgress(levels);
        save(prefs.edit().putString("credential_device", deviceId)
                .putString("registered_sheet", LeaderboardConfig.SHEET_NAME)
                .putString("registered_endpoint", LeaderboardConfig.ENDPOINT)
                .putString("username", username).putString("synced_name", username)
                .putInt("count", Math.max(profile().levelsCompleted(), levels))
                .putInt("synced_count", levels).remove("id").remove("registered")
                .remove("registration_name").remove("recovery_endpoint"));
        backup.dataChanged();
    }

    boolean hasToken() { return prefs.contains("token_ciphertext"); }

    private boolean hasAccountEvidence() {
        return legacyId() != null || prefs.contains("registered_endpoint")
                || prefs.contains("credential_device") || recoveryRequired();
    }

    synchronized void restorePublicProfile(LeaderboardPlayer player) throws IOException {
        if (profile().registered()) return;
        restoreProgress(player.levelsCompleted());
        save(prefs.edit().putString("username", player.username())
                .putInt("count", Math.max(profile().levelsCompleted(), player.levelsCompleted())));
    }

    private void restoreProgress(int levels) throws IOException {
        int through = Math.min(levels, Puzzle.CLASSIC_LEVEL_COUNT);
        int next = (int) Math.min(Puzzle.CLASSIC_LEVEL_COUNT, (long) through + 1);
        if (next >= campaignUnlock() && through > campaign.getInt(RESTORED_THROUGH, 0)) {
            save(campaign.edit().putInt(RESTORED_THROUGH, through)
                    .putInt("leaderboard_restored_extras", PlayerRules.nonCampaignClears(campaignSnapshot())));
        }
    }

    boolean recoveryRequired() {
        return LeaderboardConfig.ENDPOINT.equals(prefs.getString("recovery_endpoint", null))
                && LeaderboardConfig.SHEET_NAME.equals(prefs.getString("recovery_sheet", null));
    }

    void requireRecovery() {
        prefs.edit().putString("recovery_endpoint", LeaderboardConfig.ENDPOINT)
                .putString("recovery_sheet", LeaderboardConfig.SHEET_NAME).apply();
    }

    String legacyId() { return prefs.getString("id", null); }

    String backupId() {
        if (recoveryRequired()) return null;
        return legacyId() != null ? legacyId() : prefs.contains("registered_endpoint")
                ? prefs.getString("credential_device", null) : null;
    }

    String campaignSnapshot() { return campaign.getString("campaign", ""); }
    int campaignUnlock() { return campaignUnlock(campaign); }

    static int campaignUnlock(SharedPreferences progress) {
        return Math.max(progress.getInt("unlocked", 1),
                Math.min(Puzzle.CLASSIC_LEVEL_COUNT, 1 + progress.getInt(RESTORED_THROUGH, 0)));
    }

    synchronized void restore(String id, String token, String username, int count,
                              String snapshot, int unlocked) throws IOException, GeneralSecurityException {
        boolean legacy = legacyIdFormat(id);
        if ((!legacy && !id.equals(deviceId())) || prefs.contains("token_ciphertext")) return;
        SharedPreferences.Editor edit = prefs.edit().putString(legacy ? "id" : "credential_device", id)
                .putString("username", username).putInt("count", count);
        storeToken(edit, token);
        if (campaignSnapshot().isEmpty()) {
            save(campaign.edit().putString("campaign", snapshot).putInt("unlocked", unlocked));
        }
        save(edit.remove("recovery_endpoint"));
    }

    synchronized void progressSynced(int submittedCount) throws IOException {
        save(prefs.edit().putInt("synced_count", Math.max(submittedCount, syncedCount())));
    }

    int syncedCount() { return prefs.getInt("synced_count", -1); }
    String cache() { return prefs.getString(cacheKey(), ""); }
    void cache(String value) { prefs.edit().putString(cacheKey(), value).apply(); }
    private String cacheKey() { return "rankings:" + LeaderboardConfig.SHEET_NAME + ":" + deviceId(); }

    private static void save(SharedPreferences.Editor change) throws IOException {
        if (!change.commit()) throw new IOException("Player data could not be saved");
    }

    private static Cipher cipher() throws GeneralSecurityException {
        return Cipher.getInstance("AES/GCM/NoPadding");
    }

    private static SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        SecretKey existing = (SecretKey) keys.getKey(KEY_ALIAS, null);
        if (existing != null) return existing;
        if (!create) throw new GeneralSecurityException("Player key unavailable");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
}
