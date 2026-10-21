package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashSet;

/** Lite file sharing: Android owns discovery and transport. No app-managed QR, Wi-Fi or sockets. */
public final class SystemShareActivity extends Activity {
    private static final int PICK_FILES = 9201;
    private static final int BG = 0xff0e1621, PANEL = 0xff1c2937, GOLD = 0xffedc87c,
            TEXT = 0xfff5f7fa, SUBTLE = 0xffb7c4d2, BORDER = 0xff39495b;
    private static final String TAG = "ShortsSystemShare";
    private LinearLayout content;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        showHome();
    }
    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }
    private GradientDrawable panel(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), BORDER); return shape;
    }
    private TextView text(String words, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(words); v.setTextColor(color); v.setTextSize(size);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        v.setLineSpacing(dp(3), 1.1f); return v;
    }
    private void item(LinearLayout parent, String words, int size, int color, boolean bold, int top) {
        TextView label = text(words,size,color,bold);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(top); parent.addView(label,params);
    }
    private Button button(LinearLayout parent, String title, boolean primary, View.OnClickListener click) {
        Button control=new Button(this);
        control.setAllCaps(false);control.setText(title);control.setTextSize(15);
        control.setTextColor(primary?BG:TEXT);control.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        control.setBackground(panel(primary?GOLD:0xff2b3b4c,13));
        control.setOnClickListener(click); control.setMinHeight(dp(52));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,dp(54));params.topMargin=dp(13);
        parent.addView(control,params);return control;
    }
    private LinearLayout card() {
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(panel(PANEL,19));box.setPadding(dp(18),dp(17),dp(18),dp(20));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=dp(14);
        content.addView(box,params);return box;
    }
    private void frame(String title, String subtitle) {
        LinearLayout root=new LinearLayout(this);root.setBackgroundColor(BG);root.setOrientation(LinearLayout.VERTICAL);
        setContentView(root);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(15),dp(10),dp(16),dp(10));
        Button back=new Button(this);back.setText("‹");back.setTextColor(TEXT);back.setTextSize(29);
        back.setContentDescription("Back to browser");back.setAllCaps(false);back.setBackgroundColor(Color.TRANSPARENT);
        head.addView(back,new LinearLayout.LayoutParams(dp(55),dp(55)));back.setOnClickListener(v->finish());
        LinearLayout caption=new LinearLayout(this);caption.setOrientation(LinearLayout.VERTICAL);
        item(caption,title,20,TEXT,true,0);item(caption,subtitle,12,SUBTLE,false,2);
        head.addView(caption,new LinearLayout.LayoutParams(0,-2,1f));
        root.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16),dp(17),dp(16),dp(26)); scroll.addView(content);
    }
    private void showHome() {
        frame("File sharing","Works with Android sharing services");
        LinearLayout send=card();
        item(send,"Send to another phone",22,TEXT,true,0);
        item(send,"Choose one or more files, then select Bluetooth, Quick Share, or an installed sharing app.",14,SUBTLE,false,10);
        button(send,"Choose files to send  ↗",true,v->chooseFiles());
        LinearLayout receive=card();
        item(receive,"Receive from another phone",20,TEXT,true,0);
        item(receive,"Turn on Bluetooth or your phone's supported nearby-sharing service. Accept the incoming request on this phone.",14,SUBTLE,false,10);
        button(receive,"How to receive  ↙",false,v->showReceive());
        LinearLayout downloads=card();
        item(downloads,"Your received files",17,TEXT,true,0);
        item(downloads,"Files received through Android sharing are usually saved to Downloads.",13,SUBTLE,false,6);
        button(downloads,"Open Downloads",false,v->openDownloads());
        item(content,"There is no QR pairing or Shorts Browser account required. Availability depends on the phone and installed services.",12,SUBTLE,false,2);
    }
    private void showReceive() {
        frame("Receive files","Accept transfers in Android");
        LinearLayout basics=card();
        item(basics,"1. Turn on Bluetooth",19,TEXT,true,0);
        item(basics,"Pair with the other phone if requested. For Quick Share, use the device's Quick Settings to make it visible.",14,SUBTLE,false,9);
        button(basics,"Bluetooth settings",true,v->{
            try {startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}
            catch (Exception e) {Toast.makeText(this,"Open Bluetooth from Android Settings",Toast.LENGTH_LONG).show();}
        });
        LinearLayout accept=card();
        item(accept,"2. Accept incoming files",19,TEXT,true,0);
        item(accept,"On the sending phone, select a file and choose Bluetooth or a compatible sharing service. Confirm the transfer on this phone.",14,SUBTLE,false,9);
        button(accept,"Open Downloads",false,v->openDownloads());
        button(accept,"Back to sharing",false,v->showHome());
        item(content,"If a service is missing, use Bluetooth. Some older phones do not support Quick Share.",12,SUBTLE,false,2);
    }
    private void chooseFiles() {
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*"); picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try {startActivityForResult(picker,PICK_FILES);}
        catch(ActivityNotFoundException ex) {
            Log.w(TAG,"File picker unavailable",ex);
            Toast.makeText(this,"Open Files to select documents",Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=PICK_FILES||result!=RESULT_OK||data==null)return;
        LinkedHashSet<Uri> chosen=new LinkedHashSet<>();
        if(data.getData()!=null)chosen.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null){for(int i=0;i<clip.getItemCount();i++){
            Uri uri=clip.getItemAt(i).getUri();if(uri!=null)chosen.add(uri);
        }}
        if(chosen.isEmpty()){Toast.makeText(this,"No files selected",Toast.LENGTH_SHORT).show();return;}
        if(chosen.size()>30){new AlertDialog.Builder(this).setMessage("Choose up to 30 files at once.")
                .setPositiveButton("OK",null).show();return;}
        ArrayList<Uri> uris=new ArrayList<>();
        for(Uri uri:chosen){if("content".equals(uri.getScheme()))uris.add(uri);}
        if(uris.size()!=chosen.size()){Toast.makeText(this,"Select files from Android Files",Toast.LENGTH_LONG).show();return;}
        try {
            Intent send=new Intent(uris.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE);
            send.setType("*/*");
            if(uris.size()==1)send.putExtra(Intent.EXTRA_STREAM,uris.get(0));
            else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
            ClipData grant=ClipData.newUri(getContentResolver(),"Selected files",uris.get(0));
            for(int i=1;i<uris.size();i++)grant.addItem(new ClipData.Item(uris.get(i)));
            send.setClipData(grant);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send,"Share files"));
        } catch(Exception ex) {
            Log.e(TAG,"Unable to launch sharing app",ex);
            new AlertDialog.Builder(this).setTitle("Can't open sharing")
              .setMessage("Your phone needs Bluetooth or another sharing app. Check Android Settings and try again.")
              .setPositiveButton("OK",null).show();
        }
    }
    private void openDownloads() {
        try {startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS));}
        catch(Exception e) {
            try {startActivity(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE));}
            catch(Exception unavailable){Toast.makeText(this,"Open your phone's Files app",Toast.LENGTH_LONG).show();}
        }
    }
    @Override public void onBackPressed(){finish();}
}
