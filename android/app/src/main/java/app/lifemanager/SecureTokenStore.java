package app.lifemanager;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SecureTokenStore {
    private static final String KEY_ALIAS = "life-manager-api-token-v1";
    private static final String PREF_KEY = "encrypted_access_token";
    private static final String ANDROID_KEY_STORE = "AndroidKeyStore";

    private SecureTokenStore() {
    }

    static String load(SharedPreferences preferences) throws Exception {
        String stored = preferences.getString(PREF_KEY, null);
        if (stored == null || stored.isEmpty()) {
            return null;
        }
        byte[] packed = Base64.decode(stored, Base64.NO_WRAP);
        if (packed.length < 13) {
            throw new IllegalStateException("The saved cloud session is invalid.");
        }
        ByteBuffer buffer = ByteBuffer.wrap(packed);
        byte[] iv = new byte[12];
        buffer.get(iv);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    static void save(SharedPreferences preferences, String token) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] ciphertext = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        ByteBuffer packed = ByteBuffer.allocate(cipher.getIV().length + ciphertext.length);
        packed.put(cipher.getIV());
        packed.put(ciphertext);
        if (!preferences.edit().putString(PREF_KEY, Base64.encodeToString(packed.array(), Base64.NO_WRAP)).commit()) {
            throw new IllegalStateException("Could not securely save the cloud session.");
        }
    }

    static void clear(SharedPreferences preferences) {
        preferences.edit().remove(PREF_KEY).apply();
    }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance(ANDROID_KEY_STORE);
        store.load(null);
        java.security.Key existing = store.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) {
            return (SecretKey) existing;
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
