package com.shorts.downloader;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.util.Log;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.Uri;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * v9.5.18 first-party Shorts Transfer. Files travel over local Wi-Fi, not Quick Share.
 * QR delivers a single-session authentication secret. Both devices need this version installed.
 * Receiving is explicitly user initiated and automatically stops when the Activity closes.
 * Initial implementation: QR pairing; same-Wi-Fi and user-approved local-only hotspot.
 * A real two-phone interoperability/security review remains mandatory before wide release.
 */
public final class NearbyTransferActivity extends EdgeToEdgeActivity {
    private static final int PICK_FILES = 6517, WIFI_PERMISSION = 6518, SYSTEM_SHARE_PICK = 6521;
    private static final int BG = 0xff0d111b, PANEL = 0xff1b2230, PANEL2 = 0xff252e40;
    private static final int WHITE = 0xfff7f8fc, MUTED = 0xffa5b3c8, GOLD = 0xffe4b45a;
    private static final int MINT = 0xff57d5b2, STROKE = 0xff354052;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayList<SelectedFile> selected = new ArrayList<>();
    private volatile boolean active, cancelled;
    private boolean lowMemoryDevice;
    private static final String TAG = "ShortsTransfer";
    private volatile Socket socket;
    private volatile TransferSession session;
    private String connectedPeer = "";
    private String chosenCategory = "Files";
    private volatile long lastProgressMs;
    private volatile ServerSocket listener;
    private volatile Thread worker;
    private volatile Network attachedNetwork;
    private ConnectivityManager.NetworkCallback wifiCallback;
    private WifiManager.LocalOnlyHotspotReservation hotspot;
    private byte[] receiveSecret;
    private TransferWire.Ticket pendingWifiTicket;
    private int listenPort;
    private String hotspotSsid = "", hotspotPassword = "";
    private String mode = "home";
    private LinearLayout root, body;
    private TextView statusLabel, progressLabel;
    private android.widget.ProgressBar transferProgress;
    private RadarView radar;
    private LinearLayout pairingCard;
    private LinearLayout receiveControls;
    private AlertDialog approvalDialog;
    private final AtomicBoolean waitingApproval = new AtomicBoolean(false);
    private volatile boolean approvalGranted;
    private volatile CountDownLatch approvalLatch;

