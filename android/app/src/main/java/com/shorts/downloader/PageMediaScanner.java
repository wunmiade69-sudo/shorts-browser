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
    static final String JS = ""
            + "(function(){"
            + "  var out=[],seen=Object.create(null);"
            + "  var file=/\\.(mp4|m4v|webm|mov|mp3|m4a|aac|ogg|wav|flac)(?:$|[?#])/i;"
            + "  var playlist=/\\.(m3u8|mpd)(?:$|[?#])/i;"
            + "  function looksDownloadText(v){return /(download|get file|save|480p|720p|1080p|mp4|mp3|audio|video)/i.test(String(v||''));}"
            + "  function add(raw,label,kind){"
            + "    try {"
            + "      if (!raw || out.length>=40) return;"
            + "      var u=new URL(raw,document.baseURI);"
            + "      if(!/^https?:$/.test(u.protocol)||!u.hostname||seen[u.href]||playlist.test(u.href))return;"
            + "      if(!file.test(u.href)&&kind!=='media'&&kind!=='download'&&kind!=='typed')return;"
            + "      seen[u.href]=1;"
            + "      var title=String(label||u.pathname.split('/') .pop()||'Media file').trim().replace(/\\s+/g,' ').slice(0,110);"
            + "      out.push({url:u.href,title:title,kind:kind});"
            + "    } catch(e){}"
            + "  }"
            + "  Array.prototype.forEach.call(document.querySelectorAll('a[href],video[src],audio[src],source[src],[data-href],[data-src]'),function(el){"
            + "    var tag=(el.tagName||'').toLowerCase();"
            + "    var raw=el.getAttribute('href')||el.getAttribute('src')||el.getAttribute('data-href')||el.getAttribute('data-src');"
            + "    var label=el.getAttribute('download')||el.getAttribute('title')||el.getAttribute('aria-label')||el.textContent||'Media file';"
            + "    var kind='link';"
            + "    if(tag==='a'&&(el.hasAttribute('download')||looksDownloadText(label)||looksDownloadText(raw)))kind='download';"
            + "    else if(tag==='video'||tag==='audio'||tag==='source')kind='media';"
            + "    else if(/^\\s*(audio|video)\\//i.test(el.getAttribute('type')||''))kind='typed';"
            + "    add(raw,label,kind);"
            + "  });"
            + "  Array.prototype.forEach.call(document.querySelectorAll('video,audio'),function(el){"
            + "    if(el.currentSrc)add(el.currentSrc,el.getAttribute('title')||'Playing media','media');"
            + "  });"
            + "  add(location.href,document.title||'Current media file',looksDownloadText(document.title)?'download':'link');"
            + "  return out;"
            + "})()";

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
                String normalized = path == null ? "" : path.toLowerCase(Locale.ROOT);
                // Never treat playlist manifests as directly downloadable video files.
                if (normalized.matches(".*\\.(m3u8|mpd)$")) continue;
                boolean directExtension = normalized.matches(".*\\.(mp4|m4v|webm|mov|mp3|m4a|aac|ogg|wav|flac)$");
                String kind = item.optString("kind", "link");
                boolean explicitFile = "media".equals(kind) || "download".equals(kind) || "typed".equals(kind);
                if (!directExtension && !explicitFile) continue;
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
