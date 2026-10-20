package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaDataSource;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;

/** Offline private vault. Files remain AES-GCM encrypted under a random master key.
 * Password unlock and authenticated Android Keystore fingerprint unlock. */
public class VaultActivity extends Activity {
    private static final int PICK_IMPORT = 501;
    private static final int PICK_EXPORT = 502;
    private static final int PICK_BACKUP_SAVE = 503;
    private static final int PICK_BACKUP_RESTORE = 504;
    private static final long AUTO_LOCK_MS = 120_000L;
    private static final int MAX_MEMORY_PREVIEW = 64 * 1024 * 1024;
    private final int bg = Color.rgb(15,17,21), panel = Color.rgb(24,28,36), secondary = Color.rgb(34,40,51);
    private final int text = Color.rgb(245,247,250), muted = Color.rgb(167,176,188), gold = Color.rgb(212,168,79);
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private VaultStorage store;
    private byte[] sessionKey;
    private byte[] previewBytes;
    private MediaPlayer mediaPlayer;
    private LinearLayout root;
    private ArrayList<Uri> pendingImport;
    private VaultStorage.Entry pendingExport;
    private Uri pendingExportUri;
    private Uri pendingBackupUri;
    private VaultStorage.Entry viewing;
    private long lastInteraction;
    private boolean filePickerOpen;
    private boolean working;
    private int failures;
    private long lockedUntil;

