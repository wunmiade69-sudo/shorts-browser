package com.shorts.downloader;

import android.net.Uri;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** On-device privacy rules. This class never uploads browsing data or contacts a filter server. */
public final class PrivacyProtection {
    private static final Set<String> TRACKER_DOMAINS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "google-analytics.com",
            "googletagmanager.com",
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "connect.facebook.net",
            "pixel.facebook.com",
            "analytics.tiktok.com",
            "ads-twitter.com",
            "analytics.twitter.com",
            "snap.licdn.com",
            "px.ads.linkedin.com",
            "static.hotjar.com",
            "script.hotjar.com",
            "api.segment.io",
            "cdn.segment.com",
            "api-js.mixpanel.com",
            "cdn.mxpnl.com",
            "www.clarity.ms",
            "bat.bing.com",
            "tr.snapchat.com",
            "stats.g.doubleclick.net",
            "pagead2.googlesyndication.com"
    )));

    private PrivacyProtection() { }

    public static boolean shouldBlockTracker(Uri resource, String firstPartyHost,
                                             boolean enabled, boolean mainFrame) {
        if (!enabled || mainFrame || resource == null) return false;
        String scheme = resource.getScheme();
        if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) return false;
        String host = normalizeHost(resource.getHost());
        String firstParty = normalizeHost(firstPartyHost);
        // If the top-level origin is unknown, fail open to avoid breaking early page resources.
        if (host.isEmpty() || firstParty.isEmpty() || !isTrackerHost(host)) return false;
        return !sameSite(host, firstParty);
    }

    public static boolean isTrackerHost(String hostValue) {
        String host = normalizeHost(hostValue);
        if (host.isEmpty()) return false;
        for (String domain : TRACKER_DOMAINS) {
            if (host.equals(domain) || host.endsWith("." + domain)) return true;
        }
        return false;
    }

    private static boolean sameSite(String a, String b) {
        return a.equals(b) || a.endsWith("." + b) || b.endsWith("." + a);
    }

    private static String normalizeHost(String host) {
        if (host == null) return "";
        String clean = host.trim().toLowerCase(Locale.US);
        while (clean.startsWith(".")) clean = clean.substring(1);
        while (clean.endsWith(".")) clean = clean.substring(0, clean.length() - 1);
        return clean;
    }

    /** Return a tiny empty response instead of allowing the known tracker request. */
    public static WebResourceResponse blockedResponse() {
        return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content",
                Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }
}
