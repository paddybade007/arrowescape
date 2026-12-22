package com.paddy.ropeescape.leaderboard;

import android.app.backup.BackupAgent;
import android.app.backup.BackupDataInput;
import android.app.backup.BackupDataOutput;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import com.paddy.ropeescape.BuildConfig;
import com.paddy.ropeescape.game.LevelManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

/** Exports credentials only to Android backup transports with client-side encryption. */
public final class PlayerBackupAgent extends BackupAgent {
    private static final String PLAYER = "leaderboard_player_v1";
    private static final int MAX_RESTORE_BYTES = 1024 * 1024;

    @Override
    public void onBackup(ParcelFileDescriptor oldState, BackupDataOutput data,
                         ParcelFileDescriptor newState) throws IOException {
        if (Build.VERSION.SDK_INT < 28
                || (data.getTransportFlags() & FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED) == 0) return;
        PlayerPreferences players = new PlayerPreferences(this, BuildConfig.LEADERBOARD_URL);
        PlayerProfile player = players.backupProfile();
        if (player == null) return;

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            byte[] name = player.username.getBytes(StandardCharsets.UTF_8);
            // Old records start with a nonzero device ID length.
            output.writeShort(0);
            output.writeUTF(players.credentialId());
            output.writeUTF(players.token());
            output.writeInt(name.length);
            output.write(name);
            output.writeInt(player.levelsCompleted);
        } catch (GeneralSecurityException failure) {
            throw new IOException("Player credentials unavailable for backup", failure);
        }
        byte[] record = bytes.toByteArray();
        data.writeEntityHeader(PLAYER, record.length);
        data.writeEntityData(record, record.length);
    }

    @Override
    public void onRestore(BackupDataInput data, int appVersionCode,
                          ParcelFileDescriptor newState) throws IOException {
        while (data.readNextHeader()) {
            int size = data.getDataSize();
            if (!PLAYER.equals(data.getKey()) || size <= 0 || size > MAX_RESTORE_BYTES) {
                data.skipEntityData();
                continue;
            }
            byte[] record = new byte[size];
            int read = 0;
            while (read < size) {
                int count = data.readEntityData(record, read, size - read);
                if (count <= 0) throw new IOException("Incomplete player backup");
                read += count;
            }
            try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(record))) {
                input.mark(2);
                boolean legacyFormat = input.readUnsignedShort() != 0;
                if (legacyFormat) input.reset();
                String id = input.readUTF();
                String token = input.readUTF();
                String name;
                if (legacyFormat) {
                    name = input.readUTF();
                } else {
                    int nameBytes = input.readInt();
                    if (nameBytes <= 0 || nameBytes > input.available() - Integer.BYTES) continue;
                    byte[] rawName = new byte[nameBytes];
                    input.readFully(rawName);
                    name = new String(rawName, StandardCharsets.UTF_8);
                }
                int levels = input.readInt();
                if ((!PlayerProfile.isLegacyId(id) && !PlayerProfile.isDeviceId(id)) || !token.matches("[A-Za-z0-9_-]{43}")
                        || Username.isEmpty(name) || levels < 0
                        || levels > LevelManager.FINAL_LEVEL || input.read() != -1) continue;
                new PlayerPreferences(this, BuildConfig.LEADERBOARD_URL)
                        .restoreIdentity(id, token, name, levels);
            } catch (GeneralSecurityException failure) {
                throw new IOException("Unable to protect restored player credentials", failure);
            }
        }
    }
}
