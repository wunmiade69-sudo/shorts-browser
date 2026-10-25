package com.shorts.downloader;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.LruCache;

/** Shared Canvas renderer used by live preview and future export pipelines. */
public final class AnimationRenderer {
    public interface ImageResolver { Bitmap resolve(String uri); }

    private static final int CACHE_BYTES = 6 * 1024 * 1024;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final LruCache<String, Bitmap> imageCache = new LruCache<String, Bitmap>(CACHE_BYTES) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : Math.max(1, value.getByteCount());
        }
    };

    public void draw(Canvas target, AnimationProject project, long timeMs, int outputWidth,
                     int outputHeight, boolean onionSkin, ImageResolver imageResolver) {
        if (target == null || project == null || outputWidth <= 0 || outputHeight <= 0) return;
        target.drawColor(Color.rgb(8, 14, 20));
        float scale = Math.min(outputWidth / (float) Math.max(1, project.canvasWidth),
                outputHeight / (float) Math.max(1, project.canvasHeight));
        float left = (outputWidth - project.canvasWidth * scale) / 2f;
        float top = (outputHeight - project.canvasHeight * scale) / 2f;
        target.save();
        target.translate(left, top);
        target.scale(scale, scale);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(project.backgroundColor);
        paint.setAlpha(255);
        target.drawRect(0, 0, project.canvasWidth, project.canvasHeight, paint);
        target.clipRect(0, 0, project.canvasWidth, project.canvasHeight);
        target.translate(project.canvasWidth / 2f, project.canvasHeight / 2f);

        AnimationEvaluator.SceneFrame evaluated = AnimationEvaluator.at(project, timeMs);
        for (AnimationEvaluator.EvaluatedObject item : evaluated.objects) {
            drawObject(target, item, onionSkin, imageResolver);
        }
        target.restore();
    }

    private void drawObject(Canvas canvas, AnimationEvaluator.EvaluatedObject item,
                            boolean onionSkin, ImageResolver imageResolver) {
        AnimationProject.AnimObject object = item.source;
        if (object == null || "GROUP".equals(object.type)) return;
        canvas.save();
        canvas.translate(item.x, item.y);
        canvas.rotate(item.rotation);
        canvas.scale(clamp(item.scaleX, -100f, 100f), clamp(item.scaleY, -100f, 100f));
        int alpha = Math.round(255f * clamp(item.opacity, 0f, 1f));
        switch (object.type) {
            case "TEXT":
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(object.color);
                paint.setAlpha(alpha);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                paint.setTextSize(clamp(object.height * .58f, 12f, 240f));
                Paint.FontMetrics metrics = paint.getFontMetrics();
                canvas.drawText(object.text == null ? "" : object.text, 0f,
                        -(metrics.ascent + metrics.descent) / 2f, paint);
                break;
            case "DRAWING":
                canvas.saveLayer(-Math.max(1f, object.width) / 2f, -Math.max(1f, object.height) / 2f,
                        Math.max(1f, object.width) / 2f, Math.max(1f, object.height) / 2f, null);
                drawDrawing(canvas, object, item.drawingFrameIndex, alpha, onionSkin);
                canvas.restore();
                break;
            case "IMAGE":
                drawImage(canvas, object, alpha, imageResolver);
                break;
            case "SHAPE":
            case "CHARACTER_PART":
                drawShape(canvas, object, alpha);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    private void drawShape(Canvas canvas, AnimationProject.AnimObject object, int alpha) {
        paint.setColor(object.color);
        paint.setAlpha(alpha);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        RectF rect = new RectF(-Math.abs(object.width) / 2f, -Math.abs(object.height) / 2f,
                Math.abs(object.width) / 2f, Math.abs(object.height) / 2f);
        if ("LINE".equals(object.shape)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, object.strokeWidth));
            canvas.drawLine(rect.left, rect.centerY(), rect.right, rect.centerY(), paint);
        } else {
            paint.setStyle(Paint.Style.FILL);
            if ("CIRCLE".equals(object.shape)) {
                float radius = Math.min(rect.width(), rect.height()) / 2f;
                canvas.drawCircle(0f, 0f, radius, paint);
            } else if ("OVAL".equals(object.shape)) {
                canvas.drawOval(rect, paint);
            } else {
                canvas.drawRoundRect(rect, Math.min(18f, rect.height() * .12f),
                        Math.min(18f, rect.height() * .12f), paint);
            }
        }
    }

    private void drawDrawing(Canvas canvas, AnimationProject.AnimObject object, int currentIndex,
                             int alpha, boolean onionSkin) {
        if (object.drawingFrames.isEmpty()) return;
        int index = Math.max(0, Math.min(currentIndex, object.drawingFrames.size() - 1));
        if (onionSkin && object.drawingFrames.size() > 1) {
            int previous = (index + object.drawingFrames.size() - 1) % object.drawingFrames.size();
            drawStrokes(canvas, object.drawingFrames.get(previous), Math.round(alpha * .22f));
        }
        drawStrokes(canvas, object.drawingFrames.get(index), alpha);
    }

    private void drawStrokes(Canvas canvas, AnimationProject.DrawingFrame frame, int alpha) {
        for (AnimationProject.Stroke stroke : frame.strokes) {
            if (stroke.points.isEmpty()) continue;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(0.5f, stroke.width));
            paint.setColor(stroke.color);
            paint.setAlpha(alpha);
            paint.setXfermode(stroke.erase ? new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) : null);
            Path path = new Path();
            AnimationProject.Point first = stroke.points.get(0);
            path.moveTo(first.x, first.y);
            if (stroke.points.size() == 1) {
                path.lineTo(first.x + .01f, first.y + .01f);
            } else {
                for (int i = 1; i < stroke.points.size(); i++) {
                    AnimationProject.Point point = stroke.points.get(i);
                    path.lineTo(point.x, point.y);
                }
            }
            canvas.drawPath(path, paint);
            paint.setXfermode(null);
        }
    }

    private void drawImage(Canvas canvas, AnimationProject.AnimObject object, int alpha,
                           ImageResolver imageResolver) {
        Bitmap bitmap = object.imageUri == null ? null : imageCache.get(object.imageUri);
        if (bitmap == null && imageResolver != null && object.imageUri != null) {
            try { bitmap = imageResolver.resolve(object.imageUri); }
            catch (RuntimeException ignored) { bitmap = null; }
            if (bitmap != null && !bitmap.isRecycled()) imageCache.put(object.imageUri, bitmap);
        }
        if (bitmap == null || bitmap.isRecycled()) return;
        paint.setAlpha(alpha);
        paint.setStyle(Paint.Style.FILL);
        RectF destination = new RectF(-Math.abs(object.width) / 2f, -Math.abs(object.height) / 2f,
                Math.abs(object.width) / 2f, Math.abs(object.height) / 2f);
        canvas.drawBitmap(bitmap, null, destination, paint);
    }

    public void clearImageCache() { imageCache.evictAll(); }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}
