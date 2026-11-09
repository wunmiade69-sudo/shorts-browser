package com.shorts.downloader;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

/** Recent local videos only; keeps small playback positions in app-private storage. */
final class PlaybackHistory {
    private static final String PREF = "shorts_video_history";
    private static final String KEY = "continue_watching";
    private static final int LIMIT = 30;

    static synchronized void save(Context context, Uri uri, String name, int position, int duration) {
        if (uri == null || !"content".equalsIgnoreCase(uri.getScheme()) || duration < 30_000) return;
        String url = uri.toString();
        JSONArray old = read(context), updated = new JSONArray();
        if (position >= 5_000 && duration - position > 10_000) {
            JSONObject item = new JSONObject();
            try {
                item.put("url", url); item.put("name", name == null ? "Video" : name);
                item.put("position", position); item.put("duration", duration);
                updated.put(item);
            } catch (Exception ignored) { return; }
        }
        for (int i = 0; i < old.length() && updated.length() < LIMIT; i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !url.equals(item.optString("url"))) updated.put(item);
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, updated.toString()).apply();
    }

    static synchronized Item find(Context context, Uri uri) {
        if (uri == null) return null;
        for (Item item : list(context)) if (uri.toString().equals(item.uri.toString())) return item;
        return null;
    }

    static synchronized ArrayList<Item> list(Context context) {
        ArrayList<Item> out = new ArrayList<>();
        JSONArray values = read(context);
        for (int i = 0; i < values.length(); i++) {
            JSONObject value = values.optJSONObject(i);
            if (value == null) continue;
            try {
                Uri uri = Uri.parse(value.optString("url"));
                if (!"content".equalsIgnoreCase(uri.getScheme())) continue;
                int position = value.optInt("position", 0), duration = value.optInt("duration", 0);
                if (position > 0 && duration > position) out.add(new Item(uri, value.optString("name", "Video"), position, duration));
            } catch (Exception ignored) {}
        }
        return out;
    }

    private static JSONArray read(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        try { return new JSONArray(prefs.getString(KEY, "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    static final class Item {
        final Uri uri;
        final String name;
        final int position, duration;
        Item(Uri uri, String name, int position, int duration) {
            this.uri = uri; this.name = name; this.position = position; this.duration = duration;
        }
    }
    private PlaybackHistory() {}
}
