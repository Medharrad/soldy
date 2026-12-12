package dev.med.inwibalance;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Win email + password, encrypted with a key that never leaves the phone's keystore. Used only to re-login. */
final class Creds {
    private static final String ALIAS = "win-login";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("creds", Context.MODE_PRIVATE); }

    static boolean has(Context c) { return p(c).contains("blob"); }

    static String email(Context c) { return p(c).getString("email", ""); }

    static void save(Context c, String email, String password) {
        try {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.ENCRYPT_MODE, key());
            byte[] enc = ci.doFinal(password.getBytes(StandardCharsets.UTF_8));
            p(c).edit().putString("email", email)
                    .putString("iv", Base64.encodeToString(ci.getIV(), Base64.NO_WRAP))
                    .putString("blob", Base64.encodeToString(enc, Base64.NO_WRAP)).apply();
        } catch (Exception e) { clear(c); }
    }

    static String[] load(Context c) {
        SharedPreferences s = p(c);
        if (!s.contains("blob")) return null;
        try {
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s.getString("iv", ""), Base64.NO_WRAP)));
            String pw = new String(ci.doFinal(Base64.decode(s.getString("blob", ""), Base64.NO_WRAP)), StandardCharsets.UTF_8);
            return new String[]{s.getString("email", ""), pw};
        } catch (Exception e) { return null; }
    }

    static void clear(Context c) { p(c).edit().clear().apply(); }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return ((KeyStore.SecretKeyEntry) ks.getEntry(ALIAS, null)).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
}