    private static final class SelectedFile {
        final Uri uri;
        final TransferWire.Item metadata;
        SelectedFile(Uri uri, TransferWire.Item metadata) { this.uri = uri; this.metadata = metadata; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        ActivityManager memory = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        lowMemoryDevice = memory != null && (memory.isLowRamDevice() || memory.getMemoryClass() <= 128);
        showSystemHome();
    }
    private int d(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(d(radius));
        if (stroke != 0) g.setStroke(d(1), stroke); return g;
    }
    private GradientDrawable gradient(int start, int end, int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {start, end});
        g.setCornerRadius(d(radius)); return g;
    }
    private TextView t(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(value); v.setTextColor(color); v.setTextSize(size);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        v.setGravity(Gravity.CENTER_VERTICAL); v.setLineSpacing(d(2), 1.05f); return v;
    }
    private void label(LinearLayout to, String text, int size, int color, boolean bold, int top) {
        TextView line = t(text, size, color, bold);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = d(top);
        to.addView(line, lp);
    }
    private Button button(String name, boolean accent, View.OnClickListener action) {
        Button b = new Button(this); b.setText(name); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(accent ? BG : WHITE); b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(shape(accent ? GOLD : PANEL2, accent ? 0 : STROKE, 17));
        b.setPadding(d(12), d(8), d(12), d(8)); b.setOnClickListener(action); b.setMinHeight(d(54));
        return b;
    }
    private void addButton(LinearLayout to, String text, boolean primary, View.OnClickListener action) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = d(15);
        to.addView(button(text, primary, action), p);
    }
    private LinearLayout card(int fill) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(d(19),d(19),d(19),d(19)); c.setBackground(shape(fill, STROKE, 24));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=d(15);
        body.addView(c,p); return c;
    }
    private void layout(String title, String subtitle) {
        statusLabel = progressLabel = null;
        transferProgress = null;
        // Release the previous infinite radar animator before rebuilding screens.
        // Retained animators otherwise keep detached Views alive across reconnects.
        if (radar != null) { radar.stop(); radar = null; }
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        setContentView(root);
        LinearLayout toolbar = new LinearLayout(this); toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(d(15),d(6),d(15),d(6));
        TextView back = t("‹", 38, WHITE, false); back.setGravity(Gravity.CENTER);
        toolbar.addView(back,new LinearLayout.LayoutParams(d(45),d(56))); back.setOnClickListener(v->onBackPressed());
        LinearLayout titleCol = new LinearLayout(this); titleCol.setOrientation(LinearLayout.VERTICAL);
        label(titleCol,title,20,WHITE,true,0); label(titleCol,subtitle,12,MUTED,false,1);
        toolbar.addView(titleCol,new LinearLayout.LayoutParams(0,-2,1f));
        TextView help = t("ⓘ", 26, GOLD,true); help.setGravity(Gravity.CENTER);
        toolbar.addView(help,new LinearLayout.LayoutParams(d(46),d(56)));
        help.setContentDescription("Nearby Transfer Guide"); help.setOnClickListener(v->showGuide());
        toolbar.setMinimumHeight(d(70));
        back.setContentDescription("Back");
        root.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll = new ScrollView(this); scroll.setClipToPadding(false); scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        int gutter = Math.max(d(12), (d(getResources().getConfiguration().screenWidthDp) - d(680)) / 2);
        body.setPadding(gutter,d(14),gutter,d(36)); scroll.addView(body);
    }
    private void animate(View v, int delay) {
        // Android Go and low-RAM devices must never spend resources on cosmetic motion.
        if (lowMemoryDevice || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return;
        v.setAlpha(0f); v.setTranslationY(d(18));
        v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(360).start();
    }
    private View connectionArtwork(int heightDp) {
        if (!lowMemoryDevice) {
            radar = new RadarView(this);
            return radar;
        }
        // Static, hardware-friendly fallback for 1 GB Android Go phones.
        TextView mark = t("◎", 82, GOLD, false);
        mark.setGravity(Gravity.CENTER);
        mark.setContentDescription("Local Wi-Fi pairing");
        return mark;
    }
    /**
     * System share mode: the Android provider (Bluetooth / Quick Share / other
     * installed targets) owns device discovery, connection and file transfer.
     * Avoids the app's custom QR transport on Android Go devices.
     */
    private void showSystemHome() {
        mode="system-home";
        layout("File sharing", "Android sharing · No account needed");
        LinearLayout hero=card(PANEL);
        label(hero,"Share with another phone",22,WHITE,true,0);
        label(hero,"Choose your files, then pick Bluetooth or another sharing service available on this phone.",14,MUTED,false,11);
        addButton(hero,"Send files",true,v->pickForSystemShare());
        LinearLayout receive=card(PANEL);
        label(receive,"Receive files",18,WHITE,true,0);
        label(receive,"Use Bluetooth or Quick Share on the receiving phone. Android manages the connection and asks before accepting files.",13,MUTED,false,8);
        addButton(receive,"Receive instructions",false,v->showSystemReceive());
        LinearLayout links=card(PANEL);
        option(links,"▦","Open Downloads",()->openSystemDownloads());
        label(body,"Available sharing options depend on your Android device. No QR pairing is required.",12,MUTED,false,7);
    }
    private void pickForSystemShare() {
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try {startActivityForResult(picker,SYSTEM_SHARE_PICK);}
        catch(ActivityNotFoundException e){error("Files unavailable","This phone needs an Android file picker.");}
    }
    private void sendUsingAndroid(Intent data) {
        java.util.LinkedHashSet<Uri> uris=new java.util.LinkedHashSet<>();
        if(data.getData()!=null)uris.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());
        if(uris.isEmpty()){message("No files selected");return;}
        try {
            ArrayList<Uri> items=new ArrayList<>(uris);
            Intent share=new Intent(items.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE);
            share.setType("*/*");
            if(items.size()==1)share.putExtra(Intent.EXTRA_STREAM,items.get(0));
            else share.putParcelableArrayListExtra(Intent.EXTRA_STREAM,items);
            ClipData grants=ClipData.newUri(getContentResolver(),"Files to share",items.get(0));
            for(int i=1;i<items.size();i++)grants.addItem(new ClipData.Item(items.get(i)));
            share.setClipData(grants);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share,"Send with"));
        } catch(Exception e){
            Log.e(TAG,"Android share chooser unavailable",e);
            error("Sharing unavailable","Choose Bluetooth or another service installed on your phone.");
        }
    }
    private void showSystemReceive() {
        mode="system-receive";
        layout("Receive files","Use your phone's sharing controls");
        LinearLayout c=card(PANEL);
        label(c,"1. Enable Bluetooth",18,WHITE,true,0);
        label(c,"Open Bluetooth settings. Turn it on and pair with the sending device if needed.",13,MUTED,false,8);
        addButton(c,"Bluetooth settings",true,v->{
            try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
            catch(Exception e){message("Open Bluetooth in Android Settings");}
        });
        LinearLayout quick=card(PANEL);
        label(quick,"2. Accept the incoming file",18,WHITE,true,0);
        label(quick,"For Bluetooth, confirm the incoming transfer on this phone. If Quick Share is installed, enable its Receive mode in Android's Quick Settings.",13,MUTED,false,8);
        addButton(quick,"Open Downloads",false,v->openSystemDownloads());
        addButton(quick,"Back to file sharing",false,v->showSystemHome());
        label(body,"Received files are saved by Android's sharing service, usually in Downloads. Shorts Browser does not control that destination.",12,MUTED,false,3);
    }
    private void openSystemDownloads() {
        try {startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS));}
        catch(Exception e){
            try {startActivity(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE));}
            catch(Exception ignored){message("Open your phone's Files app to see downloads");}
        }
    }
    private void showHome() {
        mode="home"; layout("Shorts Transfer","Private · Local Wi-Fi · No mobile data");
        LinearLayout hero=card(PANEL);
        hero.setBackground(gradient(0xff253029,0xff252232,27));
        hero.addView(connectionArtwork(150),new LinearLayout.LayoutParams(-1,d(150)));
        TextView heading=t("Share freely, stay in control",22,WHITE,true); heading.setGravity(Gravity.CENTER);
        hero.addView(heading);
        TextView sub=t("Send and receive between Shorts Browser devices",12,MUTED,false);
        sub.setGravity(Gravity.CENTER); sub.setPadding(0,d(7),0,d(5));hero.addView(sub);
        animate(hero,0);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,d(133)); rp.bottomMargin=d(16); body.addView(row,rp);
        LinearLayout send=actionTile("↗","Send",true,()->showScanReady());
        LinearLayout recv=actionTile("↙","Receive",false,()->startReceiving());
        LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-1,1f);a.rightMargin=d(9);
        row.addView(send,a); row.addView(recv,new LinearLayout.LayoutParams(0,-1,1f));
        animate(row,60);
        LinearLayout options=card(PANEL);
        option(options,"▦","Received files",()->showReceivedFiles());
        option(options,"◷","Transfer history",()->showHistory());
        option(options,"?","How to connect",()->showGuide());
        animate(options,110);
        TextView foot=t("Both phones need the updated Shorts Browser · Keep both apps open.",11,MUTED,false);
        foot.setGravity(Gravity.CENTER); body.addView(foot);
        if(lowMemoryDevice)label(body,"Lite mode enabled for this device · Reduced animations",11,MINT,false,12);
    }
    private LinearLayout actionTile(String icon,String title,boolean primary,Runnable click) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER); c.setBackground(gradient(primary ? 0xffeac36a : 0xff222d3e,
                primary ? 0xffd49c42 : 0xff1a2433,23));
        TextView symbol=t(icon,37,primary ? BG : MINT,true); symbol.setGravity(Gravity.CENTER);
        c.addView(symbol); TextView line=t(title,19,primary?BG:WHITE,true);line.setGravity(Gravity.CENTER);
        c.addView(line); c.setOnClickListener(v->click.run()); c.setContentDescription(title+" files"); return c;
    }
    private void option(LinearLayout c,String icon,String title,Runnable click) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,d(8),0,d(8));
        TextView glyph=t(icon,24,GOLD,true);glyph.setGravity(Gravity.CENTER);
        row.addView(glyph,new LinearLayout.LayoutParams(d(42),d(45)));
        TextView name=t(title,15,WHITE,true); row.addView(name,new LinearLayout.LayoutParams(0,-2,1f));
        TextView chevron=t("›",29,MUTED,false); row.addView(chevron);
        row.setMinimumHeight(d(59));
        c.addView(row,new LinearLayout.LayoutParams(-1,-2)); row.setOnClickListener(v->click.run());
    }
    private void chooseFiles() {
        if (session == null || !session.isConnected()) { message("Connect to another phone first"); return; }
        if (session.isSending()) {message("Wait for the current send to finish");return;}
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT); pick.addCategory(Intent.CATEGORY_OPENABLE);
        String type = "*/*";
        if ("Photos".equals(chosenCategory)) type="image/*";
        else if ("Videos".equals(chosenCategory)) type="video/*";
        else if ("Music".equals(chosenCategory)) type="audio/*";
        else if ("Apps".equals(chosenCategory)) type="application/vnd.android.package-archive";
        else if ("Contacts".equals(chosenCategory)) type="text/x-vcard";
        pick.setType(type); pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try { startActivityForResult(pick,PICK_FILES); }
        catch(ActivityNotFoundException e) { message("Android's file picker is not available"); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==SYSTEM_SHARE_PICK){
            if(result==RESULT_OK && data!=null)sendUsingAndroid(data);
            return;
        }
        IntentResult scanned;
        try { scanned=IntentIntegrator.parseActivityResult(request,result,data); }
        catch (RuntimeException problem) {
            Log.e(TAG, "QR scanner result failed", problem);
            error("Couldn't read the QR", "Return to Send and try again.");
            return;
        }
        if (scanned != null) {
            if (scanned.getContents()!=null) {
                try { connectTicket(TransferWire.parseTicket(scanned.getContents())); }
                catch(IOException e) { error("Pairing unsuccessful",e.getMessage()); }
            } else showScanReady();
            return;
        }
        if(request!=PICK_FILES || result!=RESULT_OK || data==null) return;
        java.util.LinkedHashSet<Uri> docs=new java.util.LinkedHashSet<>();
        if(data.getData()!=null) docs.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++) docs.add(clip.getItemAt(i).getUri());
        if(docs.isEmpty()||docs.size()+selected.size()>TransferWire.MAX_FILES){message("Choose between 1 and 100 files per batch");return;}
        // ContentResolver.query can block on low-end phones and slow providers;
        // never enumerate metadata on Android's main UI thread.
        postStatus("Preparing selected files…");
        Thread prepare=new Thread(()->{
            ArrayList<SelectedFile> prepared=new ArrayList<>();
            try {
            for(Uri uri:docs) {
                if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Choose files through Android Files");
                String name="Shared_file"; long size=-1;
                try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)) {
                    if(cursor!=null&&cursor.moveToFirst()) {
                        int n=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME),s=cursor.getColumnIndex(OpenableColumns.SIZE);
                        if(n>=0&&!cursor.isNull(n))name=cursor.getString(n);
                        if(s>=0&&!cursor.isNull(s))size=cursor.getLong(s);
                    }
                }
                if(size<0)throw new IOException("File size unavailable: "+name);
                prepared.add(new SelectedFile(uri,new TransferWire.Item(TransferWire.safeFilename(name),size)));
            }
            runOnUiThread(()->{
                if(isFinishing() || session==null || !session.isConnected())return;
                for(SelectedFile item:prepared){
                    boolean duplicate=false;
                    for(SelectedFile existing:selected)if(existing.uri.equals(item.uri))duplicate=true;
                    if(!duplicate)selected.add(item);
                }
                try {
                    ArrayList<TransferWire.Item> items=new ArrayList<>();
                    for(SelectedFile file:selected)items.add(file.metadata);
                    TransferWire.manifest(items);
                    showConnectedDashboard();
                } catch(IOException invalid) {error("Can't prepare files",invalid.getMessage());}
            });
            } catch(Exception e) {
                Log.e(TAG,"File picker metadata failed",e);
                runOnUiThread(()->{if(!isFinishing())error("Can't prepare files",e.getMessage());});
            }
        },"shorts-transfer-file-picker");
        prepare.start();
    }
    private View scanArtwork() {
        // The Send screen uses a stable icon instead of an infinite animator.
        TextView symbol=t("◎",78,GOLD,false);
        symbol.setGravity(Gravity.CENTER);
        symbol.setContentDescription("Scan the receiving phone's QR code");
        return symbol;
    }
    private void showScanReady() {
        if(session!=null && session.isConnected()) {showConnectedDashboard();return;}
        mode="send";layout("Connect to a phone","Scan once, then share in both directions");
        LinearLayout card=card(PANEL);
        // No continuous animation on the Send screen: prevents excess work on
        // budget phones while keeping the pairing instructions visible.
        card.addView(scanArtwork(),new LinearLayout.LayoutParams(-1,d(132)));
        label(card,"Scan the receiver's QR",18,WHITE,true,5);
        label(card,"On the other phone, tap Receive and show its code.",13,MUTED,false,8);
        addButton(card,"Scan QR to connect",true,v->scanCode());
        animate(card,0);
    }

    private void showConnectionAnimation() {
        mode="pairing";layout("Connected","Secure local connection ready");
        LinearLayout c=card(PANEL);c.setBackground(gradient(0xff24372f,0xff252c43,26));
        TextView rocket=t("🚀",65,GOLD,true);rocket.setGravity(Gravity.CENTER);
        c.addView(rocket,new LinearLayout.LayoutParams(-1,d(150)));
        rocket.setScaleX(.55f);rocket.setScaleY(.55f);
        if(Build.VERSION.SDK_INT<26||ValueAnimator.areAnimatorsEnabled())
            rocket.animate().scaleX(1.12f).scaleY(1.12f).setDuration(620).withEndAction(()->rocket.animate().scaleX(1).scaleY(1).setDuration(200).start()).start();
        label(c,"Connected to " + connectedPeer,20,MINT,true,10);
        label(c,"Both phones can now send files",14,MUTED,false,8);
        main.postDelayed(()->{if(session!=null&&session.isConnected()&&!isFinishing())showConnectedDashboard();},850);
    }

    private void showConnectedDashboard() {
        TransferSession established=session;
        if(established==null||!established.isConnected()) {showDisconnected();return;}
        mode="connected";
        layout("Shorts Transfer","Connected session · Two-way sharing");
        LinearLayout connection=card(PANEL);
        connection.setBackground(gradient(0xff183a35,0xff253044,22));
        TextView state=t("● CONNECTED",12,MINT,true);connection.addView(state);
        label(connection,connectedPeer,18,WHITE,true,7);
        label(connection,"You can both send and receive until Disconnect is tapped.",12,MUTED,false,5);
        addButton(connection,"Disconnect",false,v->new AlertDialog.Builder(this)
            .setTitle("Disconnect from " + connectedPeer + "?")
            .setNegativeButton("Stay connected",null)
            .setPositiveButton("Disconnect",(a,b)->{closeSession();showDisconnected();}).show());
        animate(connection,0);

        label(body,"SELECT FILES",12,GOLD,true,5);
        android.widget.HorizontalScrollView categoryScroll=new android.widget.HorizontalScrollView(this);
        categoryScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs=new LinearLayout(this);tabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] categories={"Photos","Videos","Music","Files","Apps","Contacts"};
        String[] emoji={"▧","▶","♫","▤","▣","♙"};
        for(int i=0;i<categories.length;i++){
            final String category=categories[i];
            Button tab=button(emoji[i]+"  "+category,category.equals(chosenCategory),v->{
                chosenCategory=category;chooseFiles();
            });
            tab.setTextSize(13);tab.setMinWidth(d(112));
            LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,d(52));tp.rightMargin=d(8);
            tabs.addView(tab,tp);
        }
        categoryScroll.addView(tabs);body.addView(categoryScroll);
        label(body,"Choose a category to add files. Only the files you select are shared.",12,MUTED,false,9);

        LinearLayout queue=card(PANEL);
        label(queue,"Ready to send  ·  " + selected.size() + " files",19,WHITE,true,0);
        long total=0;for(SelectedFile f:selected)total+=f.metadata.size;
        label(queue,readable(total),12,MUTED,false,5);
        for(int i=0;i<Math.min(8,selected.size());i++) {
            SelectedFile file=selected.get(i);
            label(queue,"•  " + file.metadata.name,13,WHITE,false,7);
        }
        if(selected.size()>8) label(queue,"+"+(selected.size()-8)+" more files",12,MUTED,false,8);
        addButton(queue,selected.isEmpty()?"Select files above":"Send " + selected.size() + " files  ↗",true,v->sendQueuedFiles());
        if(!selected.isEmpty())addButton(queue,"Clear selection",false,v->{selected.clear();showConnectedDashboard();});
        LinearLayout recent=card(PANEL);
        option(recent,"▦","Received files",()->showReceivedWhileConnected());
        option(recent,"◷","Transfer history",()->showHistoryWhileConnected());
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(d(16),d(5),d(16),d(7));
        footer.setBackground(shape(PANEL,STROKE,16));
        statusLabel=t("● Connected to " + connectedPeer,13,MINT,true);
        statusLabel.setGravity(Gravity.CENTER);
        statusLabel.setSingleLine(true);
        statusLabel.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        footer.addView(statusLabel,new LinearLayout.LayoutParams(-1,-2));
        transferProgress = new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        transferProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
        transferProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(STROKE));
        transferProgress.setContentDescription("File transfer progress");
        footer.addView(transferProgress,new LinearLayout.LayoutParams(-1,d(14)));
        progressLabel=t("Ready to share",12,MUTED,false);progressLabel.setGravity(Gravity.CENTER);
        footer.addView(progressLabel,new LinearLayout.LayoutParams(-1,-2));
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        animate(queue,80);
    }
    private void showDisconnected(){
        mode="disconnected";layout("Shorts Transfer","Connection ended");
        LinearLayout c=card(PANEL);
        label(c,"●  Disconnected",21,0xfff29a9a,true,0);
        label(c,connectedPeer.isEmpty()?"No phone connected":connectedPeer + " is no longer connected",15,MUTED,false,9);
        addButton(c,"Connect again",true,v->showHome());
        addButton(c,"Received files",false,v->showReceivedFiles());
    }
    private void showReceivedWhileConnected() { showReceivedFiles(); }
    private void showHistoryWhileConnected(){ showHistory(); }
    private void sendQueuedFiles() {
        TransferSession established=session;
        if(established==null||!established.isConnected()){showDisconnected();return;}
        if(selected.isEmpty()){message("Choose photos, videos, music or files first");return;}
        if(established.isSending()){message("Please wait for the current batch to finish");return;}
        ArrayList<SelectedFile> sendingNow=new ArrayList<>(selected);
        ArrayList<TransferWire.Item> metadata=new ArrayList<>();
        for(SelectedFile file:sendingNow)metadata.add(file.metadata);
        if(established.sendBatch(metadata,index->getContentResolver().openInputStream(sendingNow.get(index).uri))) {
            postStatus("Sending to " + connectedPeer + "…");
            if(progressLabel != null) progressLabel.setText("Waiting for receiver approval…");
            if(transferProgress != null) transferProgress.setProgress(0);
        } else {
            message("Unable to start sending. Check your connection and try again.");
        }
    }

    private void scanCode() {
        if(Build.VERSION.SDK_INT<26){message("Nearby Transfer requires Android 8 or newer");return;}
        try {
            new IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                    .setCaptureActivity(ShortsQrCaptureActivity.class)
                    .setPrompt("Align the receiver's QR code in the frame")
                    .setBeepEnabled(false).setOrientationLocked(true).initiateScan();
        } catch (RuntimeException problem) {
            Log.e(TAG, "QR scanner launch failed", problem);
            error("Scanner unavailable", "Check camera permission, then try scanning again.");
        }
    }
    private String ipAddress() {
        try {
            Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
            String backup=null;
            while(interfaces.hasMoreElements()) {
                NetworkInterface n=interfaces.nextElement();
                if(!n.isUp() || n.isLoopback())continue;
                String interfaceName=n.getName().toLowerCase(Locale.US);
                // VPN and mobile interfaces are not reachable from a neighbouring Wi-Fi phone.
                if(interfaceName.startsWith("tun") || interfaceName.startsWith("rmnet")
                        || interfaceName.startsWith("ccmni") || interfaceName.startsWith("pdp"))continue;
                Enumeration<InetAddress> addresses=n.getInetAddresses();
                while(addresses.hasMoreElements()) {
                    InetAddress ip=addresses.nextElement();
                    if(ip instanceof Inet4Address && TransferWire.isLanIpv4(ip.getHostAddress())) {
                        if(interfaceName.startsWith("wlan")||interfaceName.startsWith("wifi")
                                ||interfaceName.startsWith("ap"))return ip.getHostAddress();
                        if(backup==null)backup=ip.getHostAddress();
                    }
                }
            }
            return backup;
        }catch(Exception ignored){}
        return null;
    }
    private void startReceiving() {
        if(Build.VERSION.SDK_INT<26){error("Unsupported Android version","Transfer requires Android 8 or later.");return;}
        closeSession(); active=true;cancelled=false;receiveSecret=TransferWire.newSecret();
        mode="receive"; layout("Receive files","Waiting for sender to scan QR"); pairingCard=null;
        LinearLayout c=card(PANEL);c.setBackground(gradient(0xff222f31,0xff272436,25));
        c.addView(connectionArtwork(120),new LinearLayout.LayoutParams(-1,d(120)));
        statusLabel=t("Preparing secure connection…",17,WHITE,true);statusLabel.setGravity(Gravity.CENTER);
        c.addView(statusLabel); label(c,"Show this QR code to the sender",12,MUTED,false,10);
        LinearLayout link=card(PANEL); receiveControls=link;
        addButton(link,"Create temporary Wi-Fi hotspot",false,v->requestHotspot());
        addButton(link,"Stop receiving",false,v->{closeSession();showHome();});
        worker=new Thread(this::serve,"shorts-transfer-receiver");worker.start();
        animate(c,0);animate(link,100);
    }
    private void serve() {
        try(ServerSocket server=new ServerSocket(0)) {
            listener=server;server.setSoTimeout(1600);listenPort=server.getLocalPort();
            runOnUiThread(this::refreshQr);
            while(active&&!cancelled && session==null) {
                try {
                    Socket peer=server.accept();socket=peer;
                    attachSession(peer,receiveSecret,false);
                    return; // Connected socket survives; the listener is no longer needed.
                }catch(java.net.SocketTimeoutException ignored){}
                catch(IOException e) {quietClose(socket);socket=null;if(active&&!cancelled)postStatus("Waiting for a valid connection…");}
            }
        }catch(IOException e){if(active&&!cancelled)runOnUiThread(()->error("Can't start receiving",e.getMessage()));}
        finally{listener=null;}
    }
    private void refreshQr() {
        if(!active||!"receive".equals(mode)||listenPort==0)return;
        String ip=hotspot!=null?"gateway":ipAddress();
        if(ip==null){postStatus("Connect to Wi-Fi or create a hotspot to receive");return;}
        if(pairingCard!=null && pairingCard.getParent()==body) body.removeView(pairingCard);
        LinearLayout holder=card(PANEL); pairingCard=holder;
        if(receiveControls!=null&&receiveControls.getParent()==body){
            LinearLayout.LayoutParams cardParams=(LinearLayout.LayoutParams)holder.getLayoutParams();
            body.removeView(holder);
            body.addView(holder,body.indexOfChild(receiveControls),cardParams);
        }
        label(holder,hotspot!=null?"Hotspot pairing":"Connect on the same Wi-Fi",18,WHITE,true,0);
        label(holder,"Scan this QR on the sending phone",12,MUTED,false,7);
        String code=TransferWire.ticket(ip,listenPort,receiveSecret,hotspotSsid,hotspotPassword);
        try {
            ImageView qr=new ImageView(this);qr.setImageBitmap(createQr(code));
            qr.setBackground(shape(Color.WHITE,0,20));qr.setPadding(d(11),d(11),d(11),d(11));
            int size = Math.min(d(320),d(getResources().getConfiguration().screenWidthDp - 68));
            qr.setContentDescription("Pairing QR code for the sending device");
            qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(size,size);p.gravity=Gravity.CENTER;
            p.topMargin=d(15);holder.addView(qr,p);
        }catch(Exception e){label(holder,"QR unavailable on this device",13,MUTED,false,8);}
        if(hotspot!=null) {
            label(holder,"Wi-Fi: "+hotspotSsid,12,WHITE,true,8);
            label(holder,"The sender will be asked to join this temporary network.",12,MUTED,false,3);
        }
        statusLabel.setText("Ready to receive · Scan QR");
    }
    private Bitmap createQr(String text) throws WriterException {
        java.util.Map<EncodeHintType,Object> hints=new java.util.HashMap<>();
        hints.put(EncodeHintType.MARGIN,1);
        // 288px is enough for an in-app QR while using less memory than 450px.
        BitMatrix bits=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,288,288,hints);
        int w=bits.getWidth(), h=bits.getHeight();
        int[] pixels=new int[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)
            pixels[y*w+x]=bits.get(x,y)?Color.BLACK:Color.WHITE;
        Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);
        result.setPixels(pixels,0,w,0,0,w,h);
        return result;
    }
    private void requestHotspot() {
        if(Build.VERSION.SDK_INT<26){message("Android 8+ is needed for temporary hotspots");return;}
        if(hotspot!=null){message("Temporary hotspot is already on");return;}
        String permission=Build.VERSION.SDK_INT>=33?Manifest.permission.NEARBY_WIFI_DEVICES:Manifest.permission.ACCESS_FINE_LOCATION;
        if(checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{permission},WIFI_PERMISSION);return;}
        createHotspot();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==WIFI_PERMISSION) {
            if(pendingWifiTicket!=null) {
                TransferWire.Ticket ticket=pendingWifiTicket;pendingWifiTicket=null;
                if(grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED)connectWifi(ticket);
                else showManualJoin(ticket);
            } else if(grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED)createHotspot();
            else message("Nearby Wi-Fi permission is needed to create a hotspot");
        }
    }
    @SuppressWarnings("deprecation") private void createHotspot() {
        if(!active)return;
        WifiManager wifi=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
        if(wifi==null){message("Wi-Fi not available");return;}
        try {
            wifi.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback(){
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation reservation){
                    if(!active){reservation.close();return;}
                    hotspot=reservation;
                    if(Build.VERSION.SDK_INT>=30){
                        android.net.wifi.SoftApConfiguration cfg=reservation.getSoftApConfiguration();
                        hotspotSsid=cfg.getSsid();hotspotPassword=cfg.getPassphrase();
                    }else{
                        WifiConfiguration cfg=reservation.getWifiConfiguration();
                        hotspotSsid=cfg.SSID;hotspotPassword=cfg.preSharedKey;
                    }
                    if(hotspotSsid==null)hotspotSsid="";
                    if(hotspotPassword==null)hotspotPassword="";
                    if(hotspotSsid.length()<1||hotspotPassword.length()<8){
                        message("This phone's hotspot uses an unsupported Wi-Fi configuration");
                        reservation.close();hotspot=null;return;
                    }
                    refreshQr();
                }
                @Override public void onFailed(int reason){message("Couldn't start hotspot ("+reason+"). Use the same Wi-Fi network instead.");}
                @Override public void onStopped(){hotspot=null;hotspotSsid="";hotspotPassword="";if(active)refreshQr();}
            },main);
        }catch(SecurityException e){message("Nearby Wi-Fi permission denied");}
        catch(IllegalStateException e){message("Hotspot unavailable. Try connecting both phones to the same Wi-Fi.");}
    }
    private void connectTicket(TransferWire.Ticket ticket) {
        if(session!=null && session.isConnected()){message("Already connected");return;}
        if(!ticket.ssid.isEmpty()&&Build.VERSION.SDK_INT>=29) {
            new AlertDialog.Builder(this).setTitle("Join receiver's Wi-Fi?")
              .setMessage("Android will ask you to approve joining a temporary local Wi-Fi network. No mobile data is needed.")
              .setPositiveButton("Join & connect",(a,b)->connectWifi(ticket))
              .setNegativeButton("Already connected",(a,b)->beginSending(ticket,null)).show();
        }else if(!ticket.ssid.isEmpty())showManualJoin(ticket);
        else beginSending(ticket,null);
    }
    private void showManualJoin(TransferWire.Ticket ticket) {
        new AlertDialog.Builder(this).setTitle("Join temporary Wi-Fi")
          .setMessage("Network: "+ticket.ssid+"\nPassword: "+ticket.wifiPassword+
            "\n\nConnect to this network in Android Settings, then return and select 'Connected'.")
          .setPositiveButton("Connected",(a,b)->beginSending(ticket,null))
          .setNegativeButton("Wi-Fi Settings",(a,b)->{
              startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
              // Scan the same QR again after returning and choose Already connected.
          }).show();
    }
    private void connectWifi(TransferWire.Ticket ticket) {
        if(Build.VERSION.SDK_INT<29){beginSending(ticket,null);return;}
        String permission=Build.VERSION.SDK_INT>=33?Manifest.permission.NEARBY_WIFI_DEVICES:Manifest.permission.ACCESS_FINE_LOCATION;
        if(checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED){
            pendingWifiTicket=ticket;
            requestPermissions(new String[]{permission},WIFI_PERMISSION);return;
        }
        try{
            WifiNetworkSpecifier specifier=new WifiNetworkSpecifier.Builder().setSsid(ticket.ssid)
                    .setWpa2Passphrase(ticket.wifiPassword).build();
            NetworkRequest req=new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(specifier).build();
            ConnectivityManager connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            if(connectivity==null)throw new IOException("Wi-Fi service unavailable");
            if(wifiCallback!=null)connectivity.unregisterNetworkCallback(wifiCallback);
            wifiCallback=new ConnectivityManager.NetworkCallback(){
                @Override public void onAvailable(Network network){
                    if(cancelled || isFinishing()) return;
                    attachedNetwork=network;
                    runOnUiThread(()->{if(!cancelled && !active && !isFinishing())beginSending(ticket,network);});
                }
                @Override public void onUnavailable(){
                    runOnUiThread(()->{if(!cancelled && !active && !isFinishing())showManualJoin(ticket);});
                }
            };
            connectivity.requestNetwork(req,wifiCallback,25000);
            message("Approve the Wi-Fi connection on your phone");
        }catch(Exception e){showManualJoin(ticket);}
    }
    private String resolveGateway(Network network) {
        try {
            ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            if(cm!=null&&network!=null){
                LinkProperties links=cm.getLinkProperties(network);
                if(links!=null)for(RouteInfo route:links.getRoutes()){
                    InetAddress address=route.getGateway();
                    if(route.isDefaultRoute()&&address instanceof Inet4Address && TransferWire.isLanIpv4(address.getHostAddress()))
                        return address.getHostAddress();
                }
            }
            WifiManager wifi=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
            if(wifi!=null && wifi.getDhcpInfo()!=null){
                int value=wifi.getDhcpInfo().gateway;
                String ip=(value&255)+"."+((value>>>8)&255)+"."+((value>>>16)&255)+"."+((value>>>24)&255);
                if(TransferWire.isLanIpv4(ip))return ip;
            }
        }catch(Exception ignored){}
        return null;
    }
    private String localDeviceName() {
        String manufacturer=Build.MANUFACTURER==null?"Android":Build.MANUFACTURER;
        String model=Build.MODEL==null?"phone":Build.MODEL;
        String name=model.toLowerCase(Locale.ROOT).startsWith(manufacturer.toLowerCase(Locale.ROOT))
                ?model:manufacturer+" "+model;
        return TransferSession.displayName(name);
    }
    private TransferSession.Listener sessionEvents() {
        return new TransferSession.Listener(){
            @Override public boolean approve(String peer,List<TransferWire.Item> files){
                return approveRequest(new ArrayList<>(files));
            }
            @Override public void progress(boolean outgoing,long done,long total,String name){
                // File chunks can arrive hundreds of times each second; queueing one
                // Android UI Runnable per chunk can itself trigger an ANR.
                long now=android.os.SystemClock.uptimeMillis();
                if(done < total && now-lastProgressMs < 220) return;
                lastProgressMs=now;
                postStatus((outgoing?"Sending ":"Receiving ")+name);
                postProgress(done,total);
            }
            @Override public void batchComplete(boolean outgoing,int count){
                String text=(outgoing?"Sent ":"Received ")+count+" file"+(count==1?"":"s");
                saveHistory(text);
                runOnUiThread(()->{if(session!=null && session.isConnected()){
                    if(outgoing){selected.clear();showConnectedDashboard();}
                    postStatus(text+" ✓  ·  Connected to "+connectedPeer);
                    message(text+" successfully");
                }});
            }
            @Override public void error(String message){
                runOnUiThread(()->{if(!isFinishing())postStatus("Connection issue: "+message);});
            }
            @Override public void disconnected(){
                runOnUiThread(()->{
                    if(session==null)return;
                    boolean wasConnected="connected".equals(mode)||"pairing".equals(mode);
                    closeSession();
                    if(!isFinishing() && wasConnected)showDisconnected();
                    else if(!isFinishing() && ("received".equals(mode)||"history".equals(mode)))message("Disconnected from " + connectedPeer);
                });
            }
        };
    }
    private void saveHistory(String description) {
        String line=System.currentTimeMillis()+"|"+description+" · "+connectedPeer+"\n";
        String history=line+getPreferences(MODE_PRIVATE).getString("history", "");
        getPreferences(MODE_PRIVATE).edit().putString("history",history.substring(0,Math.min(5000,history.length()))).apply();
    }
    private void attachSession(Socket peer,byte[] secret,boolean initiator) throws IOException {
        TransferSession established=new TransferSession(peer,secret,initiator,localDeviceName(),receivedDirectory(),sessionEvents());
        if(cancelled) {established.close();return;}
        session=established;connectedPeer=established.peerName();active=true;
        runOnUiThread(()->{
            if(!isFinishing() && established.isConnected())showConnectionAnimation();
        });
        established.start();
    }
    private void beginSending(TransferWire.Ticket ticket,Network network) {
        if(active){message("Already connected or receiving");return;}
        active=true;cancelled=false;mode="connecting";
        layout("Connecting","Establishing an encrypted session");
        LinearLayout c=card(PANEL);
        c.addView(connectionArtwork(145),new LinearLayout.LayoutParams(-1,d(145)));
        label(c,"Connecting to receiver…",18,WHITE,true,7);
        addButton(c,"Cancel",false,v->{closeSession();showHome();});
        worker=new Thread(()->{
            Socket peer=null;
            try{
                String host="gateway".equals(ticket.host)?resolveGateway(network):ticket.host;
                if(host==null)throw new IOException("Could not find receiver on Wi-Fi");
                peer=network==null?new Socket():network.getSocketFactory().createSocket();
                socket=peer;
                peer.connect(new java.net.InetSocketAddress(host,ticket.port),12000);
                attachSession(peer,ticket.secret,true);
            }catch(IOException | SecurityException error){
                quietClose(peer);
                if(!cancelled)runOnUiThread(()->{
                    if(isFinishing() || cancelled)return;
                    closeSession();
                    showScanReady();
                    this.error("Could not connect",error.getMessage());
                });
            }
        },"shorts-session-connector");worker.start();
    }
    private boolean approveRequest(ArrayList<TransferWire.Item> files){
        approvalGranted=false;waitingApproval.set(true);
        CountDownLatch latch=new CountDownLatch(1);approvalLatch=latch;
        StringBuilder names=new StringBuilder();long bytes=0;
        for(TransferWire.Item item:files){bytes+=item.size;if(names.length()<600)names.append("\n• ").append(item.name);}
        final String message=files.size()+" file(s) · "+readable(bytes)+names;
        runOnUiThread(()->{
            if(!active || isFinishing() || isDestroyed()){latch.countDown();return;}
            approvalDialog=new AlertDialog.Builder(this).setTitle("Accept incoming files?")
                    .setMessage(message).setCancelable(false)
                    .setPositiveButton("Accept",(a,b)->{approvalGranted=true;latch.countDown();})
                    .setNegativeButton("Decline",(a,b)->latch.countDown())
                    .show();
        });
        try{if(!latch.await(60,TimeUnit.SECONDS))return false;}
        catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
        finally{waitingApproval.set(false);approvalLatch=null;runOnUiThread(()->{if(approvalDialog!=null){approvalDialog.dismiss();approvalDialog=null;}});}
        return !cancelled&&active&&approvalGranted;
    }
    private File receivedDirectory() throws IOException{
        File external=getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        File base=external!=null?external:new File(getFilesDir(),"downloads");
        File directory=new File(base,"ShortsReceived");
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Can't prepare receiving folder");
        File[] previous=directory.listFiles();
        if(previous!=null)for(File file:previous){
            if(file.isFile() && file.getName().matches(".*\\.part[0-9]+")
                   && System.currentTimeMillis()-file.lastModified()>86400000L)file.delete();
        }
        return directory;
    }
    private void postStatus(String text){runOnUiThread(()->{
        if(statusLabel!=null&&active)statusLabel.setText(text);
    });}
    private void postProgress(long done,long total){
        int percent = total == 0 ? 100 : (int)Math.min(100,100d*done/total);
        final String info=percent+"% · "+readable(done)+" / "+readable(total);
        runOnUiThread(()->{
            if(progressLabel!=null && active) {
                progressLabel.setText(info);
                transferProgress.setProgress(percent);
            }
        });
    }
    private void error(String title,String message){
        if(isFinishing())return;
        new AlertDialog.Builder(this).setTitle(title).setMessage(message==null?"Please try again":message)
            .setPositiveButton("OK",null).show();
    }
    private void message(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private static String readable(long bytes){
        if(bytes<1024)return bytes+" B";
        final String[] units={"KB","MB","GB","TB"};double n=bytes;
        int pos=-1;do{n/=1024;pos++;}while(n>=1024&&pos<3);
        return String.format(Locale.US,"%.1f %s",n,units[pos]);
    }
    private void showReceivedFiles(){
        mode="received";layout("Received files","Stored locally on this phone");
        if(session!=null && session.isConnected()){
            LinearLayout back=card(PANEL);
            label(back,"● Connected to " + connectedPeer,13,MINT,true,0);
            addButton(back,"Back to sharing",true,v->showConnectedDashboard());
        }
        try{
            File[] items=receivedDirectory().listFiles(f->f.isFile()&&!f.getName().startsWith(".shorts-")&&!f.getName().matches(".*\\.part[0-9]+"));
            if(items==null||items.length==0){LinearLayout c=card(PANEL);label(c,"No received files yet",18,WHITE,true,0);return;}
            java.util.Arrays.sort(items,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
            for(int i=0;i<Math.min(items.length,200);i++){
                File item=items[i];LinearLayout c=card(PANEL);
                label(c,item.getName(),15,WHITE,true,0);
                label(c,readable(item.length()),12,MUTED,false,4);
                addButton(c,"File actions  ···",false,v->new AlertDialog.Builder(this)
                    .setTitle(item.getName())
                    .setItems(new String[]{"Open","Share","Delete"},(dialog,action)->{
                        if(action==0)openReceived(item);
                        else if(action==1)shareReceived(item);
                        else new AlertDialog.Builder(this)
                            .setTitle("Delete received file?").setMessage(item.getName())
                            .setNegativeButton("Cancel",null)
                            .setPositiveButton("Delete",(a,b)->{
                                if(item.delete()){message("File deleted");showReceivedFiles();}
                                else message("Couldn't delete file");
                            }).show();
                    }).show());
            }
        }catch(IOException e){error("Couldn't show files",e.getMessage());}
    }
    private void openReceived(File file){
        try{
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".downloads",file);
            Intent intent=new Intent(Intent.ACTION_VIEW);
            String type=getContentResolver().getType(uri);
            if(type==null||type.isEmpty())type="*/*";
            intent.setDataAndType(uri,type);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent,"Open received file"));
        }catch(Exception e){error("No compatible viewer",e.getMessage());}
    }
    private void shareReceived(File file){
        try{
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".downloads",file);
            String type=getContentResolver().getType(uri);
            if(type==null||type.isEmpty())type="*/*";
            Intent share=new Intent(Intent.ACTION_SEND);
            share.setType(type);share.putExtra(Intent.EXTRA_STREAM,uri);
            share.setClipData(ClipData.newUri(getContentResolver(),"Shorts received file",uri));
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share,"Share received file"));
        }catch(Exception e){error("Couldn't share file",e.getMessage());}
    }
    private void showHistory(){
        mode="history";layout("Transfer history","Recent local transfers");
        if(session!=null && session.isConnected()){
            LinearLayout back=card(PANEL);
            label(back,"● Connected to " + connectedPeer,13,MINT,true,0);
            addButton(back,"Back to sharing",true,v->showConnectedDashboard());
        }
        String history=getPreferences(MODE_PRIVATE).getString("history", "");
        if(history.trim().isEmpty()){LinearLayout c=card(PANEL);label(c,"No transfers yet",17,MUTED,true,0);return;}
        String[] entries=history.split("\n");
        for(String entry:entries){String[] fields=entry.split("\\|",2);if(fields.length!=2)continue;
            LinearLayout c=card(PANEL);label(c,fields[1],16,WHITE,true,0);
            try{label(c,java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(Long.parseLong(fields[0]))),12,MUTED,false,5);}catch(Exception ignored){}
        }
        addButton(body,"Clear transfer history",false,v->new AlertDialog.Builder(this)
           .setTitle("Clear transfer history?").setMessage("Your received files will not be deleted.")
           .setNegativeButton("Cancel",null).setPositiveButton("Clear",(a,b)->{
               getPreferences(MODE_PRIVATE).edit().remove("history").apply();showHistory();}).show());
    }
    private void showGuide(){
        new AlertDialog.Builder(this).setTitle("Nearby Transfer Guide")
         .setMessage("CONNECT\nReceiver: Tap Receive and show the QR code. Sender: Tap Send and scan. Wait for the rocket and Connected status.\n\nSHARE\nAfter connection, either phone can choose Photos, Videos, Music, Files, APKs or exported .vcf contacts and tap Send. The receiver approves each batch. Keep sending until either phone taps Disconnect.\n\nWI-FI\nConnect both phones to the same Wi-Fi, or use a temporary hotspot. No mobile data is needed. Both phones must keep Shorts Browser open.\n\nSAFETY\nOnly selected files are shared. Never share QR codes publicly. Private Vault stays protected. Interruptions cancel the current batch; resume is not yet supported.")
         .setPositiveButton("Got it",null).show();
    }
    private void closeSession(){
        cancelled=true;active=false;
        TransferSession established=session;session=null;
        if(established!=null)established.close();
        CountDownLatch latch=approvalLatch;if(latch!=null)latch.countDown();
        // Socket and listener teardown is I/O: never make the main thread wait.
        Socket oldSocket=socket;
        ServerSocket oldListener=listener;
        socket=null;listener=null;
        if(oldSocket!=null || oldListener!=null){
            Thread cleanup=new Thread(()->{
                quietClose(oldSocket);quietClose(oldListener);
            },"shorts-transfer-socket-cleanup");
            cleanup.setDaemon(true);
            cleanup.start();
        }
        if(hotspot!=null){hotspot.close();hotspot=null;}
        hotspotSsid="";hotspotPassword="";attachedNetwork=null;receiveSecret=null;pairingCard=null;receiveControls=null;
        if(wifiCallback!=null){
            ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            try{if(cm!=null)cm.unregisterNetworkCallback(wifiCallback);}catch(Exception ignored){}
            wifiCallback=null;
        }
        if(approvalDialog!=null){approvalDialog.dismiss();approvalDialog=null;}
        if(radar!=null){radar.stop();radar=null;}
        pendingWifiTicket=null;
    }
    private static void quietClose(java.io.Closeable c){if(c!=null)try{c.close();}catch(IOException ignored){}}
    @Override public void onBackPressed(){
        if(session!=null&&session.isConnected()&&("received".equals(mode)||"history".equals(mode))){
            showConnectedDashboard();return;
        }
        if(session!=null&&session.isConnected()) {
            new AlertDialog.Builder(this).setTitle("Disconnect from " + connectedPeer + "?")
                .setMessage("Both phones can keep sharing until you disconnect.")
                .setNegativeButton("Stay connected",null)
                .setPositiveButton("Disconnect",(dialog,which)->{closeSession();showDisconnected();}).show();
            return;
        }
        if("system-home".equals(mode)) {super.onBackPressed();return;}
        if("system-receive".equals(mode)){showSystemHome();return;}
        closeSession();if("home".equals(mode))super.onBackPressed();else showSystemHome();
    }
    @Override protected void onStop(){
        super.onStop();
        // Do not leave an unpaired receiver socket running after leaving Receive.
        // Approved transfers may finish if briefly backgrounded, but no reliability is promised.
        if(active && "receive".equals(mode)){
            closeSession();
            if(!isFinishing())main.post(()->{
                // Explain interruptions instead of silently bouncing to Home.
                if ("receive".equals(mode)) showDisconnected();
            });
        }
    }
    @Override protected void onDestroy(){closeSession();super.onDestroy();}

    /** Small, native animated radar: cosmetic only, not an assertion that a device was detected. */
    private static final class RadarView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator motion;
        private float phase;
        RadarView(Context context){
            super(context);
            if(Build.VERSION.SDK_INT<26||ValueAnimator.areAnimatorsEnabled()){
                motion=ValueAnimator.ofFloat(0,1);
                motion.setDuration(2500); motion.setRepeatCount(ValueAnimator.INFINITE);
                motion.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});
                motion.start();
            }
        }
        void stop() {
            if (motion != null) { motion.cancel(); motion.removeAllUpdateListeners(); motion = null; }
        }
        @Override protected void onDetachedFromWindow() {
            stop();
            super.onDetachedFromWindow();
        }
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.41f;
            for(int i=3;i>=1;i--){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);
                paint.setColor(Color.argb(32+14*i,87,213,178));canvas.drawCircle(cx,cy,r*i/3f,paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(60,87,213,178));canvas.drawCircle(cx,cy,r*(.20f+.80f*phase),paint);
            paint.setColor(0xffe4b45a);canvas.drawCircle(cx,cy,dot(12),paint);
            paint.setColor(WHITE);paint.setTextSize(dot(26));paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("⌁",cx,cy+dot(8),paint);
        }
        private float dot(float dp){return dp*getResources().getDisplayMetrics().density;}
    }
}
