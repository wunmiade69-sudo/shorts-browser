package com.shorts.downloader;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * Applies safe system-bar and display-cutout insets on Android 15+.
 * Android 15 enforces edge-to-edge for targetSdk 35+, so all native screens
 * inherit this small compatibility layer instead of hiding content under bars.
 * The activity root background remains visible behind transparent system bars;
 * interactive content is padded into the safe area.
 */
public abstract class EdgeToEdgeActivity extends Activity {
    private boolean contentReady;

    @Override protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        contentReady = true;
        applyEdgeToEdge(this);
    }

    @Override public void onContentChanged() {
        super.onContentChanged();
        // Editor and transfer screens replace their root during navigation.
        if (contentReady) applyEdgeToEdge(this);
    }

    static void applyEdgeToEdge(Activity activity) {
        if (Build.VERSION.SDK_INT < 35) return;

        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(
                activity.getWindow(), activity.getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        View contentFrame = activity.findViewById(android.R.id.content);
        if (contentFrame == null) return;
        // Inset the activity's root child, not the content frame: the root
        // background then remains visible behind transparent system bars.
        View content = contentFrame instanceof ViewGroup && ((ViewGroup) contentFrame).getChildCount() > 0
                ? ((ViewGroup) contentFrame).getChildAt(0) : contentFrame;

        final int baseLeft = content.getPaddingLeft();
        final int baseTop = content.getPaddingTop();
        final int baseRight = content.getPaddingRight();
        final int baseBottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
            Insets safe = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int bottom = Math.max(safe.bottom, ime.bottom);
            view.setPadding(baseLeft + safe.left, baseTop + safe.top,
                    baseRight + safe.right, baseBottom + bottom);
            // Keep dispatching insets to children for any specialized controls.
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(content);
    }
}
