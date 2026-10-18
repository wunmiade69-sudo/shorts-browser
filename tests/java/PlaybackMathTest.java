package com.shorts.downloader;

public final class PlaybackMathTest {
    private static void equal(Object expected, Object actual, String message) {
        if (!expected.equals(actual)) throw new AssertionError(message + ": " + actual + " != " + expected);
    }
    public static void main(String[] args) {
        equal(10_000, PlaybackMath.seek(0, 10_000, 120_000), "forward 10s");
        equal(0, PlaybackMath.seek(2000, -10_000, 120_000), "rewind clamped to start");
        equal(120_000, PlaybackMath.seek(119_000, 10_000, 120_000), "forward clamped to end");
        equal(0, PlaybackMath.seek(0, -10_000, 0), "unknown duration");
        equal(2_147_483_600, PlaybackMath.seek(2_147_483_600, 10_000, 2_147_483_600), "overflow safe");
        equal(70_000, PlaybackMath.swipeSeek(10_000, 500f, 1000f, 180_000), "swipe forward 60 sec");
        equal(0, PlaybackMath.swipeSeek(10_000, -500f, 1000f, 180_000), "swipe rewind start");
        equal(10_000, PlaybackMath.swipeSeek(10_000, 50f, 0f, 180_000), "zero viewport");
        equal("0:00", PlaybackMath.formatTime(-500), "negative timestamps");
        equal("1:01", PlaybackMath.formatTime(61_000), "minutes");
        equal("1:02:03", PlaybackMath.formatTime(3_723_000), "hours");
        System.out.println("PASS: playback math tests (11 checks)");
    }
}
