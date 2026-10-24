package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Offline bitmap editor with sampled loading to stay usable on low-memory devices. */
public final class PhotoStudioActivity extends Activity {
    private static final int PICK_IMAGE = 810;
    private static final int SAVE_IMAGE = 811;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ImageView preview;
    private TextView status;
    private TextView imageInfo;
    private Bitmap original;
    private Bitmap rendered;
    private Uri inputUri;
    private int rotation;
    private boolean flipped;
    private float cropFactor = 1f;
    private float brightness;
    private float saturation = 1f;
    private float contrast = 1f;
    private String caption = "";
    private boolean compareOriginal;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);
        LinearLayout content = StudioUi.root(this);
        TextView back = StudioUi.text(this, "‹   Media Studio", 14, StudioUi.GOLD, true);
        back.setPadding(0, 0, 0, StudioUi.dp(this, 8));
        back.setOnClickListener(v -> finish()); content.addView(back);
        StudioUi.add(content, StudioUi.heading(this, "Photo Studio"), this, 1);
        StudioUi.add(content, StudioUi.paragraph(this, "Edit a copy offline. Your original photo is not overwritten."), this, 10);

        LinearLayout imageCard = StudioUi.card(this);
        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackgroundColor(Color.rgb(10, 12, 16));
        preview.setContentDescription("Photo edit preview");
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 240));
        imageCard.addView(preview, imageParams);
        imageInfo = StudioUi.text(this, "Choose a picture to begin", 12, StudioUi.MUTED, false);
        imageInfo.setPadding(0, StudioUi.dp(this, 10), 0, 0);
        imageCard.addView(imageInfo);
        StudioUi.add(content, imageCard, this, 12);

        LinearLayout primary = StudioUi.row(this);
        android.widget.Button choose = StudioUi.button(this, "Choose photo", true);
        choose.setOnClickListener(v -> pickImage());
        android.widget.Button save = StudioUi.button(this, "Save a copy", false);
        save.setOnClickListener(v -> saveCopy());
        StudioUi.equalWeight(primary, choose, this, 8); StudioUi.equalWeight(primary, save, this, 0);
        StudioUi.add(content, primary, this, 10);

        LinearLayout transforms = StudioUi.row(this);
        android.widget.Button rotate = StudioUi.button(this, "↻ Rotate", false);
        rotate.setOnClickListener(v -> { rotation = (rotation + 90) % 360; renderEdits(); });
        android.widget.Button flip = StudioUi.button(this, "⇋ Flip", false);
        flip.setOnClickListener(v -> { flipped = !flipped; renderEdits(); });
        android.widget.Button crop = StudioUi.button(this, "□ Crop", false);
        crop.setOnClickListener(v -> { cropFactor = cropFactor < .99f ? 1f : .82f; renderEdits(); });
        StudioUi.equalWeight(transforms, rotate, this, 6);
        StudioUi.equalWeight(transforms, flip, this, 6);
        StudioUi.equalWeight(transforms, crop, this, 0);
        StudioUi.add(content, transforms, this, 10);

        LinearLayout textRow = StudioUi.row(this);
        android.widget.Button addText = StudioUi.button(this, "Add text", false);
        addText.setOnClickListener(v -> askCaption());
        android.widget.Button compare = StudioUi.button(this, "Hold to compare", false);
        compare.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) { compareOriginal = true; showBitmap(); return true; }
            if (event.getAction() == android.view.MotionEvent.ACTION_UP || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                compareOriginal = false; showBitmap(); return true;
            }
            return true;
        });
        StudioUi.equalWeight(textRow, addText, this, 8); StudioUi.equalWeight(textRow, compare, this, 0);
        StudioUi.add(content, textRow, this, 4);

        StudioUi.add(content, StudioUi.label(this, "LIGHT & COLOUR"), this, 2);
        addSlider(content, "Brightness", -60, 60, 100, (value) -> { brightness = value; });
        addSlider(content, "Contrast", 0, 200, 100, (value) -> { contrast = value / 100f; });
        addSlider(content, "Saturation", 0, 200, 100, (value) -> { saturation = value / 100f; });
        status = StudioUi.paragraph(this, "Ready. Adjustments are applied to the preview and included when you save.");
        StudioUi.add(content, status, this, 6);
        setContentView(StudioUi.scroll(this, content));
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(160, i * 20));
    }

    private interface SliderChange { void set(float value); }

    private void addSlider(LinearLayout parent, String title, float min, float max, int initial, SliderChange change) {
        LinearLayout card = StudioUi.card(this);
        TextView label = StudioUi.text(this, title + " · " + displayValue(title, initial), 12, StudioUi.TEXT, true);
        card.addView(label);
        SeekBar seek = new SeekBar(this);
        seek.setMax(200); seek.setProgress(initial); seek.setContentDescription(title);
        card.addView(seek, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 42)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                label.setText(title + " · " + displayValue(title, progress));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                float value = min + (max - min) * bar.getProgress() / 200f;
                change.set(value);
                renderEdits();
            }
        });
        StudioUi.add(parent, card, this, 8);
    }

    private String displayValue(String title, int progress) {
        if ("Brightness".equals(title)) return String.valueOf(Math.round(-60 + 120 * progress / 200f));
        return Math.round(progress) + "%";
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_IMAGE);
    }

    private void loadImage(Uri uri) {
        inputUri = uri; busy = true; status.setText("Loading a memory-friendly preview…");
        worker.execute(() -> {
            Bitmap bmp = null; String issue = null; int exifRotation = 0; boolean exifFlip = false;
            try {
                try (InputStream exifStream = getContentResolver().openInputStream(uri)) {
                    if (exifStream != null) {
                        android.media.ExifInterface exif = new android.media.ExifInterface(exifStream);
                        int orientation = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                                android.media.ExifInterface.ORIENTATION_NORMAL);
                        switch (orientation) {
                            case android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL: exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_ROTATE_180: exifRotation = 180; break;
                            case android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL: exifRotation = 180; exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_TRANSPOSE: exifRotation = 90; exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_ROTATE_90: exifRotation = 90; break;
                            case android.media.ExifInterface.ORIENTATION_TRANSVERSE: exifRotation = 270; exifFlip = true; break;
                            case android.media.ExifInterface.ORIENTATION_ROTATE_270: exifRotation = 270; break;
                            default: break;
                        }
                    }
                } catch (Exception ignored) { /* Not every image format contains EXIF orientation. */ }
                BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, bounds); }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IllegalArgumentException("This image format could not be read.");
                int sample = 1;
                while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > 2200) sample *= 2;
                BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize = sample;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                try (InputStream in = getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(in, null, options); }
                if (bmp == null) throw new IllegalArgumentException("The selected image could not be opened.");
            } catch (Exception e) { issue = e.getMessage() == null ? "Could not load this image." : e.getMessage(); }
            final Bitmap loaded = bmp; final String error = issue;
            final int loadedRotation = exifRotation; final boolean loadedFlip = exifFlip;
            runOnUiThread(() -> {
                busy = false;
                if (error != null) { status.setText(error); toast(error); return; }
                if (original != null && !original.isRecycled()) original.recycle();
                if (rendered != null && !rendered.isRecycled()) rendered.recycle();
                original = loaded; rendered = loaded; rotation = loadedRotation; flipped = loadedFlip; cropFactor = 1f;
                brightness = 0f; saturation = 1f; contrast = 1f; caption = "";
                imageInfo.setText(loaded.getWidth() + " × " + loaded.getHeight() + " px · Preview may be resized on large images");
                status.setText("Photo ready. Original file remains unchanged.");
                if (rotation != 0 || flipped) renderEdits(); else showBitmap();
            });
        });
    }

    private void renderEdits() {
        if (original == null || busy) { if (original == null) toast("Choose a photo first."); return; }
        busy = true; status.setText("Updating preview…");
        final Bitmap src = original;
        final int r = rotation; final boolean f = flipped; final float cf = cropFactor;
        final float br = brightness, sat = saturation, con = contrast; final String txt = caption;
        worker.execute(() -> {
            Bitmap output = null; String issue = null;
            try { output = transform(src, r, f, cf, br, sat, con, txt); }
            catch (OutOfMemoryError | Exception e) { issue = "This edit needs more memory. Try a smaller image or reset the crop."; }
            final Bitmap result = output; final String error = issue;
            runOnUiThread(() -> {
                busy = false;
                if (error != null) { status.setText(error); toast(error); return; }
                if (rendered != null && rendered != original && !rendered.isRecycled()) rendered.recycle();
                rendered = result; compareOriginal = false; showBitmap(); status.setText("Preview updated. Save a copy to keep these edits.");
            });
        });
    }

    private Bitmap transform(Bitmap source, int degrees, boolean flip, float cropRatio,
                             float bright, float sat, float con, String text) {
        Matrix rotateMatrix = new Matrix(); rotateMatrix.postRotate(degrees);
        Bitmap work = degrees % 360 == 0 ? source : Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), rotateMatrix, true);
        boolean ownWork = work != source;
        if (flip) {
            Matrix fm = new Matrix(); fm.setScale(-1f, 1f, work.getWidth() / 2f, work.getHeight() / 2f);
            Bitmap next = Bitmap.createBitmap(work, 0, 0, work.getWidth(), work.getHeight(), fm, true);
            if (ownWork && work != source) work.recycle(); work = next; ownWork = true;
        }
        if (cropRatio < .99f) {
            int cw = Math.max(1, Math.round(work.getWidth() * cropRatio));
            int ch = Math.max(1, Math.round(work.getHeight() * cropRatio));
            Bitmap next = Bitmap.createBitmap(work, (work.getWidth() - cw) / 2, (work.getHeight() - ch) / 2, cw, ch);
            if (ownWork && work != source) work.recycle(); work = next; ownWork = true;
        }
        Bitmap output = Bitmap.createBitmap(work.getWidth(), work.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        ColorMatrix cm = new ColorMatrix(); cm.setSaturation(Math.max(0f, sat));
        float translate = 128f * (1f - con);
        ColorMatrix contrastMatrix = new ColorMatrix(new float[]{con,0,0,0,translate, 0,con,0,0,translate, 0,0,con,0,translate, 0,0,0,1,0});
        ColorMatrix brightnessMatrix = new ColorMatrix(new float[]{1,0,0,0,bright, 0,1,0,0,bright, 0,0,1,0,bright, 0,0,0,1,0});
        cm.postConcat(contrastMatrix); cm.postConcat(brightnessMatrix);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(cm)); canvas.drawBitmap(work, 0, 0, p);
        if (text != null && !text.trim().isEmpty()) {
            Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG); shadow.setColor(Color.BLACK); shadow.setTextSize(Math.max(24, output.getWidth() * .055f)); shadow.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)); shadow.setShadowLayer(4, 2, 2, Color.BLACK);
            float left = Math.max(18, output.getWidth() * .05f); float y = output.getHeight() - Math.max(25, output.getHeight() * .06f);
            Paint white = new Paint(shadow); white.setColor(Color.WHITE); canvas.drawText(text, left, y, shadow); canvas.drawText(text, left, y, white);
        }
        if (ownWork && work != source && !work.isRecycled()) work.recycle();
        return output;
    }

    private void showBitmap() {
        Bitmap shown = compareOriginal ? original : rendered;
        if (preview != null && shown != null && !shown.isRecycled()) preview.setImageBitmap(shown);
    }

    private void askCaption() {
        EditText input = new EditText(this); input.setSingleLine(true); input.setText(caption);
        input.setHint("Text to place near the bottom"); input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new AlertDialog.Builder(this).setTitle("Add text to photo").setView(input)
                .setNegativeButton("Cancel", null).setNeutralButton("Remove text", (d, w) -> { caption = ""; renderEdits(); })
                .setPositiveButton("Apply", (d, w) -> { caption = input.getText().toString().trim(); renderEdits(); }).show();
    }

    private void saveCopy() {
        if (rendered == null || busy) { toast("Choose a photo and wait for the preview to finish."); return; }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("image/jpeg");
        intent.putExtra(Intent.EXTRA_TITLE, "shorts-photo-edited.jpg");
        startActivityForResult(intent, SAVE_IMAGE);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == PICK_IMAGE) {
            try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) { }
            loadImage(uri);
        } else if (request == SAVE_IMAGE) writeImage(uri);
    }

    private void writeImage(Uri uri) {
        Bitmap bitmap = rendered;
        if (bitmap == null) return;
        status.setText("Saving edited photo…");
        worker.execute(() -> {
            String error = null;
            try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                if (out == null) throw new IllegalStateException("Destination is not writable.");
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw new IllegalStateException("The image couldn't be encoded.");
            } catch (Exception e) { error = e.getMessage() == null ? "Could not save this image." : e.getMessage(); }
            final String issue = error;
            runOnUiThread(() -> {
                status.setText(issue == null ? "Saved a new JPEG copy. Your original remains unchanged." : issue);
                toast(issue == null ? "Edited photo saved." : issue);
            });
        });
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        if (original != null && !original.isRecycled()) original.recycle();
        if (rendered != null && rendered != original && !rendered.isRecycled()) rendered.recycle();
        super.onDestroy();
    }
}