    private final Runnable idleCheck = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (sessionKey != null && SystemClock.elapsedRealtime() - lastInteraction > AUTO_LOCK_MS) lockVault();
            handler.postDelayed(this, 10000);
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        store = new VaultStorage(this);
        lastInteraction = SystemClock.elapsedRealtime();
        handler.postDelayed(idleCheck, 10000);
        showCurrentScreen();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) lastInteraction = SystemClock.elapsedRealtime();
        return super.dispatchTouchEvent(event);
    }

    @Override protected void onResume() {
        super.onResume();
        long now = SystemClock.elapsedRealtime();
        // Android may suspend delayed callbacks while the system file picker is open.
        // Enforce expiry before refreshing the interaction clock.
        if (sessionKey != null && now - lastInteraction > AUTO_LOCK_MS) lockVault();
        lastInteraction = now;
    }

    @Override protected void onStop() {
        // A system file picker may obscure this activity. Never expose the unlocked
        // vault to a different foreground app; picker sessions still expire on idle.
        if (!filePickerOpen) lockVault();
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(idleCheck);
        lockVault();
        io.shutdown();
        super.onDestroy();
    }

    private void lockVault() {
        closePreview();
        if (sessionKey != null) { Arrays.fill(sessionKey, (byte) 0); sessionKey = null; }
        if (!isFinishing() && !isDestroyed() && !filePickerOpen) showCurrentScreen();
    }

    private void closePreview() {
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Exception ignored) { }
            mediaPlayer.release(); mediaPlayer = null;
        }
        if (previewBytes != null) { Arrays.fill(previewBytes, (byte) 0); previewBytes = null; }
        viewing = null;
    }

    private void showCurrentScreen() {
        if (sessionKey != null) showVault();
        else showLocked();
    }

    private void base(String title, String subtitle) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(bg);
        root = new LinearLayout(this);
        root.setPadding(dp(18), dp(20), dp(18), dp(22));
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);
        setContentView(scroll);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = label("‹", 30, text, true);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> { if (viewing != null) { closePreview(); showVault(); } else finish(); });
        header.addView(back, new LinearLayout.LayoutParams(dp(43),dp(48)));
        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.addView(label(title, 22, text, true));
        titleBlock.addView(label(subtitle, 11, muted, false));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,-2,1);
        titleParams.leftMargin = dp(9);
        header.addView(titleBlock, titleParams);
        root.addView(header);
        spacer(18);
    }

    private void showLocked() {
        if (store == null) return;
        base("Private Vault", "Encrypted and stored only on this phone");
        LinearLayout hero = cardView();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_vault_shield);
        icon.setColorFilter(gold);
        LinearLayout.LayoutParams vaultMark = new LinearLayout.LayoutParams(dp(56),dp(56));
        vaultMark.gravity = Gravity.CENTER_HORIZONTAL;
        vaultMark.bottomMargin = dp(10);
        hero.addView(icon,vaultMark);
        TextView heading = label(store.exists() ? "Vault locked" : "Protect your private files", 20, text, true);
        heading.setGravity(Gravity.CENTER);
        hero.addView(heading);
        TextView info = label(store.exists()
                ? "Enter your password or use your registered fingerprint. Files remain encrypted while locked."
                : "Set a strong password to create an encrypted vault. A fingerprint can be added after setup.", 13, muted, false);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(5), dp(12), dp(5), dp(14));
        hero.addView(info);
        button(hero, store.exists() ? "Unlock with password" : "Create encrypted vault", true,
                store.exists() ? this::askPassword : this::askNewPassword);
        if (store.exists() && store.hasBiometricKey() && VaultBiometrics.available(this)) {
            button(hero, "Unlock with fingerprint", false, this::unlockFingerprint);
        }
        if (!store.exists()) button(hero,"Restore encrypted backup",false,this::pickVaultBackup);
        root.addView(hero);
        spacer(18);
        infoPanel("Your privacy", "AES-256-GCM encryption  ·  Android Keystore fingerprint access",
                "The vault keeps a secure copy of imported files. Originals stay in their existing folders until you delete them yourself.");
        if (!store.exists()) {
            spacer(10);
            infoPanel("Important", "Keep your password safe",
                    "There is no online account or password reset. Losing your password and device access can permanently lock your files. Standard app backups do not include the vault.");
        }
    }

    private void askNewPassword() {
        EditText[] fields = passwordFields("Password (12+ characters)", "Confirm password");
        LinearLayout content = dialogFields(fields);
        new AlertDialog.Builder(this).setTitle("Create Private Vault")
                .setMessage("This password protects your encryption key. There is no password reset.")
                .setView(content).setNegativeButton("Cancel", null)
                .setPositiveButton("Create vault", (d,w) -> {
                    char[] first = fields[0].getText().toString().toCharArray();
                    char[] second = fields[1].getText().toString().toCharArray();
                    fields[0].getText().clear(); fields[1].getText().clear();
                    if (first.length < 12 || !Arrays.equals(first, second)) {
                        toast("Use matching passwords of at least 12 characters.");
                        Arrays.fill(first, '\0'); Arrays.fill(second, '\0'); return;
                    }
                    Arrays.fill(second, '\0');
                    job("Creating encrypted vault…", () -> store.create(first), result -> {
                        sessionKey = result;
                        showVault();
                        toast("Vault created. You can enable fingerprint in Vault settings.");
                    }, first);
                }).show();
    }

    private void askPassword() {
        if (SystemClock.elapsedRealtime() < lockedUntil) {
            toast("Too many attempts. Please wait before trying again."); return;
        }
        EditText[] fields = passwordFields("Vault password");
        new AlertDialog.Builder(this).setTitle("Unlock Private Vault")
                .setView(dialogFields(fields)).setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock", (d,w) -> {
                    char[] pass = fields[0].getText().toString().toCharArray();
                    fields[0].getText().clear();
                    job("Unlocking…", () -> store.unlock(pass), key -> {
                        failures = 0; sessionKey = key; lastInteraction = SystemClock.elapsedRealtime();
                        showVault(); runPendingFileAction();
                    }, pass);
                }).show();
    }

    private interface Job<T> { T perform() throws Exception; }
    private interface Success<T> { void show(T result); }
    private <T> void job(String message, Job<T> action, Success<T> onSuccess, char[] passwordToClear) {
        if (working) { if (passwordToClear != null) Arrays.fill(passwordToClear, '\0'); return; }
        working = true;
        final AlertDialog progress = new AlertDialog.Builder(this).setTitle(message)
                .setMessage("Please wait. Do not close the app.")
                .setCancelable(false).create();
        progress.show();
        io.execute(() -> {
            T result = null;
            Exception failure = null;
            try { result = action.perform(); }
            catch (Exception e) { failure = e; }
            finally { if (passwordToClear != null) Arrays.fill(passwordToClear, '\0'); }
            final T completed = result;
            final Exception error = failure;
            handler.post(() -> {
                working = false;
                progress.dismiss();
                if (isFinishing() || isDestroyed()) {
                    if (completed instanceof byte[]) Arrays.fill((byte[]) completed, (byte) 0);
                    return;
                }
                if (error != null) {
                    failures++;
                    if (failures >= 5) { lockedUntil = SystemClock.elapsedRealtime() + 30_000; failures = 0; }
                    toast("Vault operation failed. Check the password, file access or available space.");
                } else { lastInteraction = SystemClock.elapsedRealtime(); onSuccess.show(completed); }
            });
        });
    }

    private void unlockFingerprint() {
        if (!VaultBiometrics.available(this) || !store.hasBiometricKey()) {
            toast("Set up a fingerprint on your phone and unlock with password first."); return;
        }
        try {
            byte[][] parts = store.readBiometric();
            Cipher cipher = VaultBiometrics.prepare(false, parts[0]);
            VaultBiometrics.prompt(this, cipher, new VaultBiometrics.Result() {
                @Override public void approved(Cipher authenticatedCipher) {
                    byte[] master = null;
                    try {
                        master = authenticatedCipher.doFinal(parts[1]);
                        // Validate the authenticated encrypted catalog before using the key.
                        store.list(master);
                        sessionKey = master;
                        lastInteraction = SystemClock.elapsedRealtime();
                        showVault(); runPendingFileAction();
                    } catch (Exception e) {
                        if (master != null) Arrays.fill(master, (byte) 0);
                        toast("Fingerprint key changed. Unlock using your password and set up fingerprint again.");
                    }
                }
                @Override public void cancelledOrFailed(String explanation) { toast(explanation); }
            });
        } catch (Exception e) { toast("Fingerprint is unavailable. Unlock with your password."); }
    }

    private void showVault() {
        if (sessionKey == null) { showLocked(); return; }
        closePreview();
        base("Private Vault", "Unlocked · Auto-locks after 2 minutes");
        LinearLayout actions = cardView();
        button(actions, "+  Import private files", true, this::pickFiles);
        button(actions, "Save encrypted vault backup", false, this::saveVaultBackup);
        button(actions, "Vault security settings", false, this::showSecurity);
        button(actions, "Lock vault", false, this::lockVault);
        root.addView(actions);
        spacer(14);
        TextView heading = label("Your protected files", 16, text, true);
        root.addView(heading);
        spacer(8);
        try {
            ArrayList<VaultStorage.Entry> entries = store.list(sessionKey);
            if (entries.isEmpty()) {
                infoPanel("No files yet", "Add photos, videos, music or documents",
                        "Imported files are encrypted and kept separate from the normal Library, Downloads and Cleaner.");
            }
            for (VaultStorage.Entry entry : entries) fileCard(entry);
            if (!entries.isEmpty()) {
                spacer(8);
                root.addView(label(entries.size() + " encrypted file(s) · saved privately on this device", 11, muted, false));
            }
        } catch (Exception e) { toast("Encrypted file list could not be opened."); lockVault(); }
    }

    private void fileCard(VaultStorage.Entry entry) {
        LinearLayout tile = cardView();
        tile.setPadding(dp(13),dp(13),dp(13),dp(13));
        LinearLayout line = new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
        String icon = entry.mime.startsWith("image/") ? "▧" : entry.mime.startsWith("video/") ? "▷"
                : entry.mime.startsWith("audio/") ? "♫" : entry.mime.equals("application/pdf") ? "PDF" : "▤";
        TextView art = label(icon, 19, gold, true);
        art.setBackground(round(secondary, 11)); art.setGravity(Gravity.CENTER);
        line.addView(art, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout details = new LinearLayout(this); details.setOrientation(LinearLayout.VERTICAL);
        TextView name = label(entry.name, 13, text, true); name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        details.addView(name);
        details.addView(label(formatSize(entry.size) + " · Encrypted", 11, muted, false));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0,-2,1);
        dp.leftMargin = dp(12);
        line.addView(details, dp);
        line.addView(label("›", 26, muted, false));
        tile.addView(line);
        tile.setOnClickListener(v -> showFileActions(entry));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2);
        p.bottomMargin = dp(8); root.addView(tile,p);
    }

    private void showFileActions(VaultStorage.Entry entry) {
        if (sessionKey == null) return;
        String[] actions = {"View privately", "Export a decrypted copy", "Delete encrypted vault copy", "Cancel"};
        new AlertDialog.Builder(this).setTitle(entry.name).setItems(actions, (d,which) -> {
            if (which == 0) preview(entry);
            if (which == 1) confirmExport(entry);
            if (which == 2) confirmDelete(entry);
        }).show();
    }

    private void pickFiles() {
        if (sessionKey == null) return;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.setType("*/*");
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { filePickerOpen = true; startActivityForResult(picker, PICK_IMPORT); }
        catch (Exception e) { filePickerOpen = false; toast("Android file picker unavailable."); }
    }

    private void confirmExport(VaultStorage.Entry entry) {
        new AlertDialog.Builder(this).setTitle("Export an unencrypted copy?")
                .setMessage("The exported file will NOT be protected by your vault. Choose its location carefully. The encrypted original stays in the vault.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Choose destination",(d,w)-> {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(entry.mime == null || entry.mime.isEmpty() ? "application/octet-stream" : entry.mime);
                    intent.putExtra(Intent.EXTRA_TITLE, entry.name);
                    try { pendingExport = entry; filePickerOpen = true; startActivityForResult(intent, PICK_EXPORT); }
                    catch (Exception e) { filePickerOpen = false; pendingExport = null; toast("Cannot open export picker."); }
                }).show();
    }

    private void confirmDelete(VaultStorage.Entry entry) {
        new AlertDialog.Builder(this).setTitle("Delete encrypted vault copy?")
                .setMessage("This permanently removes the encrypted file from your vault. It does not delete a copy outside the vault. You cannot undo this.")
                .setNegativeButton("Keep",null)
                .setPositiveButton("Delete",(d,w) -> {
                    byte[] key = sessionKey == null ? null : sessionKey.clone();
                    if (key == null) return;
                    job("Removing encrypted file…", () -> {
                        try { store.remove(entry,key); return Boolean.TRUE; }
                        finally { Arrays.fill(key,(byte)0); }
                    }, result -> { showVault(); toast("Encrypted file deleted."); }, null);
                }).show();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        filePickerOpen = false;
        if (resultCode != RESULT_OK || data == null) {
            if (requestCode == PICK_EXPORT) pendingExport = null;
            return;
        }
        if (requestCode == PICK_IMPORT) {
            ArrayList<Uri> uris = new ArrayList<>();
            ClipData clips = data.getClipData();
            if (clips != null) {
                for (int i=0;i<Math.min(clips.getItemCount(), 80);i++) uris.add(clips.getItemAt(i).getUri());
            } else if (data.getData() != null) uris.add(data.getData());
            pendingImport = uris;
            runPendingFileAction();
        } else if (requestCode == PICK_EXPORT) {
            pendingExportUri = data.getData();
            runPendingFileAction();
        } else if (requestCode == PICK_BACKUP_SAVE) {
            pendingBackupUri = data.getData();
            runPendingFileAction();
        } else if (requestCode == PICK_BACKUP_RESTORE) {
            if (data.getData() != null) askRestorePassword(data.getData());
        }
    }

    private void saveVaultBackup() {
        if (sessionKey == null) return;
        new AlertDialog.Builder(this).setTitle("Back up your encrypted vault")
                .setMessage("The backup remains encrypted and requires your vault password. Save it somewhere safe BEFORE uninstalling this app or changing APK signing keys. Never forget the password.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Choose backup location",(d,w)-> {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.setType("application/octet-stream");
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.putExtra(Intent.EXTRA_TITLE,"Shorts-Private-Vault.svault");
                    try { filePickerOpen=true;startActivityForResult(intent,PICK_BACKUP_SAVE); }
                    catch(Exception e){filePickerOpen=false;toast("Backup picker unavailable.");}
                }).show();
    }

    private void exportVaultBackup(Uri destination) {
        if(sessionKey==null){toast("Unlock again before saving a backup.");return;}
        byte[] key=sessionKey.clone();
        job("Saving encrypted vault backup…",()-> {
            try(OutputStream stream=getContentResolver().openOutputStream(destination,"w")){
                if(stream==null)throw new IOException("Backup destination unavailable");
                store.createEncryptedBackup(stream,key);
                return Boolean.TRUE;
            }finally{Arrays.fill(key,(byte)0);}
        },success->new AlertDialog.Builder(this).setTitle("Encrypted backup saved")
                .setMessage("Keep this backup and your vault password safe. The fingerprint key isn't included: restore with your password and re-enable fingerprint after restoring.")
                .setPositiveButton("Done",null).show(),null);
    }

    private void pickVaultBackup() {
        if(store.exists())return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try{filePickerOpen=true;startActivityForResult(intent,PICK_BACKUP_RESTORE);}
        catch(Exception e){filePickerOpen=false;toast("Backup picker unavailable.");}
    }

    private void askRestorePassword(Uri source) {
        if(store.exists())return;
        EditText[] fields=passwordFields("Original vault password");
        new AlertDialog.Builder(this).setTitle("Restore encrypted vault")
                .setMessage("This will import your encrypted vault backup. You need the password used when the backup was created. This works only before a new vault is created.")
                .setView(dialogFields(fields)).setNegativeButton("Cancel",null)
                .setPositiveButton("Restore encrypted files",(d,w)->{
                    char[] pass=fields[0].getText().toString().toCharArray();
                    fields[0].getText().clear();
                    job("Verifying encrypted backup…",()->{
                        try(java.io.InputStream stream=getContentResolver().openInputStream(source)){
                            if(stream==null)throw new IOException("Backup file inaccessible");
                            return store.restoreEncryptedBackup(stream,pass);
                        }
                    },key->{sessionKey=key;showVault();
                            new AlertDialog.Builder(this).setTitle("Vault restored")
                                    .setMessage("Your encrypted files have been restored. Set up fingerprint unlock again in Vault security settings.")
                                    .setPositiveButton("Done",null).show();},pass);
                }).show();
    }

    private void runPendingFileAction() {
        if (sessionKey == null) { showLocked(); toast("Unlock your vault to finish importing or exporting."); return; }
        if (pendingExport != null && pendingExportUri != null) {
            VaultStorage.Entry entry = pendingExport;
            Uri destination = pendingExportUri;
            pendingExport = null; pendingExportUri = null;
            exportFile(entry,destination);
            return;
        }
        if (pendingBackupUri != null) {
            Uri destination = pendingBackupUri;
            pendingBackupUri = null;
            exportVaultBackup(destination);
            return;
        }
        if (pendingImport == null || pendingImport.isEmpty()) return;
        final ArrayList<Uri> batch = pendingImport; pendingImport = null;
        byte[] key = sessionKey.clone();
        job("Encrypting private files…", () -> {
            int success = 0, failures = 0;
            try {
                for (Uri uri : batch) {
                    try { store.importFile(this, uri, key); success++; }
                    catch (Exception e) { failures++; }
                }
            } finally { Arrays.fill(key,(byte)0); }
            return new int[]{success, failures};
        }, outcome -> {
            showVault();
            new AlertDialog.Builder(this).setTitle("Import complete")
                    .setMessage(outcome[0] + " file(s) safely copied into your encrypted vault. "
                            + outcome[1] + " failed. Original files were not deleted.")
                    .setPositiveButton("Done",null).show();
        }, null);
    }

    private void exportFile(VaultStorage.Entry entry, Uri destination) {
        if (sessionKey == null) { toast("Unlock again before exporting."); return; }
        byte[] key = sessionKey.clone();
        job("Exporting private file…", () -> {
            try (OutputStream output = getContentResolver().openOutputStream(destination,"w")) {
                if (output == null) throw new IOException("Export location unavailable");
                store.decryptTo(entry,key,output);
                output.flush();
                return Boolean.TRUE;
            } finally { Arrays.fill(key,(byte)0); }
        }, ok -> toast("Exported unencrypted copy to the location you chose."), null);
    }

    private void showSecurity() {
        if (sessionKey == null) return;
        String option = store.hasBiometricKey() ? "Disable fingerprint unlock" : "Enable fingerprint unlock";
        String[] items = {option, "Change vault password", "Lock now", "Cancel"};
        new AlertDialog.Builder(this).setTitle("Vault security").setItems(items,(dialog,index)-> {
            if (index == 0) {
                if (store.hasBiometricKey()) {
                    new AlertDialog.Builder(this).setTitle("Disable fingerprint unlock?")
                            .setMessage("Your password will continue to unlock the vault.")
                            .setNegativeButton("Cancel",null)
                            .setPositiveButton("Disable",(d,w)-> {
                                try { store.disableBiometric(); VaultBiometrics.deleteKey(); showVault(); }
                                catch (Exception e) { toast("Couldn't disable fingerprint key."); }
                            }).show();
                } else enableFingerprint();
            }
            if (index == 1) askChangePassword();
            if (index == 2) lockVault();
        }).show();
    }

    private void enableFingerprint() {
        if (sessionKey == null) return;
        if (!VaultBiometrics.available(this)) {
            new AlertDialog.Builder(this).setTitle("Fingerprint unavailable")
                    .setMessage("Add a fingerprint and a secure device screen lock in Android Settings, then return here. Your vault password still works.")
                    .setPositiveButton("OK",null).show();
            return;
        }
        try {
            Cipher encrypt = VaultBiometrics.prepare(true,null);
            VaultBiometrics.prompt(this,encrypt,new VaultBiometrics.Result() {
                @Override public void approved(Cipher cipher) {
                    if (sessionKey == null) return;
                    try {
                        byte[] encrypted = cipher.doFinal(sessionKey);
                        store.saveBiometric(cipher.getIV(),encrypted);
                        showVault(); toast("Fingerprint unlock enabled. Keep your password safe.");
                    } catch (Exception e) { toast("Fingerprint setup failed. Your password still works."); }
                }
                @Override public void cancelledOrFailed(String error) { toast(error); }
            });
        } catch (Exception e) { toast("Fingerprint setup unavailable. Use your password."); }
    }

    private void askChangePassword() {
        EditText[] fields = passwordFields("Current password", "New password (12+ characters)", "Confirm new password");
        new AlertDialog.Builder(this).setTitle("Change vault password")
                .setView(dialogFields(fields)).setNegativeButton("Cancel",null)
                .setPositiveButton("Change password",(d,w)-> {
                    char[] old = fields[0].getText().toString().toCharArray();
                    char[] updated = fields[1].getText().toString().toCharArray();
                    char[] confirmation = fields[2].getText().toString().toCharArray();
                    for (EditText field : fields) field.getText().clear();
                    if (updated.length < 12 || !Arrays.equals(updated,confirmation)) {
                        toast("New passwords must match and have at least 12 characters.");
                        Arrays.fill(old,'\0'); Arrays.fill(updated,'\0'); Arrays.fill(confirmation,'\0'); return;
                    }
                    Arrays.fill(confirmation,'\0');
                    byte[] key = sessionKey == null ? null : sessionKey.clone();
                    if (key == null) { Arrays.fill(old,'\0'); Arrays.fill(updated,'\0'); return; }
                    job("Changing vault password…",()-> {
                        try {
                            byte[] validated = store.unlock(old);
                            try {
                                if (!MessageDigest.isEqual(key,validated)) throw new IOException("Master key mismatch");
                                store.changePassword(key,updated);
                            } finally { Arrays.fill(validated,(byte)0); }
                            return Boolean.TRUE;
                        } finally {
                            Arrays.fill(key,(byte)0);
                            Arrays.fill(old,'\0');
                            Arrays.fill(updated,'\0');
                        }
                    }, success -> { toast("Vault password updated."); showVault(); }, null);
                }).show();
    }

    private void preview(VaultStorage.Entry entry) {
        if (sessionKey == null) return;
        if (entry.size > MAX_MEMORY_PREVIEW) {
            new AlertDialog.Builder(this).setTitle("File too large for private preview")
                    .setMessage("For privacy, this vault previews media in memory instead of creating unencrypted temporary files. Files larger than 64 MB must be exported explicitly to view in another app.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Export copy",(d,w)->confirmExport(entry)).show();
            return;
        }
        byte[] key = sessionKey.clone();
        job("Opening private preview…",()-> {
            try { return store.previewBytes(entry, key, MAX_MEMORY_PREVIEW); }
            finally { Arrays.fill(key,(byte)0); }
        }, bytes -> showPrivatePreview(entry,bytes), null);
    }

    private void showPrivatePreview(VaultStorage.Entry entry, byte[] clear) {
        closePreview();
        previewBytes = clear;
        viewing = entry;
        base(entry.name,"Protected preview · stored in memory only");
        if (entry.mime.startsWith("image/")) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(previewBytes,0,previewBytes.length,opts);
            int sample=1;
            while (opts.outWidth/sample>1600 || opts.outHeight/sample>1600) sample*=2;
            opts.inJustDecodeBounds=false; opts.inSampleSize=sample;
            try {
                Bitmap bmp = BitmapFactory.decodeByteArray(previewBytes,0,previewBytes.length,opts);
                if (bmp == null) { viewerFallback(entry); return; }
                ImageView view = new ImageView(this);
                view.setImageBitmap(bmp);
                view.setAdjustViewBounds(true);
                view.setScaleType(ImageView.ScaleType.FIT_CENTER);
                root.addView(view,new LinearLayout.LayoutParams(-1,dp(420)));
            } catch (OutOfMemoryError e) { viewerFallback(entry); return; }
        } else if (entry.mime.startsWith("audio/") || entry.mime.startsWith("video/")) {
            buildMediaPreview(entry.mime.startsWith("video/"));
        } else if (entry.mime.startsWith("text/") && clear.length <= 512*1024) {
            TextView content = label(new String(clear,java.nio.charset.StandardCharsets.UTF_8),13,text,false);
            content.setTextIsSelectable(false);
            root.addView(content);
        } else viewerFallback(entry);
        spacer(16);
        button(root,"Close private preview",true,()-> { closePreview(); showVault(); });
    }

    private void viewerFallback(VaultStorage.Entry entry) {
        infoPanel("Preview not supported",entry.name,
                "This format cannot be safely previewed in memory. Choose Export to open a decrypted copy outside the vault.");
        button(root,"Export unencrypted copy",false,()->confirmExport(entry));
    }

    private void buildMediaPreview(boolean isVideo) {
        byte[] data = previewBytes;
        if (data == null) return;
        SurfaceView surface = null;
        if (isVideo) {
            surface = new SurfaceView(this);
            root.addView(surface,new LinearLayout.LayoutParams(-1,dp(320)));
        }
        final TextView toggle = label("Loading media…",14,gold,true);
        toggle.setGravity(Gravity.CENTER);
        toggle.setBackground(round(secondary,12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,dp(54));
        params.topMargin=dp(14);root.addView(toggle,params);
        SurfaceView attachedSurface = surface;
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(new MediaDataSource() {
                @Override public int readAt(long offset,byte[] buffer,int bufferOffset,int size) {
                    if (size <= 0) return 0;
                    if (offset<0 || offset>=data.length) return -1;
                    int count=(int)Math.min(size,data.length-offset);
                    System.arraycopy(data,(int)offset,buffer,bufferOffset,count);
                    return count;
                }
                @Override public long getSize(){return data.length;}
                @Override public void close(){ }
            });
            MediaPlayer player = mediaPlayer;
            if (attachedSurface != null) {
                attachedSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
                    @Override public void surfaceCreated(SurfaceHolder h) { if (mediaPlayer==player) player.setDisplay(h); }
                    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int hgt) { }
                    @Override public void surfaceDestroyed(SurfaceHolder h) { if (mediaPlayer==player) player.setDisplay(null); }
                });
            }
            player.setOnPreparedListener(p->{
                if (mediaPlayer!=p) return;
                toggle.setText("▶  Play preview");
                toggle.setOnClickListener(v->{
                    if (p.isPlaying()){p.pause();toggle.setText("▶  Resume preview");}
                    else {p.start();toggle.setText("Ⅱ  Pause preview");}
                    lastInteraction=SystemClock.elapsedRealtime();
                });
            });
            player.setOnCompletionListener(p->{if(mediaPlayer==p)toggle.setText("▶  Replay preview");});
            player.setOnErrorListener((p,what,extra)-> { toggle.setText("Preview unavailable for this codec");return true; });
            player.prepareAsync();
        } catch (Exception e) { toggle.setText("Preview unavailable for this file"); }
    }

    private EditText[] passwordFields(String... labels) {
        EditText[] fields = new EditText[labels.length];
        for(int i=0;i<labels.length;i++) {
            EditText edit = new EditText(this);
            edit.setHint(labels[i]);
            edit.setSingleLine(true);
            edit.setTextColor(text);edit.setHintTextColor(muted);
            edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            fields[i]=edit;
        }
        return fields;
    }
    private LinearLayout dialogFields(EditText[] fields) {
        LinearLayout group=new LinearLayout(this);group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(dp(18),dp(8),dp(18),dp(4));
        for(EditText field:fields) group.addView(field,new LinearLayout.LayoutParams(-1,dp(58)));
        return group;
    }
    private void infoPanel(String title,String subtitle,String body) {
        LinearLayout panel=cardView();
        panel.addView(label(title,16,text,true));
        TextView sub=label(subtitle,12,gold,true);sub.setPadding(0,dp(8),0,dp(6));panel.addView(sub);
        TextView description=label(body,12,muted,false);description.setLineSpacing(dp(3),1f);panel.addView(description);
        root.addView(panel);
    }
    private LinearLayout cardView() {
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(panel,17));card.setPadding(dp(15),dp(16),dp(15),dp(16));return card;
    }
    private void button(LinearLayout parent,String caption,boolean primary,Runnable action) {
        TextView b=label(caption,13,primary?bg:text,true);
        b.setBackground(round(primary?gold:secondary,12));
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(caption);
        b.setFocusable(true);
        b.setOnClickListener(v-> {lastInteraction=SystemClock.elapsedRealtime();action.run();});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(47));lp.topMargin=dp(9);
        parent.addView(b,lp);
    }
    private GradientDrawable round(int fill,int radius) {
        GradientDrawable draw=new GradientDrawable();draw.setColor(fill);draw.setCornerRadius(dp(radius));return draw;
    }
    private TextView label(String content,float size,int color,boolean bold) {
        TextView label=new TextView(this);label.setText(content);label.setTextSize(size);label.setTextColor(color);
        if(bold)label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return label;
    }
    private int dp(int size){return Math.round(size*getResources().getDisplayMetrics().density);}
    private void spacer(int height){root.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private String formatSize(long size){
        if(size<1024)return size+" B";
        if(size<1024*1024)return String.format(Locale.getDefault(),"%.0f KB",size/1024.0);
        return String.format(Locale.getDefault(),"%.1f MB",size/(1024.0*1024.0));
    }
    @Override public void onBackPressed() {
        if(viewing!=null){closePreview();showVault();}else super.onBackPressed();
    }
}
