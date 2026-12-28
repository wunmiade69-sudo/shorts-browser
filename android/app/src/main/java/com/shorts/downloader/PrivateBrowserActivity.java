package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicReference;
import android.widget.Toast;

/** Single private tab with a separate process/WebView data directory on Android 9+. */
public final class PrivateBrowserActivity extends EdgeToEdgeActivity {
    private WebView browser;
    private EditText address;
    private static final int BG = Color.rgb(15, 17, 21);
    private static final int GOLD = Color.rgb(212, 168, 79);
    private static final String BROWSER_PREFS = "shorts_browser";
    private boolean backgroundNetworkBlocked = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT < 28) { // API 24-27 cannot isolate WebView storage safely.
            Toast.makeText(this, "Private browsing requires Android 9 or newer.", Toast.LENGTH_LONG).show();
            finish(); return;
        }
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BG);
        setContentView(screen);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(5), dp(8), dp(5));
        TextView close = new TextView(this);
        close.setText("×"); close.setTextSize(26); close.setTextColor(Color.WHITE);
        close.setGravity(Gravity.CENTER); close.setContentDescription("Close private tab");
        close.setOnClickListener(v -> confirmExit());
        bar.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(13); address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.rgb(149, 160, 176));
        address.setHint("Private search or web address");
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setSelectAllOnFocus(true);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.rgb(34, 40, 51)); inputBg.setCornerRadius(dp(12));
        address.setBackground(inputBg);
        address.setPadding(dp(10), 0, dp(10), 0);
        bar.addView(address, new LinearLayout.LayoutParams(0, dp(44), 1));
        screen.addView(bar, new LinearLayout.LayoutParams(-1, dp(56)));
        TextView warning = new TextView(this);
        warning.setText("PRIVATE TAB · History isn't saved here. Websites and your network can still see activity.");
        warning.setTextSize(11); warning.setTextColor(GOLD);
        warning.setPadding(dp(16), dp(9), dp(16), dp(9));
        screen.addView(warning);
        browser = new WebView(this);
        browser.setBackgroundColor(BG);
        // Keep the private browser seamless too: no native scroll tracks over web content.
        browser.setVerticalScrollBarEnabled(false);
        browser.setHorizontalScrollBarEnabled(false);
        browser.setScrollbarFadingEnabled(true);
        browser.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            browser.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
        }
        WebSettings settings = browser.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.setSafeBrowsingEnabled(true);
        settings.setSupportMultipleWindows(false);
        settings.setLoadsImagesAutomatically(true);
        boolean dataSaver = getSharedPreferences(BROWSER_PREFS, MODE_PRIVATE).getBoolean("data_saver_enabled", false);
        settings.setBlockNetworkImage(dataSaver);
        settings.setCacheMode(dataSaver ? WebSettings.LOAD_CACHE_ELSE_NETWORK : WebSettings.LOAD_DEFAULT);
        final AtomicReference<String> privateTopLevelHost = new AtomicReference<>("");
        browser.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                android.net.Uri page = android.net.Uri.parse(url);
                String host = page.getHost();
                privateTopLevelHost.set(host == null ? "" : host.toLowerCase(java.util.Locale.US));
            }
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view, android.webkit.WebResourceRequest request) {
                boolean shield = getSharedPreferences(BROWSER_PREFS, MODE_PRIVATE)
                        .getBoolean("tracker_blocking_enabled", true);
                if (PrivacyProtection.shouldBlockTracker(request.getUrl(), privateTopLevelHost.get(),
                        shield, request.isForMainFrame())) return PrivacyProtection.blockedResponse();
                return null;
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                runOnUiThread(() -> Toast.makeText(PrivateBrowserActivity.this,
                        "Secure connection blocked: certificate could not be verified.", Toast.LENGTH_LONG).show());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                android.net.Uri target=request.getUrl();
                String scheme=target.getScheme()==null?"":target.getScheme().toLowerCase(java.util.Locale.US);
                String host=target.getHost()==null?"":target.getHost().toLowerCase(java.util.Locale.US);
                boolean telegram=(host.equals("t.me")||host.equals("telegram.me")||host.equals("telegram.dog")||scheme.equals("tg"));
                boolean whatsapp=(host.equals("wa.me")||host.equals("api.whatsapp.com")||scheme.equals("whatsapp"));
                if (request.isForMainFrame() && (telegram || whatsapp)
                        && (request.hasGesture() || request.isRedirect() || scheme.equals("tg") || scheme.equals("whatsapp"))) {
                    String pkg=telegram?"org.telegram.messenger":"com.whatsapp";
                    new android.app.AlertDialog.Builder(PrivateBrowserActivity.this)
                        .setTitle(telegram?"Open Telegram?":"Open WhatsApp?")
                        .setMessage("Opening another app leaves private browsing. Continue?")
                        .setNegativeButton("Cancel",null)
                        .setNeutralButton(scheme.equals("https")?"Stay in browser":"Close",(dialog,which)->{
                            if(scheme.equals("https"))view.loadUrl(target.toString());
                        })
                        .setPositiveButton("Open app",(dialog,which)->{
                            try {
                                android.content.Intent open=new android.content.Intent(android.content.Intent.ACTION_VIEW,target);
                                open.addCategory(android.content.Intent.CATEGORY_BROWSABLE);open.setPackage(pkg);
                                startActivity(open);
                            } catch(Exception e){android.widget.Toast.makeText(PrivateBrowserActivity.this,"Matching app not found",android.widget.Toast.LENGTH_SHORT).show();}
                        }).show();
                    return true;
                }
                if(scheme.equals("intent")) return true; // Never execute raw intent:// commands in private mode.
                return !"https".equals(scheme) && !"http".equals(scheme);
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (!address.hasFocus()) address.setText(url);
            }
            @Override public boolean onRenderProcessGone(WebView view,
                    android.webkit.RenderProcessGoneDetail detail) {
                // Never revive or persist a private session after its renderer exits.
                // Remove and destroy the dead WebView, then let onDestroy clear its data.
                if (browser == view) browser = null;
                try {
                    android.view.ViewParent parent = view.getParent();
                    if (parent instanceof android.view.ViewGroup)
                        ((android.view.ViewGroup) parent).removeView(view);
                } catch (Exception ignored) { }
                try { view.destroy(); } catch (Exception ignored) { }
                Toast.makeText(PrivateBrowserActivity.this,
                        "The private tab stopped unexpectedly. Its session has been closed.",
                        Toast.LENGTH_LONG).show();
                finish();
                return true;
            }
        });
        browser.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override public void onPermissionRequest(android.webkit.PermissionRequest request) { request.deny(); }
            @Override public void onGeolocationPermissionsShowPrompt(String origin,
                    android.webkit.GeolocationPermissions.Callback callback) { callback.invoke(origin, false, false); }
        });
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false);
        browser.clearHistory();
        screen.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1));
        address.setOnEditorActionListener((v, id, event) -> {
            if (id == EditorInfo.IME_ACTION_GO || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                navigate(); return true;
            }
            return false;
        });
        browser.loadUrl("https://www.google.com/");
    }

    @Override protected void onPause() {
        if (browser != null) {
            boolean batterySaver = getSharedPreferences(BROWSER_PREFS, MODE_PRIVATE).getBoolean("battery_saver_enabled", false);
            if (batterySaver && Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                try { browser.evaluateJavascript("(function(){document.querySelectorAll('audio,video').forEach(function(m){try{m.pause();}catch(e){}});})()", null); }
                catch (Exception ignored) { }
            }
            boolean restrictNetwork = getSharedPreferences(BROWSER_PREFS, MODE_PRIVATE).getBoolean("pause_background_network", false);
            if (restrictNetwork) {
                try { browser.getSettings().setBlockNetworkLoads(true); backgroundNetworkBlocked = true; }
                catch (SecurityException ignored) { }
            }
            browser.onPause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (browser != null) {
            browser.onResume();
            if (backgroundNetworkBlocked) {
                try { browser.getSettings().setBlockNetworkLoads(false); }
                catch (SecurityException ignored) { }
                backgroundNetworkBlocked = false;
                // Do not silently reload: the page may contain an unsent form or a submitted action.
                new AlertDialog.Builder(this).setTitle("Resume page network requests?")
                        .setMessage("This private page was restricted in the background. Reloading may discard unsent form entries or repeat a website action. Reload only when it is safe.")
                        .setNegativeButton("Keep page", null)
                        .setPositiveButton("Reload page", (dialog, which) -> { if (browser != null) browser.reload(); })
                        .show();
            }
        }
    }

    private void navigate() {
        String raw = address.getText().toString().trim();
        if (raw.isEmpty()) return;
        String url;
        if (raw.startsWith("https://") || raw.startsWith("http://")) url = raw;
        else if (!raw.contains(" ") && raw.matches("(?i)^[a-z0-9-]+(\\.[a-z0-9-]+)+(?:/.*)?$")) url = "https://" + raw;
        else url = "https://www.google.com/search?q=" + Uri.encode(raw);
        try {
            Uri parsed = Uri.parse(url);
            if (parsed.getHost() == null || parsed.getHost().isEmpty()) throw new IllegalArgumentException("No host");
            browser.loadUrl(url);
            address.clearFocus();
        } catch (Exception e) { Toast.makeText(this, "Enter a valid search or website.", Toast.LENGTH_SHORT).show(); }
    }

    private void confirmExit() {
        new AlertDialog.Builder(this).setTitle("Close private tab?")
                .setMessage("This private session will end. Downloaded files, if any, are not automatically deleted.")
                .setNegativeButton("Stay", null)
                .setPositiveButton("Close tab", (d, w) -> finish()).show();
    }
    @Override public void onBackPressed() {
        if (browser != null && browser.canGoBack()) browser.goBack();
        else confirmExit();
    }
    @Override protected void onDestroy() {
        if (browser != null) {
            browser.stopLoading();
            browser.loadUrl("about:blank");
            browser.clearHistory();
            browser.clearCache(true);
            browser.removeAllViews();
            browser.destroy(); browser = null;
        }
        // This process uses its own WebView data directory on Android 9+.
        if (Build.VERSION.SDK_INT >= 28) {
            CookieManager.getInstance().removeAllCookies(null);
            WebStorage.getInstance().deleteAllData();
        }
        super.onDestroy();
    }
    private int dp(float amount) { return Math.round(amount * getResources().getDisplayMetrics().density); }
}
