package com.shorts.downloader;

/** HTTP Range checks. A resumed open-ended request is complete only at the entity's final byte. */
final class ResumeRange {
    static boolean matches(long offset, int httpStatus, String contentRange) {
        if (offset <= 0) return httpStatus == 200;
        Parsed parsed = parse(contentRange);
        return httpStatus == 206 && parsed != null && parsed.start == offset
                && parsed.end >= offset && (parsed.total < 0 || parsed.total > parsed.end);
    }

    /** The service sends Range: bytes=N-, so a 206 ending before total-1 is truncated. */
    static boolean isCompleteOpenEnded(long offset, int httpStatus, String contentRange) {
        if (offset <= 0 || httpStatus != 206) return false;
        Parsed parsed = parse(contentRange);
        return parsed != null && parsed.start == offset && parsed.total >= 0
                && parsed.end == parsed.total - 1;
    }

    static long totalSize(String contentRange) {
        Parsed parsed = parse(contentRange);
        return parsed == null ? -1L : parsed.total;
    }

    /** Prefer a strong ETag; weak ETags are not valid If-Range validators. */
    static String validator(String etag, String lastModified) {
        String tag = clean(etag);
        if (!tag.isEmpty() && !tag.regionMatches(true, 0, "W/", 0, 2)) return tag;
        return clean(lastModified);
    }

    /** If a server supplies a validator on the 206 response, it must match the saved one. */
    static boolean validatorMatches(String requested, String responseEtag, String responseModified) {
        if (requested == null || requested.isEmpty()) return true;
        String response = requested.startsWith("\"")
                ? clean(responseEtag) : clean(responseModified);
        return response.isEmpty() || requested.equals(response);
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }

    private static Parsed parse(String value) {
        if (value == null || !value.startsWith("bytes ")) return null;
        int dash = value.indexOf('-', 6);
        int slash = dash < 0 ? -1 : value.indexOf('/', dash + 1);
        if (dash < 0 || slash < 0) return null;
        try {
            long start = Long.parseLong(value.substring(6, dash));
            long end = Long.parseLong(value.substring(dash + 1, slash));
            String totalText = value.substring(slash + 1).trim();
            long total = "*".equals(totalText) ? -1L : Long.parseLong(totalText);
            if (start < 0 || end < start || (total >= 0 && total <= end)) return null;
            return new Parsed(start, end, total);
        } catch (NumberFormatException e) { return null; }
    }

    private static final class Parsed {
        final long start, end, total;
        Parsed(long start, long end, long total) { this.start = start; this.end = end; this.total = total; }
    }
    private ResumeRange() { }
}
