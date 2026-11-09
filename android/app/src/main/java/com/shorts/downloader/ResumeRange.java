package com.shorts.downloader;

/** No guessed byte offsets. An HTTP Range response is usable only at the requested start. */
final class ResumeRange {
    static boolean matches(long offset, int httpStatus, String contentRange) {
        if (offset <= 0) return httpStatus == 200;
        if (httpStatus != 206 || contentRange == null) return false;
        String prefix = "bytes " + offset + "-";
        if (!contentRange.startsWith(prefix)) return false;
        int slash = contentRange.indexOf('/');
        int dash = contentRange.indexOf('-');
        if (slash < 0 || dash < 0 || dash >= slash) return false;
        try {
            long end = Long.parseLong(contentRange.substring(dash + 1, slash));
            if (end < offset) return false;
            String total = contentRange.substring(slash + 1);
            return "*".equals(total) || Long.parseLong(total) > end;
        } catch (NumberFormatException e) { return false; }
    }
    private ResumeRange() { }
}
