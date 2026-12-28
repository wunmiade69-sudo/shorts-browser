package com.shorts.downloader;

import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure-Java rules that keep page download results limited to real, direct files. */
final class DirectDownloadPolicy {
    /** Extensions recognised as direct files. Keep in sync with PageMediaScanner.EXTENSIONS. */
    static final String EXTENSIONS = "mp4|m4v|webm|mov|mkv|avi|3gp|flv|wmv|mpg|mpeg|ogv|mp3|m4a|aac|ogg|oga|opus|wav|flac|wma|mka"
            + "|pdf|epub|zip|rar|7z|apk|docx|xlsx|pptx";
    private static final Pattern EXTENSION =
            Pattern.compile("\\.(" + EXTENSIONS + ")(?:$|[?#&;])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATH_EXTENSION =
            Pattern.compile("\\.(" + EXTENSIONS + ")$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAYLIST =
            Pattern.compile("\\.(m3u8|mpd)(?:$|[?#&;])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE_ENDPOINT = Pattern.compile(
            "\\.(?:html?|xhtml|php\\d*|aspx?|jsp|jspx|cgi|pl|do|action|json|xml|txt)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TRACKING = Pattern.compile(
            "^(?:utm_[a-z0-9_]+|fbclid|gclid|dclid|msclkid|mc_cid|mc_eid|_ga|_gl|igsh|igshid|yclid|gbraid|wbraid"
                    + "|twclid|ttclid|mkt_tok|_hsenc|_hsmi|vero_id|oly_anon_id|oly_enc_id|spm|scm|ref_src|ref_url"
                    + "|tracking|tracking_id|trk|trk_contact|trk_module|trk_sid)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GENERIC_TITLE_PATTERN = Pattern.compile(
            "^(?:download|save|get|open|play|view|click)(?: here| now| file| files| video| audio| media| link| page| app| it| for free)?$"
                    + "|^(?:file download|direct file)$");
    private static final Pattern NUMERIC_OR_HASH = Pattern.compile("^(?:[0-9]+|[0-9a-f]{8,})$");
    private static final Pattern SHARE_HOST = Pattern.compile(
            "^(?:play\\.google\\.com|apps\\.apple\\.com|itunes\\.apple\\.com|appgallery\\.huawei\\.com"
                    + "|apps\\.microsoft\\.com|galaxystore\\.samsung\\.com)$",
            Pattern.CASE_INSENSITIVE);
    private static final Set<String> GENERIC_TITLES = new HashSet<>(Arrays.asList(
            "download", "downloads", "download now", "download file", "download here", "download video",
            "download audio", "download media", "click here", "click to download", "save", "save file",
            "save video", "save audio", "get file", "get it", "get", "open", "link", "file", "files",
            "media", "media file", "media provided by this page", "playing media", "video", "audio",
            "play", "view", "more", "free download", "direct download", "direct file", "untitled",
            "untitled file", "home", "page", "website", "current file", "downloadable file",
            "video poster", "watch", "stream", "no title", "document", "archive", "app", "image",
            "mp4", "mp3", "pdf", "zip", "apk", "video file", "audio file", "getfile", "downloadfile",
            "download php", "index html", "index php", "dl", "embed", "player", "api"));
    private static final Set<String> GENERIC_PATH_WORDS = new HashSet<>(Arrays.asList(
            "download", "downloads", "file", "files", "media", "get", "stream", "watch", "view", "embed",
            "player", "index", "api", "v1", "v2", "v3", "content", "assets", "static", "cdn", "dl",
            "attachment", "attachments", "page", "home", "site", "video", "audio", "music",
            "document", "documents"));

    private DirectDownloadPolicy() {}

    static String cleanWhitespace(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        boolean pendingSpace = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                if (out.length() > 0) pendingSpace = true;
            } else {
                if (pendingSpace) out.append(' ');
                pendingSpace = false;
                out.append(c);
            }
        }
        return out.toString();
    }

    static String clip(String value, int max) {
        String text = cleanWhitespace(value);
        if (text.length() <= max) return text;
        String cut = text.substring(0, Math.max(0, max - 1)).trim();
        return cut + "\u2026";
    }

    private static URI parseUri(String url) {
        if (url == null) return null;
        try {
            return new URI(url);
        } catch (Exception e) {
            return null;
        }
    }

    private static URI parseHttp(String url) {
        URI uri = parseUri(url);
        if (uri == null) return null;
        String scheme = uri.getScheme();
        if (scheme == null) return null;
        if (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) return null;
        if (uri.getHost() == null || uri.getHost().isEmpty()) return null;
        return uri;
    }

