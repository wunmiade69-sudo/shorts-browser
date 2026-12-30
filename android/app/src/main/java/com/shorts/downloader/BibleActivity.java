package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Offline reading library is isolated from the browser and the encrypted Private Vault. */
public final class BibleActivity extends EdgeToEdgeActivity {
    private WebView reader;
    private static final int EXPORT_NOTES = 5010, IMPORT_NOTES = 5011;
    private static final int EXPORT_HYMNS = 5012, IMPORT_HYMNS = 5013;
    private static final int MAX_BACKUP_BYTES = 2 * 1024 * 1024;
    private String pendingHymnExportCollection = "cs";
    private int readerSafeTopDp;
    private int readerSafeBottomDp;
    private static final String HOME = "https://appassets.androidplatform.net/assets/reading/index.html";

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
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                applyReaderSafeAreaCss();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                // Local navigation actions are accepted only from the bundled reading library.
                if ("shorts".equals(url.getScheme()) && "backup".equals(url.getHost())) {
                    String action=url.getPath();
                    if ("/export".equals(action))runOnUiThread(BibleActivity.this::startExport);
                    else if ("/import".equals(action))runOnUiThread(BibleActivity.this::confirmImport);
                    return true;
                }
                if ("shorts".equals(url.getScheme()) && "hymns".equals(url.getHost())) {
                    String action=url.getPath();
                    if ("/export".equals(action)) {
                        String collection=url.getQueryParameter("collection");
                        runOnUiThread(()->startHymnExport(collection));
                    } else if ("/import".equals(action)) runOnUiThread(BibleActivity.this::confirmHymnImport);
                    return true;
                }
                // Explicit return to the browser from both Bible home and reading detail.
                if ("shorts".equals(url.getScheme()) && "home".equals(url.getHost())) {
                    runOnUiThread(BibleActivity.this::finish);
                    return true;
                }
                if ("appassets.androidplatform.net".equals(url.getHost()) &&
                        "https".equals(url.getScheme()) && url.getPath() != null &&
                        (url.getPath().startsWith("/assets/reading/") ||
                         url.getPath().startsWith("/assets/scripture/") ||
                         url.getPath().startsWith("/assets/quran/"))) return false;
                if (!"https".equals(url.getScheme())) return true;
                try { startActivity(new Intent(Intent.ACTION_VIEW, url)); }
                catch (ActivityNotFoundException ignored) { }
                return true;
            }
        });
        setContentView(reader);
        String section = getIntent().getStringExtra("section");
        if (section == null || section.isEmpty() || "home".equals(section)) {
            // The Reading Library tile should open the choice screen first, not jump straight into the Bible.
            reader.loadUrl(HOME);
        } else if ("bible".equals(section) || "quran".equals(section) || "notes".equals(section) || "saved".equals(section)) {
            reader.loadUrl(HOME + "#" + section);
        } else {
            reader.loadUrl(HOME);
        }
    }
    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        if (reader == null) return;
        // Keep the WebView drawing edge-to-edge, but move its HTML controls below
        // the status bar and above the gesture area using the real device insets.
        // This replaces EdgeToEdgeActivity's generic view-padding listener for this
        // HTML screen, avoiding a CSS/native double inset on Android 15+.
        ViewCompat.setOnApplyWindowInsetsListener(reader, (view, windowInsets) -> {
            Insets safe = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            float density = getResources().getDisplayMetrics().density;
            readerSafeTopDp = Math.max(0, Math.round(safe.top / density));
            readerSafeBottomDp = Math.max(0, Math.round(safe.bottom / density));
            view.setPadding(0, 0, 0, 0);
            applyReaderSafeAreaCss();
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(reader);
    }

    private void applyReaderSafeAreaCss() {
        if (reader == null) return;
        String script = "(function(){var r=document.documentElement;"
                + "r.style.setProperty('--native-safe-top','" + readerSafeTopDp + "px');"
                + "r.style.setProperty('--native-safe-bottom','" + readerSafeBottomDp + "px');"
                + "})();";
        reader.evaluateJavascript(script, null);
    }

    private void startExport() {
        new AlertDialog.Builder(this).setTitle("Export reading notes")
                .setMessage("Your notes and bookmarks will be saved as an unencrypted JSON file. Choose a private storage location and do not share the file publicly.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{
                    Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    intent.putExtra(Intent.EXTRA_TITLE,"shorts-reading-backup.json");
                    try{startActivityForResult(intent,EXPORT_NOTES);}
                    catch(ActivityNotFoundException e){showError("No document storage provider available.");}
                }).show();
    }
    private void startHymnExport(String collection) {
        pendingHymnExportCollection = ("english".equals(collection) || "yoruba".equals(collection) || "all".equals(collection)) ? collection : "cs";
        boolean all = "all".equals(pendingHymnExportCollection);
        new AlertDialog.Builder(this).setTitle(all ? "Download all hymns" : "Export offline hymn pack")
                .setMessage(all
                        ? "This saves every bundled hymn collection — English, Yoruba and C&S Classics — as one JSON file you can keep, back up or move to another phone. Only share a pack if you have permission to redistribute its contents."
                        : "The JSON file may contain hymn lyrics. Only share a pack if you have permission to redistribute its contents. Choose a private folder for your copy.")
                .setNegativeButton("Cancel", null).setPositiveButton("Continue", (d,w) -> {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    intent.putExtra(Intent.EXTRA_TITLE, all ? "shorts-all-hymns-offline.json" : "shorts-" + pendingHymnExportCollection + "-hymns-offline.json");
                    try { startActivityForResult(intent, EXPORT_HYMNS); }
                    catch (ActivityNotFoundException e) { showError("No document storage provider available."); }
                }).show();
    }

    private void confirmHymnImport() {
        new AlertDialog.Builder(this).setTitle("Import offline hymn pack")
                .setMessage("Choose a Shorts Browser Hymn Pack JSON file containing lyrics you have permission to store offline. Existing hymns will be kept; matching IDs will be updated. Import only files you trust.")
                .setNegativeButton("Cancel", null).setPositiveButton("Choose pack", (d,w) -> {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    try { startActivityForResult(intent, IMPORT_HYMNS); }
                    catch (ActivityNotFoundException e) { showError("No document picker available."); }
                }).show();
    }

    private void confirmImport() {
        new AlertDialog.Builder(this).setTitle("Restore reading notes")
                .setMessage("Select a backup created by Shorts Browser. Existing notes will be kept; newer copies from the backup will replace matching notes. Import only files you trust.")
                .setNegativeButton("Cancel",null).setPositiveButton("Choose backup",(d,w)->{
                    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    try{startActivityForResult(intent,IMPORT_NOTES);}
                    catch(ActivityNotFoundException e){showError("No document picker available.");}
                }).show();
    }
    private void showError(String message) {
        if(isFinishing())return;
        new AlertDialog.Builder(this).setTitle("Reading backup")
          .setMessage(message).setPositiveButton("OK",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri uri=data.getData();
        if(request==EXPORT_NOTES){
            reader.evaluateJavascript("window.ReaderBackup && JSON.stringify(window.ReaderBackup.exportData())", value->{
                try {
                    Object resultValue=new org.json.JSONTokener(value).nextValue();
                    if(!(resultValue instanceof String))throw new IllegalArgumentException("No notes to export");
                    byte[] bytes=((String)resultValue).getBytes(StandardCharsets.UTF_8);
                    if(bytes.length>MAX_BACKUP_BYTES)throw new IllegalArgumentException("Backup exceeds 2 MB");
                    new Thread(()->{
                        String error=null;
                        try(OutputStream stream=getContentResolver().openOutputStream(uri,"wt")){
                            if(stream==null)throw new IllegalArgumentException("Unable to write backup");
                            stream.write(bytes);stream.flush();
                        }catch(Exception exception){error="Couldn't save backup: "+exception.getMessage();}
                        final String exportError=error;
                        runOnUiThread(()->showError(exportError==null?"Backup saved. Keep the file private.":exportError));
                    },"shorts-notes-export").start();
                }catch(Exception exception){showError("Backup failed: "+exception.getMessage());}
            });
        } else if(request==EXPORT_HYMNS){
            final String collection = pendingHymnExportCollection;
            final String exportCall = "all".equals(collection)
                    ? "window.ReaderOfflineHymns && window.ReaderOfflineHymns.exportAllPacks()"
                    : "window.ReaderOfflineHymns && window.ReaderOfflineHymns.exportPack("+JSONObject.quote(collection)+")";
            reader.evaluateJavascript(exportCall, value -> {
                try {
                    Object resultValue = new org.json.JSONTokener(value).nextValue();
                    if (!(resultValue instanceof String)) throw new IllegalArgumentException("No hymn pack is available");
                    byte[] bytes = ((String)resultValue).getBytes(StandardCharsets.UTF_8);
                    if (bytes.length > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Hymn pack exceeds 2 MB");
                    new Thread(() -> {
                        String error = null;
                        try (OutputStream stream = getContentResolver().openOutputStream(uri, "wt")) {
                            if (stream == null) throw new IllegalArgumentException("Unable to write hymn pack");
                            stream.write(bytes); stream.flush();
                        } catch (Exception exception) { error = "Couldn't export hymns: "+exception.getMessage(); }
                        final String exportError = error;
                        runOnUiThread(() -> showError(exportError == null ? "Offline hymn pack saved." : exportError));
                    }, "shorts-hymn-export").start();
                } catch (Exception exception) { showError("Hymn export failed: "+exception.getMessage()); }
            });
        } else if(request==IMPORT_HYMNS){
            new Thread(() -> {
                String error = null, payload = null;
                try (InputStream stream = getContentResolver().openInputStream(uri)) {
                    if (stream == null) throw new IllegalArgumentException("Cannot read this document");
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream(); byte[] part = new byte[8192]; int count;
                    while ((count = stream.read(part)) != -1) {
                        if (buffer.size() + count > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Hymn pack exceeds 2 MB");
                        buffer.write(part, 0, count);
                    }
                    payload = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                    JSONObject pack = new JSONObject(payload);
                    boolean single = pack.has("hymns");
                    boolean combined = pack.has("collections");
                    if (pack.optInt("format") != 1 || !"Shorts Browser Hymn Pack".equals(pack.optString("app")) || (!single && !combined))
                        throw new IllegalArgumentException("This is not a Shorts Browser Hymn Pack JSON file");
                } catch (Exception exception) { error = "Hymn import failed: "+exception.getMessage(); }
                final String contents = payload, problem = error;
                runOnUiThread(() -> {
                    if (problem != null) { showError(problem); return; }
                    if (reader != null) reader.evaluateJavascript("window.ReaderOfflineHymns && window.ReaderOfflineHymns.importPack("+JSONObject.quote(contents)+")", value -> {
                        if ("true".equals(value)) showError("Hymns imported and saved for offline reading.");
                        else showError("Import failed. The format, collection or hymn content was invalid; existing hymns were kept.");
                    });
                });
            }, "shorts-hymn-import").start();
        } else if(request==IMPORT_NOTES){
            new Thread(()->{
                String error=null, payload=null;
                try(InputStream stream=getContentResolver().openInputStream(uri)){
                    if(stream==null)throw new IllegalArgumentException("Cannot read this document");
                    ByteArrayOutputStream buffer=new ByteArrayOutputStream();byte[] part=new byte[8192];int count;
                    while((count=stream.read(part))!=-1){
                        if(buffer.size()+count>MAX_BACKUP_BYTES)throw new IllegalArgumentException("Backup exceeds 2 MB");
                        buffer.write(part,0,count);
                    }
                    payload=new String(buffer.toByteArray(),StandardCharsets.UTF_8);
                    JSONObject envelope=new JSONObject(payload);
                    if(envelope.optInt("format")!=1)throw new IllegalArgumentException("Unrecognized backup format");
                }catch(Exception exception){error="Import failed: "+exception.getMessage();}
                final String contents=payload, problem=error;
                runOnUiThread(()->{
                    if(problem!=null){showError(problem);return;}
                    if(reader!=null){
                        reader.evaluateJavascript("window.ReaderBackup.restoreData("+JSONObject.quote(contents)+")",value->{
                            if("true".equals(value))showError("Reading notes and bookmarks restored.");
                            else showError("Import failed. Existing notes were kept.");
                        });
                    }
                });
            },"shorts-notes-import").start();
        }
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
