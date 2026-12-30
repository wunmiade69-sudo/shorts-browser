package com.shorts.downloader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.CheckBox;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ProgressBar;

import androidx.webkit.WebViewAssetLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Standalone Android browser shell. The home page is bundled in the APK, so the browser
 * no longer needs a Python server or the old short-link/media-extractor workflow.
 */
public class MainActivity extends EdgeToEdgeActivity {
    private static final String PREFS = "shorts_browser";
    private static final String KEY_ENGINE = "search_engine";
    private static final String KEY_BOOKMARKS = "browser_bookmarks_json";
    private static final String KEY_HISTORY = "browser_history_json";
    private static final String KEY_DESKTOP = "desktop_mode";
    private static final String KEY_DATA_SAVER = "data_saver_enabled";
    private static final String KEY_BATTERY_SAVER = "battery_saver_enabled";
    private static final String KEY_BACKGROUND_NETWORK = "pause_background_network";
    private static final String KEY_BLOCK_THIRD_PARTY = "block_third_party_cookies";
    private static final String KEY_TRACKER_SHIELD = "tracker_blocking_enabled";
    private static final String KEY_TABS = "browser_open_tabs_v2";
    private static final String KEY_ACTIVE_TAB = "browser_active_tab_v2";
    private static final String APP_ASSET_ORIGIN = "https://appassets.androidplatform.net";
    private static final String HOME_URL = APP_ASSET_ORIGIN + "/assets/browser.html";
    private static final int MAX_SAVED_PAGES = 120;
    private static final int MAX_TABS = 12;
    private static final int REQ_WRITE_STORAGE = 31;
    private static final int REQ_NOTIFICATIONS = 32;
    private static final AtomicInteger DOWNLOAD_SERIAL = new AtomicInteger();

    // User-triggered, on-device article extraction. Shadow DOM keeps the site DOM intact.
    private static final String READER_MODE_SCRIPT = """
            (function () {
              try {
                var hostId = '__shorts_reader_host';
                var previous = document.getElementById(hostId);
                if (previous) { previous.remove(); return 'disabled'; }
                var candidates = Array.from(document.querySelectorAll(
                  'article, main, [role="main"], [itemprop="articleBody"], .article-content, .post-content, .entry-content'
                ));
                function score(node) {
                  var text = (node.innerText || node.textContent || '').trim();
                  return text.length + node.querySelectorAll('p').length * 150;
                }
                candidates.sort(function (a, b) { return score(b) - score(a); });
                var root = candidates.length && score(candidates[0]) >= 280 ? candidates[0] : document.body;
                if (!root) return 'unavailable';
                var titleNode = document.querySelector('h1');
                var title = ((titleNode && titleNode.innerText) || document.title || 'Reader view').trim().slice(0, 180);
                var sourceBlocks = Array.from(root.querySelectorAll('h1,h2,h3,p,blockquote,li')).slice(0, 240);
                var blocks = [];
                var wordCount = 0;
                sourceBlocks.forEach(function (node) {
                  if (node.closest('nav,header,footer,aside,[role="navigation"],[aria-hidden="true"]')) return;
                  var tag = node.tagName.toLowerCase();
                  if (tag === 'blockquote' && node.querySelector('p,h1,h2,h3')) return;
                  if (tag === 'li' && node.querySelector('p,h1,h2,h3,blockquote')) return;
                  var text = (node.innerText || node.textContent || '').replace(/\\s+/g, ' ').trim();
                  if (!text || (text.length < 28 && !/^h[1-3]$/.test(tag))) return;
                  if (node.getClientRects && node.getClientRects().length === 0) return;
                  blocks.push({tag: tag, text: text.slice(0, 12000)});
                  wordCount += text.split(/\\s+/).filter(Boolean).length;
                });
                if (wordCount < 45 || blocks.length < 2) return 'unavailable';
                var host = document.createElement('div'); host.id = hostId;
                var shadow = host.attachShadow({mode: 'open'});
                var style = document.createElement('style');
                style.textContent = `
                  :host{all:initial;position:fixed;inset:0;z-index:2147483647;display:block;color-scheme:dark}
                  *{box-sizing:border-box}
                  .screen{position:absolute;inset:0;overflow-y:auto;overscroll-behavior:contain;background:#101216;color:#edf0f6;font:16px/1.78 system-ui,-apple-system,Roboto,sans-serif}
                  .top{position:sticky;top:0;z-index:2;display:flex;align-items:center;gap:8px;padding:calc(env(safe-area-inset-top) + 10px) 16px 10px;background:rgba(16,18,22,.96);border-bottom:1px solid #292e38;backdrop-filter:blur(12px)}
                  .brand{flex:1;min-width:0;font-size:12px;font-weight:700;letter-spacing:.08em;color:#d6b56f}
                  button{font:600 13px system-ui;border:1px solid #353c48;border-radius:10px;background:#20252e;color:#f2f3f6;padding:8px 10px;min-height:36px}
                  .paper{max-width:760px;margin:0 auto;padding:34px 24px calc(56px + env(safe-area-inset-bottom))}
                  h1{font-size:clamp(27px,7vw,38px);line-height:1.22;letter-spacing:-.035em;margin:0 0 14px;color:inherit}
                  .meta{font-size:12px;color:#a7afbd;margin:0 0 24px}
                  .body{font-size:var(--reader-size,18px);line-height:1.8;overflow-wrap:anywhere}
                  .body p{margin:0 0 1.25em}.body h2{font-size:1.35em;line-height:1.3;margin:1.8em 0 .7em}.body h3{font-size:1.12em;margin:1.5em 0 .6em}
                  .body blockquote{border-left:3px solid #d6b56f;margin:1.2em 0;padding:.2em 0 .2em 1em;color:#cbd1dc}
                  .body li{margin:.45em 0}.body li::marker{color:#d6b56f}
                  .screen.light{background:#fbfaf7;color:#20242b;color-scheme:light}.screen.light .top{background:rgba(251,250,247,.96);border-color:#e7e3da}.screen.light button{background:#fff;border-color:#ded9ce;color:#242830}.screen.light .meta{color:#666d78}.screen.light .body blockquote{color:#414957}
                  @media(min-width:600px){.paper{padding-left:38px;padding-right:38px}}
                `;
                shadow.appendChild(style);
                var screen = document.createElement('div'); screen.className = 'screen';
                var top = document.createElement('div'); top.className = 'top';
                var brand = document.createElement('span'); brand.className = 'brand'; brand.textContent = 'SHORTS READER'; top.appendChild(brand);
                var paper = document.createElement('main'); paper.className = 'paper';
                function control(label, titleText, action) { var b=document.createElement('button');b.type='button';b.textContent=label;b.setAttribute('aria-label',titleText);b.addEventListener('click',action);top.appendChild(b); }
                control('A−','Decrease text size',function(){var n=parseInt(getComputedStyle(paper).getPropertyValue('--reader-size'))||18;paper.style.setProperty('--reader-size',Math.max(15,n-1)+'px');});
                control('A+','Increase text size',function(){var n=parseInt(getComputedStyle(paper).getPropertyValue('--reader-size'))||18;paper.style.setProperty('--reader-size',Math.min(26,n+1)+'px');});
                control('Theme','Switch reading theme',function(){screen.classList.toggle('light');});
                control('Close','Close Reader mode',function(){host.remove();});
                screen.appendChild(top);
                var heading = document.createElement('h1'); heading.textContent = title; paper.appendChild(heading);
                var meta = document.createElement('p'); meta.className = 'meta';
                meta.textContent = wordCount.toLocaleString() + ' words · ' + Math.max(1,Math.ceil(wordCount/220)) + ' min read · ' + location.hostname;
                paper.appendChild(meta);
                var body = document.createElement('div'); body.className = 'body';
                blocks.forEach(function (block) {
                  var tag = /^h[1-3]$/.test(block.tag) ? block.tag : (block.tag === 'blockquote' ? 'blockquote' : (block.tag === 'li' ? 'p' : 'p'));
                  if (tag === 'h1' && block.text.toLowerCase() === title.toLowerCase()) return;
                  var element = document.createElement(tag); element.textContent = block.text; body.appendChild(element);
                });
                paper.appendChild(body); screen.appendChild(paper); shadow.appendChild(screen);
                document.documentElement.appendChild(host);
                return 'enabled';
              } catch (_) { return 'error'; }
            })();
            """;

