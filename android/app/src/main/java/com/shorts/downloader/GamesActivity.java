package com.shorts.downloader;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.webkit.WebViewAssetLoader;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** Eight bundled games. Sandboxed local WebView: no network, sign-in or JavaScript bridge. */
public final class GamesActivity extends EdgeToEdgeActivity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String URL = "https://" + HOST + "/assets/games/index.html";
    private WebView games;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(15, 17, 21));
        getWindow().setNavigationBarColor(Color.rgb(15, 17, 21));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 17, 21));
        setContentView(root);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(12), dp(4), dp(18), dp(4));
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(37);
        back.setTextColor(Color.rgb(245, 246, 250));
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Return to Shorts Browser");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(49), dp(50)));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText("Offline Games");
        name.setTextColor(Color.rgb(245, 246, 250));
        name.setTextSize(17);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        brand.addView(name);
        TextView subtitle = new TextView(this);
        subtitle.setText("8 games · no data needed");
        subtitle.setTextSize(11);
        subtitle.setTextColor(Color.rgb(166, 174, 188));
        brand.addView(subtitle);
        toolbar.addView(brand);
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(61)));

        games = new WebView(this);
        games.setBackgroundColor(Color.rgb(15, 17, 21));
        games.setVerticalScrollBarEnabled(false);
        WebSettings settings = games.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(true);

        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        games.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Never allow a game link to open websites or other app schemes.
                return !isInternal(request.getUrl());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (isInternal(request.getUrl())) return loader.shouldInterceptRequest(request.getUrl());
                return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked",
                        java.util.Collections.emptyMap(),
                        new ByteArrayInputStream("Offline games cannot access the internet".getBytes(StandardCharsets.UTF_8)));
            }
        });
        root.addView(games, new LinearLayout.LayoutParams(-1, 0, 1));
        games.loadUrl(URL);
    }

    private boolean isInternal(android.net.Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && HOST.equals(uri.getHost())
                && uri.getPath() != null && uri.getPath().startsWith("/assets/games/");
    }

    private int dp(float d) { return (int)(d * getResources().getDisplayMetrics().density + .5f); }

    @Override public void onBackPressed() {
        if (games == null) { finish(); return; }
        games.evaluateJavascript("window.ShortsGames ? window.ShortsGames.back() : false", result -> {
            if (!"true".equals(result) && !isFinishing()) finish();
        });
    }
    @Override protected void onPause() { if (games != null) games.onPause(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); if (games != null) games.onResume(); }
    @Override protected void onDestroy() {
        if (games != null) { games.stopLoading(); games.loadUrl("about:blank"); games.destroy(); games=null; }
        super.onDestroy();
    }
}
