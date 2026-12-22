package com.paddy.ropeescape.leaderboard;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Only the random IV and authenticated ciphertext leave this class for storage. */
final class PlayerTokenStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private final String alias;

    PlayerTokenStore(String alias) {
        this.alias = alias;
    }

    private SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(KEYSTORE);
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(alias, null);
        if (existing != null) return existing;
        if (!create) throw new GeneralSecurityException("Player key unavailable");

        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }

    String create(String playerId, SecureRandom random) throws GeneralSecurityException, IOException {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return encrypt(playerId, bytes);
    }

    String seal(String playerId, String token) throws GeneralSecurityException, IOException {
        if (!token.matches("[A-Za-z0-9_-]{43}")) {
            throw new GeneralSecurityException("Invalid player credentials");
        }
        return encrypt(playerId, Base64.decode(token, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP));
    }

    private String encrypt(String playerId, byte[] bytes) throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        cipher.updateAAD(playerId.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "."
                + Base64.encodeToString(cipher.doFinal(bytes), Base64.NO_WRAP);
    }

    String open(String playerId, String encrypted) throws GeneralSecurityException, IOException {
        int separator = encrypted.indexOf('.');
        if (separator <= 0) throw new GeneralSecurityException("Missing player credentials");
        try {
            byte[] iv = Base64.decode(encrypted.substring(0, separator), Base64.NO_WRAP);
            byte[] data = Base64.decode(encrypted.substring(separator + 1), Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, iv));
            cipher.updateAAD(playerId.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(cipher.doFinal(data),
                    Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        } catch (IllegalArgumentException invalid) {
            throw new GeneralSecurityException("Invalid player credentials");
        }
    }
}
