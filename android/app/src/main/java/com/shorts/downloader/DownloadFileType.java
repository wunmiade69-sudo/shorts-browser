package com.shorts.downloader;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Conservative content classification. Never calls an unverified .bin download a video. */
final class DownloadFileType {
    static final class Kind {
        final String label;
        final String mime;
        Kind(String label, String mime) { this.label = label; this.mime = mime; }
    }

    static Kind classify(String mime, String filename, byte[] header, int count) {
        String lowerName = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        String lowerMime = mime == null ? "" : mime.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        // APKs are ZIP containers too; identify the explicit package type/extension before generic ZIP magic.
        if (lowerMime.equals("application/vnd.android.package-archive") || lowerName.endsWith(".apk"))
            return new Kind("APP · APK installer", "application/vnd.android.package-archive");
        if (header != null && count >= 4) {
            if (count >= 8 && ascii(header, 4, "ftyp")) return new Kind("VIDEO · MP4", "video/mp4");
            if (ascii(header, 0, "ID3") || (count >= 2 && (header[0] & 0xff) == 0xff
                    && (header[1] & 0xe0) == 0xe0)) return new Kind("AUDIO · MP3", "audio/mpeg");
            if (ascii(header, 0, "OggS")) return new Kind("AUDIO · OGG", "audio/ogg");
            if (ascii(header, 0, "fLaC")) return new Kind("AUDIO · FLAC", "audio/flac");
            if (count >= 12 && ascii(header, 0, "RIFF") && ascii(header, 8, "WAVE"))
                return new Kind("AUDIO · WAV", "audio/wav");
            if (ascii(header, 0, "%PDF")) return new Kind("DOCUMENT · PDF", "application/pdf");
            if (header[0] == 'P' && header[1] == 'K' && header[2] == 3 && header[3] == 4) {
                if ("application/epub+zip".equalsIgnoreCase(mime)
                        || (filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".epub")))
                    return new Kind("BOOK · EPUB", "application/epub+zip");
                return new Kind("ARCHIVE · ZIP", "application/zip");
            }
            if (count >= 4 && (header[0] & 0xff) == 0x1a && (header[1] & 0xff) == 0x45
                    && (header[2] & 0xff) == 0xdf && (header[3] & 0xff) == 0xa3)
                return new Kind("VIDEO · WEBM/MKV", "video/webm");
            if (count >= 8 && (header[0] & 0xff) == 0x89 && ascii(header, 1, "PNG"))
                return new Kind("IMAGE · PNG", "image/png");
            if ((header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8)
                return new Kind("IMAGE · JPEG", "image/jpeg");
            String start = new String(header, 0, Math.min(count, 80), StandardCharsets.US_ASCII)
                    .trim().toLowerCase(Locale.ROOT);
            if (start.startsWith("<!doctype html") || start.startsWith("<html")
                    || start.startsWith("<?xml")) return new Kind("WEBPAGE · Not media", "text/html");
        }
        return fromMetadata(mime, filename);
    }

    static Kind fromMetadata(String mime, String filename) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        String n = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (m.startsWith("video/")) return new Kind("VIDEO", m);
        if (m.startsWith("audio/")) return new Kind("AUDIO", m);
        if (m.startsWith("image/")) return new Kind("IMAGE", m);
        if (m.equals("application/pdf")) return new Kind("DOCUMENT · PDF", m);
        if (m.equals("application/zip")) return new Kind("ARCHIVE · ZIP", m);
        if (m.equals("text/html")) return new Kind("WEBPAGE · Not media", m);
        if (m.equals("application/epub+zip")) return new Kind("BOOK · EPUB", m);
        if (m.equals("application/vnd.android.package-archive") || n.endsWith(".apk"))
            return new Kind("APP · APK installer", "application/vnd.android.package-archive");
        if (m.equals("application/octet-stream") || m.isEmpty()) {
            // The filename alone does not verify the content of an untyped server response.
            if (n.endsWith(".bin") || n.endsWith(".dat"))
                return new Kind("UNKNOWN · .bin file", "application/octet-stream");
            return new Kind("FILE · Type unverified", "application/octet-stream");
        }
        return new Kind("FILE", m);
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
