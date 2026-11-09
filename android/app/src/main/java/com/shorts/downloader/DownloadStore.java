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
        add(context, id, title, "", "", "", "");
    }

    static synchronized void add(Context context, long id, String title,
                                  String url, String userAgent, String mime, String referer) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = read(prefs);
        JSONArray next = new JSONArray();
        JSONObject entry = new JSONObject();
        try {
            entry.put("id", id);
            entry.put("title", title);
            entry.put("url", url == null ? "" : url);
            entry.put("userAgent", userAgent == null ? "" : userAgent);
            entry.put("mime", mime == null ? "" : mime);
            entry.put("referer", referer == null ? "" : referer);
            next.put(entry);
            for (int i = 0; i < old.length() && next.length() < LIMIT; i++) {
                JSONObject item = old.optJSONObject(i);
                if (item != null && item.optLong("id", -1) != id) next.put(item);
            }
        } catch (Exception ignored) { return; }
        prefs.edit().putString(KEY, next.toString()).apply();
    }

    static synchronized void remove(Context context, long id) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = read(prefs);
        JSONArray keep = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && item.optLong("id", -1) != id) keep.put(item);
        }
        prefs.edit().putString(KEY, keep.toString()).remove("notified_" + id).apply();
    }

    static synchronized ArrayList<Item> list(Context context) {
        JSONArray saved = read(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE));
        ArrayList<Item> entries = new ArrayList<>();
        for (int i = 0; i < saved.length(); i++) {
            JSONObject item = saved.optJSONObject(i);
            if (item == null) continue;
            long id = item.optLong("id", -1);
            if (id >= 0) entries.add(new Item(id, item.optString("title", "Download"),
                    item.optString("url", ""), item.optString("userAgent", ""),
                    item.optString("mime", ""), item.optString("referer", "")));
        }
        return entries;
    }

    static synchronized Item find(Context context, long id) {
        if (id < 0) return null;
        for (Item item : list(context)) if (item.id == id) return item;
        return null;
    }

    /** Persist the completion alert marker so duplicate Android broadcasts do not alert twice. */
    static synchronized boolean markCompletionNotified(Context context, long id) {
        if (find(context, id) == null) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String key = "notified_" + id;
        if (prefs.getBoolean(key, false)) return false;
        return prefs.edit().putBoolean(key, true).commit();
    }

    private static JSONArray read(SharedPreferences preferences) {
        try { return new JSONArray(preferences.getString(KEY, "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    static final class Item {
        final long id;
        final String title;
        final String url, userAgent, mime, referer;
        Item(long id, String title, String url, String userAgent, String mime, String referer) {
            this.id = id; this.title = title; this.url = url; this.userAgent = userAgent;
            this.mime = mime; this.referer = referer;
        }
    }
    private DownloadStore() {}
}
