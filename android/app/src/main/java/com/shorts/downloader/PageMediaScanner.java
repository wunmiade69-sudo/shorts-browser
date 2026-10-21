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
            + "  var file=/\\.(mp4|m4v|webm|mov|mkv|avi|3gp|mp3|m4a|aac|ogg|wav|flac|pdf|epub|zip)(?:$|[?#])/i;"
            + "  var playlist=/\\.(m3u8|mpd)(?:$|[?#])/i;"
            + "  function isDownloadAction(el){"
            + "    var text=[el.getAttribute(\"aria-label\"),el.getAttribute(\"title\"),el.textContent,el.getAttribute(\"class\")].join(\" \");"
            + "    return /\\b(download|save (?:file|video|audio)|get file)\\b/i.test(text);"
            + "  }"
            + "  function add(raw,label,kind,fileName,mime,base){"
            + "    try {"
            + "      if(!raw || out.length>=40) return;"
            + "      var u=new URL(raw,base||document.baseURI);"
            + "      if(!/^https?:$/.test(u.protocol)||!u.hostname||seen[u.href]||playlist.test(u.href))return;"
            + "      if(!file.test(u.href)&&kind!==\"media\"&&kind!==\"download\"&&kind!==\"typed\"&&kind!==\"metadata\")return;"
            + "      seen[u.href]=1;"
            + "      var title=String(label||u.pathname.split(\"/\").pop()||\"Downloadable file\").trim().replace(/\\s+/g,\" \").slice(0,110);"
            + "      out.push({url:u.href,title:title,kind:kind,filename:String(fileName||\"\").slice(0,160),mime:String(mime||\"\").slice(0,80)});"
            + "    }catch(e){}"
            + "  }"
            + "  function scan(doc){"
            + "    Array.prototype.forEach.call(doc.querySelectorAll(\"a[href],video[src],audio[src],source[src],[data-href],[data-src]\"),function(el){"
            + "      var tag=(el.tagName||\"\").toLowerCase();"
            + "      var raw=el.getAttribute(\"href\")||el.getAttribute(\"src\")||el.getAttribute(\"data-href\")||el.getAttribute(\"data-src\");"
            + "      var mime=el.getAttribute(\"type\")||\"\";"
            + "      var kind=\"link\";"
            + "      if(tag===\"a\"&&(el.hasAttribute(\"download\")||isDownloadAction(el)))kind=\"download\";"
            + "      else if(tag===\"video\"||tag===\"audio\"||tag===\"source\")kind=\"media\";"
            + "      else if(/^\\s*(audio|video)\\//i.test(mime))kind=\"typed\";"
            + "      add(raw,el.getAttribute(\"download\")||el.getAttribute(\"aria-label\")||el.getAttribute(\"title\")||el.textContent,kind,el.getAttribute(\"download\"),mime,doc.baseURI);"
            + "    });"
            + "    Array.prototype.forEach.call(doc.querySelectorAll(\"video,audio\"),function(el){"
            + "      if(el.currentSrc)add(el.currentSrc,el.getAttribute(\"title\")||\"Playing media\",\"media\",\"\",\"\",doc.baseURI);"
            + "      if(el.poster && file.test(el.poster))add(el.poster,\"Video poster\",\"link\",\"\",\"\",doc.baseURI);"
            + "    });"
            + "    Array.prototype.forEach.call(doc.querySelectorAll(\"meta[property],meta[name]\"),function(el){"
            + "      var key=(el.getAttribute(\"property\")||el.getAttribute(\"name\")||\"\").toLowerCase();"
            + "      if(/^(og:video(?::secure_url|:url)?|og:audio(?::secure_url|:url)?|twitter:player:stream)$/.test(key))"
            + "        add(el.getAttribute(\"content\"),\"Media provided by this page\",\"metadata\",\"\",\"\",doc.baseURI);"
            + "    });"
            + "    Array.prototype.forEach.call(doc.querySelectorAll(\"iframe\"),function(el){"
            + "      try{if(el.contentDocument && el.contentDocument!==doc)scan(el.contentDocument);}catch(e){}"
            + "    });"
            + "  }"
            + "  scan(document);"
            + "  add(location.href,document.title||\"Current file\",\"link\",\"\",\"\",document.baseURI);"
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
                boolean directExtension = normalized.matches(".*\\.(mp4|m4v|webm|mov|mkv|avi|3gp|mp3|m4a|aac|ogg|wav|flac|pdf|epub|zip)$");
                String kind = item.optString("kind", "link");
                boolean explicitFile = "media".equals(kind) || "download".equals(kind) || "typed".equals(kind) || "metadata".equals(kind);
                if (!directExtension && !explicitFile) continue;
                if (!found.add(url)) continue;
                String title = item.optString("title", "Media file").replaceAll("[\\r\\n\\t]", " ").trim();
                if (title.isEmpty()) title = uri.getLastPathSegment();
                if (title.length() > 90) title = title.substring(0, 90) + "…";
                String fileHint = item.optString("filename", "").replace('\\', '_').replace('/', '_').replace('"', '_')
                        .replace('\r', '_').replace('\n', '_').replace('\t', '_').trim();
                if (fileHint.length() > 120) fileHint = fileHint.substring(0, 120);
                String mime = item.optString("mime", "").trim();
                if (mime.length() > 80 || mime.contains("\r") || mime.contains("\n")) mime = "";
                result.add(new Entry(url, title, fileHint, mime));
            }
        } catch (Exception ignored) { /* Page might have navigated while scanning. */ }
        return result;
    }

    static final class Entry {
        final String url;
        final String title;
        final String filenameHint;
        final String mime;
        Entry(String url, String title, String filenameHint, String mime) {
            this.url = url; this.title = title; this.filenameHint = filenameHint; this.mime = mime;
        }
    }
    private PageMediaScanner() {}
}
