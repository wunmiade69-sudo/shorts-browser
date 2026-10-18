package com.shorts.downloader;

import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

/** User-triggered, document-only scan for public direct-media links. No protected stream extraction. */
final class PageMediaScanner {
    static final int MAX_RESULTS = 40;

    // Executed only when the user taps the browser's download button. It sees DOM links,
    // not traffic, session internals, media segments, or protected streaming manifests.
    static final String JS = "(function(){"
            + "var out=[],seen=Object.create(null);"
            + "function add(url,label){try{var u=new URL(url,location.href);"
            + "if(!/^https?:$/.test(u.protocol)||!u.hostname||seen[u.href])return;"
            + "if(!/\\.(mp4|m4v|webm|mov|mp3|m4a|aac|ogg|wav|flac)(?:$|[?#])/i.test(u.href))return;"
            + "seen[u.href]=1;out.push({url:u.href,title:String(label||u.pathname.split('/').pop()||'Media file').slice(0,110)});"
            + "}catch(e){}}"
            + "Array.prototype.forEach.call(document.querySelectorAll('a[href],video[src],audio[src],source[src]'),function(el){"
            + "var url=el.getAttribute('href')||el.getAttribute('src');"
            + "if(url)add(url,el.getAttribute('download')||el.getAttribute('title')||el.textContent||'Media file');"
            + "});return out.slice(0,40);})()";

    static ArrayList<Entry> parse(String value) {
        ArrayList<Entry> result = new ArrayList<>();
        HashSet<String> found = new HashSet<>();
        try {
            JSONArray array = new JSONArray(value);
            for (int i = 0; i < array.length() && result.size() < MAX_RESULTS; i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String url = item.optString("url", "");
                Uri uri = Uri.parse(url);
                String protocol = uri.getScheme();
                if (protocol == null || !(protocol.equalsIgnoreCase("https") || protocol.equalsIgnoreCase("http"))) continue;
                if (uri.getHost() == null || uri.getHost().isEmpty()) continue;
                String path = uri.getPath();
                if (path == null || !path.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|m4v|webm|mov|mp3|m4a|aac|ogg|wav|flac)$")) continue;
                if (!found.add(url)) continue;
                String title = item.optString("title", "Media file").replaceAll("[\\r\\n\\t]", " ").trim();
                if (title.isEmpty()) title = uri.getLastPathSegment();
                if (title.length() > 90) title = title.substring(0, 90) + "…";
                result.add(new Entry(url, title));
            }
        } catch (Exception ignored) { /* Page might have navigated while scanning. */ }
        return result;
    }

    static final class Entry {
        final String url;
        final String title;
        Entry(String url, String title) { this.url = url; this.title = title; }
    }
    private PageMediaScanner() {}
}
