package com.shorts.downloader;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

/** Offline Bible reading is isolated from the browser and the encrypted Private Vault. */
public final class BibleActivity extends Activity {
    private WebView reader;
    private static final String HOME = "https://appassets.androidplatform.net/assets/bible/index.html";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(14, 19, 29));
        getWindow().setNavigationBarColor(Color.rgb(14, 19, 29));
        reader = new WebView(this);
        reader.setBackgroundColor(Color.rgb(14, 19, 29));
        WebSettings settings = reader.getSettings();
        settings.setJavaScriptEnabled(true); // Local Bible UI only; no JavaScript bridge.
        settings.setDomStorageEnabled(true); // Bookmarks and reading progress on device.
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        reader.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                // Explicit return to the browser from both Bible home and reading detail.
                if ("shorts".equals(url.getScheme()) && "home".equals(url.getHost())) {
                    runOnUiThread(BibleActivity.this::finish);
                    return true;
                }
                if ("appassets.androidplatform.net".equals(url.getHost()) &&
                        "https".equals(url.getScheme()) && url.getPath() != null &&
                        url.getPath().startsWith("/assets/bible/")) return false;
                if (!"https".equals(url.getScheme())) return true;
                try { startActivity(new Intent(Intent.ACTION_VIEW, url)); }
                catch (ActivityNotFoundException ignored) { }
                return true;
            }
        });
        setContentView(reader);
        reader.loadUrl(HOME);
    }
    @Override public void onBackPressed() {
        // This local reader uses JS views, not browser history. Android Back exits
        // directly to the launching browser Activity instead of trapping the user.
        finish();
    }
    @Override protected void onDestroy() {
        if (reader != null) { reader.stopLoading(); reader.destroy(); reader = null; }
        super.onDestroy();
    }
}
