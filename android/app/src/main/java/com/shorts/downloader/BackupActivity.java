package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Export/import non-sensitive settings and saved links via Android's document picker. */
public final class BackupActivity extends EdgeToEdgeActivity {
    private static final int EXPORT = 701, IMPORT = 702, MAX_BACKUP = 1024 * 1024;
    private static final int BG = Color.rgb(15, 17, 21), GOLD = Color.rgb(212, 168, 79);
    private static final String PREF = "shorts_browser";
    private static final String MUSIC = "shorts_music_collections";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL); page.setBackgroundColor(BG);
        setContentView(page);
        ScrollView scrolling = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setPadding(dp(18), dp(18), dp(18), dp(25)); body.setOrientation(LinearLayout.VERTICAL);
        scrolling.addView(body); page.addView(scrolling);
        TextView heading = label("‹    Backup & restore", 21, Color.WHITE);
        heading.setOnClickListener(v -> finish());
        body.addView(heading);
        TextView intro = label("Keep a copy of bookmarks, playlists and browser preferences.", 14, Color.rgb(170, 180, 196));
        intro.setPadding(0, dp(16), 0, dp(18)); body.addView(intro);
        addButton(body, "Save backup", "Choose where to save the backup file.", this::exportBackup);
        addButton(body, "Restore backup", "Review the saved settings before replacing current ones.", this::importBackup);
        TextView note = label("The backup does not contain your videos, music files, downloads, cookies, passwords, history or private sessions. Playlist items may need to be selected again on another phone.", 12, Color.rgb(170, 180, 196));
        note.setPadding(dp(4), dp(20), dp(4), 0); body.addView(note);
    }
    private void addButton(LinearLayout body, String title, String subtitle, Runnable action) {
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(15), dp(15), dp(15));
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(Color.rgb(27, 33, 44)); drawable.setCornerRadius(dp(15));
        card.setBackground(drawable);
        card.addView(label(title, 16, GOLD)); card.addView(label(subtitle, 12, Color.rgb(169, 181, 196)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12); body.addView(card, lp);
        card.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); action.run(); });
    }
    private void exportBackup() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "shorts-browser-backup.json");
        try { startActivityForResult(intent, EXPORT); }
        catch (Exception e) { toast("No file picker found."); }
    }
    private void importBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        try { startActivityForResult(intent, IMPORT); }
        catch (Exception e) { toast("No file picker found."); }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (resultCode != RESULT_OK || intent == null || intent.getData() == null) return;
        if (requestCode == EXPORT) writeBackup(intent.getData());
        if (requestCode == IMPORT) readBackup(intent.getData());
    }
    private JSONObject backupData() throws Exception {
        SharedPreferences browser = getSharedPreferences(PREF, MODE_PRIVATE);
        SharedPreferences music = getSharedPreferences(MUSIC, MODE_PRIVATE);
        JSONObject backup = new JSONObject();
        backup.put("format", "shorts-browser-backup"); backup.put("schema", 1);
        backup.put("bookmarks", new JSONArray(browser.getString("browser_bookmarks_json", "[]")));
        backup.put("searchEngine", browser.getString("search_engine", "google"));
        backup.put("desktopMode", browser.getBoolean("desktop_mode", false));
        backup.put("favorites", new JSONArray(music.getString("favorites", "[]")));
        backup.put("playlists", new JSONArray(music.getString("playlists", "[]")));
        return backup;
    }
    private void writeBackup(Uri file) {
        try (OutputStream stream = getContentResolver().openOutputStream(file, "wt")) {
            if (stream == null) throw new IllegalStateException();
            byte[] bytes = backupData().toString(2).getBytes(StandardCharsets.UTF_8);
            stream.write(bytes); stream.flush();
            toast("Backup saved.");
        } catch (Exception e) { toast("Could not save this backup."); }
    }
    private void readBackup(Uri file) {
        try (InputStream stream = getContentResolver().openInputStream(file)) {
            if (stream == null) throw new IllegalArgumentException();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192]; int count;
            while ((count = stream.read(buffer)) != -1) {
                if (out.size() + count > MAX_BACKUP) throw new IllegalArgumentException("File too large");
                out.write(buffer, 0, count);
            }
            JSONObject backup = new JSONObject(out.toString("UTF-8"));
            if (!"shorts-browser-backup".equals(backup.optString("format")) || backup.optInt("schema") != 1)
                throw new IllegalArgumentException("Incorrect format");
            JSONArray bookmarks = backup.getJSONArray("bookmarks");
            JSONArray favorites = backup.getJSONArray("favorites");
            JSONArray playlists = backup.getJSONArray("playlists");
            // Only keep public website bookmarks and bounded playlists; reject malformed data.
            JSONArray safeBookmarks = new JSONArray();
            for (int i = 0; i < bookmarks.length() && safeBookmarks.length() < 120; i++) {
                JSONObject item = bookmarks.optJSONObject(i); if (item == null) continue;
                String url = item.optString("url");
                Uri parsed = Uri.parse(url);
                if (parsed.getHost() == null || !("https".equalsIgnoreCase(parsed.getScheme()) || "http".equalsIgnoreCase(parsed.getScheme()))) continue;
                JSONObject saved = new JSONObject();
                saved.put("url", url); saved.put("title", item.optString("title", "Saved website")); safeBookmarks.put(saved);
            }
            JSONArray safeFavorites = validatedTracks(favorites, 120);
            JSONArray safeLists = new JSONArray();
            for (int i = 0; i < playlists.length() && safeLists.length() < 10; i++) {
                JSONObject entry = playlists.optJSONObject(i); if (entry == null) continue;
                JSONArray items = entry.optJSONArray("tracks"); if (items == null) continue;
                JSONArray safeItems = validatedTracks(items, 120);
                if (safeItems.length() == 0) continue;
                JSONObject group = new JSONObject();
                group.put("name", entry.optString("name", "Playlist").substring(0, Math.min(48, entry.optString("name", "Playlist").length())));
                group.put("tracks", safeItems); safeLists.put(group);
            }
            final String engine = backup.optString("searchEngine", "google");
            final boolean desktop = backup.optBoolean("desktopMode", false);
            String summary = safeBookmarks.length() + " bookmarks · " + safeFavorites.length() + " favourites · " + safeLists.length() + " playlists";
            new AlertDialog.Builder(this).setTitle("Restore this backup?")
                    .setMessage(summary + "\n\nThis replaces your current bookmarks, favourites and playlists. Existing media files won't change.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Restore", (dialog, which) -> {
                        getSharedPreferences(PREF, MODE_PRIVATE).edit()
                                .putString("browser_bookmarks_json", safeBookmarks.toString())
                                .putString("search_engine", engine).putBoolean("desktop_mode", desktop).apply();
                        getSharedPreferences(MUSIC, MODE_PRIVATE).edit()
                                .putString("favorites", safeFavorites.toString())
                                .putString("playlists", safeLists.toString()).apply();
                        toast("Backup restored. Reopen the browser to apply preferences.");
                    }).show();
        } catch (Exception e) { toast("This file isn't a supported Shorts Browser backup."); }
    }
    private static JSONArray validatedTracks(JSONArray source, int max) throws Exception {
        JSONArray result = new JSONArray();
        for (int i = 0; i < source.length() && result.length() < max; i++) {
            JSONObject item = source.optJSONObject(i); if (item == null) continue;
            String raw = item.optString("uri");
            if (!"content".equalsIgnoreCase(Uri.parse(raw).getScheme())) continue;
            JSONObject safe = new JSONObject(); safe.put("uri", raw); safe.put("title", item.optString("title", "Track"));
            result.put(safe);
        }
        return result;
    }
    private TextView label(String text, int size, int color) {
        TextView item = new TextView(this); item.setText(text); item.setTextSize(size); item.setTextColor(color);
        item.setGravity(Gravity.CENTER_VERTICAL); return item;
    }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
    private int dp(float amount) { return Math.round(amount * getResources().getDisplayMetrics().density); }
}
