package com.shorts.downloader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

/** A 3x3 pattern pad. Dots are numbered 0..8 row by row; the finished pattern is
 * delivered as a char[] of those digits. Passing over an unvisited dot connects it,
 * like Android's own lock screen, so one pattern has exactly one representation. */
public final class PatternLockView extends View {
    public interface Listener { void onPatternComplete(char[] pattern); }

    private static final int GRID = 3;
    private final float[] cx = new float[GRID * GRID];
    private final float[] cy = new float[GRID * GRID];
    private final int[] order = new int[GRID * GRID];
    private final boolean[] visited = new boolean[GRID * GRID];
    private int count;
    private float fingerX, fingerY;
    private boolean drawing;
    private boolean error;
    private Listener listener;
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int idle = 0xFF6B7584, active = 0xFFD4A84F, failed = 0xFFE5736A;

    public PatternLockView(Context context) {
        super(context);
        dot.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription("Pattern pad. Drag across the dots to draw your pattern.");
    }

    public void setListener(Listener listener) { this.listener = listener; }

    public void reset() {
        count = 0; drawing = false; error = false;
        java.util.Arrays.fill(visited, false);
        invalidate();
    }

    public void showError() { error = true; invalidate(); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int wanted = Math.round(280 * getResources().getDisplayMetrics().density);
        int w = resolveSize(wanted, widthSpec);
        int h = resolveSize(wanted, heightSpec);
        int side = Math.min(w, h);
        setMeasuredDimension(side, side);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float cell = Math.min(w, h) / (float) GRID;
        for (int i = 0; i < GRID * GRID; i++) {
            cx[i] = (i % GRID + .5f) * cell;
            cy[i] = (i / GRID + .5f) * cell;
        }
    }

    private float hitRadius() { return Math.min(getWidth(), getHeight()) / (float) GRID * .36f; }

    private int nodeAt(float x, float y) {
        float r = hitRadius();
        for (int i = 0; i < GRID * GRID; i++) {
            float dx = x - cx[i], dy = y - cy[i];
            if (dx * dx + dy * dy <= r * r) return i;
        }
        return -1;
    }

    private void add(int node) {
        if (node < 0 || visited[node]) return;
        if (count > 0) {
            int previous = order[count - 1];
            int ax = previous % GRID, ay = previous / GRID, bx = node % GRID, by = node / GRID;
            int dx = Math.abs(ax - bx), dy = Math.abs(ay - by);
            if (dx % 2 == 0 && dy % 2 == 0 && (dx != 0 || dy != 0)) {
                int middle = ((ay + by) / 2) * GRID + (ax + bx) / 2;
                if (!visited[middle]) { visited[middle] = true; order[count++] = middle; }
            }
        }
        visited[node] = true;
        order[count++] = node;
        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                reset();
                drawing = true;
                fingerX = x; fingerY = y;
                add(nodeAt(x, y));
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!drawing) return true;
                fingerX = x; fingerY = y;
                add(nodeAt(x, y));
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (!drawing) return true;
                drawing = false;
                invalidate();
                if (count > 0 && listener != null) {
                    char[] pattern = new char[count];
                    for (int i = 0; i < count; i++) pattern[i] = (char) ('0' + order[i]);
                    listener.onPatternComplete(pattern);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                reset();
                return true;
            default:
                return true;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        float density = getResources().getDisplayMetrics().density;
        int color = error ? failed : active;
        line.setColor(color);
        line.setStrokeWidth(4 * density);
        Path path = new Path();
        for (int i = 0; i < count; i++) {
            if (i == 0) path.moveTo(cx[order[i]], cy[order[i]]);
            else path.lineTo(cx[order[i]], cy[order[i]]);
        }
        if (count > 0) {
            if (drawing) path.lineTo(fingerX, fingerY);
            canvas.drawPath(path, line);
        }
        for (int i = 0; i < GRID * GRID; i++) {
            boolean on = visited[i];
            dot.setColor(on ? color : idle);
            canvas.drawCircle(cx[i], cy[i], (on ? 8 : 6) * density, dot);
            if (on) {
                ring.setColor(color);
                ring.setStrokeWidth(2 * density);
                canvas.drawCircle(cx[i], cy[i], 20 * density, ring);
            }
        }
    }
}
