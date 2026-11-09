package com.shorts.downloader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Deterministic animation timing and transform evaluation; deliberately Android-free. */
public final class AnimationEvaluator {
    private AnimationEvaluator() { }

    public static SceneFrame at(AnimationProject project, long timeMs) {
        if (project == null) throw new IllegalArgumentException("Project is required");
        long sceneTime = clamp(timeMs, 0L, Math.max(0L, project.durationMs));
        List<AnimationProject.AnimObject> objects = project.allObjects();
        Map<String, LocalTransform> locals = new HashMap<>();
        for (AnimationProject.AnimObject object : objects) {
            long localTime = Math.max(0L, sceneTime - object.startMs);
            locals.put(object.id, new LocalTransform(
                    valueAt(object, "x", localTime, object.x),
                    valueAt(object, "y", localTime, object.y),
                    valueAt(object, "scaleX", localTime, object.scaleX),
                    valueAt(object, "scaleY", localTime, object.scaleY),
                    valueAt(object, "rotation", localTime, object.rotation),
                    clamp(valueAt(object, "opacity", localTime, object.opacity), 0f, 1f)));
        }

        List<EvaluatedObject> result = new ArrayList<>();
        Set<String> resolving = new HashSet<>();
        for (AnimationProject.AnimObject object : objects) {
            if (!object.visible || sceneTime < object.startMs || sceneTime > object.startMs + object.durationMs) continue;
            LocalTransform transform = resolve(object, project, locals, resolving, 0);
            int frameIndex = drawingFrameIndexAt(object, Math.max(0L, sceneTime - object.startMs));
            result.add(new EvaluatedObject(object, transform.x, transform.y, transform.scaleX,
                    transform.scaleY, transform.rotation, transform.opacity, frameIndex));
        }
        return new SceneFrame(sceneTime, result);
    }

    public static float valueAt(AnimationProject.AnimObject object, String property,
                                long timeMs, float fallback) {
        if (object == null || property == null || object.keyframes.isEmpty()) return fallback;
        AnimationProject.Keyframe first = null;
        AnimationProject.Keyframe exact = null;
        AnimationProject.Keyframe previous = null;
        AnimationProject.Keyframe next = null;
        // Scan the original keyframe list instead of allocating and sorting a list on
        // every rendered frame. Exports may evaluate tens of thousands of frames on
        // modest Android devices, so this routine must stay allocation-free.
        for (AnimationProject.Keyframe keyframe : object.keyframes) {
            if (keyframe == null || !property.equals(keyframe.property)) continue;
            if (first == null || keyframe.timeMs < first.timeMs) first = keyframe;
            if (keyframe.timeMs == timeMs && exact == null) exact = keyframe;
            if (keyframe.timeMs <= timeMs) {
                // The last item at a duplicate timestamp is the post-keyframe value
                // when time moves past that timestamp, matching stable sorted order.
                if (previous == null || keyframe.timeMs >= previous.timeMs) previous = keyframe;
            } else if (next == null || keyframe.timeMs < next.timeMs) {
                // Keep the first list item at the nearest later timestamp.
                next = keyframe;
            }
        }
        if (first == null) return fallback;
        if (timeMs <= first.timeMs) return first.value;
        if (exact != null) return exact.value;
        if (previous == null) return first.value;
        if (next == null) return previous.value;
        long span = next.timeMs - previous.timeMs;
        if (span <= 0L) return next.value;
        float progress = (float) (timeMs - previous.timeMs) / (float) span;
        progress = ease(progress, previous.easing);
        return previous.value + (next.value - previous.value) * progress;
    }