    private WebViewAssetLoader assetLoader;
    private WebView webView;
    private LinearLayout browserBar;
    private LinearLayout navigationHost;
    // Settings lives in a trusted local WebView panel, but is not a browser page.
    private final java.util.WeakHashMap<WebView, Boolean> settingsOpenInTabs = new java.util.WeakHashMap<>();
    private LinearLayout webContainer;
    private ProgressBar pageLoadingIndicator;
    private EditText addressInput;
    private TextView tabCountBadge;
    private final ArrayList<WebView> webTabs = new ArrayList<>();
    private final ConcurrentHashMap<WebView, String> topLevelHosts = new ConcurrentHashMap<>();
    private final AtomicInteger blockedTrackerRequests = new AtomicInteger();
    // Reloading a saved open tab on app startup is session restoration, not a new visit.
    // Without this guard onPageFinished repopulates a history the user already cleared.
    // Saved tabs are opened one at a time: only the active tab loads at startup; the rest wait here
    // until selected, so a restart does not spin up up to 12 pages at once on a low-memory phone.
    private final java.util.Map<WebView, String> deferredTabUrls = new java.util.WeakHashMap<>();
    private boolean restoringTabs;
    private final java.util.Set<WebView> suppressRestoredTabHistory =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final java.util.Set<WebView> loadingTabs =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final java.util.Set<WebView> backgroundNetworkRestrictedTabs =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final ArrayList<String> tabLabels = new ArrayList<>();
    /** Last picture of each tab, taken while it was visible. Hidden WebViews cannot be drawn reliably. */
    private final java.util.WeakHashMap<WebView, Bitmap> tabPreviews = new java.util.WeakHashMap<>();
    private final java.util.Set<WebView> readerModeTabs =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private int activeTabIndex = 0;
    private View fullScreenView;
    private WebChromeClient.CustomViewCallback fullScreenCallback;
    private FrameLayout fullScreenContainer;
    private int previousSystemUiVisibility = 0;
    private int previousOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private boolean desktopMode = false;
    private boolean searchScreenVisible = false;
    private OnBackInvokedCallback systemBackCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(15, 17, 21));
        getWindow().setNavigationBarColor(Color.rgb(15, 17, 21));
        assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        desktopMode = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESKTOP, false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 17, 21));
        setContentView(root);

        browserBar = new LinearLayout(this);
        browserBar.setOrientation(LinearLayout.HORIZONTAL);
        browserBar.setGravity(Gravity.CENTER_VERTICAL);
        browserBar.setPadding(dp(4), dp(3), dp(4), dp(3));
        browserBar.setBackgroundColor(Color.rgb(23, 27, 34));
        // Keep a readable address bar on narrow phones. Navigation gets its own
        // compact upper strip instead of squeezing six icons and URL into one row.
        boolean narrow = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density < 420f;
        LinearLayout navStrip = new LinearLayout(this);
        navStrip.setGravity(Gravity.CENTER);
        navStrip.setBackgroundColor(Color.rgb(23, 27, 34));
        navigationHost = narrow ? navStrip : browserBar;
        navStrip.setVisibility(View.GONE);
        root.addView(navStrip, new LinearLayout.LayoutParams(-1, dp(48)));
        browserBar.setVisibility(View.GONE);
        root.addView(browserBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        // Thin native progress line: visible during network navigation and refresh.
        pageLoadingIndicator = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pageLoadingIndicator.setIndeterminate(true);
        pageLoadingIndicator.setIndeterminateTintList(ColorStateList.valueOf(Color.rgb(221, 176, 83)));
        pageLoadingIndicator.setVisibility(View.GONE);
        root.addView(pageLoadingIndicator, new LinearLayout.LayoutParams(-1, dp(3)));

        // Always-visible browser navigation, including on narrower phones.
        addBrowserButton(navigationHost, R.drawable.ic_nav_back, "Back", false,
                () -> { if (webView != null && webView.canGoBack()) webView.goBack(); });
        addBrowserButton(navigationHost, R.drawable.ic_nav_home, "Browser home", false, this::goHome);
        addBrowserButton(navigationHost, R.drawable.ic_nav_forward, "Forward", false,
                () -> { if (webView != null && webView.canGoForward()) webView.goForward(); });

        addressInput = new EditText(this);
        addressInput.setSingleLine(true);
        addressInput.setTextSize(15);
        addressInput.setMinHeight(dp(48));
        addressInput.setTextColor(Color.rgb(237, 240, 247));
        addressInput.setHintTextColor(Color.rgb(143, 153, 171));
        addressInput.setHint("Search or enter website");
        addressInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        addressInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        addressInput.setSelectAllOnFocus(true);
        addressInput.setPadding(dp(10), 0, dp(6), 0);
        GradientDrawable addressBackground = new GradientDrawable();
        addressBackground.setColor(Color.rgb(34, 40, 51));
        addressBackground.setCornerRadius(dp(13));
        addressBackground.setStroke(dp(1), Color.rgb(48, 55, 70));
        addressInput.setBackground(addressBackground);
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(0, -2, 1f);
        addressParams.setMargins(dp(2), 0, dp(2), 0);
        browserBar.addView(addressInput, addressParams);
        addressInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                navigateAddress();
                return true;
            }
            return false;
        });
        addBrowserButton(R.drawable.ic_nav_download, "Find direct page downloads", true, this::showPageDownloads);
        addTabCountButton(navigationHost);
        addBrowserButton(R.drawable.ic_nav_menu, "Browser menu", false, this::showBrowserMenu);
        // The activity survives rotation and split-screen resizing. Move only the
        // navigation buttons so the live address field and WebViews retain focus.
        root.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            int available = r - l - view.getPaddingLeft() - view.getPaddingRight();
            boolean split = available < dp(456);
            if (available <= 0 || split == (navigationHost == navStrip)) return;
            if (split) {
                navigationHost = navStrip;
                for (int i = 0; i < 3; i++) moveNavItem(browserBar, 0, navStrip, i);
                moveNavItem(browserBar, 2, navStrip, 3);
                navStrip.setVisibility(browserBar.getVisibility());
            } else {
                navigationHost = browserBar;
                for (int i = 0; i < 3; i++) moveNavItem(navStrip, 0, browserBar, i);
                moveNavItem(navStrip, 0, browserBar, 5);
                navStrip.setVisibility(View.GONE);
            }
        });

        webContainer = new LinearLayout(this);
        webContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(webContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = createConfiguredWebView();
        webContainer.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        webTabs.add(webView);
        tabLabels.add("Shorts Browser");
        restoreSavedTabs();
        updateTabCountBadge();
        // A link selected in another Android app takes priority over restored tabs.
        openExternalWebIntent(getIntent());
        showPreviousCrashReport();

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE_STORAGE);
        }
    }

    /** Shows the previous crash/ANR (if any) so the cause can be copied and reported. Stays on this phone. */
    private void showPreviousCrashReport() {
        final String report = CrashReport.pending(this);
        if (report == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("Shorts Browser closed unexpectedly");
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        TextView body = new TextView(this);
        body.setText("This report stays on your phone. Tap Copy and send it to the developer so the problem can be fixed.\n\n" + report);
        body.setTextSize(11);
        body.setTextIsSelectable(true);
        body.setPadding(dp(18), dp(10), dp(18), dp(10));
        scroll.addView(body);
        builder.setView(scroll)
                .setPositiveButton("Copy", (d, w) -> {
                    android.content.ClipboardManager clip = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clip != null) clip.setPrimaryClip(android.content.ClipData.newPlainText("Shorts Browser crash report", report));
                    toast("Crash report copied.");
                    CrashReport.clear(this);
                })
                .setNegativeButton("Dismiss", (d, w) -> CrashReport.clear(this))
                .setOnCancelListener(d -> CrashReport.clear(this))
                .show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openExternalWebIntent(intent);
    }

    /** Only HTTP(S) links received from Android's chooser/default-browser role.
     * Reject internal/file schemes and URLs containing userinfo credentials. */
    private void openExternalWebIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return;
        Uri incoming = intent.getData();
        if (!isHttpPage(incoming) || incoming == null || incoming.getUserInfo() != null
                || isTrustedAppPage(incoming.toString())) return;
        if (incoming.toString().length() > 8192) return;
        if (webView == null) return;
        settingsOpenInTabs.remove(webView);
        setBrowserChromeVisible(true);
        if(knownAppDomain(incoming)){offerExternalApp(incoming,webView);return;}
        webView.loadUrl(incoming.toString());
    }

    /** Ask Android to select a default browser; never change the choice silently. */
    private void requestDefaultBrowser() {
        if (Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager roles = getSystemService(android.app.role.RoleManager.class);
            if (roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)) {
                if (roles.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)) {
                    toast("Shorts Browser is already your default browser.");
                    return;
                }
                try {
                    startActivityForResult(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER), 214);
                    return;
                } catch (Exception ignored) { }
            }
        }
        // Older phones: give the user Android's browser preferences screen.
        try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); }
        catch (Exception problem) { toast("Open Android Settings, then Apps → Default apps → Browser."); }
    }

    /** WebView gesture fallback for network errors. No extra SDK dependency. */
    private void installWebPullToRefresh(WebView page) {
        final float[] startX = {0f}, startY = {0f};
        final boolean[] eligible = {false};
        final long[] lastRefresh = {0L};
        page.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX[0] = event.getX();
                    startY[0] = event.getY();
                    Uri target = safeUri(page.getUrl());
                    eligible[0] = page.getScrollY() <= dp(3) && target != null
                            && isHttpPage(target) && !isTrustedAppPage(target.toString());
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    eligible[0] = false;
                    break;
                case MotionEvent.ACTION_UP:
                    if (eligible[0] && page == webView && fullScreenView == null) {
                        float dx = event.getX() - startX[0];
                        float dy = event.getY() - startY[0];
                        long now = android.os.SystemClock.elapsedRealtime();
                        if (dy > dp(105) && Math.abs(dx) < dy * .55f
                                && page.getScrollY() <= dp(3) && now - lastRefresh[0] > 1200L) {
                            lastRefresh[0] = now;
                            page.reload();
                            toast("Refreshing page…");
                            return true;
                        }
                    }
                    eligible[0] = false;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    eligible[0] = false;
                    break;
                default: break;
            }
            return false;
        });
    }

    private WebView createConfiguredWebView() {
        WebView view = new WebView(this);
        view.setBackgroundColor(Color.rgb(15, 17, 21));
        // The app shell is designed as a seamless page; never draw side/bottom scroll tracks over it.
        view.setVerticalScrollBarEnabled(false);
        view.setHorizontalScrollBarEnabled(false);
        view.setScrollbarFadingEnabled(true);
        view.setOverScrollMode(View.OVER_SCROLL_NEVER);
        // A visible tab gets important renderer priority; Android may reclaim an inactive
        // tab renderer under memory pressure. v9.5.51 recovery recreates it if selected later.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
        }
        // Block cross-site cookies by default; website sign-in can require the opt-out.
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, !blockThirdPartyCookies());
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setLoadsImagesAutomatically(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.setSafeBrowsingEnabled(true);
        // Websites never get device location or recording permission automatically.
        settings.setGeolocationEnabled(false);
        applyUserAgent(settings);
        applyDataSaverSettings(settings);

        view.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View customView, CustomViewCallback callback) {
                showFullScreenVideo(customView, callback);
            }
            @Override public void onHideCustomView() { hideFullScreenVideo(); }
            @Override public void onPermissionRequest(android.webkit.PermissionRequest request) {
                request.deny();
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin, android.webkit.GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }
            @Override public boolean onCreateWindow(WebView source, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (!isUserGesture || webTabs.size() >= MAX_TABS) {
                    if (webTabs.size() >= MAX_TABS) toast("You have 12 tabs open. Close one first.");
                    return false;
                }
                WebView popup = createBlankBrowserTab();
                if (popup == null || !(resultMsg.obj instanceof WebView.WebViewTransport)) return false;
                ((WebView.WebViewTransport) resultMsg.obj).setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }
            @Override public void onReceivedTitle(WebView source, String title) {
                updateTabLabel(source);
            }
        });

        // Downward pull at the top of a real web page reloads it. Browser home,
        // Settings, horizontal gestures, and ordinary page scrolling are untouched.
        installWebPullToRefresh(view);
        view.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView source, String url, Bitmap favicon) {
                Uri pageOrigin = safeUri(url);
                if (pageOrigin != null && isHttpPage(pageOrigin) && pageOrigin.getHost() != null)
                    topLevelHosts.put(source, pageOrigin.getHost().toLowerCase(java.util.Locale.US));
                else topLevelHosts.remove(source);
                // A new document replaces any temporary Reader overlay from the previous page.
                readerModeTabs.remove(source);
                loadingTabs.add(source);
                if (source == webView && pageLoadingIndicator != null)
                    pageLoadingIndicator.setVisibility(View.VISIBLE);
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView source, WebResourceRequest request) {
                WebResourceResponse appAsset = assetLoader.shouldInterceptRequest(request.getUrl());
                if (appAsset != null) return appAsset;
                boolean shield = getSharedPreferences(PREFS, MODE_PRIVATE)
                        .getBoolean(KEY_TRACKER_SHIELD, true);
                if (PrivacyProtection.shouldBlockTracker(request.getUrl(), topLevelHosts.get(source),
                        shield, request.isForMainFrame())) {
                    blockedTrackerRequests.incrementAndGet();
                    return PrivacyProtection.blockedResponse();
                }
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView source, WebResourceRequest request) {
                Uri target = request.getUrl();
                String scheme = lower(target.getScheme());
                if ("shorts".equals(scheme)) {
                    if (isTrustedAppPage(source.getUrl())) handleBrowserCommand(target);
                    else toast("That app action is only available from Shorts Browser pages.");
                    return true;
                }
                if ("mailto".equals(scheme) || "tel".equals(scheme)) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, target)); }
                    catch (Exception ignored) { toast("No installed app can open that link."); }
                    return true;
                }
                if ("file".equals(scheme) || "content".equals(scheme)) return true;
                if (request.isForMainFrame() && "intent".equals(scheme)) {
                    openSafeIntentRedirect(source, target);
                    return true;
                }
                if (request.isForMainFrame() && ("tg".equals(scheme)
                        || "whatsapp".equals(scheme) || "market".equals(scheme))) {
                    offerExternalApp(target, null);
                    return true;
                }
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    // Android WebView does not launch external apps on its own.
                    // Offer the corresponding installed app only for recognized
                    // links, never for arbitrary cross-site redirect schemes.
                    if (request.isForMainFrame() && knownAppDomain(target)
                            && (request.hasGesture() || request.isRedirect())) {
                        offerExternalApp(target, source);
                        return true;
                    }
                    if (source == webView && !isTrustedAppPage(target.toString())) {
                        settingsOpenInTabs.remove(source);
                        setSearchScreenVisible(false);
                        setBrowserChromeVisible(true);
                    }
                    if (source == webView) updateBrowserBar(target);
                    return false;
                }
                return true;
            }
            @Override public void onPageFinished(WebView source, String url) {
                super.onPageFinished(source, url);
                if (source == webView && pageLoadingIndicator != null)
                    pageLoadingIndicator.setVisibility(View.GONE);
                updateTabLabel(source);
                saveTabSessions();
                loadingTabs.remove(source);
                Uri uri = safeUri(url);
                if (uri == null) return;
                if (source == webView) {
                    settingsOpenInTabs.remove(source);
                    boolean appPage = isTrustedAppPage(url);
                    setBrowserChromeVisible(!appPage);
                    setSearchScreenVisible(appPage && "search".equals(uri.getFragment()));
                    updateBrowserBar(uri);
                    updateSystemBackCallback();
                }
                if (isHttpPage(uri) && !isTrustedAppPage(url)) {
                    // A restored tab is just being reopened. Do not turn saved open-tab URLs
                    // back into browsing history after the user cleared it.
                    if (!suppressRestoredTabHistory.remove(source)) addBrowserHistory(source, url);
                }
                if (isTrustedAppPage(url)) {
                    syncRecentSitesToHome(source);
                    source.evaluateJavascript("if(window.ShortsBrowser){window.ShortsBrowser.setNativeCookiePolicy("
                            + (blockThirdPartyCookies() ? "true" : "false") + ");window.ShortsBrowser.setNativeDownloadPolicy("
                            + (DownloadPolicy.wifiOnly(MainActivity.this) ? "true" : "false")
                            + ");window.ShortsBrowser.setNativeTrackerPolicy("
                            + (trackerShieldEnabled() ? "true" : "false") + ","
                            + blockedTrackerRequests.get() + ");}", null);
                }
            }
            @Override public void onReceivedError(WebView source, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    loadingTabs.remove(source);
                    suppressRestoredTabHistory.remove(source);
                    if (source == webView && pageLoadingIndicator != null)
                        pageLoadingIndicator.setVisibility(View.GONE);
                    toast("Can't load page. Reconnect, then pull down to retry.");
                }
            }
            @Override public boolean onRenderProcessGone(WebView source,
                    android.webkit.RenderProcessGoneDetail detail) {
                // Android requires the affected WebView to be removed and destroyed.
                // Recreate it in the same tab slot so the rest of the session survives.
                recoverRendererTab(source, detail != null && detail.didCrash());
                return true;
            }
            @Override public void onReceivedSslError(WebView source, SslErrorHandler handler, SslError error) {
                // Never offer a user-facing bypass for an invalid certificate.
                handler.cancel();
                if (source == webView) toast("Secure connection blocked: the site's certificate could not be verified.");
            }
        });

        view.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            Uri candidate = safeUri(url);
            if (!isHttpPage(candidate)) { toast("This website did not provide a direct download URL."); return; }
            String label = URLUtil.guessFileName(url, contentDisposition, mimeType);
            new AlertDialog.Builder(this).setTitle("Download file?")
                    .setMessage(label)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Download", (dialog, which) ->
                            enqueueBrowserDownload(url, userAgent, contentDisposition, mimeType)).show();
        });
        return view;
    }

    /** Recover one tab after Android reports that its WebView renderer has exited. */
    private void recoverRendererTab(WebView crashed, boolean didCrash) {
        int index = webTabs.indexOf(crashed);
        if (index < 0 || webContainer == null || isFinishing()) {
            // A tab may have been closed or its Activity may be finishing while
            // the renderer callback was queued. The dead WebView must still die.
            try { crashed.destroy(); } catch (Exception ignored) { }
            return;
        }

        String resumeUrl = null;
        try { resumeUrl = crashed.getUrl(); } catch (Exception ignored) { }
        if (resumeUrl == null || resumeUrl.isEmpty()) resumeUrl = deferredTabUrls.get(crashed);
        Uri resumeUri = safeUri(resumeUrl);
        if (!isHttpPage(resumeUri) || resumeUrl == null || resumeUrl.length() > 2048
                || resumeUri.getUserInfo() != null) resumeUrl = HOME_URL;

        boolean wasActive = crashed == webView || index == activeTabIndex;
        if (wasActive && fullScreenView != null) hideFullScreenVideo();
        ViewGroup.LayoutParams oldParams = crashed.getLayoutParams();

        // Remove stale WebView references before destruction; keep the tab's position and label.
        webContainer.removeView(crashed);
        WebView replacement = createConfiguredWebView();
        replacement.setVisibility(wasActive ? View.VISIBLE : View.GONE);
        if (oldParams != null) webContainer.addView(replacement, index, oldParams);
        else webContainer.addView(replacement, index, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        webTabs.set(index, replacement);

        tabPreviews.remove(crashed);
        topLevelHosts.remove(crashed);
        backgroundNetworkRestrictedTabs.remove(crashed);
        settingsOpenInTabs.remove(crashed);
        deferredTabUrls.remove(crashed);
        suppressRestoredTabHistory.remove(crashed);
        loadingTabs.remove(crashed);
        readerModeTabs.remove(crashed);
        deferredTabUrls.put(replacement, resumeUrl);
        Uri replacementUri = safeUri(resumeUrl);
        if (replacementUri != null && replacementUri.getHost() != null)
            topLevelHosts.put(replacement, replacementUri.getHost().toLowerCase(java.util.Locale.US));
        try { crashed.destroy(); } catch (Exception ignored) { }

        if (wasActive) {
            activeTabIndex = index;
            webView = replacement;
            replacement.onResume();
            if (pageLoadingIndicator != null) pageLoadingIndicator.setVisibility(View.VISIBLE);
        } else {
            replacement.onPause();
        }
        if (wasActive) {
            // Load only the affected tab. Other tabs remain untouched and keep their state.
            loadDeferredTab(replacement);
            boolean appPage = isTrustedAppPage(resumeUrl);
            Uri activeUri = safeUri(resumeUrl);
            setBrowserChromeVisible(!appPage);
            setSearchScreenVisible(appPage && activeUri != null
                    && "search".equals(activeUri.getFragment()));
            updateBrowserBar(activeUri);
            updateSystemBackCallback();
        }
        saveTabSessions();
        updateTabCountBadge();
        if (wasActive) {
            toast(didCrash ? "A page stopped unexpectedly. Its tab is recovering."
                    : "A page renderer was restarted. Its tab is recovering.");
        } else {
            toast("A background tab stopped. It will reload when opened.");
        }
    }

    private static boolean knownAppDomain(Uri url) {
        if (url == null || !"https".equalsIgnoreCase(url.getScheme())) return false;
        String host = url.getHost();
        if (host == null) return false;
        host = host.toLowerCase(java.util.Locale.US);
        return host.equals("t.me") || host.equals("telegram.me") || host.equals("telegram.dog")
                || host.equals("wa.me") || host.equals("api.whatsapp.com")
                || host.equals("discord.gg") || host.equals("discord.com");
    }
    private String preferredSocialPackage(Uri url) {
        String scheme=lower(url.getScheme());
        String host=url.getHost()==null?"":lower(url.getHost());
        if ("tg".equals(scheme) || host.equals("t.me") || host.equals("telegram.me")
                || host.equals("telegram.dog")) return "org.telegram.messenger";
        if ("whatsapp".equals(scheme) || host.equals("wa.me") || host.equals("api.whatsapp.com"))
            return "com.whatsapp";
        if (host.equals("discord.gg") || host.equals("discord.com")) return "com.discord";
        return null;
    }
    /** Always require user approval before opening an external application. */
    private void offerExternalApp(Uri target, WebView source) {
        String packageName=preferredSocialPackage(target);
        String appName=packageName!=null && packageName.contains("telegram")?"Telegram":
                packageName!=null && packageName.contains("whatsapp")?"WhatsApp":
                packageName!=null && packageName.contains("discord")?"Discord":"another app";
        new AlertDialog.Builder(this)
                .setTitle("Open in " + appName + "?")
                .setMessage("This link will leave Shorts Browser. Continue only if you trust the destination.")
                .setNegativeButton("Cancel",null)
                .setNeutralButton(source!=null?"Stay in browser":"Copy link",(dialog,which)->{
                    if (source!=null && ("https".equalsIgnoreCase(target.getScheme())
                            || "http".equalsIgnoreCase(target.getScheme()))) source.loadUrl(target.toString());
                    else {
                        android.content.ClipboardManager board=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                        if(board!=null)board.setPrimaryClip(android.content.ClipData.newPlainText("App link",target.toString()));
                    }
                })
                .setPositiveButton("Open app",(dialog,which)->launchExternalApp(target,packageName,source))
                .show();
    }
    private void launchExternalApp(Uri target,String packageName,WebView source) {
        if (packageName!=null) {
            String[] packages=packageName.equals("org.telegram.messenger")?
                    new String[]{"org.telegram.messenger","org.telegram.messenger.web","org.thunderdog.challegram"}:
                    new String[]{packageName};
            for(String app:packages) {
                try {
                    Intent open=new Intent(Intent.ACTION_VIEW,target);
                    open.addCategory(Intent.CATEGORY_BROWSABLE);
                    open.setPackage(app);
                    startActivity(open);
                    return;
                } catch (android.content.ActivityNotFoundException ignored) {}
                catch (SecurityException ignored) {}
            }
        } else {
            try {
                Intent open=new Intent(Intent.ACTION_VIEW,target);
                open.addCategory(Intent.CATEGORY_BROWSABLE);
                startActivity(Intent.createChooser(open,"Open with"));return;
            }catch(Exception ignored){}
        }
        new AlertDialog.Builder(this).setTitle("App not found")
                .setMessage("Install the matching app or continue using the website in Shorts Browser.")
                .setNegativeButton("Close",null)
                .setPositiveButton("Open website",(d,w)->{
                    if(source!=null && knownAppDomain(target)) source.loadUrl(target.toString());
                    else toast("No installed app can handle this link.");
                }).show();
    }
    private void openSafeIntentRedirect(WebView source,Uri target) {
        try {
            Intent redirect=Intent.parseUri(target.toString(),Intent.URI_INTENT_SCHEME);
            Uri data=redirect.getData();
            if (data!=null && (knownAppDomain(data) || "tg".equalsIgnoreCase(data.getScheme())
                    || "whatsapp".equalsIgnoreCase(data.getScheme()))) {
                offerExternalApp(data,source);return;
            }
            String fallback=redirect.getStringExtra("browser_fallback_url");
            Uri fallbackUri=fallback==null?null:Uri.parse(fallback);
            if (fallbackUri!=null && "https".equalsIgnoreCase(fallbackUri.getScheme())
                    && fallbackUri.getHost()!=null) {
                new AlertDialog.Builder(this).setTitle("Open website instead?")
                        .setMessage("The app link isn't supported. Continue to its website?")
                        .setNegativeButton("Cancel",null)
                        .setPositiveButton("Continue",(d,w)->source.loadUrl(fallbackUri.toString())).show();
                return;
            }
        } catch(Exception ignored) {}
        toast("This app redirect isn't supported or is unsafe.");
    }

    private void applyUserAgent(WebSettings settings) {
        if (desktopMode) {
            settings.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
        } else {
            settings.setUserAgentString(null);
        }
    }

    private boolean dataSaverEnabled() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DATA_SAVER, false);
    }

    private boolean batterySaverEnabled() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_BATTERY_SAVER, false);
    }

    private boolean backgroundNetworkRestrictionEnabled() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_BACKGROUND_NETWORK, false);
    }

    /** Blocks only network-hosted images; inline/data images and app assets remain available. */
    private void applyDataSaverSettings(WebSettings settings) {
        boolean enabled = dataSaverEnabled();
        settings.setLoadsImagesAutomatically(true);
        settings.setBlockNetworkImage(enabled);
        settings.setCacheMode(enabled ? WebSettings.LOAD_CACHE_ELSE_NETWORK : WebSettings.LOAD_DEFAULT);
    }

    private void setBackgroundNetworkBlocked(WebView tab, boolean blocked) {
        if (tab == null) return;
        try {
            // Requires the existing INTERNET permission; no new manifest permission is needed.
            tab.getSettings().setBlockNetworkLoads(blocked);
        } catch (SecurityException ignored) {
            // Fail open rather than leave a tab permanently offline on unusual Android builds.
        }
    }

    private void pauseWebsiteMedia(WebView tab) {
        if (tab == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT) return;
        try {
            tab.evaluateJavascript("(function(){document.querySelectorAll('audio,video').forEach(function(m){try{m.pause();}catch(e){}});})()", null);
        } catch (Exception ignored) { }
    }

    private void confirmNetworkReload(WebView tab) {
        if (tab == null || tab != webView || isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("Resume page network requests?")
                .setMessage("This page was restricted while Shorts Browser was in the background. Reloading may discard unsent form entries and some websites may repeat an action. Keep the current page or reload only when it is safe.")
                .setNegativeButton("Keep page", null)
                .setPositiveButton("Reload page", (dialog, which) -> {
                    if (tab == webView) tab.reload();
                })
                .show();
    }

    private void navigateAddress() {
        String raw = addressInput == null ? "" : addressInput.getText().toString().trim();
        if (raw.isEmpty()) return;
        String target;
        if (raw.matches("(?i)^https?://.*")) target = raw;
        else if (!raw.contains(" ") && raw.matches("(?i)^(localhost|[a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?::\\d+)?(?:/.*)?$")) target = "https://" + raw;
        else target = buildSearchUrl(raw, selectedSearchEngine());
        Uri uri = safeUri(target);
        if (uri == null || !isHttpPage(uri)) { toast("Enter a website address or a search term."); return; }
        addressInput.clearFocus();
        if(knownAppDomain(uri)){offerExternalApp(uri,webView);return;}
        webView.loadUrl(target);
    }

    private boolean blockThirdPartyCookies() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_BLOCK_THIRD_PARTY, true);
    }

    private boolean trackerShieldEnabled() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_TRACKER_SHIELD, true);
    }

    /** Local, opt-in diagnostics: no addresses, browsing URLs, titles, or filenames. */
    private void showDiagnostics() {
        StringBuilder summary = new StringBuilder("Shorts Browser diagnostics");
        try {
            android.content.pm.PackageInfo app = getPackageManager().getPackageInfo(getPackageName(), 0);
            summary.append("\nApp version: ").append(app.versionName);
        } catch (Exception ignored) { summary.append("\nApp version: unavailable"); }
        summary.append("\nAndroid API: ").append(Build.VERSION.SDK_INT);
        if (Build.VERSION.SDK_INT >= 26) {
            android.content.pm.PackageInfo webview = WebView.getCurrentWebViewPackage();
            summary.append("\nSystem WebView: ")
                    .append(webview == null ? "unavailable" : webview.versionName);
        }
        summary.append("\nPrivate tabs: ").append(Build.VERSION.SDK_INT >= 28 ? "supported" : "unavailable");
        summary.append("\nThird-party cookies: ").append(blockThirdPartyCookies() ? "blocked" : "allowed");
        summary.append("\nDownload policy: ").append(DownloadPolicy.wifiOnly(this) ? "Wi-Fi only" : "Any network");
        summary.append("\nStorage warning: ").append(DownloadPolicy.lowSpace(this) ? "low space" : "not triggered");
        summary.append("\nIncludes no browsing URLs or personal files.");
        final String report = summary.toString();
        String[] keys = {"Shorts Browser", "Android", "WebView", "Private browsing", "Third-party cookies", "New downloads", "Storage"};
        String[] values = {
                reportValue(report, "App version:"),
                "API " + Build.VERSION.SDK_INT,
                reportValue(report, "System WebView:"),
                Build.VERSION.SDK_INT >= 28 ? "Available" : "Needs Android 9+",
                blockThirdPartyCookies() ? "Blocked" : "Allowed",
                DownloadPolicy.wifiOnly(this) ? "Wi-Fi only" : "Wi-Fi and mobile data",
                DownloadPolicy.lowSpace(this) ? "Low space" : "Space available"};
        new AlertDialog.Builder(this).setTitle("App diagnostics")
                .setView(settingsInfoView("DEVICE CHECK", "Device and browser details",
                        "No browsing history, page addresses or filenames are included.", keys, values))
                .setNegativeButton("Close", null)
                .setPositiveButton("Copy report", (d, w) -> {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Shorts Browser diagnostics", report));
                        toast("Report copied. It contains no browsing history.");
                    }
                }).show();
    }

    private String reportValue(String report, String marker) {
        int start = report.indexOf(marker);
        if (start < 0) return "Unavailable";
        int end = report.indexOf('\n', start);
        return report.substring(start + marker.length(), end < 0 ? report.length() : end).trim();
    }

    /** Visual information panels use native Android components, not unformatted AlertDialog text. */
    private ScrollView settingsInfoView(String eyebrow, String heading, String subtitle,
                                        String[] labels, String[] values) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(12), dp(20), dp(8));
        scroll.addView(body);
        addInfoText(body, eyebrow, 11, Color.rgb(212, 168, 79), true, 0);
        addInfoText(body, heading, 18, Color.rgb(245, 247, 250), true, 7);
        addInfoText(body, subtitle, 12, Color.rgb(167, 176, 188), false, 8);
        for (int i = 0; i < labels.length && i < values.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(13), dp(11), dp(13), dp(11));
            row.setBackground(panelShape(Color.rgb(34, 40, 51), 12));
            addInfoText(row, labels[i], 11, Color.rgb(167, 176, 188), false, 0);
            addInfoText(row, values[i], 14, Color.rgb(245, 247, 250), true, 5);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = dp(8);
            body.addView(row, rp);
        }
        return scroll;
    }

    private void addInfoText(LinearLayout parent, String label, int size, int color, boolean strong, int top) {
        TextView line = new TextView(this);
        line.setText(label);
        line.setTextSize(size);
        line.setTextColor(color);
        line.setTypeface(null, strong ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        parent.addView(line, lp);
    }

    private String buildSearchUrl(String query, String engine) {
        String q = enc(query == null ? "" : query.trim());
        String safeEngine = (engine == null || engine.trim().isEmpty()) ? "google" : engine.trim().toLowerCase();
        switch (safeEngine) {
            case "bing": return "https://www.bing.com/search?q=" + q;
            case "brave": return "https://search.brave.com/search?q=" + q;
            case "duckduckgo": return "https://duckduckgo.com/?q=" + q;
            case "yahoo": return "https://search.yahoo.com/search?p=" + q;
            case "ecosia": return "https://www.ecosia.org/search?q=" + q;
            case "startpage": return "https://www.startpage.com/sp/search?query=" + q;
            case "ask": return "https://www.ask.com/web?q=" + q;
            case "yandex": return "https://yandex.com/search/?text=" + q;
            case "aol": return "https://search.aol.com/aol/search?q=" + q;
            case "qwant": return "https://www.qwant.com/?q=" + q;
            case "mojeek": return "https://www.mojeek.com/search?q=" + q;
            case "wikipedia": return "https://en.wikipedia.org/w/index.php?search=" + q;
            case "youtube": return "https://www.youtube.com/results?search_query=" + q;
            default: return "https://www.google.com/search?q=" + q;
        }
    }

    private String selectedSearchEngine() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_ENGINE, "google");
    }

    private void handleBrowserCommand(Uri command) {
        String action = lower(command.getHost());
        if ("screen".equals(action)) {
            String view = command.getQueryParameter("view");
            if (!"settings".equals(view) && !"browse".equals(view) && !"search".equals(view)) return;
            if (webView != null && isTrustedAppPage(webView.getUrl())) {
                settingsOpenInTabs.put(webView, "settings".equals(view));
                setSearchScreenVisible("search".equals(view));
                setBrowserChromeVisible(false);
            }
            return;
        }
        if ("defaultbrowser".equals(action)) { requestDefaultBrowser(); return; }
        if ("sitesettings".equals(action)) { showSiteSettings(); return; }
        if ("diagnostics".equals(action)) { showDiagnostics(); return; }
        if ("downloadpolicy".equals(action)) {
            String wifi = command.getQueryParameter("wifi");
            if (!"1".equals(wifi) && !"0".equals(wifi)) return;
            boolean enabled = "1".equals(wifi);
            DownloadPolicy.setWifiOnly(this, enabled);
            toast(enabled ? "New downloads will wait for Wi-Fi." : "New downloads may use mobile data.");
            return;
        }
        if ("cookiepolicy".equals(action)) {
            String value = command.getQueryParameter("block");
            if (!"1".equals(value) && !"0".equals(value)) return;
            boolean block = "1".equals(value);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_BLOCK_THIRD_PARTY, block).apply();
            for (WebView tab : webTabs) CookieManager.getInstance().setAcceptThirdPartyCookies(tab, !block);
            toast(block ? "Third-party cookies blocked for new page loads." : "Third-party cookies allowed for new page loads.");
            return;
        }
        if ("trackerpolicy".equals(action)) {
            String value = command.getQueryParameter("block");
            if (!"1".equals(value) && !"0".equals(value)) return;
            boolean enabled = "1".equals(value);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_TRACKER_SHIELD, enabled).apply();
            if (webView != null && isTrustedAppPage(webView.getUrl())) {
                webView.evaluateJavascript("if(window.ShortsBrowser)window.ShortsBrowser.setNativeTrackerPolicy("
                        + (enabled ? "true" : "false") + "," + blockedTrackerRequests.get() + ");", null);
            }
            toast(enabled ? "Privacy Shield is active for known third-party trackers." : "Tracker blocking is paused.");
            return;
        }
        if ("games".equals(action)) { startActivity(new Intent(this, GamesActivity.class)); return; }
        if ("studio".equals(action)) { startActivity(new Intent(this, MediaStudioActivity.class)); return; }
        if ("photo".equals(action)) { startActivity(new Intent(this, PhotoStudioActivity.class)); return; }
        if ("video".equals(action)) { startActivity(new Intent(this, VideoStudioActivity.class)); return; }
        if ("archives".equals(action)) { startActivity(new Intent(this, ArchiveManagerActivity.class)); return; }
        if ("cleaner".equals(action)) { startActivity(new Intent(this, StorageCleanerActivity.class)); return; }
        if ("reading".equals(action)) { startActivity(new Intent(this, BibleActivity.class)); return; }
        if ("bible".equals(action) || "quran".equals(action) || "notes".equals(action)) {
            Intent reader = new Intent(this, BibleActivity.class);
            reader.putExtra("section", action);
            startActivity(reader); return;
        }
        if ("nearby".equals(action)) { startActivity(new Intent(this, SystemShareActivity.class)); return; }
        if ("vault".equals(action)) { startActivity(new Intent(this, VaultActivity.class)); return; }
        if ("backup".equals(action)) { startActivity(new Intent(this, BackupActivity.class)); return; }
        if ("private".equals(action)) { openPrivateBrowsing(); return; }
        if ("updates".equals(action)) {
            startActivity(new Intent(this, UpdateActivity.class));
            return;
        }
        if ("search".equals(action)) {
            String query = command.getQueryParameter("q");
            if (query == null || query.trim().isEmpty()) { toast("Type something to search for."); return; }
            query = query.trim();
            String engine = command.getQueryParameter("engine");
            if (!isSupportedEngine(engine)) engine = selectedSearchEngine();
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_ENGINE, engine).apply();
            // Match the address-bar behaviour: a typed URL opens directly, while ordinary text
            // is sent to the user's selected search provider.
            String target;
            if (query.matches("(?i)^https?://.*")) target = query;
            else if (!query.contains(" ") && query.matches("(?i)^(localhost|[a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?::\\d+)?(?:/.*)?$")) target = "https://" + query;
            else target = buildSearchUrl(query, engine);
            Uri destination = safeUri(target);
            if (!isHttpPage(destination) || destination.getUserInfo() != null) {
                toast("Enter a valid website or search term."); return;
            }
            setSearchScreenVisible(false);
            setBrowserChromeVisible(true);
            if (knownAppDomain(destination)) { offerExternalApp(destination, webView); return; }
            webView.loadUrl(target);
            return;
        }
        if ("open".equals(action)) {
            String raw = command.getQueryParameter("url");
            Uri target = safeUri(raw);
            if (target == null || !isHttpPage(target)) { toast("That website address is not valid."); return; }
            webView.loadUrl(target.toString());
            return;
        }
        if ("searchscreen".equals(action) || "focussearch".equals(action)) {
            if (webView != null && isTrustedAppPage(webView.getUrl())) {
                webView.evaluateJavascript("if(window.ShortsBrowser){window.ShortsBrowser.showSearchPanel(true,true);}", null);
            }
            return;
        }
        if ("library".equals(action)) {
            Intent intent = new Intent(this, LibraryActivity.class);
            String section = command.getQueryParameter("section");
            if (section != null) intent.putExtra("section", section);
            startActivity(intent);
            return;
        }
        if ("newtab".equals(action)) { createNewTab(HOME_URL); return; }
        if ("setsearch".equals(action)) {
            String engine = command.getQueryParameter("engine");
            if (!isSupportedEngine(engine)) { toast("That search site isn't supported."); return; }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_ENGINE, engine).apply();
            return;
        }
        if ("clearhistory".equals(action)) {
            clearBrowserHistory();
            return;
        }
        if ("cleardata".equals(action)) { showClearDataDialog(); return; }
        if ("home".equals(action)) { goHome(); return; }
        toast("This browser action isn't available.");
    }

    private boolean isSupportedEngine(String id) {
        if (id == null) return false;
        String[] values = {"google","bing","brave","duckduckgo","yahoo","ecosia","startpage","ask","yandex","aol","qwant","mojeek","wikipedia","youtube"};
        for (String value : values) if (value.equals(id)) return true;
        return false;
    }

    /** Keep up to 12 web addresses, not page contents or session secrets. */
    private void saveTabSessions() {
        if (webTabs.isEmpty()) return;
        JSONArray items = new JSONArray();
        for (WebView tab : webTabs) {
            // A deferred address represents an interrupted or not-yet-opened navigation;
            // prefer it over the WebView's previous committed URL when persisting the session.
            String url = deferredTabUrls.get(tab);
            if (url == null) url = tab.getUrl();
            Uri uri = safeUri(url);
            if (isHttpPage(uri) && url != null && url.length() <= 2048
                    && uri.getUserInfo() == null) items.put(url);
            else items.put(HOME_URL);
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_TABS, items.toString())
                .putInt(KEY_ACTIVE_TAB, activeTabIndex).apply();
    }

    private void restoreSavedTabs() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        JSONArray saved = readArray(prefs.getString(KEY_TABS, "[]"));
        int wantedTab = prefs.getInt(KEY_ACTIVE_TAB, 0);
        if (saved.length() == 0) { webView.loadUrl(HOME_URL); return; }
        int count = Math.min(saved.length(), MAX_TABS);
        restoringTabs = true;
        try {
            for (int i = 0; i < count; i++) {
                String url = saved.optString(i, HOME_URL);
                Uri uri = safeUri(url);
                if (!isHttpPage(uri) || url.length() > 2048 || uri.getUserInfo() != null) url = HOME_URL;
                WebView tab = i == 0 ? webView : createBlankBrowserTab();
                if (tab != null) {
                    deferredTabUrls.put(tab, url);
                    Uri tabUri = safeUri(url);
                    int tabIndex = webTabs.indexOf(tab);
                    if (tabIndex >= 0 && tabUri != null && tabUri.getHost() != null && !isTrustedAppPage(url))
                        tabLabels.set(tabIndex, tabUri.getHost());
                }
            }
        } finally {
            restoringTabs = false;
        }
        // Only the selected tab loads now; the others load when the user switches to them.
        switchToTab(Math.max(0, Math.min(wantedTab, webTabs.size() - 1)));
        updateTabCountBadge();
    }

    private void loadDeferredTab(WebView tab) {
        String url = deferredTabUrls.remove(tab);
        if (url == null) return;
        // Reopening a saved tab must not repopulate a history that has been cleared.
        // The suppression is consumed by the next completed main-frame page load.
        if (isHttpPage(safeUri(url)) && !isTrustedAppPage(url)) suppressRestoredTabHistory.add(tab);
        tab.loadUrl(url);
    }

    private void closeAllTabs() {
        for (int i = webTabs.size() - 1; i >= 1; i--) {
            WebView closing = webTabs.remove(i);
            tabLabels.remove(i);
            webContainer.removeView(closing);
            tabPreviews.remove(closing);
            topLevelHosts.remove(closing);
            backgroundNetworkRestrictedTabs.remove(closing);
            closing.stopLoading(); closing.destroy();
        }
        activeTabIndex = 0;
        webView = webTabs.get(0);
        webView.setVisibility(View.VISIBLE);
        goHome();
        saveTabSessions();
        updateTabCountBadge();
    }

    /** Origin-scoped site privacy manager. App-owned assets are never exposed as deletable site data. */
    private void showSiteSettings() {
        final String pageUrl = webView == null ? null : webView.getUrl();
        final Uri uri = pageUrl == null ? null : safeUri(pageUrl);
        final boolean appHome = uri == null || !isHttpPage(uri) || isTrustedAppPage(pageUrl)
                || "appassets.androidplatform.net".equalsIgnoreCase(uri.getHost());
        final String host = appHome ? "Browser home" :
                (uri.getHost() == null ? "Unknown website" : uri.getHost());
        final String origin = appHome ? "" : siteOrigin(uri);
        final boolean https = !appHome && "https".equalsIgnoreCase(uri.getScheme());

        Dialog dialog = new Dialog(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(14));
        root.setBackground(panelShape(Color.rgb(20, 24, 31), 22));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        addInfoText(heading, "PRIVACY CENTER", 10, Color.rgb(212, 168, 79), true, 0);
        addInfoText(heading, "Site controls", 21, Color.rgb(245, 247, 250), true, 4);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = sheetText("×", 25, Color.rgb(218, 225, 234));
        close.setGravity(Gravity.CENTER);
        close.setBackground(panelShape(Color.rgb(42, 49, 60), 20));
        header.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        cards.setPadding(0, dp(12), 0, dp(8));
        scroll.addView(cards);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        String connection = appHome ? "Protected app content" :
                (https ? "Encrypted HTTPS connection" : "Not encrypted · HTTP");
        LinearLayout connectionCard = sitePrivacyCard(R.drawable.ic_vault_shield,
                https || appHome ? "Encrypted connection" : "Connection warning",
                host + "\n" + connection,
                https || appHome ? Color.rgb(112, 211, 170) : Color.rgb(235, 175, 95));
        cards.addView(connectionCard, siteCardParams());

        LinearLayout permissionCard = sitePrivacyCard(R.drawable.ic_vault_shield,
                "Device permissions",
                "Camera · blocked\nMicrophone · blocked\nLocation · blocked\nWebsites cannot access these automatically.",
                Color.rgb(112, 211, 170));
        cards.addView(permissionCard, siteCardParams());

        LinearLayout storageCard = sitePrivacyCard(R.drawable.ic_file_document,
                "Website storage",
                appHome ? "App-owned reading data is protected and excluded from site cleanup." :
                        "Checking storage used by this site's origin…\nCookies and downloads are not included in this site-only cleanup.",
                Color.rgb(127, 174, 240));
        cards.addView(storageCard, siteCardParams());
        TextView storageValue = (TextView) storageCard.getTag();
        if (!appHome && !origin.isEmpty()) {
            WebStorage.getInstance().getOrigins(origins -> {
                if (storageValue != null) {
                    // WebStorage#getOrigins exposes a raw Map on the Android API.
                    // Read through Object and validate the value before casting so
                    // this compiles against the platform signature and fails safely.
                    Object rawItem = origins == null ? null : origins.get(origin);
                    WebStorage.Origin item = rawItem instanceof WebStorage.Origin
                            ? (WebStorage.Origin) rawItem : null;
                    long bytes = item == null ? 0L : Math.max(0L, item.getUsage());
                    storageValue.setText("This site's WebView storage: " + formatSiteBytes(bytes)
                            + "\nCookies and downloads are not included.");
                }
            });
            Button clearSite = siteActionButton("Clear this site's storage", false);
            cards.addView(clearSite, siteCardParams());
            clearSite.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Clear storage for " + host + "?")
                    .setMessage("This removes WebView-managed storage for this website's origin. It does not clear cookies, HTTP cache, downloaded files, bookmarks or data belonging to other websites. The website may reset locally saved preferences or sign you out if it stores sign-in state locally.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear site storage", (confirm, which) -> {
                        WebStorage.getInstance().deleteOrigin(origin);
                        if (storageValue != null) storageValue.setText("Site storage cleared · " + formatSiteBytes(0));
                        toast("Storage for " + host + " cleared. Cookies were kept.");
                    }).show());
        }

        Button manage = siteActionButton("Manage stored website data", false);
        cards.addView(manage, siteCardParams());
        manage.setOnClickListener(v -> { dialog.dismiss(); showSiteStorageManager(); });
        Button clearAll = siteActionButton("Clear all website data", true);
        cards.addView(clearAll, siteCardParams());
        clearAll.setOnClickListener(v -> { dialog.dismiss(); showClearDataDialog(); });

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.62f);
        }
        dialog.show();
        if (window != null) {
            window.setGravity(Gravity.CENTER);
            window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(24), dp(440)),
                    Math.min(getResources().getDisplayMetrics().heightPixels - dp(72), dp(690)));
        }
        root.setAlpha(0f);
        root.setTranslationY(dp(18));
        animateSitePanel(root, 18, 220);
    }

    private String siteOrigin(Uri uri) {
        if (!isHttpPage(uri) || uri.getHost() == null || uri.getHost().trim().isEmpty()) return "";
        String scheme = uri.getScheme().toLowerCase(Locale.US);
        String host = uri.getHost().toLowerCase(Locale.US);
        if (host.indexOf(':') >= 0 && !host.startsWith("[")) host = "[" + host + "]";
        int port = uri.getPort();
        boolean defaultPort = port < 0 || ("https".equals(scheme) && port == 443)
                || ("http".equals(scheme) && port == 80);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }

    private String formatSiteBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private LinearLayout sitePrivacyCard(int icon, String title, String description, int accent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(13), dp(12), dp(13), dp(12));
        card.setBackground(panelShape(Color.rgb(31, 37, 47), 16));
        ImageView image = new ImageView(this);
        image.setImageResource(icon);
        image.setColorFilter(accent);
        image.setPadding(dp(7), dp(7), dp(7), dp(7));
        image.setBackground(panelShape(Color.rgb(43, 51, 63), 13));
        card.addView(image, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp(12), 0, 0, 0);
        TextView name = sheetText(title, 13, Color.rgb(245, 247, 250));
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        copy.addView(name);
        TextView value = sheetText(description, 11, Color.rgb(177, 187, 201));
        value.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(-1, -2);
        valueParams.topMargin = dp(5);
        copy.addView(value, valueParams);
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        card.setTag(value);
        card.setAlpha(0f);
        card.setTranslationY(dp(8));
        card.post(() -> animateSitePanel(card, 8, 210));
        return card;
    }

    private LinearLayout.LayoutParams siteCardParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(7);
        return params;
    }

    private Button siteActionButton(String label, boolean danger) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setTextColor(danger ? Color.rgb(247, 177, 166) : Color.rgb(235, 202, 132));
        button.setMinHeight(dp(46));
        GradientDrawable actionSurface = panelShape(
                danger ? Color.rgb(65, 37, 40) : Color.rgb(39, 46, 57), 14);
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.rgb(92, 102, 119)), actionSurface, null));
        button.setCompoundDrawablePadding(dp(8));
        button.setElevation(dp(1));
        return button;
    }

    private void showSiteStorageManager() {
        WebStorage.getInstance().getOrigins(origins -> {
            if (isFinishing()) return;
            Dialog dialog = new Dialog(this);
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(18), dp(16), dp(18), dp(14));
            root.setBackground(panelShape(Color.rgb(20, 24, 31), 22));
            addInfoText(root, "ON-DEVICE STORAGE", 10, Color.rgb(212, 168, 79), true, 0);
            addInfoText(root, "Saved website data", 21, Color.rgb(245, 247, 250), true, 4);
            addInfoText(root, "Review WebView-reported origin storage. Clearing an entry does not remove cookies or downloaded files.",
                    11, Color.rgb(167, 176, 188), false, 7);
            ScrollView scroll = new ScrollView(this);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(0, dp(10), 0, dp(8));
            scroll.addView(list);
            root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

            ArrayList<String> savedOrigins = new ArrayList<>();
            if (origins != null) {
                // The platform callback is backed by a raw Map, so its keySet()
                // elements must be treated as Object and checked before use.
                for (Object rawCandidate : origins.keySet()) {
                    String candidate = rawCandidate instanceof String
                            ? (String) rawCandidate : null;
                    if (candidate == null || APP_ASSET_ORIGIN.equals(candidate)) continue;
                    Uri parsed = safeUri(candidate);
                    if (isHttpPage(parsed) && parsed.getHost() != null) savedOrigins.add(candidate);
                }
            }
            Collections.sort(savedOrigins, String.CASE_INSENSITIVE_ORDER);
            if (savedOrigins.isEmpty()) {
                LinearLayout empty = sitePrivacyCard(R.drawable.ic_file_document, "No saved website storage",
                        "Sites will appear here when WebView reports origin data.", Color.rgb(127, 174, 240));
                list.addView(empty, siteCardParams());
            } else {
                for (String savedOrigin : savedOrigins) {
                    Object rawDetail = origins.get(savedOrigin);
                    WebStorage.Origin detail = rawDetail instanceof WebStorage.Origin
                            ? (WebStorage.Origin) rawDetail : null;
                    long usage = detail == null ? 0L : Math.max(0L, detail.getUsage());
                    LinearLayout item = new LinearLayout(this);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setPadding(dp(12), dp(10), dp(12), dp(10));
                    item.setBackground(panelShape(Color.rgb(31, 37, 47), 15));
                    TextView address = sheetText(savedOrigin, 12, Color.rgb(245, 247, 250));
                    address.setTypeface(null, android.graphics.Typeface.BOLD);
                    address.setMaxLines(2);
                    item.addView(address);
                    TextView size = sheetText("Storage used · " + formatSiteBytes(usage), 10, Color.rgb(167, 190, 181));
                    LinearLayout.LayoutParams sizeParams = new LinearLayout.LayoutParams(-1, -2);
                    sizeParams.topMargin = dp(5);
                    item.addView(size, sizeParams);
                    Button clear = siteActionButton("Clear this site's storage", true);
                    LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(-1, dp(42));
                    clearParams.topMargin = dp(8);
                    item.addView(clear, clearParams);
                    clear.setOnClickListener(v -> new AlertDialog.Builder(this)
                            .setTitle("Clear saved data?")
                            .setMessage("Remove WebView-managed storage for " + savedOrigin + "? Cookies, cache and downloads are kept.")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Clear", (confirm, which) -> {
                                WebStorage.getInstance().deleteOrigin(savedOrigin);
                                list.removeView(item);
                                if (list.getChildCount() == 0) {
                                    LinearLayout empty = sitePrivacyCard(R.drawable.ic_file_document,
                                            "Storage cleared", "No other saved website origins are listed.",
                                            Color.rgb(112, 211, 170));
                                    list.addView(empty, siteCardParams());
                                }
                                toast("Website storage cleared. Cookies and downloads were kept.");
                            }).show());
                    LinearLayout.LayoutParams itemParams = siteCardParams();
                    list.addView(item, itemParams);
                }
            }
            Button done = siteActionButton("Done", false);
            LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-1, dp(46));
            doneParams.topMargin = dp(8);
            root.addView(done, doneParams);
            done.setOnClickListener(v -> dialog.dismiss());
            dialog.setContentView(root);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawableResource(android.R.color.transparent);
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(.62f);
            }
            dialog.show();
            if (window != null) {
                window.setGravity(Gravity.CENTER);
                window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(24), dp(440)),
                        Math.min(getResources().getDisplayMetrics().heightPixels - dp(72), dp(650)));
            }
            root.setAlpha(0f);
            root.setTranslationY(dp(16));
            animateSitePanel(root, 16, 210);
        });
    }

    private void animateSitePanel(View target, int travelDp, long durationMs) {
        float scale = 1f;
        try {
            scale = android.provider.Settings.Global.getFloat(getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) { }
        if (scale <= 0f || durationMs <= 0L) {
            target.setAlpha(1f);
            target.setTranslationY(0f);
            return;
        }
        target.animate().alpha(1f).translationY(0f)
                .setDuration(Math.max(1L, Math.round(durationMs * scale))).start();
    }

    @Override protected void onStop() {
        saveTabSessions();
        super.onStop();
    }

    private void goHome() {
        if (webView == null) return;
        settingsOpenInTabs.remove(webView);
        setSearchScreenVisible(false);
        setBrowserChromeVisible(false);
        webView.loadUrl(HOME_URL);
        addressInput.clearFocus();
    }

    private WebView createBlankBrowserTab() {
        if (webTabs.size() >= MAX_TABS) return null;
        WebView next = createConfiguredWebView();
        next.setVisibility(View.GONE);
        webContainer.addView(next, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        webTabs.add(next);
        tabLabels.add("New tab");
        updateTabCountBadge();
        switchToTab(webTabs.size() - 1);
        return next;
    }

    private void createNewTab(String initialUrl) {
        if (webTabs.size() >= MAX_TABS) { toast("You have 12 tabs open. Close one first."); return; }
        WebView next = createBlankBrowserTab();
        if (next == null) return;
        next.loadUrl(initialUrl == null ? HOME_URL : initialUrl);
        saveTabSessions();
    }

    private void switchToTab(int index) {
        if (index < 0 || index >= webTabs.size()) return;
        WebView previous = webView;
        if (previous != null) {
            rememberTabPreview(previous);
            previous.setVisibility(View.GONE);
            if (previous != webTabs.get(index)) {
                if (batterySaverEnabled()) pauseWebsiteMedia(previous);
                previous.onPause();
            }
        }
        activeTabIndex = index;
        webView = webTabs.get(index);
        webView.setVisibility(View.VISIBLE);
        applyDataSaverSettings(webView.getSettings());
        boolean refreshAfterNetworkBlock = backgroundNetworkRestrictedTabs.remove(webView);
        if (refreshAfterNetworkBlock) setBackgroundNetworkBlocked(webView, false);
        webView.onResume();
        if (refreshAfterNetworkBlock) {
            if (deferredTabUrls.containsKey(webView)) loadDeferredTab(webView);
            else confirmNetworkReload(webView);
        } else if (!restoringTabs) loadDeferredTab(webView);
        if (pageLoadingIndicator != null) pageLoadingIndicator.setVisibility(View.GONE);
        saveTabSessions();
        updateTabCountBadge();
        boolean appPage = isTrustedAppPage(webView.getUrl());
        setBrowserChromeVisible(!appPage);
        Uri activeUri = safeUri(webView.getUrl());
        setSearchScreenVisible(appPage && activeUri != null && "search".equals(activeUri.getFragment()));
        updateBrowserBar(activeUri);
    }

    private void updateTabLabel(WebView source) {
        int index = webTabs.indexOf(source);
        if (index < 0) return;
        String title = source.getTitle();
        if (title == null || title.trim().isEmpty()) {
            Uri uri = safeUri(source.getUrl());
            title = uri == null || uri.getHost() == null ? "New tab" : uri.getHost();
        }
        tabLabels.set(index, title.trim());
    }

    private void showTabsDialog() {
        if (webTabs.isEmpty()) { createNewTab(HOME_URL); return; }
        final int panel = Color.rgb(23, 27, 34);
        final int card = Color.rgb(28, 34, 46);
        final int line = Color.rgb(45, 52, 66);
        final int ink = Color.rgb(242, 244, 248);
        final int muted = Color.rgb(158, 168, 184);
        final int gold = Color.rgb(239, 192, 81);
        final Dialog dialog = new Dialog(this);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(18), dp(18), dp(18));
        sheet.setBackground(panelShape(panel, 22));

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = sheetText("Open tabs · " + webTabs.size(), 19, ink);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView add = sheetText("NEW TAB", 13, Color.rgb(123, 229, 228));
        add.setPadding(dp(10), dp(10), dp(10), dp(10));
        add.setOnClickListener(v -> { dialog.dismiss(); createNewTab(HOME_URL); });
        heading.addView(add);
        sheet.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(10), 0, dp(10));
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout gridRow = null;
        for (int i = 0; i < webTabs.size(); i++) {
            final int which = i;
            WebView tab = webTabs.get(i);
            Uri uri = safeUri(tab.getUrl());
            boolean appTab = isTrustedAppPage(tab.getUrl());
            String appUrl = tab.getUrl() == null ? "" : tab.getUrl();
            boolean settingsTab = appTab && Boolean.TRUE.equals(settingsOpenInTabs.get(tab));
            boolean searchTab = appTab && appUrl.contains("#search");
            if (i % 2 == 0) {   // two tab cards per row
                gridRow = new LinearLayout(this);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                list.addView(gridRow, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout cardView = new LinearLayout(this);
            cardView.setOrientation(LinearLayout.VERTICAL);
            cardView.setPadding(dp(10), dp(10), dp(10), dp(8));
            GradientDrawable background = panelShape(card, 16);
            background.setStroke(dp(1), i == activeTabIndex ? gold : line);
            cardView.setBackground(background);

            // Rounded, top-cropped preview that fills its plate edge to edge.
            FrameLayout previewFrame = new FrameLayout(this);
            GradientDrawable previewShape = new GradientDrawable();
            previewShape.setColor(Color.rgb(13, 16, 22));
            previewShape.setCornerRadius(dp(12));
            previewShape.setStroke(dp(1), line);
            previewFrame.setBackground(previewShape);
            previewFrame.setClipToOutline(true);
            if (tab == webView) rememberTabPreview(tab);   // the visible tab is captured live
            Bitmap cachedPreview = tabPreviews.get(tab);
            if (cachedPreview == null && tab.getWidth() > 0 && tab.getHeight() > 0) {
                try {
                    cachedPreview = captureTabPreview(tab);
                    tabPreviews.put(tab, cachedPreview);
                } catch (Throwable ignored) { /* fall back to the monogram tile below */ }
            }
            if (cachedPreview != null && !cachedPreview.isRecycled()) {
                ImageView preview = new ImageView(this);
                preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                preview.setImageBitmap(cachedPreview);
                previewFrame.addView(preview, new FrameLayout.LayoutParams(-1, -1));
            } else {
                // Before a surface exists (fresh or lazily restored tab), show a calm monogram
                // tile instead of a blank dark rectangle.
                String seed = appTab ? (searchTab ? "Search" : settingsTab ? "Settings" : "Shorts Browser")
                        : (uri != null && uri.getHost() != null ? uri.getHost() : "New tab");
                String mark = seed.trim().isEmpty() ? "S"
                        : seed.trim().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
                LinearLayout fallback = new LinearLayout(this);
                fallback.setOrientation(LinearLayout.VERTICAL);
                fallback.setGravity(Gravity.CENTER);
                fallback.setBackgroundColor(Color.rgb(20, 25, 34));
                TextView monogram = sheetText(mark, 25, gold);
                monogram.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
                monogram.setGravity(Gravity.CENTER);
                fallback.addView(monogram);
                TextView hint = sheetText(appTab ? "On-device" : "Tap to open", 10, muted);
                hint.setGravity(Gravity.CENTER);
                hint.setPadding(0, dp(2), 0, 0);
                fallback.addView(hint);
                previewFrame.addView(fallback, new FrameLayout.LayoutParams(-1, -1));
            }
            if (i == activeTabIndex) {
                TextView currentPill = sheetText("CURRENT", 8, panel);
                currentPill.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
                currentPill.setLetterSpacing(.08f);
                currentPill.setGravity(Gravity.CENTER);
                currentPill.setPadding(dp(6), dp(3), dp(6), dp(3));
                currentPill.setBackground(panelShape(gold, 6));
                FrameLayout.LayoutParams pillParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
                pillParams.setMargins(dp(7), dp(7), 0, 0);
                previewFrame.addView(currentPill, pillParams);
            }
            cardView.addView(previewFrame, new LinearLayout.LayoutParams(-1, dp(112)));

            String displayName = tabLabels.get(i);
            if (searchTab) displayName = "Search";
            else if (settingsTab) displayName = "Settings";
            else {
                String trimmed = displayName == null ? "" : displayName.trim();
                if (trimmed.isEmpty() || trimmed.equals("New tab")
                        || trimmed.contains("appassets.androidplatform.net")) {
                    displayName = appTab ? "Start page" : "New tab";
                }
            }
            TextView name = sheetText(displayName, 14, ink);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, -2);
            nameParams.topMargin = dp(8);
            cardView.addView(name, nameParams);

            String location;
            if (appTab) location = "On-device page";
            else if (uri != null && uri.getHost() != null) {
                location = uri.getHost().startsWith("www.") ? uri.getHost().substring(4) : uri.getHost();
            } else location = "New tab";
            LinearLayout tabActions = new LinearLayout(this);
            tabActions.setGravity(Gravity.CENTER_VERTICAL);
            TextView meta = sheetText((i == activeTabIndex ? "Current tab · " : "") + location, 11, muted);
            meta.setSingleLine(true);
            meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tabActions.addView(meta, new LinearLayout.LayoutParams(0, dp(44), 1f));
            TextView closeThis = sheetText("×", 23, Color.rgb(244, 201, 188));
            closeThis.setGravity(Gravity.CENTER);
            closeThis.setBackground(panelShape(Color.rgb(44, 48, 58), 11));
            closeThis.setContentDescription("Close tab " + (i + 1));
            closeThis.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                dialog.dismiss();
                closeTabAt(which);
            });
            tabActions.addView(closeThis, new LinearLayout.LayoutParams(dp(44), dp(44)));
            cardView.addView(tabActions);
            cardView.setOnClickListener(v -> { dialog.dismiss(); switchToTab(which); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(i % 2 == 0 ? 0 : dp(5), 0, i % 2 == 0 ? dp(5) : 0, dp(10));
            gridRow.addView(cardView, lp);
        }
        if (gridRow != null && webTabs.size() % 2 == 1) {   // keep a lone last card half width
            LinearLayout.LayoutParams filler = new LinearLayout.LayoutParams(0, 1, 1f);
            filler.leftMargin = dp(5);
            gridRow.addView(new View(this), filler);
        }

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.END);
        TextView close = sheetText("CLOSE CURRENT", 13, ink);
        close.setPadding(dp(12), dp(10), dp(12), dp(10));
        close.setOnClickListener(v -> { dialog.dismiss(); closeCurrentTab(); });
        footer.addView(close);
        TextView closeAll = sheetText("CLOSE ALL", 13, ink);
        closeAll.setPadding(dp(10), dp(10), dp(10), dp(10));
        closeAll.setOnClickListener(v -> {
            dialog.dismiss();
            new AlertDialog.Builder(this).setTitle("Close all tabs?")
                    .setMessage("All open tabs will close. You can open a new tab from the start page.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Close all", (d, w) -> closeAllTabs()).show();
        });
        footer.addView(closeAll);
        sheet.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.60f);
        }
        dialog.show();
        if (window != null) {
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            window.setGravity(Gravity.CENTER);
            window.setLayout(Math.min(screenWidth - dp(18), dp(420)), Math.min(getResources().getDisplayMetrics().heightPixels - dp(40), dp(620)));
        }
    }

    /** Saves a small picture of a visible tab for the tab switcher. */
    private void rememberTabPreview(WebView tab) {
        if (tab == null || tab.getWidth() <= 0 || tab.getHeight() <= 0) return;
        try {
            Bitmap picture = captureTabPreview(tab);
            tabPreviews.put(tab, picture);   // the old picture is left to the garbage collector
        } catch (Throwable ignored) { /* A missing preview just shows a blank card. */ }
    }

    private Bitmap captureTabPreview(WebView tab) {
        // Compact RGB_565 previews keep the tab switcher from retaining full-colour
        // screenshots for every open tab on memory-constrained phones.
        int width = Math.max(dp(144), Math.min(getResources().getDisplayMetrics().widthPixels / 2, dp(176)));
        int measuredWidth = tab.getWidth();
        int measuredHeight = tab.getHeight();
        float ratio = (measuredWidth > 0 && measuredHeight > 0) ? (measuredHeight / (float) measuredWidth) : (9f / 16f);
        int height = Math.max(dp(88), Math.min(dp(128), Math.round(width * ratio)));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(13, 16, 22));
        if (measuredWidth > 0 && measuredHeight > 0) {
            // Cover-crop from the top of the page so tall mobile pages fill the card
            // instead of sitting in a tiny strip between dark side bars.
            float scale = Math.max(width / (float) measuredWidth, height / (float) measuredHeight);
            float offsetX = (width - measuredWidth * scale) / 2f;
            int save = canvas.save();
            canvas.translate(offsetX, 0f);
            canvas.scale(scale, scale);
            tab.draw(canvas);
            canvas.restoreToCount(save);
        }
        return bitmap;
    }

    private void closeCurrentTab() { closeTabAt(activeTabIndex); }

    private void closeTabAt(int index) {
        if (index < 0 || index >= webTabs.size()) return;
        if (webTabs.size() <= 1) { goHome(); toast("Kept the last tab open."); updateTabCountBadge(); return; }
        WebView closing = webTabs.remove(index);
        tabLabels.remove(index);
        tabPreviews.remove(closing);
        topLevelHosts.remove(closing);
        backgroundNetworkRestrictedTabs.remove(closing);
        webContainer.removeView(closing);
        closing.stopLoading();
        settingsOpenInTabs.remove(closing);
        closing.destroy();
        int nextIndex = activeTabIndex;
        if (index < activeTabIndex) nextIndex--;
        if (index == activeTabIndex) nextIndex = Math.min(index, webTabs.size() - 1);
        // Keep the current page unless the user closed it.
        activeTabIndex = Math.max(0, Math.min(nextIndex, webTabs.size() - 1));
        webView = null;
        for (WebView tab : webTabs) tab.setVisibility(View.GONE);
        switchToTab(activeTabIndex);
        saveTabSessions();
        updateTabCountBadge();
    }

    /** A single, compact browser menu rather than Android's unstyled text dialog. */
    private void openPrivateBrowsing() {
        if (android.os.Build.VERSION.SDK_INT < 28) {
            new AlertDialog.Builder(this).setTitle("Private browsing")
                    .setMessage("Private tabs with separated website storage are available on Android 9 and newer. Regular tabs still work on this device.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        startActivity(new Intent(this, PrivateBrowserActivity.class));
    }

    private void showBrowserMenu() {
        String[] actions = {"Home", "Forward", "Reload", "Save bookmark",
                "Offline Games", "File sharing", "Bookmarks", "History", desktopMode ? "Mobile site" : "Desktop site", "Site settings", "Private tab", "Download from link", "Reader mode", "Data & battery saver"};
        String[] details = {"Browser start page", "Go to the next page", "Refresh this page",
                "Save the current website", "Eight games that work without mobile data", "Send by Bluetooth or another Android sharing service", "Open or remove saved sites", "Previously visited sites", "Change site layout", "Review permissions and saved site data", "Browse without saving history", "Paste a direct file URL supplied by a website", "Show a clean, adjustable text view on this device", "Reduce image data and pause background activity"};
        final Dialog dialog = new Dialog(this);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(panelShape(Color.rgb(23, 27, 34), 22));
        sheet.setPadding(dp(18), dp(17), dp(18), dp(15));
        TextView heading = sheetText("Browser menu", 18, Color.rgb(246, 247, 251));
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        sheet.addView(heading);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, 0);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < actions.length; i++) {
            final int action = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            row.setBackground(panelShape(Color.rgb(34, 40, 51), 13));
            row.addView(sheetText(actions[i], 13, Color.rgb(240, 243, 249)));
            row.addView(sheetText(details[i], 11, Color.rgb(149, 159, 177)));
            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(-1, -2);
            itemParams.bottomMargin = dp(7);
            list.addView(row, itemParams);
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                dialog.dismiss();
                switch (action) {
                    case 0: goHome(); break;
                    case 1: if (webView != null && webView.canGoForward()) webView.goForward(); break;
                    case 2: if (webView != null) webView.reload(); break;
                    case 3: addBookmark(); break;
                    case 4: startActivity(new Intent(this, GamesActivity.class)); break;
                    case 5: startActivity(new Intent(this, SystemShareActivity.class)); break;
                    case 6: showSavedPagesDialog(KEY_BOOKMARKS, "Bookmarks", false); break;
                    case 7: showSavedPagesDialog(KEY_HISTORY, "History", true); break;
                    case 8: toggleDesktopMode(); break;
                    case 9: showSiteSettings(); break;
                    case 10: openPrivateBrowsing(); break;
                    case 11: showDirectDownloadPrompt(); break;
                    case 12: toggleReaderMode(); break;
                    case 13: showSaverSettingsDialog(); break;
                    default: break;
                }
            });
        }
        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.55f);
        }
        dialog.show();
        if (window != null) {
            window.setGravity(Gravity.BOTTOM);
            window.setLayout(-1, Math.min(getResources().getDisplayMetrics().heightPixels - dp(70), dp(640)));
        }
    }

    private void showSaverSettingsDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(8), dp(2), dp(8), dp(2));

        TextView intro = sheetText(
                "Choose how Shorts Browser uses data and runs when it is not on screen. " +
                "These options are off by default and can be changed at any time.",
                13, Color.rgb(176, 185, 201));
        intro.setPadding(0, 0, 0, dp(12));
        content.addView(intro);

        CheckBox dataSaver = new CheckBox(this);
        dataSaver.setText("Data Saver — block network images and prefer cached pages");
        dataSaver.setTextColor(Color.rgb(240, 243, 249));
        dataSaver.setTextSize(14);
        dataSaver.setChecked(dataSaverEnabled());
        content.addView(dataSaver);

        CheckBox batterySaver = new CheckBox(this);
        batterySaver.setText("Battery Saver — pause website audio and video when leaving a tab or the app");
        batterySaver.setTextColor(Color.rgb(240, 243, 249));
        batterySaver.setTextSize(14);
        batterySaver.setChecked(batterySaverEnabled());
        content.addView(batterySaver);

        CheckBox backgroundNetwork = new CheckBox(this);
        backgroundNetwork.setText("Restrict background network — stop all page network requests while the app is in the background");
        backgroundNetwork.setTextColor(Color.rgb(240, 243, 249));
        backgroundNetwork.setTextSize(14);
        backgroundNetwork.setChecked(backgroundNetworkRestrictionEnabled());
        content.addView(backgroundNetwork);

        TextView warning = sheetText(
                "Important: pages affected by background network restriction ask before reloading when you return so blocked resources can load again. " +
                "Unsubmitted form entries may be lost and some websites may repeat an action. Keep this option off while filling long forms or making purchases.",
                11, Color.rgb(219, 181, 105));
        warning.setPadding(0, dp(10), 0, 0);
        content.addView(warning);

        new AlertDialog.Builder(this)
                .setTitle("Data & battery saver")
                .setView(content)
                .setPositiveButton("Save settings", (dialog, which) -> {
                    boolean oldNetworkPolicy = backgroundNetworkRestrictionEnabled();
                    boolean nextDataSaver = dataSaver.isChecked();
                    boolean nextBatterySaver = batterySaver.isChecked();
                    boolean nextNetworkPolicy = backgroundNetwork.isChecked();
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putBoolean(KEY_DATA_SAVER, nextDataSaver)
                            .putBoolean(KEY_BATTERY_SAVER, nextBatterySaver)
                            .putBoolean(KEY_BACKGROUND_NETWORK, nextNetworkPolicy)
                            .apply();

                    for (WebView tab : new ArrayList<>(webTabs)) {
                        if (tab == null) continue;
                        try { applyDataSaverSettings(tab.getSettings()); } catch (Exception ignored) { }
                        if (oldNetworkPolicy && !nextNetworkPolicy
                                && backgroundNetworkRestrictedTabs.contains(tab)) {
                            // Unblock immediately; keep the refresh marker until this tab is selected.
                            setBackgroundNetworkBlocked(tab, false);
                        }
                    }
                    // No page reload is forced: existing form state is preserved. Network images
                    // are blocked immediately; newly enabled images apply fully on the next visit.
                    toast("Saver settings saved. Network image blocking applies immediately; background network limits apply when you leave Shorts Browser.");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openLibrary(String section) {
        Intent intent = new Intent(this, LibraryActivity.class);
        intent.putExtra("section", section == null ? "all" : section);
        startActivity(intent);
    }

    private void toggleDesktopMode() {
        desktopMode = !desktopMode;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_DESKTOP, desktopMode).apply();
        for (WebView view : webTabs) { applyUserAgent(view.getSettings()); view.reload(); }
        toast(desktopMode ? "Desktop websites requested." : "Mobile websites requested.");
    }

    private void showClearDataDialog() {
        new AlertDialog.Builder(this).setTitle("Clear website data?")
                .setMessage("This clears website cookies, external website storage and page cache. It may sign you out of websites. Reading Library notes and bookmarks are kept.")
                .setPositiveButton("Clear data", (dialog, which) -> {
                    CookieManager.getInstance().removeAllCookies(null);
                    CookieManager.getInstance().flush();
                    // Preserve private reading notes and notepad content stored on
                    // the appassets origin. Only clear web origins, not local app UI.
                    WebStorage.getInstance().getOrigins(origins -> {
                        if (origins == null) return;
                        for (Object originKey : origins.keySet()) {
                            String origin = originKey == null ? null : String.valueOf(originKey);
                            if (origin == null || origin.startsWith("https://appassets.androidplatform.net")) continue;
                            WebStorage.getInstance().deleteOrigin(origin);
                        }
                    });
                    for (WebView view : webTabs) { view.clearCache(true); view.clearFormData(); }
                    toast("Website data cleared.");
                }).setNegativeButton("Cancel", null).show();
    }

    private void addBookmark() {
        if (webView == null) return;
        String pageUrl = webView.getUrl();
        Uri uri = safeUri(pageUrl);
        if (uri == null || !isHttpPage(uri)) { toast("Open a website before bookmarking it."); return; }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        JSONArray old = readArray(prefs.getString(KEY_BOOKMARKS, "[]"));
        JSONArray next = new JSONArray();
        JSONObject item = new JSONObject();
        try { item.put("url", pageUrl); item.put("title", cleanTitle(webView.getTitle(), uri.getHost())); next.put(item); } catch (Exception ignored) {}
        for (int i = 0; i < old.length() && next.length() < MAX_SAVED_PAGES; i++) {
            JSONObject saved = old.optJSONObject(i);
            if (saved == null || pageUrl.equals(saved.optString("url", ""))) continue;
            next.put(saved);
        }
        prefs.edit().putString(KEY_BOOKMARKS, next.toString()).apply();
        toast("Bookmark saved.");
    }

    private void addBrowserHistory(WebView source, String rawUrl) {
        Uri uri = safeUri(rawUrl);
        if (source == null || uri == null || !isHttpPage(uri)) return;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        JSONArray old = readArray(prefs.getString(KEY_HISTORY, "[]"));
        JSONArray next = new JSONArray();
        JSONObject current = new JSONObject();
        try { current.put("url", rawUrl); current.put("title", cleanTitle(source.getTitle(), uri.getHost())); current.put("time", System.currentTimeMillis()); next.put(current); }
        catch (Exception ignored) {}
        for (int i = 0; i < old.length() && next.length() < MAX_SAVED_PAGES; i++) {
            JSONObject saved = old.optJSONObject(i);
            if (saved == null || rawUrl.equals(saved.optString("url", ""))) continue;
            next.put(saved);
        }
        prefs.edit().putString(KEY_HISTORY, next.toString()).apply();
    }

    private void syncRecentSitesToHome(WebView source) {
        JSONArray history = readArray(getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_HISTORY, "[]"));
        JSONArray recent = new JSONArray();
        for (int i = 0; i < history.length() && recent.length() < 8; i++) {
            JSONObject item = history.optJSONObject(i);
            if (item == null) continue;
            String url = item.optString("url", "");
            Uri uri = safeUri(url);
            if (uri == null || !isHttpPage(uri)) continue;
            try { recent.put(new JSONObject().put("url", url).put("title", item.optString("title", uri.getHost()))); }
            catch (Exception ignored) {}
        }
        String engine = JSONObject.quote(selectedSearchEngine());
        source.evaluateJavascript("if(window.ShortsBrowser){window.ShortsBrowser.setNativeSearchEngine(" + engine + ");window.ShortsBrowser.setNativeRecents(" + JSONObject.quote(recent.toString()) + ");}", null);
    }

    /** Saved-site cards open their URL directly; deleting a bookmark never removes the website. */
    private void showSavedPagesDialog(String prefKey, String title, boolean clearable) {
        JSONArray saved = readArray(getSharedPreferences(PREFS, MODE_PRIVATE).getString(prefKey, "[]"));
        final Dialog dialog = new Dialog(this);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(18), dp(18), dp(18));
        sheet.setBackground(panelShape(Color.rgb(23, 27, 34), 22));
        TextView heading = sheetText(title, 20, Color.rgb(242, 244, 248));
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        sheet.addView(heading);
        TextView subtitle = sheetText(clearable ? "Tap a site to visit it again." :
                "Tap Open to visit a saved site.", 12, Color.rgb(159, 169, 186));
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.setMargins(0, dp(6), 0, dp(12));
        sheet.addView(subtitle, subParams);
        ScrollView scroller = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list);
        sheet.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1f));
        int count = 0;
        for (int i = 0; i < saved.length(); i++) {
            JSONObject item = saved.optJSONObject(i);
            if (item == null) continue;
            String raw = item.optString("url", "");
            Uri target = safeUri(raw);
            if (!isHttpPage(target)) continue;
            count++;
            String name = item.optString("title", "Saved website");
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(10));
            card.setBackground(panelShape(Color.rgb(27, 33, 45), 14));
            TextView label = sheetText(name, 14, Color.rgb(242, 244, 248));
            label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(label);
            TextView host = sheetText(target.getHost() == null ? raw : target.getHost(), 11, Color.rgb(156, 168, 185));
            card.addView(host);
            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            TextView open = sheetText("OPEN WEBSITE", 12, Color.rgb(212, 168, 79));
            open.setPadding(dp(9), dp(12), dp(9), dp(10));
            open.setContentDescription("Open " + name);
            actions.addView(open);
            open.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                dialog.dismiss();
                if (webView != null) webView.loadUrl(target.toString());
            });
            if (!clearable) {
                TextView remove = sheetText("REMOVE", 12, Color.rgb(183, 191, 204));
                remove.setPadding(dp(9), dp(12), dp(9), dp(10));
                actions.addView(remove);
                remove.setOnClickListener(v -> {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                    removeSavedPage(prefKey, raw);
                    dialog.dismiss();
                    showSavedPagesDialog(prefKey, title, false);
                });
            }
            card.addView(actions);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.bottomMargin = dp(9);
            list.addView(card, cp);
        }
        if (count == 0) list.addView(sheetText(clearable ? "No browsing history yet." :
                "No bookmarks saved yet. Open a website, then choose Save bookmark from the browser menu.",
                13, Color.rgb(168, 177, 191)));
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.END);
        if (clearable && count > 0) {
            TextView clear = sheetText("CLEAR HISTORY", 12, Color.rgb(212, 168, 79));
            clear.setPadding(dp(10), dp(14), dp(10), dp(10));
            clear.setOnClickListener(v -> {
                new AlertDialog.Builder(this).setTitle("Clear history?")
                        .setMessage("This removes saved visit history and recent-site suggestions. Open tabs and bookmarks remain.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Clear", (d, w) -> {
                            clearBrowserHistory();
                            dialog.dismiss();
                        }).show();
            });
            bottom.addView(clear);
        }
        TextView close = sheetText("DONE", 12, Color.rgb(242, 244, 248));
        close.setPadding(dp(10), dp(14), dp(10), dp(10));
        close.setOnClickListener(v -> dialog.dismiss());
        bottom.addView(close);
        sheet.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.6f);
        }
        dialog.show();
        if (window != null) {
            window.setGravity(Gravity.CENTER);
            window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(16), dp(420)),
                    Math.min(getResources().getDisplayMetrics().heightPixels - dp(72), dp(610)));
        }
    }

    /** Clear persisted visits, WebView back/forward stacks, and the home-page recent-sites cache.
     * Saved open tabs are intentionally retained, but their startup restoration is not logged as a visit.
     */
    private void clearBrowserHistory() {
        boolean persisted = getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_HISTORY, "[]").commit();
        for (WebView tab : webTabs) {
            if (tab == null) continue;
            try { tab.clearHistory(); } catch (Exception ignored) { }
            // A page that was already loading when Clear was tapped must not write history afterward.
            if (loadingTabs.contains(tab) && !isTrustedAppPage(tab.getUrl()))
                suppressRestoredTabHistory.add(tab);
            try {
                if (isTrustedAppPage(tab.getUrl())) {
                    tab.evaluateJavascript("try{localStorage.removeItem('shorts-browser-recent-sites-v1');if(window.ShortsBrowser)window.ShortsBrowser.setNativeRecents('[]');}catch(e){}", null);
                }
            } catch (Exception ignored) { }
        }
        toast(persisted ? "Browsing history cleared." :
                "History cleared for this session, but Android could not confirm the saved change. Try again.");
    }

    private void removeSavedPage(String key, String url) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        JSONArray old = readArray(prefs.getString(key, "[]"));
        JSONArray kept = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !url.equals(item.optString("url", ""))) kept.put(item);
        }
        prefs.edit().putString(key, kept.toString()).apply();
    }

    private void showPageDownloads() {
        final WebView current = webView;
        if (current == null || current.getUrl() == null || isTrustedAppPage(current.getUrl())) {
            new AlertDialog.Builder(this).setTitle("Page downloads")
                    .setMessage("Open a webpage that offers files directly, then tap download again. Only genuine file links are listed - pages, app stores and streams are skipped.")
                    .setPositiveButton("Paste file link", (d, w) -> showDirectDownloadPrompt())
                    .setNegativeButton("Browse first", null).show();
            return;
        }
        Uri page = safeUri(current.getUrl());
        if (!isHttpPage(page)) { toast("Open a webpage to look for direct files."); return; }
        final String scannedUrl = current.getUrl();
        // The scan reads the page as it is right now; results that load later are not included.
        if (current.getProgress() < 100) toast("Page still loading. Tap download again when it finishes for complete results.");
        current.evaluateJavascript(PageMediaScanner.JS, json -> {
            if (isFinishing() || current != webView || !scannedUrl.equals(current.getUrl())) return;
            ArrayList<PageMediaScanner.Entry> found = PageMediaScanner.parse(json);
            if (found.isEmpty()) {
                new AlertDialog.Builder(this).setTitle("No direct files found")
                        .setMessage("This page does not link to a direct downloadable file. Embedded players, streaming video and protected media are not extracted.\n\nYou can still paste a direct file link supplied by the site.")
                        .setPositiveButton("Paste file link", (d, w) -> showDirectDownloadPrompt())
                        .setNegativeButton("Close", null).show();
                return;
            }
            showDownloadSelectionSheet(current, scannedUrl, found);
        });
    }

    /** Generic download selector for files exposed directly by the current page.
     * This changes presentation only; it does not bypass website protections or access media streams.
     */
    /** File type hints in the selector are based on the site's link metadata, not verified bytes. */
    private String downloadLinkCategory(PageMediaScanner.Entry entry) {
        String mime = entry.mime == null ? "" : entry.mime.toLowerCase(java.util.Locale.ROOT);
        // Extension may sit in the path, a query value (dl.php?file=song.mp3) or a download hint.
        String ext = PageMediaScanner.extensionOf(entry.url);
        if (ext.isEmpty()) ext = DirectDownloadPolicy.fileExtension(entry.filenameHint);
        if (ext.isEmpty()) ext = DirectDownloadPolicy.fileExtension(DirectDownloadPolicy.filenameFromUrl(entry.url));
        if (mime.startsWith("video/") || ext.matches("mp4|m4v|webm|mov|mkv|avi|3gp|flv|wmv|mpg|mpeg|ogv")) return "VIDEO";
        if (mime.startsWith("audio/") || ext.matches("mp3|m4a|aac|ogg|oga|opus|wav|flac|wma|mka")) return "AUDIO";
        if (mime.equals("application/pdf") || ext.equals("pdf")) return "PDF";
        if (mime.equals("application/epub+zip") || mime.startsWith("text/") && !mime.equals("text/html")
                || mime.contains("word") || mime.contains("spreadsheet") || mime.contains("presentation")
                || ext.matches("docx|xlsx|pptx|epub")) return "DOCUMENT";
        if (mime.equals("application/zip") || mime.contains("rar") || mime.contains("7z") || ext.matches("zip|rar|7z")) return "ARCHIVE";
        if (mime.equals("application/vnd.android.package-archive") || ext.equals("apk")) return "APP · APK installer";
        return "FILE · Unverified type";
    }

    /** Representative vector glyph for each type of direct file offered by a page. */
    private int downloadLinkIcon(String kind) {
        if ("VIDEO".equals(kind)) return R.drawable.ic_file_video;
        if ("AUDIO".equals(kind)) return R.drawable.ic_file_audio;
        if ("PDF".equals(kind) || "DOCUMENT".equals(kind)) return R.drawable.ic_file_document;
        if ("ARCHIVE".equals(kind)) return R.drawable.ic_file_archive;
        if (kind != null && kind.startsWith("APP")) return R.drawable.ic_file_app;
        return R.drawable.ic_file_generic;
    }

    private int downloadLinkTint(String kind) {
        if ("VIDEO".equals(kind)) return Color.rgb(239, 192, 81);
        if ("AUDIO".equals(kind)) return Color.rgb(188, 170, 242);
        if ("PDF".equals(kind)) return Color.rgb(236, 154, 140);
        if ("DOCUMENT".equals(kind)) return Color.rgb(126, 194, 226);
        if ("ARCHIVE".equals(kind)) return Color.rgb(120, 203, 194);
        if (kind != null && kind.startsWith("APP")) return Color.rgb(126, 207, 160);
        return Color.rgb(176, 186, 202);
    }

    private int downloadLinkPlate(String kind) {
        if ("VIDEO".equals(kind)) return Color.rgb(54, 45, 28);
        if ("AUDIO".equals(kind)) return Color.rgb(42, 36, 56);
        if ("PDF".equals(kind)) return Color.rgb(55, 34, 34);
        if ("DOCUMENT".equals(kind)) return Color.rgb(28, 43, 54);
        if ("ARCHIVE".equals(kind)) return Color.rgb(26, 48, 50);
        if (kind != null && kind.startsWith("APP")) return Color.rgb(26, 49, 38);
        return Color.rgb(37, 44, 56);
    }

    private void showDownloadSelectionSheet(WebView source, String pageUrl, ArrayList<PageMediaScanner.Entry> entries) {
        if (entries.isEmpty()) return;
        final int GOLD = Color.rgb(239, 192, 81);
        final int WHITE = Color.rgb(242, 244, 248);
        final int MUTED = Color.rgb(158, 168, 184);
        final int PANEL = Color.rgb(23, 27, 34);
        final Dialog dialog = new Dialog(this);

        final int CARD = Color.rgb(28, 34, 46);
        final int CHIP = Color.rgb(37, 43, 56);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(panelShape(PANEL, 22));
        sheet.setPadding(dp(18), dp(18), dp(18), dp(18));

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        ImageView titleIcon = new ImageView(this);
        titleIcon.setImageResource(R.drawable.ic_nav_download);
        titleIcon.setColorFilter(GOLD);
        titleIcon.setPadding(dp(9), dp(9), dp(9), dp(9));
        titleIcon.setBackground(panelShape(Color.rgb(54, 45, 28), 13));
        heading.addView(titleIcon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout headingText = new LinearLayout(this);
        headingText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0, -2, 1);
        headingParams.setMargins(dp(11), 0, 0, 0);
        TextView title = sheetText("Page downloads", 19, WHITE);
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        headingText.addView(title);
        String pageHost = DirectDownloadPolicy.hostLabel(pageUrl);
        String countLabel = entries.size() + (entries.size() == 1 ? " direct file" : " direct files");
        TextView subtitle = sheetText(pageHost.isEmpty() ? countLabel : countLabel + " · " + pageHost, 12, MUTED);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        headingText.addView(subtitle);
        heading.addView(headingText, headingParams);
        TextView close = sheetText("×", 24, WHITE);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close downloads panel");
        close.setBackground(panelShape(CHIP, 12));
        close.setClickable(true); close.setFocusable(true);
        close.setOnClickListener(v -> dialog.dismiss());
        heading.addView(close, new LinearLayout.LayoutParams(dp(38), dp(38)));
        sheet.addView(heading, new LinearLayout.LayoutParams(-1, dp(50)));

        View divider = new View(this);
        divider.setBackgroundColor(Color.rgb(45, 52, 66));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.setMargins(0, dp(12), 0, dp(4));
        sheet.addView(divider, dividerParams);

        int allCount = entries.size();
        int videoCount = 0, audioCount = 0, otherCount = 0;
        for (PageMediaScanner.Entry entry : entries) {
            String entryKind = downloadLinkCategory(entry);
            if ("VIDEO".equals(entryKind)) videoCount++;
            else if ("AUDIO".equals(entryKind)) audioCount++;
            else otherCount++;
        }
        LinearLayout selectRow = new LinearLayout(this);
        selectRow.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox selectAll = new CheckBox(this);
        selectAll.setText("Select all");
        selectAll.setTextSize(13);
        selectAll.setTextColor(WHITE);
        selectAll.setButtonTintList(ColorStateList.valueOf(GOLD));
        selectRow.addView(selectAll, new LinearLayout.LayoutParams(0, dp(42), 1f));
        final TextView selectedSummary = sheetText("None selected", 11, MUTED);
        selectedSummary.setGravity(Gravity.END);
        selectRow.addView(selectedSummary, new LinearLayout.LayoutParams(-2, -2));
        sheet.addView(selectRow, new LinearLayout.LayoutParams(-1, dp(42)));
        // Filter the website's offered direct links by media type, hiding empty groups.
        LinearLayout typeTabs = new LinearLayout(this);
        typeTabs.setGravity(Gravity.CENTER_VERTICAL);
        typeTabs.setPadding(0, 0, 0, dp(8));
        final TextView noTypeMatches = sheetText("No direct files of this type were found on this page.", 11, MUTED);
        noTypeMatches.setVisibility(View.GONE);
        final ArrayList<TextView> typeButtons = new ArrayList<>();
        final ArrayList<CheckBox> filteredRows = new ArrayList<>();
        final ArrayList<View> rowCards = new ArrayList<>();
        for (String category : new String[]{"All", "Videos", "Music", "Files"}) {
            int categoryCount;
            if ("All".equals(category)) categoryCount = allCount;
            else if ("Videos".equals(category)) categoryCount = videoCount;
            else if ("Music".equals(category)) categoryCount = audioCount;
            else categoryCount = otherCount;
            if (!"All".equals(category) && categoryCount == 0) continue;
            TextView tab = sheetText(category + " · " + categoryCount, 11, "All".equals(category) ? PANEL : WHITE);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setTag(category);
            tab.setBackground(panelShape("All".equals(category) ? GOLD : CHIP, 11));
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(0, dp(35), 1f);
            tabParams.rightMargin = dp(5);
            typeTabs.addView(tab, tabParams); typeButtons.add(tab);
            tab.setOnClickListener(v -> {
                for (int j=0; j<typeButtons.size(); j++) {
                    TextView button = typeButtons.get(j);
                    boolean active = category.equals(button.getTag());
                    button.setBackground(panelShape(active ? GOLD : CHIP, 11));
                    button.setTextColor(active ? PANEL : WHITE);
                }
                int matchCount = 0;
                for (int j=0; j<filteredRows.size(); j++) {
                    String kind = downloadLinkCategory(entries.get(j));
                    boolean shown = "All".equals(category)
                            || "Videos".equals(category) && "VIDEO".equals(kind)
                            || "Music".equals(category) && "AUDIO".equals(kind)
                            || "Files".equals(category) && !"VIDEO".equals(kind) && !"AUDIO".equals(kind);
                    rowCards.get(j).setVisibility(shown ? View.VISIBLE : View.GONE);
                    filteredRows.get(j).setVisibility(shown ? View.VISIBLE : View.GONE);
                    if (shown) matchCount++;
                }
                noTypeMatches.setVisibility(matchCount == 0 ? View.VISIBLE : View.GONE);
                // Reset ALL selections when changing categories. Previously hidden rows
                // could remain checked and be downloaded without appearing on screen.
                for (CheckBox row : filteredRows) row.setChecked(false);
                selectAll.setChecked(false);
            });
        }
        sheet.addView(typeTabs);
        sheet.addView(noTypeMatches);
        ScrollView scrolling = new ScrollView(this);
        scrolling.setFillViewport(false);
        scrolling.setVerticalScrollBarEnabled(false);
        LinearLayout fileList = new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        fileList.setPadding(0, dp(4), 0, dp(8));
        scrolling.addView(fileList);
        sheet.addView(scrolling, new LinearLayout.LayoutParams(-1, 0, 1f));

        ArrayList<CheckBox> checkboxes = new ArrayList<>();
        boolean[] selected = new boolean[entries.size()];
        Button download = new Button(this);
        download.setTextSize(13);
        download.setAllCaps(false);
        download.setTextColor(Color.rgb(25, 27, 31));
        download.setBackground(panelShape(GOLD, 13));
        Runnable refresh = () -> {
            int count = 0;
            for (boolean item : selected) if (item) count++;
            download.setText(count == 0 ? "Select files" : "Download " + count + (count == 1 ? " file" : " files"));
            download.setEnabled(count > 0);
            download.setAlpha(count > 0 ? 1f : .5f);
            selectedSummary.setText(count == 0 ? "None selected" : count + " selected");
            selectedSummary.setTextColor(count == 0 ? MUTED : GOLD);
        };
        for (int i = 0; i < entries.size(); i++) {
            final int position = i;
            PageMediaScanner.Entry file = entries.get(i);
            String kind = downloadLinkCategory(file);
            LinearLayout rowCard = new LinearLayout(this);
            rowCard.setOrientation(LinearLayout.HORIZONTAL);
            rowCard.setGravity(Gravity.CENTER_VERTICAL);
            rowCard.setPadding(dp(9), dp(9), dp(4), dp(9));
            GradientDrawable rowShape = panelShape(CARD, 14);
            rowShape.setStroke(dp(1), Color.rgb(45, 52, 66));
            rowCard.setBackground(rowShape);

            ImageView icon = new ImageView(this);
            icon.setImageResource(downloadLinkIcon(kind));
            icon.setColorFilter(downloadLinkTint(kind));
            icon.setPadding(dp(8), dp(8), dp(8), dp(8));
            icon.setBackground(panelShape(downloadLinkPlate(kind), 11));
            icon.setContentDescription(kind + " file");
            rowCard.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

            LinearLayout copy = new LinearLayout(this);
            copy.setOrientation(LinearLayout.VERTICAL);
            TextView kindLabel = sheetText(kind, 10, downloadLinkTint(kind));
            kindLabel.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
            kindLabel.setLetterSpacing(.06f);
            kindLabel.setSingleLine(true);
            kindLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
            copy.addView(kindLabel);
            TextView fileName = sheetText(file.title, 13, WHITE);
            fileName.setMaxLines(2);
            fileName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            copy.addView(fileName);
            String detail = DirectDownloadPolicy.detailLine(file.url, file.filenameHint);
            if (!detail.isEmpty()) {
                TextView detailView = sheetText(detail, 10, MUTED);
                detailView.setSingleLine(true);
                detailView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                copy.addView(detailView);
            }
            LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, -2, 1f);
            copyParams.setMargins(dp(10), 0, dp(4), 0);
            rowCard.addView(copy, copyParams);

            CheckBox checkbox = new CheckBox(this);
            checkbox.setButtonTintList(ColorStateList.valueOf(GOLD));
            checkbox.setContentDescription("Select " + file.title);
            checkbox.setPadding(0, 0, 0, 0);
            rowCard.addView(checkbox, new LinearLayout.LayoutParams(dp(44), dp(48)));
            rowCard.setClickable(true);
            rowCard.setOnClickListener(v -> checkbox.toggle());
            checkbox.setOnCheckedChangeListener((view, isChecked) -> {
                selected[position] = isChecked;
                rowShape.setStroke(dp(1), isChecked ? GOLD : Color.rgb(45, 52, 66));
                rowShape.setColor(isChecked ? Color.rgb(38, 35, 28) : CARD);
                refresh.run();
            });
            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(-1, -2);
            itemParams.setMargins(0, 0, 0, dp(8));
            fileList.addView(rowCard, itemParams);
            rowCards.add(rowCard);
            checkboxes.add(checkbox);
            filteredRows.add(checkbox);
        }
        selectAll.setOnCheckedChangeListener((view, checked) -> {
            for (CheckBox checkbox : checkboxes) if (checkbox.getVisibility() == View.VISIBLE) checkbox.setChecked(checked);
            refresh.run();
        });
        refresh.run();

        TextView note = sheetText("Only files offered directly by this page can be saved. Streams and protected media are never extracted.", 10, MUTED);
        note.setPadding(0, dp(8), 0, dp(9));
        sheet.addView(note, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout secondaryActions = new LinearLayout(this);
        secondaryActions.setOrientation(LinearLayout.HORIZONTAL);
        Button downloads = new Button(this);
        downloads.setText("Open Downloads");
        downloads.setTextSize(12);
        downloads.setAllCaps(false);
        downloads.setTextColor(WHITE);
        downloads.setBackground(panelShape(CHIP, 12));
        downloads.setOnClickListener(v -> { dialog.dismiss(); openLibrary("downloads"); });
        secondaryActions.addView(downloads, new LinearLayout.LayoutParams(0, dp(42), 1f));
        Button paste = new Button(this);
        paste.setText("Paste file link");
        paste.setTextSize(12);
        paste.setAllCaps(false);
        paste.setTextColor(WHITE);
        paste.setBackground(panelShape(CHIP, 12));
        LinearLayout.LayoutParams pasteParams = new LinearLayout.LayoutParams(0, dp(42), 1f);
        pasteParams.leftMargin = dp(8);
        secondaryActions.addView(paste, pasteParams);
        paste.setOnClickListener(v -> { dialog.dismiss(); showDirectDownloadPrompt(); });
        sheet.addView(secondaryActions, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, dp(48));
        actionParams.topMargin = dp(8);
        sheet.addView(download, actionParams);
        download.setOnClickListener(v -> {
            if (source != webView || !pageUrl.equals(source.getUrl())) {
                toast("The page changed. Scan it again before downloading.");
                dialog.dismiss();
                return;
            }
            int queued = 0;
            for (int i = 0; i < entries.size(); i++) {
                if (!selected[i]) continue;
                PageMediaScanner.Entry file = entries.get(i);
                String disposition = file.filenameHint.isEmpty() ? null
                        : "attachment; filename=\"" + file.filenameHint + "\"";
                if (enqueueBrowserDownload(file.url, source.getSettings().getUserAgentString(),
                        disposition, file.mime, pageUrl)) queued++;
            }
            dialog.dismiss();
            if (queued > 0) openLibrary("downloads");
            else toast("No downloads started. Check the link or storage permission.");
        });

        dialog.setContentView(sheet);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.60f);
        }
        dialog.show();
        if (window != null) {
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            int maxHeight = Math.max(dp(320), screenHeight - dp(72));
            int contentHeight = dp(352) + Math.min(entries.size(), 4) * dp(72);
            int dialogHeight = Math.min(maxHeight, Math.min(dp(640), contentHeight));
            window.setGravity(Gravity.CENTER);
            window.setLayout(Math.min(screenWidth - dp(24), dp(424)), dialogHeight);
        }
    }

    private GradientDrawable panelShape(int fillColor, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private TextView sheetText(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        return view;
    }

    /** User-pasted link is saved only after explicit confirmation; no page scraping or login bypass. */
    private void showDirectDownloadPrompt() {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setHint("https://example.com/video.mp4");
        field.setSelectAllOnFocus(true);
        int space = dp(18);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(space, dp(4), space, dp(4));
        wrap.addView(field, new LinearLayout.LayoutParams(-1, dp(52)));
        new AlertDialog.Builder(this)
                .setTitle("Download from link")
                .setMessage("Paste a direct file URL supplied by the website. A webpage URL or streaming playlist is not a downloadable video file.")
                .setView(wrap)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Download", (d, w) -> {
                    String link = field.getText().toString().trim();
                    Uri uri = safeUri(link);
                    if (!isHttpPage(uri) || uri.getHost() == null || uri.getHost().isEmpty()
                            || isStreamingPlaylist(uri)) {
                        toast("Paste a valid direct HTTP or HTTPS file link, not a streaming playlist.");
                        return;
                    }
                    String page = webView == null ? null : webView.getUrl();
                    String agent = webView == null ? null : webView.getSettings().getUserAgentString();
                    if (enqueueBrowserDownload(link, agent, null, null, page)) openLibrary("downloads");
                }).show();
    }

    private boolean isStreamingPlaylist(Uri uri) {
        String path = uri == null ? null : uri.getPath();
        return path != null && path.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(m3u8|mpd)$");
    }

    private void enqueueBrowserDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        enqueueBrowserDownload(url, userAgent, contentDisposition, mimeType,
                webView == null ? null : webView.getUrl());
    }

    private boolean enqueueBrowserDownload(String url, String userAgent, String contentDisposition, String mimeType, String pageUrl) {
        Uri uri = safeUri(url);
        if (uri == null || !isHttpPage(uri) || uri.getHost() == null || isStreamingPlaylist(uri)) {
            toast("This isn't a supported direct file link.");
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
        try {
            String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
            name = name.replaceAll("[\\\\/\\r\\n\\t]", "_").trim();
            if (name.isEmpty() || ".".equals(name) || "..".equals(name)) name = "download";
            String directReferer = (pageUrl != null && isHttpPage(safeUri(pageUrl)) && !isTrustedAppPage(pageUrl))
                    ? pageUrl : "";
            if (ManagedDownloadService.enqueue(this, name, url, userAgent, mimeType, directReferer)) {
                toast("Download started. Open Downloads to pause or share files.");
                return true;
            }
            toast("Unable to queue managed download; trying Android downloads.");
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE_STORAGE);
                toast("Allow storage access, then try this file again.");
                return false;
            }
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(name);
            request.setDescription("Downloading with Shorts Browser");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
            request.setAllowedOverMetered(!DownloadPolicy.wifiOnly(this));
            if (DownloadPolicy.wifiOnly(this)) request.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI);
            request.setAllowedOverRoaming(false);
            if (DownloadPolicy.lowSpace(this)) toast("Storage is running low. Check available space before saving large files.");
            if (mimeType != null && !mimeType.trim().isEmpty()) request.setMimeType(mimeType);
            if (userAgent != null && !userAgent.trim().isEmpty()) request.addRequestHeader("User-Agent", userAgent);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null && !cookies.isEmpty()) request.addRequestHeader("Cookie", cookies);
            String referer = pageUrl;
            if (referer != null && isHttpPage(safeUri(referer)) && !isTrustedAppPage(referer))
                request.addRequestHeader("Referer", referer);
            // Android DownloadManager does not overwrite existing file names. Give the
            // actual destination a unique suffix but keep the friendly title in-app.
            int dot = name.lastIndexOf('.');
            String suffix = "_" + System.currentTimeMillis() + "_" + DOWNLOAD_SERIAL.incrementAndGet();
            String savedName = dot > 0 ? name.substring(0, dot) + suffix + name.substring(dot) : name + suffix;
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, savedName);
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Android download service is unavailable.");
            long id = manager.enqueue(request);
            DownloadStore.add(this, id, name, url, userAgent, mimeType, referer);
            toast("Download added. Open Library → Downloads to track it.");
            return true;
        } catch (Exception e) {
            toast("Could not start the download. Check the URL, storage and network settings.");
            return false;
        }
    }

    private void setBrowserChromeVisible(boolean visible) {
        int state = visible ? View.VISIBLE : View.GONE;
        if (browserBar != null) browserBar.setVisibility(state);
        if (navigationHost != null && navigationHost != browserBar) navigationHost.setVisibility(state);
        // The app home and Settings still show their own in-page navigation.
    }

    /** Keep Android 13+ system Back aligned with the WebView/tab stack, including Android 16. */
    private void updateSystemBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean needsAppBack = searchScreenVisible || (webView != null && (
                webTabs.size() > 1 || webView.canGoBack()
                || (webView.getUrl() != null && !isTrustedAppPage(webView.getUrl()))));
        OnBackInvokedDispatcher dispatcher = getOnBackInvokedDispatcher();
        if (needsAppBack && systemBackCallback == null) {
            systemBackCallback = this::handleBackNavigation;
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, systemBackCallback);
        } else if (!needsAppBack && systemBackCallback != null) {
            dispatcher.unregisterOnBackInvokedCallback(systemBackCallback);
            systemBackCallback = null;
        }
    }

    private void setSearchScreenVisible(boolean visible) {
        searchScreenVisible = visible;
        updateSystemBackCallback();
    }

    private void handleBackNavigation() {
        if (fullScreenView != null) { hideFullScreenVideo(); return; }
        if (webView != null && readerModeTabs.contains(webView)) {
            WebView readerTab = webView;
            readerTab.evaluateJavascript("(function(){var e=document.getElementById('__shorts_reader_host');if(e){e.remove();return 'closed';}return 'none';})()", result -> {
                readerModeTabs.remove(readerTab);
                if (!"\"closed\"".equals(result)) handleBackNavigation();
            });
            return;
        }
        if (searchScreenVisible) {
            setSearchScreenVisible(false);
            if (webView != null && isTrustedAppPage(webView.getUrl())) {
                webView.evaluateJavascript("if(window.ShortsBrowser){window.ShortsBrowser.backToHome();}else{location.replace('" + HOME_URL + "');}", null);
                setBrowserChromeVisible(false);
            }
            return;
        }
        if (webView != null && webView.canGoBack()) { webView.goBack(); return; }
        if (webTabs.size() > 1) { closeCurrentTab(); updateSystemBackCallback(); return; }
        if (webView != null && !isTrustedAppPage(webView.getUrl())) { goHome(); updateSystemBackCallback(); return; }
        finish();
    }

    private void toggleReaderMode() {
        WebView target = webView;
        Uri page = target == null ? null : safeUri(target.getUrl());
        if (target == null || !isHttpPage(page)) {
            toast("Open a website article before using Reader mode.");
            return;
        }
        target.evaluateJavascript(READER_MODE_SCRIPT, result -> {
            if ("\"enabled\"".equals(result)) {
                readerModeTabs.add(target);
                toast("Reader mode is on. Text and theme controls are available at the top.");
            } else if ("\"disabled\"".equals(result)) {
                readerModeTabs.remove(target);
                toast("Reader mode closed.");
            } else if ("\"unavailable\"".equals(result)) {
                toast("This page does not contain enough readable article text.");
            } else {
                toast("Reader mode could not open on this page.");
            }
        });
    }

    private void updateBrowserBar(Uri target) {
        if (addressInput == null) return;
        runOnUiThread(() -> {
            if (addressInput.hasFocus()) return;
            if (target == null || isTrustedAppPage(target.toString())) {
                addressInput.setText("");
                addressInput.setHint("Search or enter website");
            } else {
                addressInput.setHint("Search or enter website");
                addressInput.setText(target.toString());
            }
        });
    }

    private void moveNavItem(LinearLayout from, int index, LinearLayout to, int destination) {
        View item = from.getChildAt(index);
        from.removeViewAt(index);
        to.addView(item, destination, navSize(to));
    }

    private LinearLayout.LayoutParams navSize(LinearLayout host) {
        return host == browserBar ? new LinearLayout.LayoutParams(dp(48), dp(48))
                : new LinearLayout.LayoutParams(0, dp(48), 1f);
    }

    private void addBrowserButton(int iconRes, String description, boolean accent, Runnable action) {
        addBrowserButton(browserBar, iconRes, description, accent, action);
    }

    private void addBrowserButton(LinearLayout host, int iconRes, String description, boolean accent, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconRes);
        button.setColorFilter(accent ? Color.rgb(212, 168, 79) : Color.rgb(220, 224, 234));
        button.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setContentDescription(description);
        button.setFocusable(true);
        button.setClickable(true);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(accent ? Color.rgb(53, 44, 27) : Color.TRANSPARENT);
        surface.setCornerRadius(dp(10));
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.rgb(82, 88, 100)), surface, null));
        host.addView(button, navSize(host));
        button.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
    }

    private void addTabCountButton(LinearLayout host) {
        FrameLayout holder = new FrameLayout(this);
        ImageButton icon = new ImageButton(this);
        icon.setImageResource(R.drawable.ic_nav_tabs);
        icon.setColorFilter(Color.rgb(220, 224, 234));
        icon.setPadding(dp(12), dp(12), dp(12), dp(12));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackgroundColor(Color.TRANSPARENT);
        icon.setContentDescription("Show open tabs");
        holder.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        tabCountBadge = new TextView(this);
        tabCountBadge.setGravity(Gravity.CENTER);
        tabCountBadge.setTextSize(9);
        tabCountBadge.setTypeface(null, android.graphics.Typeface.BOLD);
        tabCountBadge.setTextColor(Color.rgb(21, 24, 31));
        tabCountBadge.setBackground(panelShape(Color.rgb(212, 168, 79), 8));
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP | Gravity.END);
        badgeLp.setMargins(0, dp(2), dp(2), 0);
        holder.addView(tabCountBadge, badgeLp);
        holder.setContentDescription("Open tabs");
        holder.setFocusable(true);
        holder.setClickable(true);
        holder.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            showTabsDialog();
        });
        icon.setOnClickListener(v -> holder.performClick());
        host.addView(holder, navSize(host));
        updateTabCountBadge();
    }

    private void updateTabCountBadge() {
        if (tabCountBadge == null) return;
        int count = webTabs.size();
        tabCountBadge.setText(Integer.toString(count));
        // Expand the pill for two-digit counts (10–12) instead of clipping the digits.
        int width = dp(count > 9 ? 23 : 16);
        ViewGroup.LayoutParams raw = tabCountBadge.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams badgeLp = (FrameLayout.LayoutParams) raw;
            if (badgeLp.width != width) {
                badgeLp.width = width;
                tabCountBadge.setLayoutParams(badgeLp);
            }
        }
        tabCountBadge.setPadding(count > 9 ? dp(3) : 0, 0, count > 9 ? dp(3) : 0, 0);
        View parent = (View) tabCountBadge.getParent();
        if (parent != null) parent.setContentDescription("Open tabs: " + count);
    }

    private void showFullScreenVideo(View customView, WebChromeClient.CustomViewCallback callback) {
        if (fullScreenView != null) { callback.onCustomViewHidden(); return; }
        fullScreenView = customView; fullScreenCallback = callback;
        previousOrientation = getRequestedOrientation();
        // Full-screen website videos can follow the physical device rotation.
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        View decor = getWindow().getDecorView();
        previousSystemUiVisibility = decor.getSystemUiVisibility();
        fullScreenContainer = new FrameLayout(this); fullScreenContainer.setBackgroundColor(Color.BLACK);
        fullScreenContainer.addView(customView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ((FrameLayout) decor).addView(fullScreenContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void hideFullScreenVideo() {
        if (fullScreenView == null) return;
        try {
            View decor = getWindow().getDecorView();
            if (fullScreenContainer != null && fullScreenContainer.getParent() == decor) ((FrameLayout) decor).removeView(fullScreenContainer);
            decor.setSystemUiVisibility(previousSystemUiVisibility);
        } catch (Exception ignored) {}
        try { if (fullScreenCallback != null) fullScreenCallback.onCustomViewHidden(); } catch (Exception ignored) {}
        setRequestedOrientation(previousOrientation);
        fullScreenView = null; fullScreenCallback = null; fullScreenContainer = null;
    }

    @Override protected void onPause() {
        // WebView.onPause is per-view. Never call pauseTimers(), which is process-global
        // and would also stop timers in the Bible and Games activities.
        boolean restrictNetwork = backgroundNetworkRestrictionEnabled();
        boolean pauseMedia = batterySaverEnabled();
        for (WebView tab : new ArrayList<>(webTabs)) {
            try {
                if (pauseMedia) pauseWebsiteMedia(tab);
                if (restrictNetwork) {
                    if (loadingTabs.contains(tab)) {
                        String pendingUrl = tab.getUrl();
                        Uri pendingUri = safeUri(pendingUrl);
                        if (pendingUrl != null && pendingUrl.length() <= 2048
                                && isHttpPage(pendingUri) && pendingUri.getUserInfo() == null) {
                            deferredTabUrls.put(tab, pendingUrl);
                        }
                        tab.stopLoading();
                        loadingTabs.remove(tab);
                    }
                    setBackgroundNetworkBlocked(tab, true);
                    backgroundNetworkRestrictedTabs.add(tab);
                }
                tab.onPause();
            } catch (Exception ignored) { }
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        for (int i = 0; i < webTabs.size(); i++) {
            WebView tab = webTabs.get(i);
            try {
                if (i == activeTabIndex) {
                    boolean wasNetworkRestricted = backgroundNetworkRestrictedTabs.remove(tab);
                    setBackgroundNetworkBlocked(tab, false);
                    applyDataSaverSettings(tab.getSettings());
                    tab.onResume();
                    if (wasNetworkRestricted) {
                        if (deferredTabUrls.containsKey(tab)) loadDeferredTab(tab);
                        else confirmNetworkReload(tab);
                    }
                } else {
                    if (backgroundNetworkRestrictionEnabled()) {
                        setBackgroundNetworkBlocked(tab, true);
                        backgroundNetworkRestrictedTabs.add(tab);
                    }
                    tab.onPause();
                }
            } catch (Exception ignored) { }
        }
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                || level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            // Tab previews are expendable; addresses and live WebViews are preserved.
            tabPreviews.clear();
        }
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        tabPreviews.clear();
    }

    @Override public void onBackPressed() {
        handleBackNavigation();
    }

    private boolean isTrustedAppPage(String rawUrl) {
        Uri uri = safeUri(rawUrl);
        return uri != null && "https".equalsIgnoreCase(uri.getScheme())
                && "appassets.androidplatform.net".equalsIgnoreCase(uri.getHost())
                && uri.getPath() != null && uri.getPath().startsWith("/assets/");
    }
    private boolean isTrustedAppPage(Uri uri) { return uri != null && isTrustedAppPage(uri.toString()); }
    private boolean isHttpPage(Uri uri) { return uri != null && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())); }
    private Uri safeUri(String value) { try { return value == null || value.trim().isEmpty() ? null : Uri.parse(value.trim()); } catch (Exception ignored) { return null; } }
    private String lower(String value) { return value == null ? "" : value.toLowerCase(); }
    private String enc(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch (UnsupportedEncodingException ignored) { return value; } }
    private String cleanTitle(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value.trim(); }
    private JSONArray readArray(String raw) { try { return new JSONArray(raw); } catch (Exception ignored) { return new JSONArray(); } }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATIONS && grantResults.length > 0 && grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            toast("Downloads still work, but Android may not show download notifications.");
        }
    }

    private void toast(String message) { runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show()); }
}
