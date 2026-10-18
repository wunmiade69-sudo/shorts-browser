package com.shorts.downloader;

import java.util.Locale;

/** Pure Java playback calculations, independently testable without an Android SDK. */
public final class PlaybackMath {
    private PlaybackMath() {}

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int seek(int positionMs, int deltaMs, int durationMs) {
        long position = (long) positionMs + deltaMs;
        long duration = Math.max(0L, durationMs);
        return (int) Math.max(0L, Math.min(duration, position));
    }

    public static int swipeSeek(int startingMs, float deltaX, float viewportWidth, int durationMs) {
        if (viewportWidth <= 0 || !Float.isFinite(deltaX)) return clamp(startingMs, 0, Math.max(0, durationMs));
        int offset = Math.round(deltaX / viewportWidth * Math.min(Math.max(0, durationMs), 120_000));
        return seek(startingMs, offset, durationMs);
    }

    public static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static String formatTime(int milliseconds) {
        int seconds = Math.max(0, milliseconds / 1000);
        int hours = seconds / 3600;
        if (hours > 0) return String.format(Locale.US, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }
}
