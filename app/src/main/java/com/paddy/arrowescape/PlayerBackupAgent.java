package com.paddy.arrowescape;

import android.app.backup.BackupAgent;
import android.app.backup.BackupDataInput;
import android.app.backup.BackupDataOutput;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

public final class PlayerBackupAgent extends BackupAgent {
    private static final String PLAYER = "leaderboard_player_v1";
    private static final int MAX_RECORD = 4 * 1024 * 1024;

    @Override
    public void onBackup(ParcelFileDescriptor oldState, BackupDataOutput data,
                         ParcelFileDescriptor newState) throws IOException {
        if (Build.VERSION.SDK_INT < 28
                || (data.getTransportFlags() & FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED) == 0) return;
        PlayerPreferences preferences = new PlayerPreferences(this);
        String id = preferences.backupId();
        if (id == null) return;
        byte[] campaign = preferences.campaignSnapshot().getBytes(StandardCharsets.UTF_8);
        if (campaign.length > MAX_RECORD - 512) throw new IOException("Campaign backup exceeds quota");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            PlayerProfile player = preferences.updateCount();
            output.writeUTF(id);
            output.writeUTF(preferences.token());
            output.writeUTF(player.username());
            output.writeInt(player.levelsCompleted());
            output.writeInt(preferences.campaignUnlock());
            output.write(campaign);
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
            if (!PLAYER.equals(data.getKey()) || size <= 0 || size > MAX_RECORD) {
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
            ByteArrayInputStream bytes = new ByteArrayInputStream(record);
            try (DataInputStream input = new DataInputStream(bytes)) {
                String id = input.readUTF();
                String token = input.readUTF();
                String name = input.readUTF();
                int levels = input.readInt();
                int unlocked = input.readInt();
                if ((!PlayerPreferences.validDevice(id) && !PlayerPreferences.legacyIdFormat(id))
                        || !token.matches("[A-Za-z0-9_-]{32,128}") || PlayerRules.nameError(name) != null
                        || levels < 0 || unlocked < 1 || unlocked > Puzzle.CLASSIC_LEVEL_COUNT) continue;
                String campaign = new String(record, size - bytes.available(), bytes.available(),
                        StandardCharsets.UTF_8);
                new PlayerPreferences(this).restore(id, token, name, levels, campaign, unlocked);
            } catch (GeneralSecurityException failure) {
                throw new IOException("Unable to protect restored player credentials", failure);
            }
        }
    }
}
