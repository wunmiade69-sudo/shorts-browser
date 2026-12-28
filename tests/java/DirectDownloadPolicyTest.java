package com.shorts.downloader;

/** Portable JVM verification for page-download filtering, dedupe and title cleanup. */
public final class DirectDownloadPolicyTest {
    private static int cases;

    private static void eq(String actual, String expected) {
        cases++;
        if (!expected.equals(actual)) throw new AssertionError("expected [" + expected + "] but got [" + actual + "]");
    }

    private static void check(boolean condition, String label) {
        cases++;
        if (!condition) throw new AssertionError(label);
    }

    public static void main(String[] args) {
        // Real files survive regardless of weak text matching.
        check(DirectDownloadPolicy.shouldKeep("download",
                "https://cdn.example.com/media/clip.mp4?token=abc", "", "", true), "direct file kept");
        check(DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/dl.php?file=song.mp3&id=4", "", "", true), "query file kept");
        check(DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/get", "holiday.mp4", "", true), "download hint kept");
        check(DirectDownloadPolicy.shouldKeep("media",
                "https://cdn.example.com/stream/12345", "", "video/mp4", false), "media mime kept");
        check(DirectDownloadPolicy.shouldKeep("typed",
                "https://cdn.example.com/audio/9", "", "audio/mpeg", false), "typed mime kept");
        check(DirectDownloadPolicy.shouldKeep("metadata",
                "https://cdn.example.com/open/abc.mp4", "", "", false), "direct metadata kept");
        check(DirectDownloadPolicy.shouldKeep("download",
                "https://files.example.com/download/12345", "", "", false), "explicit download endpoint kept");

        // Junk links, store pages, embeds and streams are removed.
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/download", "", "", true), "weak extensionless download dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://play.google.com/store/apps/details?id=com.example", "", "", true), "play store dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://apps.apple.com/app/example/id123", "", "", false), "app store dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/share?url=abc", "", "", false), "share link dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/login?next=/download", "", "", false), "login link dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/download.php?id=5", "", "", false), "page endpoint dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/", "", "", false), "homepage dropped");
        check(!DirectDownloadPolicy.shouldKeep("metadata",
                "https://www.youtube.com/embed/abc", "", "", false), "extensionless metadata dropped");
        check(!DirectDownloadPolicy.shouldKeep("media",
                "https://cdn.example.com/stream/12345", "", "", false), "untyped extensionless media dropped");
        check(!DirectDownloadPolicy.shouldKeep("link",
                "https://site.example/about", "", "", false), "extensionless link dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://cdn.example.com/video.m3u8", "", "", false), "playlist dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "https://site.example/dl?file=stream.mpd&id=2", "", "", false), "query playlist dropped");
        check(!DirectDownloadPolicy.shouldKeep("download",
                "ftp://files.example.com/clip.mp4", "", "", false), "non-http dropped");

        // Canonical keys ignore tracking params, query order, default ports, www and fragments.
        eq(DirectDownloadPolicy.canonicalKey(
                "https://www.Example.com/media/clip.mp4?utm_source=x&b=2&a=1#frag"),
                DirectDownloadPolicy.canonicalKey("https://example.com/media/clip.mp4?a=1&b=2"));
        eq(DirectDownloadPolicy.canonicalKey("http://example.com:80/clip/"),
                "http://example.com/clip");
        eq(DirectDownloadPolicy.canonicalKey("https://example.com:443/dl.php?file=a.mp3&utm_medium=y"),
                "https://example.com/dl.php?file=a.mp3");
        check(!DirectDownloadPolicy.canonicalKey("https://example.com/dl.php?file=a.mp3")
                .equals(DirectDownloadPolicy.canonicalKey("https://example.com/dl.php?file=b.mp3")),
                "distinct files stay distinct");

        // Titles are cleaned or rebuilt from filename hints and URL paths.
        eq(DirectDownloadPolicy.displayTitle("Download",
                "https://cdn.example.com/files/Holiday-Clip.mp4", ""), "Holiday Clip");
        eq(DirectDownloadPolicy.displayTitle("Download",
                "https://site.example/dl.php?file=song.mp3&id=4", ""), "Song");
        eq(DirectDownloadPolicy.displayTitle("Download",
                "https://site.example/get", "voice memo.m4a"), "Voice memo");
        eq(DirectDownloadPolicy.displayTitle("Download",
                "https://files.example.com/files/Epic-Trailer-4K", ""), "Epic Trailer 4K");
        eq(DirectDownloadPolicy.displayTitle("Download",
                "https://site.example/view?title=Evening%20Playlist", ""), "Evening Playlist");
        eq(DirectDownloadPolicy.displayTitle("Download",
                "https://files.example.com/download/987654321", ""), "files.example.com file");
        eq(DirectDownloadPolicy.displayTitle("Episode 4 - Finale",
                "https://cdn.example.com/files/Ep4.mp4", ""), "Episode 4 - Finale");
        eq(DirectDownloadPolicy.displayTitle("download.php",
                "https://cdn.example.com/files/Weekly-Report.pdf", ""), "Weekly Report");
        eq(DirectDownloadPolicy.displayTitle("  ",
                "https://cdn.example.com/a.pdf", ""), "A");
        check(DirectDownloadPolicy.displayTitle("x".repeat(140),
                "https://cdn.example.com/a.mp4", "").length() <= 90, "title capped");

        // Filenames and detail lines.
        eq(DirectDownloadPolicy.filenameFromUrl(
                "https://cdn.example.com/media/Holiday%20Clip.mp4?x=1"), "Holiday Clip.mp4");
        eq(DirectDownloadPolicy.filenameFromUrl(
                "https://site.example/dl.php?file=song.mp3&id=4"), "song.mp3");
        eq(DirectDownloadPolicy.filenameFromUrl("https://site.example/download"), "");
        eq(DirectDownloadPolicy.sanitizeFilename("../../evil\".mp4"), ".._.._evil_.mp4");
        eq(DirectDownloadPolicy.fileExtension("dl.php?file=song.mp3"), "mp3");
        eq(DirectDownloadPolicy.fileExtension("pdf"), "");
        eq(DirectDownloadPolicy.detailLine("https://www.example.com/files/clip.mp4", ""),
                "example.com \u00b7 clip.mp4");
        eq(DirectDownloadPolicy.hostLabel("https://www.Example.com:8443/a"), "example.com");

        System.out.println(cases + " passed");
    }
}
