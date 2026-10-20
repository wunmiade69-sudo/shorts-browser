package com.shorts.downloader;

import java.nio.charset.StandardCharsets;

/** Portable JVM verification: content signatures override misleading .bin extensions. */
public final class DownloadFileTypeTest {
    private static int cases;
    private static void eq(String actual, String expected) {
        cases++;
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }
    private static DownloadFileType.Kind kind(String name, String mime, byte[] bytes) {
        return DownloadFileType.classify(mime, name, bytes, bytes.length);
    }
    public static void main(String[] args) {
        byte[] mp4 = {0,0,0,24,'f','t','y','p','i','s','o','m'};
        eq(kind("goto.bin", "application/octet-stream", mp4).mime, "video/mp4");
        eq(kind("goto.bin", "application/octet-stream", mp4).label, "VIDEO · MP4");
        eq(kind("goto.bin", "application/octet-stream", "ID3version".getBytes(StandardCharsets.US_ASCII)).mime, "audio/mpeg");
        eq(kind("goto.bin", "application/octet-stream", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)).mime, "application/pdf");
        eq(kind("goto.bin", "application/octet-stream", "<!doctype html><html>".getBytes(StandardCharsets.US_ASCII)).mime, "text/html");
        eq(kind("goto.bin", "application/octet-stream", new byte[]{0,1,2,3}).mime, "application/octet-stream");
        eq(DownloadFileType.fromMetadata("audio/mpeg", "gotobin").label, "AUDIO");
        eq(DownloadFileType.fromMetadata("application/octet-stream", "goto.bin").label, "UNKNOWN · .bin file");
        eq(kind("weird.pdf", "application/pdf", "<html>invalid".getBytes(StandardCharsets.US_ASCII)).mime, "text/html");
        eq(kind("goto.bin", "application/octet-stream", new byte[]{'P','K',3,4,0,0}).mime, "application/zip");
        eq(kind("novel.epub", "application/octet-stream", new byte[]{'P','K',3,4,0,0}).mime, "application/epub+zip");
        eq(kind("download.bin", "application/epub+zip", new byte[]{'P','K',3,4,0,0}).label, "BOOK · EPUB");
        System.out.println(cases + " passed");
    }
}
