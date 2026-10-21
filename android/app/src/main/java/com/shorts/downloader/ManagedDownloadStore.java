package com.shorts.downloader;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

/** App-owned direct downloads; all mutations synchronized and persisted before reporting success. */
final class ManagedDownloadStore {
    private static final String PREFS = "shorts_managed_downloads";
    private static final String KEY = "items";
    static final int LIMIT = 120;

    static synchronized long create(Context context, String title, String url, String agent, String mime, String referer) {
        ArrayList<Item> all = list(context);
        if (all.size() >= LIMIT) return -1L;
        long id = System.currentTimeMillis() * 1000 + (System.nanoTime() & 1023L);
        while (find(context, id) != null) id++;
        Item record = new Item(id, title, url, agent, mime, referer, "queued", 0, -1, "", "", "", "Waiting to start");
        all.add(0, record);
        write(context, all);
        return id;
    }
    static synchronized Item find(Context context, long id) {
        for (Item item : list(context)) if (item.id == id) return item;
        return null;
    }
    static synchronized ArrayList<Item> list(Context context) {
        ArrayList<Item> output = new ArrayList<>();
        try {
            JSONArray data = new JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"));
            for (int i=0; i<data.length(); i++) {
                JSONObject obj = data.optJSONObject(i);
                if (obj == null) continue;
                output.add(new Item(obj.optLong("id"), obj.optString("title"), obj.optString("url"),
                        obj.optString("agent"), obj.optString("mime"), obj.optString("referer"),
                        obj.optString("state"), obj.optLong("bytes"), obj.optLong("total", -1),
                        obj.optString("etag"), obj.optString("modified"), obj.optString("uri"), obj.optString("detail")));
            }
        } catch (Exception ignored) { }
        return output;
    }
    static synchronized void update(Context context, long id, String state, long bytes, long total,
                                    String etag, String modified, String uri, String detail) {
        ArrayList<Item> records = list(context);
        for (int i=0; i<records.size(); i++) {
            Item old = records.get(i);
            if (old.id != id) continue;
            // Network progress must never overwrite a user-requested pause or cancellation.
            if (("paused".equals(old.state) || "canceled".equals(old.state))
                    && "running".equals(state)) return;
            records.set(i, new Item(id, old.title, old.url, old.agent, old.mime, old.referer,
                    state == null ? old.state : state, bytes < 0 ? old.bytes : bytes,
                    total < -1 ? old.total : total, etag == null ? old.etag : etag,
                    modified == null ? old.modified : modified, uri == null ? old.uri : uri,
                    detail == null ? old.detail : detail));
            write(context, records);
            return;
        }
    }
    static synchronized void rename(Context context, long id, String title, String changedUri) {
        ArrayList<Item> records = list(context);
        for (int i=0; i<records.size(); i++) {
            Item old = records.get(i);
            if (old.id != id) continue;
            records.set(i, new Item(id, title, old.url, old.agent, old.mime, old.referer,
                    old.state, old.bytes, old.total, old.etag, old.modified,
                    changedUri == null ? old.uri : changedUri, old.detail));
            write(context, records); return;
        }
    }
    static synchronized void remove(Context context, long id) {
        ArrayList<Item> records = list(context);
        for (int i = records.size() - 1; i >= 0; i--) if (records.get(i).id == id) records.remove(i);
        write(context, records);
    }
    private static void write(Context context, ArrayList<Item> records) {
        JSONArray json = new JSONArray();
        for (Item i : records) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("id", i.id); obj.put("title", i.title); obj.put("url", i.url);
                obj.put("agent", i.agent); obj.put("mime", i.mime); obj.put("referer", i.referer);
                obj.put("state", i.state); obj.put("bytes", i.bytes); obj.put("total", i.total);
                obj.put("etag", i.etag); obj.put("modified", i.modified);
                obj.put("uri", i.uri); obj.put("detail", i.detail);
                json.put(obj);
            } catch (Exception ignored) { }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).commit();
    }
    static final class Item {
        final long id, bytes, total;
        final String title, url, agent, mime, referer, state, etag, modified, uri, detail;
        Item(long id, String title, String url, String agent, String mime, String referer,
             String state, long bytes, long total, String etag, String modified, String uri, String detail) {
            this.id=id; this.title=title; this.url=url; this.agent=agent; this.mime=mime;
            this.referer=referer; this.state=state; this.bytes=bytes; this.total=total;
            this.etag=etag; this.modified=modified; this.uri=uri; this.detail=detail;
        }
        Uri fileUri() { return uri.isEmpty() ? null : Uri.parse(uri); }
    }
    private ManagedDownloadStore() { }
}
