package com.shorts.downloader;

import java.nio.charset.StandardCharsets;

/** Portable JVM verification: generic MIME metadata resolves to exact file categories. */
public final class DownloadFileTypeMetadataTest {
    private static int cases;

    private static void eq(String actual, String expected) {
        cases++;
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        eq(DownloadFileType.fromMetadata("application/octet-stream", "clip.mp4").category, "video");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "movie.mkv").mime, "video/x-matroska");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "song.mp3").category, "audio");
        eq(DownloadFileType.fromMetadata("", "voice.m4a").mime, "audio/mp4");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "photo.jpg").category, "image");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "anim.gif").mime, "image/gif");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "book.pdf").category, "pdf");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "novel.epub").category, "book");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "bundle.zip").category, "archive");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "app.apk").category, "app");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "notes.docx").category, "document");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "page.html").category, "webpage");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "goto.bin").category, "unknown");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "mystery.xyz").category, "unknown");
        eq(DownloadFileType.classify("application/octet-stream", "clip.mp4",
                "ID3tag".getBytes(StandardCharsets.US_ASCII), 6).category, "audio");
        System.out.println(cases + " passed");
    }
}
