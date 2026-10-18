package com.shorts.downloader;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

/** Identifiers of downloads this app initiated. No unrestricted storage access needed. */
final class DownloadStore {
    static final String PREFS = "shorts_browser_downloads";
    private static final String KEY = "items";
    private static final int LIMIT = 80;

    static synchronized void add(Context context, long id, String title) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = read(prefs);
        JSONArray next = new JSONArray();
        JSONObject entry = new JSONObject();
        try {
            entry.put("id", id);
            entry.put("title", title);
            next.put(entry);
            for (int i = 0; i < old.length() && next.length() < LIMIT; i++) {
                JSONObject item = old.optJSONObject(i);
                if (item != null && item.optLong("id", -1) != id) next.put(item);
            }
        } catch (Exception ignored) { return; }
        prefs.edit().putString(KEY, next.toString()).apply();
    }

    static synchronized ArrayList<Item> list(Context context) {
        JSONArray saved = read(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE));
        ArrayList<Item> entries = new ArrayList<>();
        for (int i = 0; i < saved.length(); i++) {
            JSONObject item = saved.optJSONObject(i);
            if (item == null) continue;
            long id = item.optLong("id", -1);
            if (id >= 0) entries.add(new Item(id, item.optString("title", "Download")));
        }
        return entries;
    }

    private static JSONArray read(SharedPreferences preferences) {
        try { return new JSONArray(preferences.getString(KEY, "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    static final class Item {
        final long id;
        final String title;
        Item(long id, String title) { this.id = id; this.title = title; }
    }
    private DownloadStore() {}
}
