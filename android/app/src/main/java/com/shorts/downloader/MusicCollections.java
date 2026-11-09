package com.shorts.downloader;

import android.content.Context;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

/** Local favourites, recent tracks and named playlists; media file bytes are never copied. */
final class MusicCollections {
    private static final String PREF = "shorts_music_collections";
    private static final String FAVORITES = "favorites", RECENT = "recent", LISTS = "playlists";
    static final int MAX_TRACKS = 120;

    static final class Track {
        final String uri, title;
        Track(String uri, String title) { this.uri = uri; this.title = title; }
    }
    static final class Playlist {
        final String name;
        final ArrayList<Track> tracks;
        Playlist(String name, ArrayList<Track> tracks) { this.name = name; this.tracks = tracks; }
    }
    private static String raw(Context context, String key) {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(key, "[]");
    }
    private static JSONArray read(Context context, String key) {
        try { return new JSONArray(raw(context, key)); }
        catch (Exception ignored) { return new JSONArray(); }
    }
    private static void write(Context context, String key, JSONArray data) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(key, data.toString()).apply();
    }
    private static boolean valid(String uri) {
        try { return "content".equalsIgnoreCase(Uri.parse(uri).getScheme()); }
        catch (Exception ignored) { return false; }
    }
    private static JSONObject asJson(String uri, String title) {
        JSONObject obj = new JSONObject();
        try { obj.put("uri", uri); obj.put("title", title == null ? "Track" : title); }
        catch (Exception ignored) {}
        return obj;
    }
    static synchronized ArrayList<Track> tracks(Context context, String key) {
        ArrayList<Track> result = new ArrayList<>();
        JSONArray saved = read(context, key);
        for (int i = 0; i < saved.length() && result.size() < MAX_TRACKS; i++) {
            JSONObject item = saved.optJSONObject(i);
            if (item != null && valid(item.optString("uri")))
                result.add(new Track(item.optString("uri"), item.optString("title", "Track")));
        }
        return result;
    }
    static synchronized void remember(Context context, String uri, String title) {
        if (!valid(uri)) return;
        ArrayList<Track> recent = tracks(context, RECENT);
        JSONArray next = new JSONArray(); next.put(asJson(uri, title));
        for (Track row : recent) {
            if (next.length() >= 30) break;
            if (!uri.equals(row.uri)) next.put(asJson(row.uri, row.title));
        }
        write(context, RECENT, next);
    }
    static synchronized boolean favourite(Context context, String uri) {
        for (Track item : tracks(context, FAVORITES)) if (uri.equals(item.uri)) return true;
        return false;
    }
    static synchronized boolean toggleFavourite(Context context, String uri, String title) {
        if (!valid(uri)) return false;
        boolean was = favourite(context, uri);
        JSONArray next = new JSONArray();
        if (!was) next.put(asJson(uri, title));
        for (Track row : tracks(context, FAVORITES)) {
            if (next.length() >= MAX_TRACKS) break;
            if (!uri.equals(row.uri)) next.put(asJson(row.uri, row.title));
        }
        write(context, FAVORITES, next);
        return !was;
    }
    static synchronized ArrayList<Track> favorites(Context context) { return tracks(context, FAVORITES); }
    static synchronized ArrayList<Track> recent(Context context) { return tracks(context, RECENT); }
    static synchronized void savePlaylist(Context context, String name, ArrayList<String> uris, ArrayList<String> titles) {
        if (name == null || name.trim().isEmpty() || uris == null || titles == null || uris.size() != titles.size()) return;
        name = name.trim(); if (name.length() > 48) name = name.substring(0, 48);
        JSONArray tracks = new JSONArray();
        for (int i = 0; i < uris.size() && tracks.length() < MAX_TRACKS; i++)
            if (valid(uris.get(i))) tracks.put(asJson(uris.get(i), titles.get(i)));
        if (tracks.length() == 0) return;
        JSONArray next = new JSONArray();
        JSONObject added = new JSONObject();
        try { added.put("name", name); added.put("tracks", tracks); next.put(added); }
        catch (Exception ignored) { return; }
        for (Playlist old : playlists(context)) {
            if (next.length() >= 10) break;
            if (name.equalsIgnoreCase(old.name)) continue;
            JSONObject json = new JSONObject(); JSONArray contents = new JSONArray();
            try {
                json.put("name", old.name);
                for (Track track : old.tracks) contents.put(asJson(track.uri, track.title));
                json.put("tracks", contents); next.put(json);
            } catch (Exception ignored) {}
        }
        write(context, LISTS, next);
    }
    static synchronized ArrayList<Playlist> playlists(Context context) {
        ArrayList<Playlist> result = new ArrayList<>();
        JSONArray groups = read(context, LISTS);
        for (int i = 0; i < groups.length() && result.size() < 10; i++) {
            JSONObject group = groups.optJSONObject(i); if (group == null) continue;
            JSONArray entries = group.optJSONArray("tracks"); if (entries == null) continue;
            ArrayList<Track> tracks = new ArrayList<>();
            for (int j = 0; j < entries.length() && tracks.size() < MAX_TRACKS; j++) {
                JSONObject item = entries.optJSONObject(j);
                if (item != null && valid(item.optString("uri"))) tracks.add(new Track(item.optString("uri"), item.optString("title", "Track")));
            }
            if (!tracks.isEmpty()) result.add(new Playlist(group.optString("name", "Playlist"), tracks));
        }
        return result;
    }
    private MusicCollections() {}
}
