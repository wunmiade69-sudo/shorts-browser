package com.shorts.downloader;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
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
    private final String alias;
    private final String prefName;
    private final boolean pattern;
    private final Context context;
    private final File file;

    public VaultPin(Context context) { this(context, false); }

    /** pattern=true keeps a fully separate record, Keystore key and attempt counter. */
    public VaultPin(Context context, boolean pattern) {
        this.context = context.getApplicationContext();
        this.pattern = pattern;
        this.alias = pattern ? "shorts_vault_pattern_hardware_v1" : "shorts_vault_pin_hardware_v1";
        this.prefName = pattern ? "vault_pattern_attempts" : "vault_pin_attempts";
        file = new File(new File(context.getNoBackupFilesDir(), "shorts_private_vault"), pattern ? "pattern.vkey" : "pin.vkey");
    }
    public boolean configured() { return file.isFile(); }

    public synchronized void configure(byte[] master, char[] pin) throws Exception {
        byte[] protectedKey = pattern ? VaultPinCrypto.wrapPattern(master, pin) : VaultPinCrypto.wrap(master, pin);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keystoreKey());
            cipher.updateAAD("shorts-vault-pin-device-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] result = cipher.doFinal(protectedKey);
            byte[] iv = cipher.getIV();
            if (iv.length != 12) throw new GeneralSecurityException("Invalid Keystore IV");
            File temp = new File(file.getParentFile(), pattern ? "pattern.vkey.part" : "pin.vkey.part");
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
                byte[] master = pattern ? VaultPinCrypto.unwrapPattern(inner,pin) : VaultPinCrypto.unwrap(inner,pin);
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

    /** Monotonic cooldown: changing the wall clock cannot end a lockout early.
     * A reboot is detected with BOOT_COUNT where available, or elapsed-time rollback;
     * on reboot the remaining policy delay is restarted rather than skipped. */
    public synchronized long retryAfterMillis() {
        SharedPreferences pref = context.getSharedPreferences(prefName, Context.MODE_PRIVATE);
        long deadline = pref.getLong("retry_after_elapsed", 0L);
        int count = pref.getInt("count", 0);
        if (deadline <= 0L && count >= 5) {
            // Safe migration for installations upgraded while an old wall-clock lockout existed.
            int steps = Math.max(0, count - 5);
            long delay = Math.min(600_000L, 30_000L * (1L << Math.min(5, steps)));
            saveCooldown(pref, delay);
            return delay;
        }
        if (deadline <= 0L) return 0L;

        long now = SystemClock.elapsedRealtime();
        long started = pref.getLong("retry_started_elapsed", now);
        int savedBoot = pref.getInt("retry_boot_count", -1);
        int currentBoot = bootCount();
        boolean rebooted = now < started || (savedBoot >= 0 && currentBoot >= 0 && savedBoot != currentBoot);
        if (rebooted) {
            long delay = Math.max(30_000L, pref.getLong("retry_delay", 30_000L));
            saveCooldown(pref, delay);
            return delay;
        }
        long remaining = deadline - now;
        // Keep the expired monotonic deadline as a marker that this is not a legacy
        // wall-clock record. A later wrong PIN replaces it with the next escalation.
        return Math.max(0L, remaining);
    }

    private void recordFailure() {
        SharedPreferences pref = context.getSharedPreferences(prefName, Context.MODE_PRIVATE);
        int count = Math.min(30, pref.getInt("count", 0) + 1);
        int steps = Math.max(0, count - 5);
        long delay = count >= 5 ? Math.min(600_000L, 30_000L * (1L << Math.min(5, steps))) : 0L;
        SharedPreferences.Editor editor = pref.edit().putInt("count", count).remove("retry_after");
        if (delay > 0L) {
            long now = SystemClock.elapsedRealtime();
            editor.putLong("retry_started_elapsed", now)
                    .putLong("retry_after_elapsed", now + delay)
                    .putLong("retry_delay", delay)
                    .putInt("retry_boot_count", bootCount());
        } else {
            editor.remove("retry_started_elapsed").remove("retry_after_elapsed")
                    .remove("retry_delay").remove("retry_boot_count");
        }
        editor.commit();
    }

    private void saveCooldown(SharedPreferences pref, long delay) {
        long now = SystemClock.elapsedRealtime();
        pref.edit().putLong("retry_started_elapsed", now)
                .putLong("retry_after_elapsed", now + delay)
                .putLong("retry_delay", delay)
                .putInt("retry_boot_count", bootCount()).commit();
    }

    private int bootCount() {
        try { return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1); }
        catch (Exception ignored) { return -1; }
    }
    private void resetAttempts() {
        context.getSharedPreferences(prefName,Context.MODE_PRIVATE).edit().clear().commit();
    }
    private SecretKey keystoreKey() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if (store.containsAlias(alias)) return (SecretKey) store.getKey(alias,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
}