    public static float ease(float progress, String easing) {
        float t = clamp(progress, 0f, 1f);
        if (easing == null) return t;
        switch (easing.toUpperCase(java.util.Locale.ROOT)) {
            case "EASE_IN": return t * t;
            case "EASE_OUT": return 1f - (1f - t) * (1f - t);
            case "EASE_IN_OUT": return t < .5f ? 2f * t * t : 1f - (float) Math.pow(-2f * t + 2f, 2d) / 2f;
            case "BOUNCE":
                // Smooth, bounded bounce-out curve suitable for a first-release preset.
                float n = 7.5625f, d = 2.75f;
                if (t < 1f / d) return n * t * t;
                if (t < 2f / d) { t -= 1.5f / d; return n * t * t + .75f; }
                if (t < 2.5f / d) { t -= 2.25f / d; return n * t * t + .9375f; }
                t -= 2.625f / d; return n * t * t + .984375f;
            default: return t;
        }
    }

    private static LocalTransform resolve(AnimationProject.AnimObject object,
            AnimationProject project, Map<String, LocalTransform> locals,
            Set<String> resolving, int depth) {
        LocalTransform local = locals.get(object.id);
        if (local == null) local = new LocalTransform(object.x, object.y, object.scaleX,
                object.scaleY, object.rotation, object.opacity);
        if (object.parentId == null || depth >= 32 || resolving.contains(object.id)) return local;
        AnimationProject.AnimObject parent = project.findObject(object.parentId);
        if (parent == null) return local;
        resolving.add(object.id);
        LocalTransform p = resolve(parent, project, locals, resolving, depth + 1);
        resolving.remove(object.id);
        double r = Math.toRadians(p.rotation);
        float lx = local.x * p.scaleX;
        float ly = local.y * p.scaleY;
        float worldX = p.x + (float) (lx * Math.cos(r) - ly * Math.sin(r));
        float worldY = p.y + (float) (lx * Math.sin(r) + ly * Math.cos(r));
        return new LocalTransform(worldX, worldY, p.scaleX * local.scaleX,
                p.scaleY * local.scaleY, p.rotation + local.rotation, p.opacity * local.opacity);
    }

    /** Returns the active drawing cel using each cel's actual duration. */
    public static int drawingFrameIndexAt(AnimationProject.AnimObject object, long timeMs) {
        if (object == null || object.drawingFrames.isEmpty()) return -1;
        long total = 0L;
        for (AnimationProject.DrawingFrame frame : object.drawingFrames) total += Math.max(1L, frame.durationMs);
        if (total <= 0L) return 0;
        long t = timeMs % total;
        for (int i = 0; i < object.drawingFrames.size(); i++) {
            long duration = Math.max(1L, object.drawingFrames.get(i).durationMs);
            if (t < duration) return i;
            t -= duration;
        }
        return object.drawingFrames.size() - 1;
    }

    private static long clamp(long value, long min, long max) { return Math.max(min, Math.min(max, value)); }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }

    private static final class LocalTransform {
        final float x, y, scaleX, scaleY, rotation, opacity;
        LocalTransform(float x, float y, float scaleX, float scaleY, float rotation, float opacity) {
            this.x = x; this.y = y; this.scaleX = scaleX; this.scaleY = scaleY;
            this.rotation = rotation; this.opacity = opacity;
        }
    }

    public static final class EvaluatedObject {
        public final AnimationProject.AnimObject source;
        public final float x, y, scaleX, scaleY, rotation, opacity;
        public final int drawingFrameIndex;
        EvaluatedObject(AnimationProject.AnimObject source, float x, float y, float scaleX,
                        float scaleY, float rotation, float opacity, int drawingFrameIndex) {
            this.source = source; this.x = x; this.y = y; this.scaleX = scaleX;
            this.scaleY = scaleY; this.rotation = rotation; this.opacity = opacity;
            this.drawingFrameIndex = drawingFrameIndex;
        }
    }

    public static final class SceneFrame {
        public final long timeMs;
        public final List<EvaluatedObject> objects;
        SceneFrame(long timeMs, List<EvaluatedObject> objects) {
            this.timeMs = timeMs;
            this.objects = java.util.Collections.unmodifiableList(objects);
        }
    }
}
