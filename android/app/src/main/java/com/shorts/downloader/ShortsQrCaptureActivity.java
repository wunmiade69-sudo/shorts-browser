package com.shorts.downloader;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.journeyapps.barcodescanner.CaptureActivity;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

/** Portrait-only scanner with browser-owned navigation; the ZXing decoding engine is unchanged. */
public final class ShortsQrCaptureActivity extends CaptureActivity {
    private static final int BACKGROUND = Color.rgb(15, 17, 23);
    private static final int SURFACE = Color.rgb(31, 37, 48);
    private static final int GOLD = Color.rgb(221, 176, 83);
    private int dp(float value) { return Math.round(getResources().getDisplayMetrics().density * value); }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    @Override protected DecoratedBarcodeView initializeContent() {
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BACKGROUND);
        setContentView(shell);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(16), dp(10));
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_nav_back);
        back.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        back.setBackground(rounded(SURFACE, 14));
        back.setContentDescription("Back to Nearby Transfer");
        back.setOnClickListener(v -> { setResult(Activity.RESULT_CANCELED); finish(); });
        top.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout captions = new LinearLayout(this);
        captions.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams captionsLp = new LinearLayout.LayoutParams(0, -2, 1f);
        captionsLp.leftMargin = dp(16);
        top.addView(captions, captionsLp);
        TextView title = new TextView(this);
        title.setText("Scan to connect");
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextSize(20);
        captions.addView(title);
        TextView subtitle = new TextView(this);
        subtitle.setText("Shorts Transfer · Secure pairing");
        subtitle.setTextColor(Color.rgb(162, 172, 190));
        subtitle.setTextSize(12);
        captions.addView(subtitle);
        shell.addView(top, new LinearLayout.LayoutParams(-1, dp(78)));

        // Inflate the library's own preview layout. CaptureManager still owns the camera,
        // permission handling, result Intent and decoding lifecycle.
        FrameLayout camera = new FrameLayout(this);
        LinearLayout.LayoutParams cameraLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        cameraLp.setMargins(dp(16), dp(5), dp(16), dp(8));
        shell.addView(camera, cameraLp);
        View capture = getLayoutInflater().inflate(com.google.zxing.client.android.R.layout.zxing_capture, camera, false);
        camera.addView(capture, new FrameLayout.LayoutParams(-1, -1));
        camera.setBackground(rounded(SURFACE, 20));
        camera.setClipToOutline(true);

        TextView help = new TextView(this);
        help.setText("Point your camera at the QR code on the receiving phone");
        help.setTextColor(Color.rgb(191, 199, 214));
        help.setTextSize(13);
        help.setGravity(Gravity.CENTER);
        help.setPadding(dp(22), dp(14), dp(22), dp(18));
        shell.addView(help, new LinearLayout.LayoutParams(-1, -2));
        return (DecoratedBarcodeView) capture.findViewById(com.google.zxing.client.android.R.id.zxing_barcode_scanner);
    }
}