    /** Lower-case file extension of a URL, filename or query hint ("" if none). */
    static String fileExtension(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return "";
        String path = trimmed;
        URI uri = parseUri(trimmed);
        if (uri != null && uri.getPath() != null && !uri.getPath().isEmpty()) path = uri.getPath();
        Matcher inPath = PATH_EXTENSION.matcher(path);
        if (inPath.find()) return inPath.group(1).toLowerCase(Locale.ROOT);
        Matcher any = EXTENSION.matcher(trimmed);
        String last = "";
        while (any.find()) last = any.group(1);
        return last.toLowerCase(Locale.ROOT);
    }

    static boolean hasDirectExtension(String url, String filenameHint) {
        return !fileExtension(url).isEmpty() || !fileExtension(filenameHint).isEmpty();
    }

    static String hostLabel(String url) {
        URI uri = parseUri(url);
        if (uri == null || uri.getHost() == null) return "";
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) host = host.substring(4);
        return host;
    }

    static boolean isDirectMime(String mime) {
        if (mime == null) return false;
        String m = mime.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        if (m.isEmpty()) return false;
        if (m.startsWith("video/") || m.startsWith("audio/") || m.startsWith("image/")) return true;
        if (m.equals("application/pdf") || m.equals("application/epub+zip")) return true;
        if (m.equals("application/zip") || m.equals("application/x-zip-compressed")) return true;
        if (m.equals("application/x-rar-compressed") || m.equals("application/x-7z-compressed")) return true;
        if (m.equals("application/vnd.android.package-archive")) return true;
        if (m.equals("application/msword") || m.equals("application/vnd.ms-excel")
                || m.equals("application/vnd.ms-powerpoint")) return true;
        return m.startsWith("application/vnd.openxmlformats-officedocument.");
    }

    private static boolean looksLikeStoreOrShare(String url) {
        URI uri = parseUri(url);
        if (uri == null) return true;
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (SHARE_HOST.matcher(host).matches()) return true;
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        if (path.contains("/sharer") || path.contains("/share") || path.contains("/intent/tweet")
                || path.contains("/pin/create") || path.contains("/sharearticle") || path.contains("/submit")) {
            return true;
        }
        if (host.equals("wa.me") || host.endsWith(".whatsapp.com") && path.startsWith("/send")) return true;
        if (host.equals("t.me") && path.startsWith("/share")) return true;
        return path.equals("/login") || path.startsWith("/login/") || path.startsWith("/signin")
                || path.startsWith("/sign-in") || path.startsWith("/signup") || path.startsWith("/sign-up")
                || path.startsWith("/register") || path.startsWith("/account") || path.startsWith("/subscribe")
                || path.startsWith("/checkout") || path.startsWith("/cart");
    }

    /**
     * Keeps only entries that point at a real file. Extensionless download actions, store/share links,
     * metadata embeds and untyped stream URLs are rejected instead of cluttering the selector.
     */
    static boolean shouldKeep(String kind, String url, String filenameHint, String mime, boolean weak) {
        URI uri = parseHttp(url);
        if (uri == null) return false;
        if (PLAYLIST.matcher(url).find()) return false;
        String k = kind == null ? "link" : kind.toLowerCase(Locale.ROOT);
        boolean hasExtension = hasDirectExtension(url, filenameHint);
        if (hasExtension) return true;
        if ("metadata".equals(k) || "link".equals(k)) return false;
        boolean directMime = isDirectMime(mime);
        if ("media".equals(k) || "typed".equals(k)) return directMime;
        if (!"download".equals(k)) return false;
        if (directMime) return true;
        if (weak) return false;
        if (looksLikeStoreOrShare(url)) return false;
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (path.isEmpty() || path.equals("/")) return false;
        if (PAGE_ENDPOINT.matcher(path.toLowerCase(Locale.ROOT)).find()) return false;
        return true;
    }

    private static String decode(String value, boolean plusAsSpace) {
        if (value == null) return "";
        try {
            return URLDecoder.decode(plusAsSpace ? value : value.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    static String sanitizeFilename(String value) {
        if (value == null) return "";
        String cleaned = value.trim();
        int cut = cleaned.length();
        int q = cleaned.indexOf('?');
        if (q >= 0) cut = Math.min(cut, q);
        int h = cleaned.indexOf('#');
        if (h >= 0) cut = Math.min(cut, h);
        cleaned = cleaned.substring(0, cut);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c == '\\' || c == '/' || c == '"' || c == '\r' || c == '\n' || c == '\t' || c < 32) {
                out.append('_');
            } else {
                out.append(c);
            }
        }
        String result = cleanWhitespace(out.toString());
        if (result.equals(".") || result.equals("..")) return "";
        if (result.length() > 120) result = result.substring(0, 120).trim();
        return result;
    }

    private static String basename(String value) {
        String text = value == null ? "" : value.trim();
        int cut = text.length();
        int q = text.indexOf('?');
        if (q >= 0) cut = Math.min(cut, q);
        int h = text.indexOf('#');
        if (h >= 0) cut = Math.min(cut, h);
        text = text.substring(0, cut).replace('\\', '/');
        int slash = text.lastIndexOf('/');
        if (slash >= 0) text = text.substring(slash + 1);
        return sanitizeFilename(text);
    }

    private static String pathBasename(String url) {
        URI uri = parseUri(url);
        if (uri == null || uri.getPath() == null) return "";
        String path = uri.getPath();
        int slash = path.lastIndexOf('/');
        return (slash >= 0 ? path.substring(slash + 1) : path).trim();
    }

    static String filenameFromUrl(String url) {
        URI uri = parseUri(url);
        if (uri == null) return "";
        String rawQuery = uri.getRawQuery();
        if (rawQuery != null && !rawQuery.isEmpty()) {
            String[] pairs = rawQuery.split("&");
            for (String pair : pairs) {
                int eq = pair.indexOf('=');
                if (eq < 0 || eq == pair.length() - 1) continue;
                String value = decode(pair.substring(eq + 1), true);
                String name = basename(value);
                if (!name.isEmpty() && !fileExtension(name).isEmpty()) return name;
            }
        }
        String rawPath = uri.getRawPath();
        if (rawPath != null && !rawPath.isEmpty()) {
            String name = basename(decode(rawPath, false));
            if (!name.isEmpty() && !fileExtension(name).isEmpty()) return name;
        }
        return "";
    }

    static String displayFilename(String url, String filenameHint) {
        String hint = sanitizeFilename(filenameHint);
        if (!hint.isEmpty() && !fileExtension(hint).isEmpty()) return hint;
        String fromUrl = filenameFromUrl(url);
        if (!fromUrl.isEmpty()) return fromUrl;
        if (!hint.isEmpty()) {
            String key = titleKey(hint);
            if (!key.isEmpty() && !GENERIC_PATH_WORDS.contains(key) && !GENERIC_TITLES.contains(key)
                    && !PAGE_ENDPOINT.matcher(hint.toLowerCase(Locale.ROOT)).find()) {
                return hint;
            }
        }
        return "";
    }

    static String detailLine(String url, String filenameHint) {
        String host = hostLabel(url);
        String name = displayFilename(url, filenameHint);
        if (host.isEmpty()) return name;
        if (name.isEmpty() || name.equalsIgnoreCase(host)) return host;
        return host + " \u00b7 " + name;
    }

    private static String titleKey(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = Character.toLowerCase(value.charAt(i));
            if (Character.isLetterOrDigit(c)) out.append(c);
            else out.append(' ');
        }
        return cleanWhitespace(out.toString());
    }

    static boolean isGenericTitle(String title, String url) {
        String cleaned = cleanWhitespace(title);
        if (cleaned.isEmpty()) return true;
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) return true;
        if (!fileExtension(cleaned).isEmpty()) return false;
        if (PAGE_ENDPOINT.matcher(lower).find()) return true;
        String key = titleKey(cleaned);
        if (key.isEmpty()) return true;
        if (GENERIC_TITLES.contains(key)) return true;
        if (GENERIC_TITLE_PATTERN.matcher(key).matches()) return true;
        String host = hostLabel(url);
        if (!host.isEmpty() && key.equals(titleKey(host))) return true;
        String baseKey = titleKey(pathBasename(url));
        if (!baseKey.isEmpty() && key.equals(baseKey)
                && (GENERIC_PATH_WORDS.contains(baseKey) || NUMERIC_OR_HASH.matcher(baseKey.replace(" ", "")).matches())) {
            return true;
        }
        return false;
    }

    private static String humanize(String value, boolean stripExtension) {
        String cleaned = cleanWhitespace(value);
        if (cleaned.isEmpty()) return "";
        if (PAGE_ENDPOINT.matcher(cleaned.toLowerCase(Locale.ROOT)).find()) return "";
        String text = cleaned;
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (stripExtension && !fileExtension(lower).isEmpty()) {
            int dot = lower.lastIndexOf('.');
            if (dot > 0) text = cleaned.substring(0, dot);
        }
        StringBuilder words = new StringBuilder();
        boolean newWord = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '-' || c == '_' || c == '.') {
                newWord = true;
            } else {
                if (newWord && words.length() > 0) words.append(' ');
                newWord = false;
                words.append(c);
            }
        }
        String result = cleanWhitespace(words.toString());
        if (result.isEmpty()) return "";
        String key = titleKey(result);
        if (key.isEmpty() || GENERIC_PATH_WORDS.contains(key) || GENERIC_TITLES.contains(key)) return "";
        if (result.indexOf(' ') < 0 && NUMERIC_OR_HASH.matcher(result.toLowerCase(Locale.ROOT)).matches()) return "";
        if (result.length() > 70) result = result.substring(0, 70).trim();
        return Character.toUpperCase(result.charAt(0)) + result.substring(1);
    }

    static String labelFromUrl(String url) {
        URI uri = parseUri(url);
        if (uri == null) return "";
        String rawQuery = uri.getRawQuery();
        if (rawQuery != null && !rawQuery.isEmpty()) {
            String[] pairs = rawQuery.split("&");
            for (String pair : pairs) {
                int eq = pair.indexOf('=');
                if (eq <= 0 || eq == pair.length() - 1) continue;
                String name = decode(pair.substring(0, eq), true).toLowerCase(Locale.ROOT);
                if (!(name.equals("title") || name.equals("name") || name.equals("filename")
                        || name.equals("file") || name.equals("video") || name.equals("audio")
                        || name.equals("track") || name.equals("song"))) continue;
                String value = decode(pair.substring(eq + 1), true);
                boolean urlValue = value.startsWith("http://") || value.startsWith("https://");
                String label = humanize(urlValue ? basename(value) : value, false);
                if (!label.isEmpty()) return label;
            }
        }
        String path = uri.getPath();
        if (path == null) return "";
        String[] segments = path.split("/");
        for (int i = segments.length - 1; i >= 0; i--) {
            String segment = segments[i];
            if (segment.isEmpty()) continue;
            String label = humanize(segment, false);
            if (!label.isEmpty()) return label;
        }
        return "";
    }

    static String displayTitle(String rawTitle, String url, String filenameHint) {
        String cleaned = cleanWhitespace(rawTitle);
        String filename = displayFilename(url, filenameHint);
        if (!cleaned.isEmpty() && !fileExtension(cleaned).isEmpty()
                && (cleaned.equalsIgnoreCase(filename) || cleaned.equalsIgnoreCase(filenameFromUrl(url)))) {
            String pretty = humanize(cleaned, true);
            if (!pretty.isEmpty()) return clip(pretty, 90);
        }
        if (!isGenericTitle(cleaned, url)) return clip(cleaned, 90);
        if (!filename.isEmpty()) {
            String pretty = humanize(filename, true);
            if (!pretty.isEmpty() && !isGenericTitle(pretty, url)) return clip(pretty, 90);
        }
        String label = labelFromUrl(url);
        if (!label.isEmpty()) return clip(label, 90);
        String host = hostLabel(url);
        return clip(host.isEmpty() ? "Direct file" : host + " file", 90);
    }

    static String canonicalKey(String url) {
        URI uri = parseUri(url);
        if (uri == null) return url == null ? "" : url.trim();
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) host = host.substring(4);
        int port = uri.getPort();
        if ((scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443)) port = -1;
        String path = uri.getRawPath() == null ? "/" : uri.getRawPath();
        if (path.isEmpty()) path = "/";
        if (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
        String query = canonicalQuery(uri.getRawQuery());
        StringBuilder key = new StringBuilder();
        key.append(scheme).append("://").append(host);
        if (port != -1) key.append(':').append(port);
        key.append(path);
        if (!query.isEmpty()) key.append('?').append(query);
        return key.toString();
    }

    private static String canonicalQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) return "";
        String[] parts = rawQuery.split("&");
        ArrayList<String> kept = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String name = eq >= 0 ? part.substring(0, eq) : part;
            String decoded = decode(name, true);
            if (TRACKING.matcher(decoded).matches()) continue;
            kept.add(part);
        }
        Collections.sort(kept);
        StringBuilder out = new StringBuilder();
        for (String part : kept) {
            if (out.length() > 0) out.append('&');
            out.append(part);
        }
        return out.toString();
    }
}
