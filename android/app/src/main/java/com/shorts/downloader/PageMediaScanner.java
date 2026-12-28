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
            + "  var directMime=/^(?:video\\/|audio\\/|image\\/|application\\/(?:pdf|epub\\+zip|zip|x-zip-compressed|x-rar-compressed|x-7z-compressed|vnd\\.android\\.package-archive|msword|vnd\\.ms-excel|vnd\\.ms-powerpoint|vnd\\.openxmlformats-officedocument\\.))/i;"
            + "  var tracking=/^(?:utm_[a-z0-9_]+|fbclid|gclid|dclid|msclkid|mc_cid|mc_eid|_ga|_gl|igsh|igshid|yclid|gbraid|wbraid|twclid|ttclid|mkt_tok|_hsenc|_hsmi|vero_id|oly_anon_id|oly_enc_id|spm|scm|ref_src|ref_url|tracking|tracking_id|trk|trk_contact|trk_module|trk_sid)$/i;"
            + "  var pageLike=/\\.(?:html?|xhtml|php\\d*|aspx?|jsp|jspx|cgi|pl|do|action|json|xml|txt)$/i;"
            + "  var storeHost=/(?:^|\\.)(?:play\\.google\\.com|apps\\.apple\\.com|itunes\\.apple\\.com|appgallery\\.huawei\\.com|apps\\.microsoft\\.com|galaxystore\\.samsung\\.com)$/i;"
            + "  var sharePath=/\\/(?:sharer|share|intent\\/tweet|pin\\/create|sharearticle|submit)(?:\\/|$)/i;"
            + "  var authPath=/\\/(?:login|signin|sign-in|signup|sign-up|register|join|account|subscribe|checkout|cart)(?:\\/|$)/i;"
            + "  var numericHash=/^(?:[0-9]+|[0-9a-f]{8,})$/i;"
            + "  var genericTitles=\" download downloads download now download file download here download video download audio download media click here click to download save save file save video save audio get file get it get open link file files media media file media provided by this page playing media video audio play view more free download direct download direct file untitled untitled file home page website current file downloadable file video poster watch stream no title document archive app image mp4 mp3 pdf zip apk video file audio file getfile downloadfile dl embed player api \";"
            + "  var genericWords=\" download downloads file files media get stream watch view embed player index api v1 v2 v3 content assets static cdn dl attachment attachments page home site video audio music document documents \";"
            + "  var inText=new RegExp(\"https?:\\\\/\\\\/[^\\\\s'\\\"<>()\\\\\\\\]+?\\\\.(?:\"+EXT+\")(?:[?#&;][^\\\\s'\\\"<>()\\\\\\\\]*)?\",\"ig\");"
            + "  var dataAttrs=[\"data-href\",\"data-src\",\"data-url\",\"data-download\",\"data-file\",\"data-audio\",\"data-video\",\"data-mp3\",\"data-link\",\"data-source\"];"
            + "  function isDownloadAction(el){"
            + "  var text=[el.getAttribute(\"aria-label\"),el.getAttribute(\"title\"),el.textContent,el.getAttribute(\"class\")].join(\" \");"
            + "  return /\\b(download|save (?:file|video|audio)|get file)\\b/i.test(text);"
            + "  }"
            + "  function keyText(value){"
            + "  var t=String(value||\"\").toLowerCase(),out=\"\";"
            + "  for(var i=0;i<t.length;i++){var c=t.charCodeAt(i);out+=((c>=48&&c<=57)||(c>=97&&c<=122)||c>=192)?t.charAt(i):\" \";}"
            + "  return out.replace(/\\s+/g,\" \").trim();"
            + "  }"
            + "  function genericTitle(title){"
            + "  var t=String(title||\"\").replace(/\\s+/g,\" \").trim();"
            + "  if(!t)return true;"
            + "  var lower=t.toLowerCase();"
            + "  if(/^https?:\\/\\//.test(lower)||/^www\\./.test(lower))return true;"
            + "  if(file.test(lower))return false;"
            + "  if(pageLike.test(lower))return true;"
            + "  var key=keyText(t);"
            + "  if(!key)return true;"
            + "  if((\" \"+genericTitles).indexOf(\" \"+key+\" \")>=0)return true;"
            + "  return /^(?:download|save|get|open|play|view|click)(?: here| now| file| files| video| audio| media| link| page| app| it| for free)?$/.test(key);"
            + "  }"
            + "  function basename(value){"
            + "  var s=String(value||\"\");try{s=decodeURIComponent(s);}catch(e){}"
            + "  s=s.replace(/\\\\/g,\"/\");"
            + "  var cut=s.search(/[?#]/);if(cut>=0)s=s.slice(0,cut);"
            + "  var i=s.lastIndexOf(\"/\");if(i>=0)s=s.slice(i+1);"
            + "  return s.replace(/[\\r\\n\\t\"]/g,\"_\").trim().slice(0,120);"
            + "  }"
            + "  function fileFromUrl(u){"
            + "  var raw=(u.search||\"\").replace(/^\\?/,\"\").split(\"&\");"
            + "  for(var i=0;i<raw.length;i++){"
            + "  var eq=raw[i].indexOf(\"=\");if(eq<0)continue;"
            + "  var val=raw[i].slice(eq+1);try{val=decodeURIComponent(val.replace(/\\+/g,\" \"));}catch(e){}"
            + "  var name=basename(val);"
            + "  if(name&&file.test(name))return name;"
            + "  }"
            + "  var seg=(u.pathname||\"\").split(\"/\").pop()||\"\";"
            + "  seg=basename(seg);"
            + "  if(seg&&file.test(seg))return seg;"
            + "  return \"\";"
            + "  }"
            + "  function humanize(value){"
            + "  var t=String(value||\"\").replace(/\\s+/g,\" \").trim();"
            + "  if(!t||pageLike.test(t.toLowerCase()))return \"\";"
            + "  var lower=t.toLowerCase();"
            + "  if(file.test(lower)){var dot=lower.lastIndexOf(\".\");if(dot>0)t=t.slice(0,dot);}"
            + "  t=t.replace(/[-_.]+/g,\" \").replace(/\\s+/g,\" \").trim();"
            + "  if(!t)return \"\";"
            + "  var key=keyText(t);"
            + "  if(!key||(\" \"+genericWords).indexOf(\" \"+key+\" \")>=0||(\" \"+genericTitles).indexOf(\" \"+key+\" \")>=0)return \"\";"
            + "  if(numericHash.test(t.replace(/\\s+/g,\"\")))return \"\";"
            + "  t=t.slice(0,70);"
            + "  return t.charAt(0).toUpperCase()+t.slice(1);"
            + "  }"
            + "  function cleanTitle(raw,u,hint){"
            + "  var t=String(raw||\"\").replace(/\\s+/g,\" \").trim();"
            + "  var hintName=basename(hint||\"\");"
            + "  var fromUrl=fileFromUrl(u);"
            + "  if(t&&!genericTitle(t)){"
            + "  var lower=t.toLowerCase();"
            + "  if(file.test(lower)&&(lower===String(hintName).toLowerCase()||lower===String(fromUrl).toLowerCase())){"
            + "  var pretty=humanize(t);if(pretty)return pretty.slice(0,110);"
            + "  }"
            + "  return t.slice(0,110);"
            + "  }"
            + "  if(hintName&&file.test(hintName)){var prettyHint=humanize(hintName);if(prettyHint)return prettyHint.slice(0,110);return hintName.slice(0,110);}"
            + "  if(fromUrl){var prettyUrl=humanize(fromUrl);if(prettyUrl)return prettyUrl.slice(0,110);return fromUrl.slice(0,110);}"
            + "  if(hintName){var prettyAny=humanize(hintName);if(prettyAny)return prettyAny.slice(0,110);}"
            + "  return (u.hostname.toLowerCase().replace(/^www\\./,\"\")||\"Direct file\").slice(0,110);"
            + "  }"
            + "  function canonical(u){"
            + "  var host=u.hostname.toLowerCase().replace(/^www\\./,\"\");"
            + "  var port=u.port;"
            + "  if((u.protocol===\"http:\"&&port===\"80\")||(u.protocol===\"https:\"&&port===\"443\"))port=\"\";"
            + "  var path=u.pathname||\"/\";"
            + "  if(path.length>1&&path.charAt(path.length-1)===\"/\")path=path.slice(0,-1);"
            + "  var kept=[],raw=(u.search||\"\").replace(/^\\?/,\"\").split(\"&\");"
            + "  for(var i=0;i<raw.length;i++){"
            + "  if(!raw[i])continue;"
            + "  var eq=raw[i].indexOf(\"=\"),name=eq>=0?raw[i].slice(0,eq):raw[i],decoded=name;"
            + "  try{decoded=decodeURIComponent(name.replace(/\\+/g,\" \"));}catch(e){}"
            + "  if(tracking.test(decoded))continue;"
            + "  kept.push(raw[i]);"
            + "  }"
            + "  kept.sort();"
            + "  return u.protocol+\"//\"+host+(port?\":\"+port:\"\")+path+(kept.length?\"?\"+kept.join(\"&\"):\"\");"
            + "  }"
            + "  function add(raw,label,kind,fileName,mime,base,weak){"
            + "  try {"
            + "  if(!raw || out.length>=LIMIT) return;"
            + "  var u=new URL(raw,base||document.baseURI);"
            + "  if(!/^https?:$/.test(u.protocol)||!u.hostname||playlist.test(u.href))return;"
            + "  var hint=String(fileName||\"\").slice(0,160),type=String(mime||\"\").split(\";\")[0].trim();"
            + "  var hasFile=file.test(u.href)||!!(hint&&file.test(hint));"
            + "  var path=(u.pathname||\"/\");"
            + "  if(!hasFile){"
            + "  if(kind===\"metadata\"||kind===\"link\")return;"
            + "  if(kind===\"media\"||kind===\"typed\"){if(!directMime.test(type))return;}"
            + "  else if(kind===\"download\"){"
            + "  if(!directMime.test(type)){"
            + "  if(weak)return;"
            + "  if(storeHost.test(u.hostname)||sharePath.test(path)||authPath.test(path)||pageLike.test(path)||path===\"/\")return;"
            + "  }"
            + "  }else{return;}"
            + "  }"
            + "  var key=canonical(u);"
            + "  if(seen[key])return;"
            + "  seen[key]=1;"
            + "  var title=cleanTitle(label,u,hint);"
            + "  out.push({url:u.href,title:title,kind:kind,filename:String(fileName||\"\").slice(0,160),mime:type.slice(0,80),weak:weak?1:0});"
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
            + "  if(el.currentSrc)add(el.currentSrc,el.getAttribute(\"title\")||\"Playing media\",\"media\",\"\",el.getAttribute(\"type\")||\"\",doc.baseURI);"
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
                String url = item.optString("url", "").trim();
                String kind = item.optString("kind", "link");
                String fileHint = DirectDownloadPolicy.sanitizeFilename(item.optString("filename", ""));
                String mime = item.optString("mime", "").trim();
                if (mime.length() > 80 || mime.contains("\r") || mime.contains("\n")) mime = "";
                boolean weak = item.optInt("weak", 0) == 1;
                if (!DirectDownloadPolicy.shouldKeep(kind, url, fileHint, mime, weak)) continue;
                // Never treat playlist manifests (m3u8|mpd) as directly downloadable video files.
                if (PLAYLIST.matcher(url).find()) continue;
                String key = DirectDownloadPolicy.canonicalKey(url);
                if (key.isEmpty() || !found.add(key)) continue;
                String title = DirectDownloadPolicy.displayTitle(item.optString("title", ""), url, fileHint);
                boolean directExtension = DirectDownloadPolicy.hasDirectExtension(url, fileHint);
                // Best matches first: real file extension + media tag, then extension, then explicit media,
                // then explicit download endpoints.
                int rank;
                if (directExtension && ("media".equals(kind) || "typed".equals(kind))) rank = 0;
                else if (directExtension && !weak) rank = 1;
                else if (directExtension) rank = 2;
                else if ("media".equals(kind) || "typed".equals(kind)) rank = 3;
                else rank = 4;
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
