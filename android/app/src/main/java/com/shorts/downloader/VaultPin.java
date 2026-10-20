package com.shorts.downloader;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Device-bound PIN unlock, double sealed: PIN-derived key then Android Keystore AES-GCM.
 * Password wrapping is retained for portable encrypted backups and emergency recovery. */
public final class VaultPin {
    private static final String ALIAS = "shorts_vault_pin_hardware_v1";
    private static final String PREF = "vault_pin_attempts";
    private final Context context;
    private final File file;

    public VaultPin(Context context) {
        this.context = context.getApplicationContext();
        file = new File(new File(context.getNoBackupFilesDir(), "shorts_private_vault"), "pin.vkey");
    }
    public boolean configured() { return file.isFile(); }

    public synchronized void configure(byte[] master, char[] pin) throws Exception {
        byte[] protectedKey = VaultPinCrypto.wrap(master, pin);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keystoreKey());
            cipher.updateAAD("shorts-vault-pin-device-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] result = cipher.doFinal(protectedKey);
            byte[] iv = cipher.getIV();
            if (iv.length != 12) throw new GeneralSecurityException("Invalid Keystore IV");
            File temp = new File(file.getParentFile(), "pin.vkey.part");
            if (!file.getParentFile().isDirectory() && !file.getParentFile().mkdirs()) throw new IOException("Vault directory unavailable");
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                stream.write(1); stream.write(iv); stream.write(result); stream.getFD().sync();
            }
            if (!temp.renameTo(file)) { temp.delete(); throw new IOException("PIN setup could not be saved"); }
            resetAttempts();
        } finally { Arrays.fill(protectedKey,(byte)0); }
    }

    public synchronized byte[] unlock(char[] pin) throws Exception {
        long wait = retryAfterMillis();
        if (wait > 0) throw new GeneralSecurityException("PIN temporarily locked. Wait " + ((wait + 999)/1000) + " seconds");
        try {
            if (!file.isFile() || file.length() < 30 || file.length() > 256) throw new GeneralSecurityException("PIN unavailable");
            byte[] record = new byte[(int) file.length()];
            try (FileInputStream in = new FileInputStream(file)) {
                int done = 0;
                while (done < record.length) {
                    int n = in.read(record, done, record.length - done);
                    if (n == -1) throw new IOException("Incomplete PIN record");
                    done += n;
                }
                if (in.read() != -1 || record[0] != 1) throw new GeneralSecurityException("Invalid PIN record");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), new GCMParameterSpec(128,Arrays.copyOfRange(record,1,13)));
            cipher.updateAAD("shorts-vault-pin-device-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] inner = cipher.doFinal(Arrays.copyOfRange(record, 13, record.length));
            try {
                byte[] master = VaultPinCrypto.unwrap(inner,pin);
                resetAttempts();
                return master;
            } finally { Arrays.fill(inner,(byte)0); }
        } catch (Exception failure) {
            recordFailure();
            throw failure;
        }
    }

    public synchronized void clear() {
        if (file.exists()) file.delete();
        resetAttempts();
    }

    public long retryAfterMillis() {
        long until = context.getSharedPreferences(PREF,Context.MODE_PRIVATE).getLong("retry_after",0);
        return Math.max(0,until-System.currentTimeMillis());
    }
    private void recordFailure() {
        SharedPreferences pref=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        int count=Math.min(30,pref.getInt("count",0)+1);
        // Persistent escalating cooldown after five wrong entries, surviving app restarts.
        int steps=Math.max(0,count-5);
        long delay=count>=5 ? Math.min(600_000L, 30_000L*(1L<<Math.min(4,steps))) : 0;
        pref.edit().putInt("count",count).putLong("retry_after",System.currentTimeMillis()+delay).commit();
    }
    private void resetAttempts() {
        context.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().clear().commit();
    }
    private SecretKey keystoreKey() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
}
