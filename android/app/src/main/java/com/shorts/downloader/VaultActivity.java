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
import android.text.InputFilter;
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
public class VaultActivity extends EdgeToEdgeActivity {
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
    private VaultPin pinUnlock;
    private VaultPin patternUnlock;
    private boolean securityScreen;
    private byte[] sessionKey;
    private byte[] previewBytes;
    private MediaPlayer mediaPlayer;
    private LinearLayout root;
    private ArrayList<Uri> pendingImport;
    private VaultStorage.Entry pendingExport;
    private Uri pendingExportUri;
    private Uri pendingBackupUri;
    private VaultStorage.Entry viewing;
    private VaultStorage.Entry selectedFile;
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
        pinUnlock = new VaultPin(this);
        patternUnlock = new VaultPin(this, true);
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
        int gutter = dp(Math.max(18, (getResources().getConfiguration().screenWidthDp - 680) / 2));
        root.setPadding(gutter, dp(20), gutter, dp(22));
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);
        setContentView(scroll);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = label("‹", 30, text, true);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> { if (viewing != null) { closePreview(); showVault(); } else if (securityScreen || selectedFile != null) { securityScreen = false; selectedFile = null; showVault(); } else finish(); });
        back.setContentDescription("Back");
        header.addView(back, new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout titleBlock = new LinearLayout(this);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        TextView screenTitle = label(title, 22, text, true);
        androidx.core.view.ViewCompat.setAccessibilityHeading(screenTitle, true);
        titleBlock.addView(screenTitle);
        titleBlock.addView(label(subtitle, 11, muted, false));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,-2,1);
        titleParams.leftMargin = dp(9);
        header.addView(titleBlock, titleParams);
        root.addView(header);
        spacer(18);
    }

    private void showLocked() {
        securityScreen = false;
        selectedFile = null;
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
        boolean hasPin = pinUnlock != null && pinUnlock.configured();
        boolean hasPattern = patternUnlock != null && patternUnlock.configured();
        TextView info = label(store.exists()
                ? (hasPin || hasPattern ? "Enter your PIN, draw your pattern or use fingerprint."
                        : "Unlock once with your recovery password, then set an 8-digit PIN for everyday access.")
                : "Set a recovery password, then choose a PIN.", 13, muted, false);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(5), dp(12), dp(5), dp(14));
        hero.addView(info);
        if (!store.exists()) {
            button(hero, "Create private vault", true, this::askNewPassword);
            button(hero, "Restore encrypted backup", false, this::pickVaultBackup);
        } else {
            if (hasPin) button(hero, "Unlock with PIN", true, this::askPin);
            if (hasPattern) button(hero, "Unlock with pattern", !hasPin, this::askPattern);
            if (store.hasBiometricKey()) {
                boolean basic = basicFingerprintSaved();
                boolean usable = basic ? VaultBiometrics.convenienceSupported(this) : VaultBiometrics.available(this);
                if (usable) button(hero, "Unlock with fingerprint", !hasPin && !hasPattern, this::unlockFingerprint);
                else button(hero, "Fingerprint help", false, this::showBiometricHelp);
            }
            button(hero, (hasPin || hasPattern) ? "Use recovery password" : "Unlock with recovery password", !hasPin && !hasPattern, this::askPassword);
        }
        root.addView(hero);
        spacer(18);
        infoPanel("File protection", "Private photos, videos and files",
                "Choose a photo, video, audio file or document from your phone. Shorts makes an encrypted copy; the original remains in your phone gallery or Files app.");
        if (!store.exists()) {
            spacer(10);
            infoPanel("Recovery", "Keep your recovery password safe",
                    "Your PIN is for this phone. The recovery password is required to restore an encrypted backup on another phone. Never forget it.");
        }
    }

    private void askNewPassword() {
        EditText[] fields = passwordFields("Password (12+ characters)", "Confirm password");
        LinearLayout content = dialogFields(fields);
        new AlertDialog.Builder(this).setView(formPanel("Create Private Vault", "First, create a strong recovery password. Next, you will set your everyday 8-digit PIN.", content)).setNegativeButton("Cancel", null)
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
                        askSetPin();
                    }, first);
                }).show();
    }

    private void askPassword() {
        if (SystemClock.elapsedRealtime() < lockedUntil) {
            toast("Too many attempts. Please wait before trying again."); return;
        }
        EditText[] fields = passwordFields("Vault password");
        new AlertDialog.Builder(this).setView(formPanel("Recovery password", "Use the password created with your vault. Set a PIN afterward for faster unlocking.", dialogFields(fields))).setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock", (d,w) -> {
                    char[] pass = fields[0].getText().toString().toCharArray();
                    fields[0].getText().clear();
                    job("Unlocking…", () -> store.unlock(pass), key -> {
                        failures = 0; sessionKey = key; lastInteraction = SystemClock.elapsedRealtime();
                        showVault(); runPendingFileAction();
                        if (!pinUnlock.configured()) askSetPin();
                    }, pass);
                }).show();
    }

    /** Normal vault entry uses the PIN; password is kept only for encrypted backup recovery. */
    private void askPin() {
        if (pinUnlock.retryAfterMillis() > 0) {
            toast("Please wait " + ((pinUnlock.retryAfterMillis()+999)/1000) + " seconds before retrying."); return;
        }
        EditText field = pinField("8-digit vault PIN");
        LinearLayout inputs = dialogFields(new EditText[]{field});
        new AlertDialog.Builder(this)
                .setView(formPanel("Unlock with PIN", "Your private files stay encrypted until you unlock them.", inputs))
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Recovery password", (d,w)->askPassword())
                .setPositiveButton("Unlock", (d,w)-> {
                    char[] pin = field.getText().toString().toCharArray(); field.getText().clear();
                    if (!VaultPinCrypto.valid(pin)) { Arrays.fill(pin,'\0'); toast("Enter exactly eight digits."); return; }
                    job("Unlocking vault…", () -> {
                        byte[] master = pinUnlock.unlock(pin);
                        try { store.list(master); return master; }
                        catch (Exception e) { Arrays.fill(master,(byte)0); throw e; }
                    }, master -> { failures=0; sessionKey=master; showVault(); runPendingFileAction(); }, pin);
                }).show();
    }

    private void askSetPin() {
        if (sessionKey == null) return;
        EditText first = pinField("Create 8-digit PIN");
        EditText second = pinField("Confirm your PIN");
        new AlertDialog.Builder(this)
                .setView(formPanel("Set your vault PIN", "Use eight digits that are not easy to guess. The recovery password is still required for backups.", dialogFields(new EditText[]{first,second})))
                .setNegativeButton("Later", null)
                .setPositiveButton("Save PIN", (d,w) -> {
                    char[] a=first.getText().toString().toCharArray();
                    char[] b=second.getText().toString().toCharArray();
                    first.getText().clear(); second.getText().clear();
                    if (!VaultPinCrypto.valid(a) || !Arrays.equals(a,b)) {
                        Arrays.fill(a,'\0');Arrays.fill(b,'\0');
                        toast("Choose matching 8-digit PINs.");return;
                    }
                    Arrays.fill(b,'\0');
                    byte[] key=sessionKey.clone();
                    job("Securing PIN…", ()->{
                        try { pinUnlock.configure(key,a); return Boolean.TRUE; }
                        finally { Arrays.fill(key,(byte)0); }
                    }, success->{ showVault();
                        styledNotice("PIN enabled", "You can now unlock the vault using your eight-digit PIN. You may also enable fingerprint in Vault security.", "Done");
                    }, a);
                }).show();
    }

    private EditText pinField(String hint) {
        EditText edit=new EditText(this);
        edit.setHint(hint);edit.setTextColor(text);edit.setHintTextColor(muted);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        edit.setBackground(round(secondary,12));
        edit.setPadding(dp(16),0,dp(16),0);
        return edit;
    }

    private interface Job<T> { T perform() throws Exception; }
    private interface Success<T> { void show(T result); }
    private <T> void job(String message, Job<T> action, Success<T> onSuccess, char[] passwordToClear) {
        if (working) { if (passwordToClear != null) Arrays.fill(passwordToClear, '\0'); return; }
        working = true;
        final AlertDialog progress = new AlertDialog.Builder(this)
                .setView(formPanel(message, "Protecting your files securely. Please keep Shorts Browser open until this finishes.", null))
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
                    if ("Unlocking vault…".equals(message) && pinUnlock.retryAfterMillis() > 0)
                        toast("Too many PIN attempts. Wait " + ((pinUnlock.retryAfterMillis()+999)/1000) + " seconds or use your recovery password.");
                    else if ("Unlocking vault…".equals(message)) toast("Incorrect PIN. Try again or use your recovery password.");
                    else if ("Unlocking with pattern…".equals(message)) {
                        if (patternUnlock.retryAfterMillis() > 0)
                            toast("Too many pattern attempts. Wait " + ((patternUnlock.retryAfterMillis()+999)/1000) + " seconds or use your recovery password.");
                        else toast("Incorrect pattern. Try again or use your recovery password.");
                    }
                    else toast("Vault operation failed. Check your unlock details, file access or free space.");
                } else { lastInteraction = SystemClock.elapsedRealtime(); onSuccess.show(completed); }
            });
        });
    }

    private boolean basicFingerprintSaved() {
        try { return store.hasBiometricKey() && store.readBiometric().length == 5; }
        catch (Exception ignored) { return false; }
    }

    private void unlockFingerprint() {
        final boolean basic = basicFingerprintSaved();
        if (!(basic ? VaultBiometrics.convenienceSupported(this) : VaultBiometrics.available(this)) || !store.hasBiometricKey()) {
            toast("Set up a compatible fingerprint on your phone and unlock with PIN or recovery password first."); return;
        }
        try {
            byte[][] parts = store.readBiometric();
            boolean timed = parts.length == 4;
            boolean compatible = parts.length == 3;
            Cipher cipher = (timed || basic) ? null : VaultBiometrics.prepare(false, parts[0], compatible);
            VaultBiometrics.Result callback = new VaultBiometrics.Result() {
                @Override public void approved(Cipher authenticatedCipher) {
                    byte[] master = null;
                    try {
                        // SVB3: Android authorizes a Keystore key for 15 seconds after BIOMETRIC_STRONG.
                        // SVB4: basic fingerprint, the prompt gates an ordinary Keystore key.
                        // SVB1/2: the Cipher CryptoObject was authorized by the prompt itself.
                        Cipher decryptor = timed ? VaultBiometrics.prepareAfterStrongFingerprint(false, parts[0])
                                : basic ? VaultBiometrics.prepareConvenience(false, parts[0])
                                : authenticatedCipher;
                        master = decryptor.doFinal(parts[1]);
                        if (master.length != 32 || (compatible &&
                                !VaultBiometrics.validIntegrityTag(master, parts[0], parts[1], parts[2])))
                            throw new java.security.GeneralSecurityException("Fingerprint record is damaged");
                        // The catalogue is separately authenticated before the vault can open.
                        store.list(master);
                        sessionKey = master;
                        lastInteraction = SystemClock.elapsedRealtime();
                        showVault(); runPendingFileAction();
                    } catch (Exception e) {
                        if (master != null) Arrays.fill(master, (byte) 0);
                        handleUnlockFingerprintFailure(e);
                    }
                }
                @Override public void cancelledOrFailed(String explanation) {
                    if (!"Fingerprint cancelled".equals(explanation))
                        styledNotice("Fingerprint unavailable", explanation, "Use PIN");
                }
            };
            if (timed) VaultBiometrics.promptStrongFingerprint(this, callback);
            else if (basic) VaultBiometrics.promptGate(this, callback);
            else VaultBiometrics.prompt(this, cipher, callback);
        } catch (Exception e) {
            handleUnlockFingerprintFailure(e);
        }
    }

    /** A key invalidated by a new fingerprint is removed so Settings offers a clean set-up. */
    private void handleUnlockFingerprintFailure(Exception e) {
        if (VaultBiometrics.isInvalidated(e)) {
            try { store.disableBiometric(); VaultBiometrics.deleteKey(); } catch (Exception ignored) { }
            showLocked();
            styledNotice("Fingerprint needs set up again",
                    "Your phone's fingerprints changed, so this vault fingerprint was switched off for safety. Unlock with your PIN or pattern, then enable fingerprint again in Vault settings.", "OK");
            return;
        }
        styledNotice("Fingerprint unlock failed",
                VaultBiometrics.failureExplanation("Decrypting vault key", e)
                        + "\n\n" + VaultBiometrics.technicalDetail(e), "Use PIN");
    }

    private void askPattern() {
        if (patternUnlock.retryAfterMillis() > 0) {
            toast("Please wait " + ((patternUnlock.retryAfterMillis()+999)/1000) + " seconds before retrying."); return;
        }
        final PatternLockView pad = new PatternLockView(this);
        final TextView hint = label("Draw your pattern", 13, muted, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(8), 0, dp(8), dp(4));
        box.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams padParams = new LinearLayout.LayoutParams(-1, -2);
        padParams.topMargin = dp(8);
        box.addView(pad, padParams);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(formPanel("Unlock with pattern", "Your private files stay encrypted until you unlock them.", box))
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Recovery password", (d, w) -> askPassword())
                .create();
        pad.setListener(pattern -> {
            if (!VaultPinCrypto.validPattern(pattern)) {
                hint.setText("Connect at least 6 dots");
                pad.showError();
                pad.postDelayed(pad::reset, 700);
                Arrays.fill(pattern, '\0');
                return;
            }
            dialog.dismiss();
            job("Unlocking with pattern…", () -> {
                byte[] master = patternUnlock.unlock(pattern);
                try { store.list(master); return master; }
                catch (Exception e) { Arrays.fill(master, (byte) 0); throw e; }
            }, master -> { failures = 0; sessionKey = master; showVault(); runPendingFileAction(); }, pattern);
        });
        dialog.show();
    }

    private void askSetPattern() {
        if (sessionKey == null) return;
        final PatternLockView pad = new PatternLockView(this);
        final TextView hint = label("Draw a pattern connecting 6 to 9 dots", 13, muted, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(8), 0, dp(8), dp(4));
        box.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams padParams = new LinearLayout.LayoutParams(-1, -2);
        padParams.topMargin = dp(8);
        box.addView(pad, padParams);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(formPanel("Set your vault pattern", "Avoid simple shapes such as a letter or the outline of the grid. The recovery password is still needed for backups.", box))
                .setNegativeButton("Cancel", null)
                .create();
        final char[][] first = new char[1][];
        pad.setListener(pattern -> {
            if (!VaultPinCrypto.validPattern(pattern)) {
                hint.setText("Connect at least 6 dots. Try again.");
                pad.showError();
                pad.postDelayed(pad::reset, 700);
                Arrays.fill(pattern, '\0');
                return;
            }
            if (first[0] == null) {
                first[0] = pattern;
                hint.setText("Draw the same pattern again to confirm");
                pad.postDelayed(pad::reset, 300);
                return;
            }
            if (!Arrays.equals(first[0], pattern)) {
                Arrays.fill(first[0], '\0'); first[0] = null;
                Arrays.fill(pattern, '\0');
                hint.setText("Patterns did not match. Start again.");
                pad.showError();
                pad.postDelayed(pad::reset, 700);
                return;
            }
            Arrays.fill(first[0], '\0'); first[0] = null;
            dialog.dismiss();
            final byte[] key = sessionKey == null ? null : sessionKey.clone();
            if (key == null) { Arrays.fill(pattern, '\0'); return; }
            job("Securing pattern…", () -> {
                try { patternUnlock.configure(key, pattern); return Boolean.TRUE; }
                finally { Arrays.fill(key, (byte) 0); }
            }, success -> {
                showSecurity();
                styledNotice("Pattern enabled", "You can now unlock the vault by drawing your pattern.", "Done");
            }, pattern);
        });
        dialog.setOnDismissListener(d -> { if (first[0] != null) { Arrays.fill(first[0], '\0'); first[0] = null; } });
        dialog.show();
    }

    private void showVault() {
        securityScreen = false;
        selectedFile = null;
        if (sessionKey == null) { showLocked(); return; }
        closePreview();
        base("Private Vault", "Unlocked · Auto-locks after 2 minutes");
        LinearLayout actions = cardView();
        button(actions, "Add photos", true, () -> pickFiles("image/*"));
        button(actions, "Add videos", false, () -> pickFiles("video/*"));
        button(actions, "Add music or files", false, () -> pickFiles("*/*"));
        TextView originalNotice = label("An encrypted copy is created in the vault. Your original stays in Gallery or Files until you remove it yourself.",11,muted,false);
        originalNotice.setPadding(dp(3),dp(12),dp(3),dp(4));
        actions.addView(originalNotice);
        root.addView(actions);
        spacer(12);
        LinearLayout tools=cardView();
        button(tools,"Vault settings",false,this::showSecurity);
        button(tools,"Back up vault",false,this::saveVaultBackup);
        button(tools,"Lock now",false,this::lockVault);
        root.addView(tools);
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
        selectedFile = entry;
        base("File details", "Stored in Private Vault");
        LinearLayout details=cardView();
        String type = entry.mime.startsWith("image/") ? "PHOTO" : entry.mime.startsWith("video/") ? "VIDEO"
                : entry.mime.startsWith("audio/") ? "AUDIO" : "FILE";
        TextView kind=label(type,12,gold,true);
        kind.setPadding(0,0,0,dp(9));details.addView(kind);
        details.addView(label(entry.name,18,text,true));
        TextView size=label(formatSize(entry.size)+"  ·  Encrypted on this device",12,muted,false);
        size.setPadding(0,dp(10),0,0);details.addView(size);
        root.addView(details);
        spacer(14);
        LinearLayout actions=cardView();
        button(actions,"Open file",true,()->preview(entry));
        button(actions,"Save a copy to your phone",false,()->confirmExport(entry));
        root.addView(actions);
        spacer(12);
        infoPanel("Save outside vault", "Copies saved outside the vault are not protected",
                "This saves an ordinary copy to your phone. Other apps may be able to open it.");
        button(root,"Delete from vault",false,()->confirmDelete(entry));
        button(root,"Back to vault",false,()-> {selectedFile=null;showVault();});
    }

    private void pickFiles() { pickFiles("*/*"); }
    private void pickFiles(String mimeType) {
        if (sessionKey == null) return;
        // Gallery for photos/videos; Android Files picker for documents, ZIPs and audio.
        Intent picker = new Intent("*/*".equals(mimeType)
                ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_GET_CONTENT);
        picker.setType(mimeType);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { filePickerOpen = true; startActivityForResult(picker, PICK_IMPORT); }
        catch (Exception e) { filePickerOpen = false; toast("Android file picker unavailable."); }
    }

    private void confirmExport(VaultStorage.Entry entry) {
        new AlertDialog.Builder(this)
                .setView(formPanel("Export unprotected copy?", "The exported file will no longer be private. The encrypted vault copy is kept. Choose where to save it carefully.", null))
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
        new AlertDialog.Builder(this)
                .setView(formPanel("Delete this vault copy?", "This permanently deletes the encrypted copy from your vault. Original files outside the vault are unaffected. This cannot be undone.", null))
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
        new AlertDialog.Builder(this)
                .setView(formPanel("Back up your vault", "Your backup stays encrypted. Restore requires the original recovery password, not your 8-digit PIN. Save it before uninstalling.", null))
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
        },success->styledNotice("Backup saved", "Keep the backup and recovery password safe. PIN and fingerprint are device-specific; set them up again after restoring.", "Done"),null);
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
        new AlertDialog.Builder(this)
                .setView(formPanel("Restore encrypted vault", "Choose your saved .svault file, then enter its original recovery password. You can create a new PIN after restoring.", dialogFields(fields))).setNegativeButton("Cancel",null)
                .setPositiveButton("Restore encrypted files",(d,w)->{
                    char[] pass=fields[0].getText().toString().toCharArray();
                    fields[0].getText().clear();
                    job("Verifying encrypted backup…",()->{
                        try(java.io.InputStream stream=getContentResolver().openInputStream(source)){
                            if(stream==null)throw new IOException("Backup file inaccessible");
                            return store.restoreEncryptedBackup(stream,pass);
                        }
                    },key->{sessionKey=key;showVault();
                            new AlertDialog.Builder(this)
                                    .setView(formPanel("Vault restored", "Your encrypted files are ready. Set a new 8-digit PIN for this phone, then enable fingerprint if compatible.", null))
                                    .setNegativeButton("Later",null)
                                    .setPositiveButton("Set PIN",(dialog,which)->askSetPin()).show();},pass);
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
            styledNotice("Files added", outcome[0] + " file(s) added. "
                    + outcome[1] + " could not be imported. Original photos and videos are still in their phone folders.", "Done");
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
        securityScreen = true;
        base("Vault settings", "PIN, fingerprint and backup");
        infoPanel("PIN", pinUnlock.configured() ? "Ready to use" : "Set up an 8-digit PIN",
                "Unlock with your 8-digit PIN. Too many wrong attempts will temporarily lock PIN entry.");
        button(root,pinUnlock.configured()?"Change vault PIN":"Set up 8-digit PIN",true,this::askSetPin);
        spacer(12);
        boolean patternReady = patternUnlock.configured();
        infoPanel("Pattern", patternReady ? "Ready to use" : "Not set up",
                "Draw a pattern across a 3×3 grid of dots (6 to 9 dots). It is protected like your PIN and has the same wrong-attempt delay.");
        button(root, patternReady ? "Change pattern" : "Set up pattern", false, this::askSetPattern);
        if (patternReady) button(root, "Remove pattern", false, () -> { patternUnlock.clear(); showSecurity(); });
        spacer(12);
        String biometricState = fingerprintStateLabel();
        infoPanel("Fingerprint", biometricState + ("On".equals(biometricState) && basicFingerprintSaved() ? " · basic mode" : ""),
                "Unlock using the fingerprint saved on your phone. If Android invalidated its key, repair it here after unlocking with PIN.");
        button(root,"Check fingerprint compatibility",false,this::showFingerprintDiagnostics);
        button(root,"On".equals(biometricState) ? "Disable fingerprint" :
                (store.hasBiometricKey() ? "Repair fingerprint" : "Enable fingerprint"),false,() -> {
            if ("On".equals(fingerprintStateLabel())) {
                new AlertDialog.Builder(this)
                        .setView(formPanel("Disable fingerprint?", "PIN and recovery password unlocking will still work.", null))
                        .setNegativeButton("Cancel",null)
                        .setPositiveButton("Disable",(d,w)-> {
                            try {store.disableBiometric();VaultBiometrics.deleteKey();showSecurity();}
                            catch(Exception e){toast("Could not remove fingerprint unlock.");}
                        }).show();
            } else enableFingerprint();
        });
        if (!"On".equals(biometricState) && VaultBiometrics.convenienceSupported(this))
            button(root, "Enable basic fingerprint (less secure)", false, () -> offerBasicFingerprint(null));
        spacer(12);
        infoPanel("Recovery password", "Needed to restore your backup",
                "Keep this password safe. You will need it to restore your vault.");
        button(root,"Change recovery password",false,this::askChangePassword);
        button(root,"Back to vault",false,()-> {securityScreen=false;showVault();});
    }

    private String fingerprintStateLabel() {
        if (!store.hasBiometricKey()) return "Off";
        try {
            byte[][] record = store.readBiometric();
            return VaultBiometrics.storedKeyUsable(record) ? "On" : "Needs setup";
        } catch (Exception ignored) {
            return "Needs setup";
        }
    }

    private void showFingerprintDiagnostics() {
        String details = VaultBiometrics.diagnosticSummary(this, store.hasBiometricKey());
        styledNotice("Fingerprint compatibility check", details, "OK");
    }

    private void showBiometricHelp() {
        String problem = VaultBiometrics.availabilityIssue(this);
        styledNotice("Fingerprint unavailable",
                problem == null
                  ? "Android could not authorize this vault fingerprint key. Try setting it up again after unlocking with PIN. Your encrypted files are unaffected."
                  : problem, "OK");
    }

    private void showBiometricFailure(String step, Exception cause) {
        String detail = VaultBiometrics.failureExplanation(step, cause)
                + "\n\nStep: " + step
                + "\nError type: " + (cause == null ? "Unknown" : cause.getClass().getSimpleName())
                + "\n" + VaultBiometrics.technicalDetail(cause);
        if (VaultBiometrics.convenienceSupported(this)) offerBasicFingerprint(detail);
        else styledNotice("Fingerprint setup failed", detail, "Use PIN");
    }

    /** Explains the trade-off in plain words, then enables only if the user agrees. */
    private void offerBasicFingerprint(String reason) {
        String text = (reason == null ? "" : reason + "\n\n")
                + "Basic fingerprint asks for your fingerprint inside the app, but Android does not lock the vault key to it. "
                + "It is less secure than standard fingerprint if the phone is rooted or compromised. "
                + "Your PIN, pattern and recovery password are not affected.";
        new AlertDialog.Builder(this)
                .setView(formPanel(reason == null ? "Basic fingerprint" : "Fingerprint setup failed", text, null))
                .setNegativeButton("Use PIN", null)
                .setPositiveButton("Use basic fingerprint", (d, w) -> enableBasicFingerprint())
                .show();
    }

    private void enableBasicFingerprint() {
        if (sessionKey == null) return;
        try {
            store.disableBiometric();
            VaultBiometrics.deleteKey();
            VaultBiometrics.promptGate(this, new VaultBiometrics.Result() {
                @Override public void approved(Cipher ignored) {
                    if (sessionKey == null) return;
                    try {
                        Cipher encrypt = VaultBiometrics.prepareConvenience(true, null);
                        byte[] encrypted = encrypt.doFinal(sessionKey);
                        store.saveBiometricBasic(encrypt.getIV(), encrypted);
                        showSecurity();
                        styledNotice("Basic fingerprint ready", "You can now unlock with fingerprint, PIN or pattern.", "Done");
                    } catch (Exception e) {
                        try { VaultBiometrics.deleteKey(); } catch (Exception ignoredCleanup) { }
                        styledNotice("Basic fingerprint failed",
                                VaultBiometrics.failureExplanation("Saving fingerprint protection", e)
                                        + "\n\n" + VaultBiometrics.technicalDetail(e), "Use PIN");
                    }
                }
                @Override public void cancelledOrFailed(String error) {
                    if (!"Fingerprint cancelled".equals(error))
                        styledNotice("Fingerprint not verified", error, "Use PIN");
                }
            });
        } catch (Exception e) {
            styledNotice("Basic fingerprint failed", VaultBiometrics.technicalDetail(e), "Use PIN");
        }
    }

    private void enableFingerprint() { enableFingerprint(false); }

    /** On a Keystore failure the key is recreated and the attempt repeated once automatically. */
    private void handleEnrollFailure(String step, Exception cause, boolean retried) {
        if (!retried) {
            try { VaultBiometrics.deleteKey(); } catch (Exception ignored) { }
            toast("Retrying fingerprint setup…");
            enableFingerprint(true);
            return;
        }
        showBiometricFailure(step, cause);
    }

    private void enableFingerprint(final boolean retried) {
        if (sessionKey == null) return;
        if (!VaultBiometrics.available(this)) {
            if (VaultBiometrics.convenienceSupported(this)) offerBasicFingerprint(VaultBiometrics.availabilityIssue(this));
            else showBiometricHelp();
            return;
        }
        try {
            // A failed earlier enrollment can leave an orphaned Keystore alias. There is no stored
            // wrapper to decrypt here, and the PIN/password-unlocked master stays untouched.
            if (store.hasBiometricKey()) {
                try {
                    if (!VaultBiometrics.storedKeyUsable(store.readBiometric())) store.disableBiometric();
                } catch (Exception invalidRecord) {
                    store.disableBiometric();
                }
            }
            if (!store.hasBiometricKey()) VaultBiometrics.deleteKey();
            // Per-operation CryptoObject with a CBC wrapper plus keyed integrity tag.
            final boolean compatible = true;
            Cipher encrypt = VaultBiometrics.prepare(true, null, compatible);
            VaultBiometrics.Result callback = new VaultBiometrics.Result() {
                @Override public void approved(Cipher authenticatedCipher) {
                    if (sessionKey == null || authenticatedCipher == null) return;
                    try {
                        byte[] encrypted = authenticatedCipher.doFinal(sessionKey);
                        byte[] iv = authenticatedCipher.getIV();
                        byte[] tag = VaultBiometrics.integrityTag(sessionKey, iv, encrypted);
                        store.saveBiometricCompatible(iv, encrypted, tag);
                        showSecurity(); styledNotice("Fingerprint ready", "You can now unlock with fingerprint or PIN.", "Done");
                    } catch (Exception e) { handleEnrollFailure("Saving fingerprint protection", e, retried); }
                }
                @Override public void cancelledOrFailed(String error) {
                    if (!"Fingerprint cancelled".equals(error))
                        styledNotice("Fingerprint not verified", error, "Use PIN");
                }
            };
            VaultBiometrics.prompt(this, encrypt, callback);
        } catch (Exception e) { handleEnrollFailure("Creating fingerprint key", e, retried); }
    }

    private void askChangePassword() {
        EditText[] fields = passwordFields("Current password", "New password (12+ characters)", "Confirm new password");
        new AlertDialog.Builder(this)
                .setView(formPanel("Change recovery password", "This changes the password required for restoring a portable encrypted backup. Your everyday vault PIN is unaffected.", dialogFields(fields))).setNegativeButton("Cancel",null)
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
            new AlertDialog.Builder(this)
                    .setView(formPanel("Private preview unavailable", "This file exceeds the 64 MB in-memory preview limit. For privacy, the vault will not create an unencrypted preview cache. You may explicitly export a copy to open in another app.", null))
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
        button(root,"Save a copy to your phone",false,()->confirmExport(entry));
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

    private LinearLayout formPanel(String heading, String description, LinearLayout fields) {
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(20),dp(20),dp(12));
        LinearLayout headingRow = new LinearLayout(this);
        headingRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView emblem = new ImageView(this);
        emblem.setImageResource(R.drawable.ic_vault_shield);
        emblem.setColorFilter(gold);
        emblem.setPadding(dp(9), dp(9), dp(9), dp(9));
        emblem.setBackground(round(secondary, 12));
        headingRow.addView(emblem, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView header=label(heading,19,text,true);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0,-2,1);
        hp.leftMargin=dp(11);
        headingRow.addView(header,hp);
        panel.addView(headingRow);
        TextView sub=label(description,13,muted,false);
        sub.setLineSpacing(dp(3),1f);sub.setPadding(0,dp(15),0,dp(14));panel.addView(sub);
        if(fields!=null)panel.addView(fields);
        return panel;
    }
    private void styledNotice(String heading,String description,String doneLabel) {
        new AlertDialog.Builder(this).setView(formPanel(heading,description,null))
                .setPositiveButton(doneLabel,null).show();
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
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(primary ? 0x33000000 : 0x55ECC981),
                round(primary ? gold : secondary, securityScreen ? 999 : 14), null));
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(caption);
        b.setFocusable(true);
        b.setOnClickListener(v-> {lastInteraction=SystemClock.elapsedRealtime();action.run();});
        b.setMinHeight(dp(48));
        b.setPadding(dp(14),dp(8),dp(14),dp(8));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);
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
        if(viewing!=null){closePreview();showVault();}
        else if(securityScreen || selectedFile!=null){securityScreen=false;selectedFile=null;showVault();}
        else super.onBackPressed();
    }
}
