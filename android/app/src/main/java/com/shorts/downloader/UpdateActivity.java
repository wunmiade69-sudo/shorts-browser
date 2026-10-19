package com.shorts.downloader;

import android.app.Activity;
import android.app.DownloadManager;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Explicit GitHub Releases update check. Android's package installer handles permission and signature checks. */
public final class UpdateActivity extends Activity {
    private static final int BG = Color.rgb(11, 13, 19);
    private static final int SURFACE = Color.rgb(25, 30, 42);
    private static final int GOLD = Color.rgb(238, 188, 76);
    private static final int WHITE = Color.rgb(244, 246, 250);
    private static final int MUTED = Color.rgb(159, 170, 187);
    private static final String RELEASE_API = "https://api.github.com/repos/wunmiade69-sudo/shorts-browser-updates/releases/latest";
    private static final String RELEASES_WEB = "https://github.com/wunmiade69-sudo/shorts-browser-updates/releases";
    private static final String PREFS = "shorts_browser_updates";
    private static final String DOWNLOAD_ID = "update_download_id";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean destroyed;
    private boolean checking;
    private String latestVersion = "";
    private String apkUrl = "";
    private TextView status;
    private TextView checkButton;
    private TextView downloadButton;
    private TextView installButton;
    private TextView currentVersion;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        buildLayout();
        refreshDownload();
    }

    private void buildLayout() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BG);
        setContentView(screen);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(8), dp(16), dp(8));
        TextView back = control("‹", 30, WHITE, SURFACE);
        back.setContentDescription("Back to settings");
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        back.setOnClickListener(v -> { haptic(v); finish(); });
        TextView title = text("App updates", 21, WHITE, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.leftMargin = dp(12);
        header.addView(title, titleParams);
        screen.addView(header, new LinearLayout.LayoutParams(-1, dp(72)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(22));
        scroll.addView(content);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout hero = card();
        hero.addView(text("Shorts Browser", 21, WHITE, true));
        currentVersion = text("Installed version " + installedVersion(), 13, MUTED, false);
        currentVersion.setPadding(0, dp(9), 0, dp(6));
        hero.addView(currentVersion);
        status = text("Tap Check now to look for a newer release.", 13, MUTED, false);
        status.setLineSpacing(dp(4), 1f);
        hero.addView(status);
        content.addView(hero);

        checkButton = control("Check now", 15, BG, GOLD);
        checkButton.setOnClickListener(v -> { haptic(v); checkUpdates(); });
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(-1, dp(52));
        checkLp.topMargin = dp(15);
        content.addView(checkButton, checkLp);

        downloadButton = control("Download update", 15, BG, GOLD);
        downloadButton.setVisibility(View.GONE);
        downloadButton.setOnClickListener(v -> { haptic(v); startDownload(); });
        LinearLayout.LayoutParams downloadLp = new LinearLayout.LayoutParams(-1, dp(52));
        downloadLp.topMargin = dp(10);
        content.addView(downloadButton, downloadLp);

        installButton = control("Install downloaded update", 14, WHITE, SURFACE);
        installButton.setVisibility(View.GONE);
        installButton.setOnClickListener(v -> { haptic(v); promptInstall(); });
        LinearLayout.LayoutParams installLp = new LinearLayout.LayoutParams(-1, dp(52));
        installLp.topMargin = dp(10);
        content.addView(installButton, installLp);

        TextView open = control("Open release page", 14, WHITE, SURFACE);
        open.setOnClickListener(v -> {
            haptic(v);
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_WEB))); }
            catch (ActivityNotFoundException ex) { toast("No browser is available to open releases."); }
        });
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(-1, dp(52));
        openLp.topMargin = dp(10);
        content.addView(open, openLp);

        LinearLayout note = card();
        note.addView(text("How updates work", 16, WHITE, true));
        TextView description = text("Download the new APK, then approve its installation on Android. Your app data is kept when the new version has the same app ID and signing key. A different signing key cannot replace the installed app.", 12, MUTED, false);
        description.setLineSpacing(dp(4), 1f);
        description.setPadding(0, dp(8), 0, 0);
        note.addView(description);
        TextView privateNote = text("Updates come from the public Shorts Browser Updates release page. Your source-code repository can stay private. The release page must be published before update checks can find anything.", 12, MUTED, false);
        privateNote.setLineSpacing(dp(4), 1f);
        privateNote.setPadding(0, dp(10), 0, 0);
        note.addView(privateNote);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(15);
        content.addView(note, noteLp);
    }

    private void checkUpdates() {
        if (checking) return;
        checking = true;
        checkButton.setEnabled(false);
        checkButton.setAlpha(.6f);
        status.setText("Checking for updates…");
        worker.execute(() -> {
            String result;
            String version = "";
            String asset = "";
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(RELEASE_API).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "ShortsBrowser-Android");
                connection.setInstanceFollowRedirects(false);
                int code = connection.getResponseCode();
                if (code == 404) {
                    result = "No update has been published yet. The updates release page needs a signed APK.";
                } else if (code != 200) {
                    result = "Update check unavailable (HTTP " + code + "). Try again later.";
                } else {
                    StringBuilder body = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null && body.length() < 160_000) body.append(line);
                    }
                    JSONObject release = new JSONObject(body.toString());
                    if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) throw new IllegalStateException("Not a stable release");
                    version = release.optString("tag_name", "").replaceFirst("^[vV]", "");
                    if (!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) throw new IllegalStateException("Unknown version number");
                    JSONArray assets = release.optJSONArray("assets");
                    if (assets != null) for (int i = 0; i < assets.length(); i++) {
                        JSONObject item = assets.optJSONObject(i);
                        if (item == null) continue;
                        String name = item.optString("name", "").toLowerCase(Locale.ROOT);
                        String link = item.optString("browser_download_url", "");
                        if (name.endsWith(".apk") && isTrustedReleaseAsset(link)) { asset = link; break; }
                    }
                    int compare = compareVersions(version, installedVersion());
                    if (compare > 0 && !asset.isEmpty()) result = "Version " + version + " is available. Download it to update your app.";
                    else if (compare > 0) result = "Version " + version + " is available, but this release has no installable APK.";
                    else result = "You're using the latest published version (" + installedVersion() + ").";
                    if (compare <= 0) asset = "";
                }
            } catch (Exception ex) {
                result = "Can't check for updates right now. Check your connection or open the release page.";
            } finally {
                if (connection != null) connection.disconnect();
            }
            final String outcome = result;
            final String found = version;
            final String file = asset;
            main.post(() -> {
                if (destroyed) return;
                latestVersion = found;
                apkUrl = file;
                checking = false;
                checkButton.setEnabled(true);
                checkButton.setAlpha(1f);
                status.setText(outcome);
                downloadButton.setVisibility(file.isEmpty() ? View.GONE : View.VISIBLE);
                reveal(status);
            });
        });
    }

    private void startDownload() {
        if (!isTrustedReleaseAsset(apkUrl) || latestVersion.isEmpty()) return;
        try {
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Downloads unavailable");
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(apkUrl));
            request.setTitle("Shorts Browser " + latestVersion);
            request.setMimeType("application/vnd.android.package-archive");
            request.setDescription("App update");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "shorts-browser-" + latestVersion + "-" + System.currentTimeMillis() + ".apk");
            long id = manager.enqueue(request);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong(DOWNLOAD_ID, id).apply();
            DownloadStore.add(this, id, "Shorts Browser " + latestVersion + " update");
            status.setText("Update added to Downloads. Install it after the download finishes.");
            downloadButton.setVisibility(View.GONE);
            refreshDownload();
        } catch (Exception ex) {
            status.setText("Could not start the download. Open the release page to download the APK.");
        }
    }

    private void refreshDownload() {
        long id = getSharedPreferences(PREFS, MODE_PRIVATE).getLong(DOWNLOAD_ID, -1L);
        if (id < 0 || installButton == null) return;
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return;
        try (android.database.Cursor cursor = manager.query(new DownloadManager.Query().setFilterById(id))) {
            if (cursor != null && cursor.moveToFirst()) {
                int state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                installButton.setVisibility(state == DownloadManager.STATUS_SUCCESSFUL ? View.VISIBLE : View.GONE);
            }
        } catch (Exception ignored) { /* Download may be deleted. */ }
    }

    private void promptInstall() {
        long id = getSharedPreferences(PREFS, MODE_PRIVATE).getLong(DOWNLOAD_ID, -1L);
        if (id < 0) return;
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return;
        Uri apk = manager.getUriForDownloadedFile(id);
        if (apk == null) { toast("Update file not found. Download it again."); return; }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this).setTitle("Allow app updates")
                    .setMessage("Android needs your approval to install updates from Shorts Browser. Turn on Allow from this source, then tap Install downloaded update again.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Open settings", (d, w) -> {
                        Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                        try { startActivity(settings); } catch (Exception ex) { toast("Open Android settings to allow installs."); }
                    }).show();
            return;
        }
        try {
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(apk, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install); // User must confirm; Android rejects a different signing key.
        } catch (Exception ex) { toast("Use Downloads to open the update APK."); }
    }

    static boolean isTrustedReleaseAsset(String value) {
        try {
            Uri uri = Uri.parse(value);
            String path = uri.getPath();
            return "https".equalsIgnoreCase(uri.getScheme())
                    && "github.com".equalsIgnoreCase(uri.getHost())
                    && path != null && path.startsWith("/wunmiade69-sudo/shorts-browser-updates/releases/download/")
                    && path.toLowerCase(Locale.ROOT).endsWith(".apk")
                    && uri.getUserInfo() == null;
        } catch (Exception ex) { return false; }
    }

    static int compareVersions(String a, String b) {
        String[] x = a.replaceFirst("^[vV]", "").split("\\.");
        String[] y = b.replaceFirst("^[vV]", "").split("\\.");
        for (int i = 0; i < 3; i++) {
            int left = i < x.length ? parse(x[i]) : 0;
            int right = i < y.length ? parse(y[i]) : 0;
            if (left != right) return Integer.compare(left, right);
        }
        return 0;
    }
    private static int parse(String n) {
        try { return Integer.parseInt(n.replaceAll("[^0-9].*$", "")); }
        catch (Exception e) { return 0; }
    }

    private String installedVersion() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName == null ? "Unknown" : info.versionName;
        } catch (Exception ex) { return "Unknown"; }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(17), dp(18), dp(18));
        GradientDrawable drawable = shape(SURFACE, 16);
        drawable.setStroke(dp(1), Color.rgb(49, 57, 72));
        card.setBackground(drawable);
        return card;
    }
    private TextView control(String title, int size, int fg, int bg) {
        TextView result = text(title, size, fg, true);
        result.setGravity(Gravity.CENTER);
        result.setBackground(shape(bg, 14));
        result.setMinHeight(dp(48));
        result.setClickable(true);
        result.setFocusable(true);
        return result;
    }
    private TextView text(String label, int size, int color, boolean bold) {
        TextView value = new TextView(this);
        value.setText(label);
        value.setTextColor(color);
        value.setTextSize(size);
        if (bold) value.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return value;
    }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }
    private void haptic(View view) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
    private void reveal(View v) {
        if (Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        v.setAlpha(.35f);
        v.animate().alpha(1f).setDuration(180).start();
    }
    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_LONG).show(); }
    private int dp(int pixels) { return Math.round(getResources().getDisplayMetrics().density * pixels); }
    @Override protected void onResume() { super.onResume(); refreshDownload(); }
    @Override protected void onDestroy() { destroyed = true; worker.shutdownNow(); super.onDestroy(); }
}
