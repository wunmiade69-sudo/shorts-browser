package com.shorts.downloader;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Conservative content classification. Never calls an unverified .bin download a video. */
final class DownloadFileType {
    static final class Kind {
        final String label;
        final String mime;
        /** One of: video, audio, pdf, book, image, archive, app, document, webpage, unknown. */
        final String category;
        Kind(String label, String mime, String category) {
            this.label = label; this.mime = mime; this.category = category;
        }
    }

    static Kind classify(String mime, String filename, byte[] header, int count) {
        String lowerName = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        String lowerMime = mime == null ? "" : mime.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        // APKs are ZIP containers too; identify the explicit package type/extension before generic ZIP magic.
        if (lowerMime.equals("application/vnd.android.package-archive") || lowerName.endsWith(".apk"))
            return new Kind("APP · APK installer", "application/vnd.android.package-archive", "app");
        if (header != null && count >= 4) {
            if (count >= 8 && ascii(header, 4, "ftyp")) return new Kind("VIDEO · MP4", "video/mp4", "video");
            if (ascii(header, 0, "ID3") || (count >= 2 && (header[0] & 0xff) == 0xff
                    && (header[1] & 0xe0) == 0xe0)) return new Kind("AUDIO · MP3", "audio/mpeg", "audio");
            if (ascii(header, 0, "OggS")) return new Kind("AUDIO · OGG", "audio/ogg", "audio");
            if (ascii(header, 0, "fLaC")) return new Kind("AUDIO · FLAC", "audio/flac", "audio");
            if (count >= 12 && ascii(header, 0, "RIFF") && ascii(header, 8, "WAVE"))
                return new Kind("AUDIO · WAV", "audio/wav", "audio");
            if (ascii(header, 0, "%PDF")) return new Kind("DOCUMENT · PDF", "application/pdf", "pdf");
            if (header[0] == 'P' && header[1] == 'K' && header[2] == 3 && header[3] == 4) {
                if ("application/epub+zip".equalsIgnoreCase(mime)
                        || (filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".epub")))
                    return new Kind("BOOK · EPUB", "application/epub+zip", "book");
                return new Kind("ARCHIVE · ZIP", "application/zip", "archive");
            }
            if (count >= 4 && (header[0] & 0xff) == 0x1a && (header[1] & 0xff) == 0x45
                    && (header[2] & 0xff) == 0xdf && (header[3] & 0xff) == 0xa3)
                return new Kind("VIDEO · WEBM/MKV", "video/webm", "video");
            if (count >= 8 && (header[0] & 0xff) == 0x89 && ascii(header, 1, "PNG"))
                return new Kind("IMAGE · PNG", "image/png", "image");
            if ((header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8)
                return new Kind("IMAGE · JPEG", "image/jpeg", "image");
            if (count >= 6 && (ascii(header, 0, "GIF87a") || ascii(header, 0, "GIF89a")))
                return new Kind("IMAGE · GIF", "image/gif", "image");
            if (count >= 12 && ascii(header, 0, "RIFF") && ascii(header, 8, "WEBP"))
                return new Kind("IMAGE · WEBP", "image/webp", "image");
            String start = new String(header, 0, Math.min(count, 80), StandardCharsets.US_ASCII)
                    .trim().toLowerCase(Locale.ROOT);
            if (start.startsWith("<!doctype html") || start.startsWith("<html")
                    || start.startsWith("<?xml")) return new Kind("WEBPAGE · Not media", "text/html", "webpage");
        }
        return fromMetadata(mime, filename);
    }

