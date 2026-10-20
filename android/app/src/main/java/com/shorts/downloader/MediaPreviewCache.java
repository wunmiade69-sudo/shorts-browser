package com.shorts.downloader;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Async, bounded thumbnails for LOCAL content URIs only. Nothing is uploaded, and no
 * browsing URLs or private tabs are tracked. Only small preview images are cached
 * in app-private storage. MediaStore, SAF and DownloadManager URIs are supported.
 */
final class MediaPreviewCache {
    private static final int THUMB_EDGE = 448;
    private static final long MAX_DISK_BYTES = 24L * 1024L * 1024L;
    private static final int MAX_DISK_FILES = 180;
    private static final int MAX_CACHE_MEMORY_KB = 8 * 1024;
    private static final ExecutorService WORKERS = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<String, Bitmap>(MAX_CACHE_MEMORY_KB) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {
            return Math.max(1, bitmap.getByteCount() / 1024);
        }
    };
    private static int writes;

    private MediaPreviewCache() {}

    /** Always call on the main thread. A recycled/rebound view never receives an old image. */
    static void bind(Context context, ImageView view, Uri uri, String kind, long revision, int fallbackResource) {
        String type = normalize(kind);
        String scheme = uri == null ? "" : uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("content") || scheme.equalsIgnoreCase("file"))) {
            view.setTag(null); // Invalidate an outstanding request for a previously bound URI.
            fallback(view, fallbackResource);
            return;
        }
        String key = keyFor(uri.toString(), type, revision);
        view.setTag(key);
        Bitmap cached = MEMORY.get(key);
        if (cached != null && !cached.isRecycled()) {
            display(view, cached, "pdf".equals(type), false);
            return;
        }
        fallback(view, fallbackResource);
        if (!(type.equals("video") || type.equals("audio") || type.equals("pdf")
                || type.equals("epub"))) return;
        Context app = context.getApplicationContext();
        WeakReference<ImageView> target = new WeakReference<>(view);
        WORKERS.execute(() -> {
            Bitmap bitmap = null;
            try {
                File disk = new File(new File(app.getCacheDir(), "media_previews"), key + ".jpg");
                if (disk.isFile()) bitmap = BitmapFactory.decodeFile(disk.getAbsolutePath());
                if (bitmap == null) {
                    bitmap = generate(app, uri, type);
                    if (bitmap != null) saveDisk(app, key, bitmap);
                }
            } catch (Exception ignored) {
                // SAF permissions can expire or a downloaded file can disappear between scans.
            }
            if (bitmap == null) return;
            final Bitmap result = bitmap;
            MEMORY.put(key, result);
            MAIN.post(() -> {
                ImageView current = target.get();
                if (current != null && key.equals(current.getTag()))
                    display(current, result, "pdf".equals(type), true);
            });
        });
    }

    private static String normalize(String kind) {
        if (kind == null) return "file";
        if (kind.equals("video") || kind.startsWith("video/")) return "video";
        if (kind.equals("audio") || kind.startsWith("audio/")) return "audio";
        if (kind.equals("pdf") || kind.equals("application/pdf")) return "pdf";
        if (kind.equals("epub") || kind.equals("application/epub+zip")) return "epub";
        return "file";
    }

    private static void fallback(ImageView view, int res) {
        view.animate().cancel();
        view.setAlpha(1f);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setPadding(dp(view, 11), dp(view, 11), dp(view, 11), dp(view, 11));
        view.setImageTintList(ColorStateList.valueOf(Color.rgb(212, 168, 79)));
        view.setImageResource(res);
    }

    private static void display(ImageView view, Bitmap bitmap, boolean pdf, boolean animate) {
        view.animate().cancel();
        view.setImageTintList(null); // Never tint real video frames or album art.
        view.setPadding(0, 0, 0, 0);
        view.setScaleType(pdf ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        view.setImageBitmap(bitmap);
        if (animate && (Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled())) {
            view.setAlpha(0.72f);
            view.animate().alpha(1f).setDuration(150).start();
        } else view.setAlpha(1f);
    }

    private static int dp(ImageView view, int n) {
        return Math.round(n * view.getResources().getDisplayMetrics().density);
    }

    private static Bitmap generate(Context context, Uri uri, String kind) {
        if ("pdf".equals(kind)) return pdfFirstPage(context, uri);
        if ("epub".equals(kind)) return epubCover(context, uri);
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(context, uri);
            if ("audio".equals(kind)) {
                byte[] art = retriever.getEmbeddedPicture();
                if (art == null || art.length == 0 || art.length > 5_000_000) return null;
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(art, 0, art.length, options);
                if (options.outWidth <= 0 || options.outHeight <= 0) return null;
                options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
                options.inJustDecodeBounds = false;
                options.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap decoded = BitmapFactory.decodeByteArray(art, 0, art.length, options);
                return bounded(decoded);
            }
            if ("video".equals(kind)) {
                Bitmap frame;
                if (Build.VERSION.SDK_INT >= 27) {
                    int sourceWidth = number(retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    int sourceHeight = number(retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    float aspect = sourceWidth > 0 && sourceHeight > 0
                            ? sourceWidth / (float) sourceHeight : 16f / 9f;
                    int targetWidth = aspect >= 1 ? THUMB_EDGE : Math.max(1, Math.round(THUMB_EDGE * aspect));
                    int targetHeight = aspect >= 1 ? Math.max(1, Math.round(THUMB_EDGE / aspect)) : THUMB_EDGE;
                    frame = retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetWidth, targetHeight);
                } else {
                    frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                }
                return bounded(frame);
            }
        } catch (Exception | OutOfMemoryError ignored) {
            return null;
        } finally {
            try { retriever.release(); } catch (Exception ignored) { }
        }
        return null;
    }

    private static int number(String value) {
        try { return Integer.parseInt(value); } catch (Exception ignored) { return 0; }
    }

    private static Bitmap pdfFirstPage(Context context, Uri uri) {
        try (ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(uri, "r")) {
            if (descriptor == null) return null;
            try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
                if (renderer.getPageCount() < 1) return null;
                try (PdfRenderer.Page page = renderer.openPage(0)) {
                    int width = Math.max(1, page.getWidth());
                    int height = Math.max(1, page.getHeight());
                    float scale = Math.min(THUMB_EDGE / (float) width, THUMB_EDGE / (float) height);
                    Bitmap preview = Bitmap.createBitmap(Math.max(1, Math.round(width * scale)),
                            Math.max(1, Math.round(height * scale)), Bitmap.Config.ARGB_8888);
                    preview.eraseColor(Color.WHITE);
                    page.render(preview, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return preview;
                }
            }
        } catch (Exception | OutOfMemoryError ignored) {
            // e.g. encrypted PDF, non-seekable provider, file removed or access revoked.
            return null;
        }
    }

    /** Bounded EPUB cover extraction; never extract ZIP paths onto the filesystem. */
    private static Bitmap epubCover(Context context, Uri uri) {
        try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
            if (raw == null) return null;
            try (ZipInputStream zip = new ZipInputStream(raw)) {
                ZipEntry entry;
                int scanned = 0;
                while ((entry = zip.getNextEntry()) != null && ++scanned <= 120) {
                    String name = entry.getName().toLowerCase(java.util.Locale.ROOT);
                    boolean supported = name.endsWith(".jpg") || name.endsWith(".jpeg")
                            || name.endsWith(".png") || name.endsWith(".webp");
                    boolean cover = name.contains("cover") && supported && !entry.isDirectory();
                    if (!cover || entry.getSize() > 3_000_000) continue;
                    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                        byte[] block = new byte[8192];
                        int count;
                        while ((count = zip.read(block)) >= 0 && out.size() <= 3_000_000) {
                            if (count > 0) out.write(block, 0, count);
                        }
                        if (out.size() > 3_000_000) return null;
                        byte[] bytes = out.toByteArray();
                        BitmapFactory.Options options = new BitmapFactory.Options();
                        options.inJustDecodeBounds = true;
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                        if (options.outWidth <= 0 || options.outHeight <= 0) continue;
                        options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
                        options.inJustDecodeBounds = false;
                        options.inPreferredConfig = Bitmap.Config.RGB_565;
                        Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                        if (decoded != null) return bounded(decoded);
                    }
                }
            }
        } catch (Exception | OutOfMemoryError ignored) { }
        return null;
    }

    private static int sampleSize(int width, int height) {
        int sample = 1;
        while (width / sample > THUMB_EDGE * 2 || height / sample > THUMB_EDGE * 2) sample *= 2;
        return sample;
    }

    private static Bitmap bounded(Bitmap bitmap) {
        if (bitmap == null) return null;
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        if (width <= THUMB_EDGE && height <= THUMB_EDGE) return bitmap;
        float factor = Math.min(THUMB_EDGE / (float) width, THUMB_EDGE / (float) height);
        Bitmap small = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(width * factor)),
                Math.max(1, Math.round(height * factor)), true);
        if (small != bitmap) bitmap.recycle();
        return small;
    }

    /** Hashed on-disk identifiers do not reveal sensitive file names or content URIs. */
    private static String keyFor(String uri, String kind, long revision) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((kind + "\n" + uri + "\n" + revision + "\n1")
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : bytes) hex.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return hex.toString();
        } catch (Exception e) { return Integer.toHexString((kind + uri + revision).hashCode()); }
    }

    private static void saveDisk(Context context, String key, Bitmap bitmap) {
        File directory = new File(context.getCacheDir(), "media_previews");
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        File temp = new File(directory, key + ".tmp");
        File finalFile = new File(directory, key + ".jpg");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)) return;
        } catch (Exception ignored) { temp.delete(); return; }
        if (!temp.renameTo(finalFile)) temp.delete();
        if (++writes % 12 == 0) trimDisk(directory);
    }

    private static void trimDisk(File directory) {
        File[] files = directory.listFiles(f -> f.isFile() && f.getName().endsWith(".jpg"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        long total = 0;
        for (int i = 0; i < files.length; i++) {
            total += files[i].length();
            if (i >= MAX_DISK_FILES || total > MAX_DISK_BYTES) files[i].delete();
        }
    }
}
