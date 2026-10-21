package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;

/**
 * User-initiated Android/Quick Share handoff. No bespoke LAN server, auto-discovery,
 * background listener, file upload, or access to Private Vault files is created.
 * Android's share provider supplies transport security, pairing consent and progress.
 */
public final class NearbyTransferActivity extends Activity {
    private static final int PICK_FILES = 6516;
    private static final int BG = Color.rgb(12, 15, 22);
    private static final int PANEL = Color.rgb(29, 34, 46);
    private static final int BORDER = Color.rgb(49, 57, 72);
    private static final int TEXT = Color.rgb(245, 246, 251);
    private static final int MUTED = Color.rgb(168, 178, 194);
    private static final int GOLD = Color.rgb(229, 181, 81);
    private LinearLayout content;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        render();
    }

    private int dp(float dip) { return Math.round(dip * getResources().getDisplayMetrics().density); }

    private GradientDrawable background(int fill, int stroke, int radius) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(fill);
        result.setCornerRadius(dp(radius));
        if (stroke != 0) result.setStroke(dp(1), stroke);
        return result;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setLineSpacing(dp(2), 1.07f);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private void addText(LinearLayout parent, String value, int size, int color,
                         boolean bold, int marginTop, int marginBottom) {
        TextView line = text(value, size, color, bold);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(marginTop);
        params.bottomMargin = dp(marginBottom);
        parent.addView(line, params);
    }

    private Button button(String label, boolean primary, View.OnClickListener callback) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextSize(14);
        btn.setAllCaps(false);
        btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btn.setTextColor(primary ? BG : TEXT);
        btn.setBackground(background(primary ? GOLD : Color.rgb(45, 52, 67),
                primary ? 0 : BORDER, 15));
        btn.setMinHeight(dp(52));
        btn.setPadding(dp(12), dp(8), dp(12), dp(8));
        btn.setOnClickListener(callback);
        return btn;
    }

    private void addButton(LinearLayout parent, String label, boolean primary, View.OnClickListener action) {
        Button btn = button(label, primary, action);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(54));
        p.topMargin = dp(14);
        parent.addView(btn, p);
    }

    private LinearLayout card() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(20), dp(20), dp(20), dp(20));
        block.setBackground(background(PANEL, BORDER, 23));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(14);
        content.addView(block, params);
        return block;
    }

    private void render() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        setContentView(root);
        TextView toolbar = text("‹     Nearby Transfer", 20, TEXT, true);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(20), 0, dp(16), 0);
        toolbar.setMinHeight(dp(62));
        toolbar.setOnClickListener(v -> finish());
        toolbar.setContentDescription("Back to browser");
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(62)));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(18), dp(18), dp(32));
        scroll.addView(content);

        LinearLayout header = card();
        header.setBackground(background(Color.rgb(43, 39, 32), Color.rgb(96, 77, 48), 23));
        TextView picture = text("▣    • • •    ▣", 38, GOLD, true);
        picture.setGravity(Gravity.CENTER);
        picture.setPadding(0, dp(8), 0, dp(13));
        header.addView(picture);
        // A short entrance animation enhances the screen without continuous motion.
        header.setAlpha(0f);
        header.setTranslationY(dp(10));
        header.animate().alpha(1f).translationY(0f).setDuration(230).start();
        addText(header, "Share files nearby", 23, TEXT, true, 5, 8);
        addText(header, "Use Android Quick Share to send files between compatible nearby devices. No mobile data is needed for a nearby connection.",
                13, MUTED, false, 0, 2);

        LinearLayout send = card();
        addText(send, "Send to another phone", 18, TEXT, true, 0, 8);
        addText(send, "Choose photos, videos, music, documents or other files. In Android's sharing panel, select Quick Share and approve the receiving device.",
                13, MUTED, false, 0, 4);
        addButton(send, "Choose files to send  →", true, v -> pickFiles());

        LinearLayout receive = card();
        addText(receive, "Receive on this phone", 18, TEXT, true, 0, 8);
        addText(receive, "Swipe down to Quick Settings, open Quick Share and make this phone discoverable. Accept only files and devices you recognize.",
                13, MUTED, false, 0, 4);
        addButton(receive, "Receiving instructions", false, v -> showReceiveInstructions());

        LinearLayout safety = card();
        addText(safety, "Private by design", 17, TEXT, true, 0, 8);
        addText(safety, "You choose which files leave your phone. Shorts Browser never opens your Private Vault or runs a background file server. Android manages device verification, transfer progress and received files.",
                12, MUTED, false, 0, 0);
        addText(content, "Availability and interface depend on Android and Google Play services. The receiver may use Quick Share on Android, or an alternate app supported by the Android sharing panel.",
                11, MUTED, false, 4, 0);
    }

    private void pickFiles() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("*/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(pick, PICK_FILES); }
        catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker is available on this phone.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode != PICK_FILES || resultCode != RESULT_OK || result == null) return;
        LinkedHashSet<Uri> files = new LinkedHashSet<>();
        if (result.getData() != null) files.add(result.getData());
        ClipData clip = result.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
            Uri uri = clip.getItemAt(i).getUri();
            if (uri != null) files.add(uri);
        }
        if (files.isEmpty()) { Toast.makeText(this, "No files selected.", Toast.LENGTH_SHORT).show(); return; }
        if (files.size() > 100) {
            Toast.makeText(this, "Select up to 100 files at a time.", Toast.LENGTH_LONG).show();
            return;
        }
        shareSelectedFiles(new ArrayList<>(files));
    }

    private void shareSelectedFiles(ArrayList<Uri> files) {
        // Never open or read selected content; the Android file-provider sends the chosen URIs.
        String type = null;
        for (Uri uri : files) {
            if (!"content".equals(uri.getScheme())) {
                Toast.makeText(this, "Select files using Android Files.", Toast.LENGTH_LONG).show();
                return;
            }
            String candidate = getContentResolver().getType(uri);
            if (candidate == null || candidate.isEmpty()) candidate = "*/*";
            if (type == null) type = candidate;
            else if (!type.equals(candidate)) type = "*/*";
        }
        boolean multiple = files.size() > 1;
        Intent send = new Intent(multiple ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND);
        send.setType(type == null ? "*/*" : type);
        if (multiple) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, files);
        else send.putExtra(Intent.EXTRA_STREAM, files.get(0));
        ClipData grants = ClipData.newUri(getContentResolver(), "Selected files", files.get(0));
        for (int i = 1; i < files.size(); i++) grants.addItem(new ClipData.Item(files.get(i)));
        send.setClipData(grants);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            Intent chooser = Intent.createChooser(send, "Send using Quick Share or another app");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "No compatible sharing app is available.", Toast.LENGTH_LONG).show();
        } catch (SecurityException error) {
            Toast.makeText(this, "File permission expired. Choose the files again.", Toast.LENGTH_LONG).show();
        }
    }

    private void showReceiveInstructions() {
        new AlertDialog.Builder(this)
                .setTitle("Receive with Quick Share")
                .setMessage("1. Enable Bluetooth and Wi-Fi on both phones.\n\n"
                        + "2. Swipe down twice to open Quick Settings. Find Quick Share, or add the tile if it is hidden.\n\n"
                        + "3. Set the device's visibility as you prefer and keep the receive screen open.\n\n"
                        + "4. On the other phone, choose files, tap Share, and select Quick Share.\n\n"
                        + "5. Check the sender/device details before accepting. Received files appear in your phone's Files or Downloads app.\n\n"
                        + "Android controls pairing and transfer progress; availability varies by device.")
                .setPositiveButton("Got it", null)
                .show();
    }
}
