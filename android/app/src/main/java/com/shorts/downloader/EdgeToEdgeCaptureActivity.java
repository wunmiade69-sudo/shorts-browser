package com.shorts.downloader;

import android.os.Bundle;

import com.journeyapps.barcodescanner.CaptureActivity;

/** Applies the same Android 15/16 safe-area behavior to ZXing's camera activity. */
public abstract class EdgeToEdgeCaptureActivity extends CaptureActivity {
    @Override protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        EdgeToEdgeActivity.applyEdgeToEdge(this);
    }
}