    static Kind fromMetadata(String mime, String filename) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        String n = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        // APK is unambiguous by extension even when the server sent octet-stream.
        if (n.endsWith(".apk") || m.equals("application/vnd.android.package-archive"))
            return new Kind("APP · APK installer", "application/vnd.android.package-archive", "app");
        if (m.startsWith("video/")) return new Kind("VIDEO", m, "video");
        if (m.startsWith("audio/")) return new Kind("AUDIO", m, "audio");
        if (m.startsWith("image/")) return new Kind("IMAGE", m, "image");
        if (m.equals("application/pdf")) return new Kind("DOCUMENT · PDF", m, "pdf");
        if (m.equals("application/zip")) return new Kind("ARCHIVE · ZIP", m, "archive");
        if (m.equals("text/html")) return new Kind("WEBPAGE · Not media", m, "webpage");
        if (m.equals("application/epub+zip")) return new Kind("BOOK · EPUB", m, "book");
        if (isGenericMime(m)) {
            // DownloadManager often reports octet-stream for ordinary website files. Use the
            // extension for display only when the server gave no usable type, and keep .bin/.dat
            // or unknown extensions explicitly unverified instead of guessing "media".
            Kind byExtension = fromExtension(n);
            if (byExtension != null) return byExtension;
            if (n.endsWith(".bin") || n.endsWith(".dat"))
                return new Kind("UNKNOWN · .bin file", "application/octet-stream", "unknown");
            return new Kind("FILE · Type unverified", "application/octet-stream", "unknown");
        }
        if (m.startsWith("text/") || isDocumentMime(m)) return new Kind("FILE", m, "document");
        return new Kind("FILE", m, "unknown");
    }

    private static boolean isGenericMime(String m) {
        return m.isEmpty() || m.equals("application/octet-stream") || m.equals("binary/octet-stream")
                || m.equals("application/unknown") || m.equals("application/download")
                || m.equals("application/x-download") || m.equals("application/force-download");
    }

    private static boolean isDocumentMime(String m) {
        return m.equals("application/rtf") || m.equals("application/msword")
                || m.equals("application/vnd.ms-excel") || m.equals("application/vnd.ms-powerpoint")
                || m.startsWith("application/vnd.openxmlformats-officedocument.")
                || m.equals("application/vnd.oasis.opendocument.text")
                || m.equals("application/vnd.oasis.opendocument.spreadsheet")
                || m.equals("application/vnd.oasis.opendocument.presentation");
    }

    private static Kind fromExtension(String n) {
        if (n.endsWith(".pdf")) return new Kind("DOCUMENT · PDF", "application/pdf", "pdf");
        if (n.endsWith(".epub")) return new Kind("BOOK · EPUB", "application/epub+zip", "book");
        if (hasExtension(n, ".mp4", ".m4v", ".mkv", ".webm", ".mov", ".avi", ".3gp", ".ts", ".mpeg", ".mpg", ".flv", ".wmv"))
            return new Kind("VIDEO · " + extensionLabel(n), "video/" + videoSubtype(n), "video");
        if (hasExtension(n, ".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".flac", ".mid", ".midi", ".amr", ".wma"))
            return new Kind("AUDIO · " + extensionLabel(n), "audio/" + audioSubtype(n), "audio");
        if (hasExtension(n, ".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp", ".heic", ".heif"))
            return new Kind("IMAGE · " + extensionLabel(n), "image/" + imageSubtype(n), "image");
        if (hasExtension(n, ".zip", ".rar", ".7z", ".tar", ".gz", ".bz2", ".xz"))
            return new Kind("ARCHIVE · " + extensionLabel(n), "application/zip", "archive");
        if (hasExtension(n, ".txt", ".md", ".rtf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".csv"))
            return new Kind("DOCUMENT · " + extensionLabel(n), "text/plain", "document");
        if (hasExtension(n, ".html", ".htm")) return new Kind("WEBPAGE · HTML", "text/html", "webpage");
        return null;
    }

    private static boolean hasExtension(String name, String... endings) {
        for (String ending : endings) if (name.endsWith(ending)) return true;
        return false;
    }

    private static String extensionLabel(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "FILE";
        return name.substring(dot + 1).toUpperCase(Locale.ROOT);
    }

    private static String videoSubtype(String n) {
        if (n.endsWith(".mp4") || n.endsWith(".m4v") || n.endsWith(".mov")) return "mp4";
        if (n.endsWith(".webm")) return "webm";
        if (n.endsWith(".mkv")) return "x-matroska";
        if (n.endsWith(".3gp")) return "3gpp";
        if (n.endsWith(".avi")) return "x-msvideo";
        if (n.endsWith(".ts")) return "mp2t";
        if (n.endsWith(".flv")) return "x-flv";
        if (n.endsWith(".wmv")) return "x-ms-wmv";
        return "mpeg";
    }

    private static String audioSubtype(String n) {
        if (n.endsWith(".mp3")) return "mpeg";
        if (n.endsWith(".m4a") || n.endsWith(".aac")) return "mp4";
        if (n.endsWith(".ogg")) return "ogg";
        if (n.endsWith(".opus")) return "opus";
        if (n.endsWith(".wav")) return "wav";
        if (n.endsWith(".flac")) return "flac";
        if (n.endsWith(".amr")) return "amr";
        if (n.endsWith(".wma")) return "x-ms-wma";
        return "midi";
    }

    private static String imageSubtype(String n) {
        if (n.endsWith(".png")) return "png";
        if (n.endsWith(".gif")) return "gif";
        if (n.endsWith(".webp")) return "webp";
        if (n.endsWith(".bmp")) return "bmp";
        if (n.endsWith(".heic") || n.endsWith(".heif")) return "heic";
        return "jpeg";
    }

    private static boolean ascii(byte[] data, int offset, String target) {
        if (offset + target.length() > data.length) return false;
        for (int i = 0; i < target.length(); i++) {
            if ((char) data[offset + i] != target.charAt(i)) return false;
        }
        return true;
    }

    private DownloadFileType() {}
}
