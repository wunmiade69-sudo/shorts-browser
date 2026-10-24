package com.shorts.downloader;

import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** User-triggered, document-only scan for public direct-media links. No protected stream extraction. */
final class PageMediaScanner {
    static final int MAX_RESULTS = 100;
    /** Extensions recognised as direct files. Keep in sync with the EXT list inside {@link #JS}. */
    static final String EXTENSIONS = "mp4|m4v|webm|mov|mkv|avi|3gp|flv|wmv|mpg|mpeg|ogv|mp3|m4a|aac|ogg|oga|opus|wav|flac|wma|mka"
            + "|pdf|epub|zip|rar|7z|apk|docx|xlsx|pptx";
    // A file extension at the end of the path, or at the end of a query value (e.g. dl.php?file=song.mp3&id=4).
    private static final Pattern FILE_EXTENSION =
            Pattern.compile("\\.(" + EXTENSIONS + ")(?:$|[?#&;])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATH_EXTENSION =
            Pattern.compile("\\.(" + EXTENSIONS + ")$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST = Pattern.compile("\\.(m3u8|mpd)(?:$|[?#&;])", Pattern.CASE_INSENSITIVE);

    // Executed only when the user taps the browser's download button. It sees DOM links,
    // not traffic, session internals, media segments, or protected streaming manifests.
    static final String JS = ""
            + "  (function(){"
            + "  var out=[],seen=Object.create(null),LIMIT=300;"
            + "  var EXT=\"mp4|m4v|webm|mov|mkv|avi|3gp|flv|wmv|mpg|mpeg|ogv|mp3|m4a|aac|ogg|oga|opus|wav|flac|wma|mka|pdf|epub|zip|rar|7z|apk|docx|xlsx|pptx\";"
            + "  var file=new RegExp(\"\\\\.(\"+EXT+\")(?:$|[?#&;])\",\"i\");"
            + "  var playlist=/\\.(m3u8|mpd)(?:$|[?#&;])/i;"
            + "  var inText=new RegExp(\"https?:\\\\/\\\\/[^\\\\s'\\\"<>()\\\\\\\\]+?\\\\.(?:\"+EXT+\")(?:[?#&;][^\\\\s'\\\"<>()\\\\\\\\]*)?\",\"ig\");"
            + "  var dataAttrs=[\"data-href\",\"data-src\",\"data-url\",\"data-download\",\"data-file\",\"data-audio\",\"data-video\",\"data-mp3\",\"data-link\",\"data-source\"];"
            + "  function isDownloadAction(el){"
            + "  var text=[el.getAttribute(\"aria-label\"),el.getAttribute(\"title\"),el.textContent,el.getAttribute(\"class\")].join(\" \");"
            + "  return /\\b(download|save (?:file|video|audio)|get file)\\b/i.test(text);"
            + "  }"
            + "  function add(raw,label,kind,fileName,mime,base,weak){"
            + "  try {"
            + "  if(!raw || out.length>=LIMIT) return;"
            + "  var u=new URL(raw,base||document.baseURI);"
            + "  if(!/^https?:$/.test(u.protocol)||!u.hostname||seen[u.href]||playlist.test(u.href))return;"
            + "  if(!file.test(u.href)&&kind!==\"media\"&&kind!==\"download\"&&kind!==\"typed\"&&kind!==\"metadata\")return;"
            + "  seen[u.href]=1;"
            + "  var title=String(label||\"\").trim().replace(/\\s+/g,\" \");"
            + "  if(!title){try{title=decodeURIComponent(u.pathname.split(\"/\").pop()||\"\");}catch(e){title=u.pathname.split(\"/\").pop()||\"\";}}"
            + "  title=(title||\"Downloadable file\").slice(0,110);"
            + "  out.push({url:u.href,title:title,kind:kind,filename:String(fileName||\"\").slice(0,160),mime:String(mime||\"\").slice(0,80),weak:weak?1:0});"
            + "  }catch(e){}"
            + "  }"
            + "  function rawFor(el){"
            + "  var raw=el.getAttribute(\"href\")||el.getAttribute(\"src\")||el.getAttribute(\"data\");"
            + "  if(raw)return raw;"
            + "  raw=el.getAttribute(\"formaction\");"
            + "  if(raw)return raw;"
            + "  for(var i=0;i<dataAttrs.length;i++){raw=el.getAttribute(dataAttrs[i]);if(raw)return raw;}"
            + "  return \"\";"
            + "  }"
            + "  function scanRoot(root,doc){"
            + "  Array.prototype.forEach.call(root.querySelectorAll(\"a[href],video[src],audio[src],source[src],embed[src],object[data],[data-href],[data-src],[data-url],[data-download],[data-file],[data-audio],[data-video],[data-mp3],[data-link],[data-source],[formaction],button,[role=button],[onclick],input[type=button],input[type=submit]\"),function(el){"
            + "  var tag=(el.tagName||\"\").toLowerCase();"
            + "  var mime=el.getAttribute(\"type\")||\"\";"
            + "  var label=el.getAttribute(\"download\")||el.getAttribute(\"aria-label\")||el.getAttribute(\"title\")||el.textContent;"
            + "  var kind=\"link\",weak=false;"
            + "  if(tag===\"a\"&&el.hasAttribute(\"download\"))kind=\"download\";"
            + "  else if(isDownloadAction(el)){kind=\"download\";weak=true;}"
            + "  else if(tag===\"video\"||tag===\"audio\"||tag===\"source\"||tag===\"embed\")kind=\"media\";"
            + "  else if(/^\\s*(audio|video)\\//i.test(mime))kind=\"typed\";"
            + "  var raw=rawFor(el);"
            + "  if(raw)add(raw,label,kind,el.getAttribute(\"download\"),mime,doc.baseURI,weak);"
            + "  var click=el.getAttribute(\"onclick\");"
            + "  if(click){var m;inText.lastIndex=0;while((m=inText.exec(click))!==null)add(m[0],label,kind===\"link\"?\"download\":kind,\"\",mime,doc.baseURI,true);}"
            + "  });"
            + "  Array.prototype.forEach.call(root.querySelectorAll(\"video,audio\"),function(el){"
            + "  if(el.currentSrc)add(el.currentSrc,el.getAttribute(\"title\")||\"Playing media\",\"media\",\"\",\"\",doc.baseURI);"
            + "  if(el.poster && file.test(el.poster))add(el.poster,\"Video poster\",\"link\",\"\",\"\",doc.baseURI);"
            + "  });"
            + "  }"
            + "  function scan(doc){"
            + "  var roots=[doc],seenRoots=0;"
            + "  while(seenRoots<roots.length&&roots.length<200){"
            + "  var root=roots[seenRoots++];"
            + "  scanRoot(root,doc);"
            + "  var all=root.querySelectorAll(\"*\");"
            + "  for(var i=0;i<all.length&&i<20000;i++){if(all[i].shadowRoot)roots.push(all[i].shadowRoot);}"
            + "  }"
            + "  Array.prototype.forEach.call(doc.querySelectorAll(\"meta[property],meta[name]\"),function(el){"
            + "  var key=(el.getAttribute(\"property\")||el.getAttribute(\"name\")||\"\").toLowerCase();"
            + "  if(/^(og:video(?::secure_url|:url)?|og:audio(?::secure_url|:url)?|twitter:player:stream)$/.test(key))"
            + "  add(el.getAttribute(\"content\"),\"Media provided by this page\",\"metadata\",\"\",\"\",doc.baseURI);"
            + "  });"
            + "  Array.prototype.forEach.call(doc.querySelectorAll(\"iframe\"),function(el){"
            + "  try{if(el.contentDocument && el.contentDocument!==doc)scan(el.contentDocument);}catch(e){}"
            + "  });"
            + "  }"
            + "  scan(document);"
            + "  add(location.href,document.title||\"Current file\",\"link\",\"\",\"\",document.baseURI);"
            + "  return out;"
            + "  })()";

    /** Lower-case file extension of a URL ("" if none), looking at the path first and then query values. */
    static String extensionOf(String url) {
        if (url == null) return "";
        Uri uri = Uri.parse(url);
        String path = uri.getPath() == null ? "" : uri.getPath();
        Matcher inPath = PATH_EXTENSION.matcher(path);
        if (inPath.find()) return inPath.group(1).toLowerCase(Locale.ROOT);
        Matcher any = FILE_EXTENSION.matcher(url);
        String last = "";
        while (any.find()) last = any.group(1);
        return last.toLowerCase(Locale.ROOT);
    }

    static ArrayList<Entry> parse(String value) {
        ArrayList<Entry> result = new ArrayList<>();
        final ArrayList<Integer> ranks = new ArrayList<>();
        HashSet<String> found = new HashSet<>();
        try {
            JSONArray array = new JSONArray(value);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String url = item.optString("url", "");
                Uri uri = Uri.parse(url);
                String protocol = uri.getScheme();
                if (protocol == null || !(protocol.equalsIgnoreCase("https") || protocol.equalsIgnoreCase("http"))) continue;
                if (uri.getHost() == null || uri.getHost().isEmpty()) continue;
                // Never treat playlist manifests (m3u8|mpd) as directly downloadable video files.
                if (PLAYLIST.matcher(url).find()) continue;
                boolean directExtension = !extensionOf(url).isEmpty();
                String kind = item.optString("kind", "link");
                boolean explicitFile = "media".equals(kind) || "download".equals(kind) || "typed".equals(kind) || "metadata".equals(kind);
                if (!directExtension && !explicitFile) continue;
                if (!found.add(url)) continue;
                String title = item.optString("title", "Media file").replaceAll("[\\r\\n\\t]", " ").trim();
                if (title.isEmpty()) title = uri.getLastPathSegment() == null ? "Downloadable file" : uri.getLastPathSegment();
                if (title.length() > 90) title = title.substring(0, 90) + "\u2026";
                String fileHint = item.optString("filename", "").replace('\\', '_').replace('/', '_').replace('"', '_')
                        .replace('\r', '_').replace('\n', '_').replace('\t', '_').trim();
                if (fileHint.length() > 120) fileHint = fileHint.substring(0, 120);
                String mime = item.optString("mime", "").trim();
                if (mime.length() > 80 || mime.contains("\r") || mime.contains("\n")) mime = "";
                boolean weak = item.optInt("weak", 0) == 1;
                // Best matches first: real file extension + media tag, then extension, then explicit media,
                // then download buttons, and finally text-only "download" links (which may be ordinary pages).
                int rank;
                if (directExtension && ("media".equals(kind) || "typed".equals(kind))) rank = 0;
                else if (directExtension && !weak) rank = 1;
                else if ("media".equals(kind) || "typed".equals(kind) || "metadata".equals(kind)) rank = 2;
                else if (!weak) rank = 3;
                else rank = directExtension ? 3 : 4;
                result.add(new Entry(url, title, fileHint, mime));
                ranks.add(rank);
            }
        } catch (Exception ignored) { /* Page might have navigated while scanning. */ }
        // Stable sort by rank, then cap, so a link-heavy page cannot push real files out of the list.
        ArrayList<Integer> order = new ArrayList<>();
        for (int i = 0; i < result.size(); i++) order.add(i);
        Collections.sort(order, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                int byRank = Integer.compare(ranks.get(a), ranks.get(b));
                return byRank != 0 ? byRank : Integer.compare(a, b);
            }
        });
        ArrayList<Entry> sorted = new ArrayList<>();
        for (int i = 0; i < order.size() && sorted.size() < MAX_RESULTS; i++) sorted.add(result.get(order.get(i)));
        return sorted;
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
