package com.shorts.downloader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Editable, renderer-independent data model for Animation Studio projects. */
public final class AnimationProject {
    public static final int SCHEMA_VERSION = 1;
    public static final int DEFAULT_WIDTH = 720;
    public static final int DEFAULT_HEIGHT = 1280;
    public static final int DEFAULT_FPS = 24;
    public static final long DEFAULT_DURATION_MS = 5000L;

    public String id;
    public String name;
    public int schemaVersion = SCHEMA_VERSION;
    public int canvasWidth = DEFAULT_WIDTH;
    public int canvasHeight = DEFAULT_HEIGHT;
    public int fps = DEFAULT_FPS;
    public long durationMs = DEFAULT_DURATION_MS;
    public int backgroundColor = 0xFF101A23;
    public long updatedAtMs = System.currentTimeMillis();
    public final List<Scene> scenes = new ArrayList<>();

    public AnimationProject(String name) {
        this.id = newId();
        this.name = name == null || name.trim().isEmpty() ? "Untitled animation" : name.trim();
        Scene scene = new Scene("Scene 1");
        Layer layer = new Layer("Artwork");
        scene.layers.add(layer);
        scenes.add(scene);
    }

    public Scene firstScene() {
        if (scenes.isEmpty()) {
            Scene scene = new Scene("Scene 1");
            scene.layers.add(new Layer("Artwork"));
            scenes.add(scene);
        }
        return scenes.get(0);
    }

    public Layer firstLayer() {
        Scene scene = firstScene();
        if (scene.layers.isEmpty()) scene.layers.add(new Layer("Artwork"));
        return scene.layers.get(0);
    }

    public List<AnimObject> allObjects() {
        List<AnimObject> result = new ArrayList<>();
        for (Scene scene : scenes) {
            for (Layer layer : scene.layers) {
                if (layer.visible) result.addAll(layer.objects);
            }
        }
        return result;
    }

    public AnimObject findObject(String objectId) {
        if (objectId == null) return null;
        for (Scene scene : scenes) {
            for (Layer layer : scene.layers) {
                for (AnimObject object : layer.objects) {
                    if (objectId.equals(object.id)) return object;
                }
            }
        }
        return null;
    }

    public static String newId() { return UUID.randomUUID().toString(); }

    public static final class Scene {
        public String id = newId();
        public String name;
        public long durationMs = DEFAULT_DURATION_MS;
        public int backgroundColor = 0xFF101A23;
        public final List<Layer> layers = new ArrayList<>();
        public final List<AudioClip> audioClips = new ArrayList<>();
        public Scene(String name) { this.name = name == null ? "Scene" : name; }
    }

    public static final class Layer {
        public String id = newId();
        public String name;
        public boolean visible = true;
        public boolean locked;
        public final List<AnimObject> objects = new ArrayList<>();
        public Layer(String name) { this.name = name == null ? "Layer" : name; }
    }

    /**
     * One transformable scene object. x/y are the object's origin relative to the
     * canvas centre. Drawing points use the same centre-relative coordinate space.
     */
    public static final class AnimObject {
        public String id = newId();
        public String type = "SHAPE"; // DRAWING, TEXT, SHAPE, CHARACTER_PART, IMAGE
        public String name = "Object";
        public String text = "";
        public String shape = "RECT"; // RECT, CIRCLE, OVAL, LINE
        public String parentId;
        public String imageUri;
        public int color = 0xFFE7C774;
        public float x;
        public float y;
        public float width = 160f;
        public float height = 100f;
        public float scaleX = 1f;
        public float scaleY = 1f;
        public float rotation;
        public float opacity = 1f;
        public float strokeWidth = 5f;
        public long startMs;
        public long durationMs = DEFAULT_DURATION_MS;
        public boolean visible = true;
        public final List<Keyframe> keyframes = new ArrayList<>();
        public final List<DrawingFrame> drawingFrames = new ArrayList<>();

        public static AnimObject text(String value) {
            AnimObject object = new AnimObject();
            object.type = "TEXT";
            object.name = "Text";
            object.text = value == null ? "Text" : value;
            object.color = 0xFFF5F7F6;
            object.width = 500f;
            object.height = 100f;
            return object;
        }

        public static AnimObject shape(String kind, int color) {
            AnimObject object = new AnimObject();
            object.type = "SHAPE";
            object.name = "Shape";
            object.shape = kind == null ? "RECT" : kind;
            object.color = color;
            return object;
        }

        public static AnimObject drawing(int canvasWidth, int canvasHeight) {
            AnimObject object = new AnimObject();
            object.type = "DRAWING";
            object.name = "Hand-drawn clip";
            object.color = 0xFFF5F7F6;
            object.strokeWidth = 6f;
            object.width = canvasWidth;
            object.height = canvasHeight;
            object.x = 0f;
            object.y = 0f;
            object.drawingFrames.add(new DrawingFrame());
            return object;
        }

        public static AnimObject characterPart(String name, String shape, int color,
                                               float x, float y, float width, float height,
                                               String parentId) {
            AnimObject object = new AnimObject();
            object.type = "CHARACTER_PART";
            object.name = name;
            object.shape = shape;
            object.color = color;
            object.x = x;
            object.y = y;
            object.width = width;
            object.height = height;
            object.parentId = parentId;
            return object;
        }
    }

    public static final class Keyframe {
        public String property; // x, y, scaleX, scaleY, rotation, opacity
        public long timeMs;
        public float value;
        public String easing = "LINEAR"; // LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BOUNCE
        public Keyframe(String property, long timeMs, float value, String easing) {
            this.property = property;
            this.timeMs = Math.max(0L, timeMs);
            this.value = value;
            this.easing = easing == null ? "LINEAR" : easing;
        }
    }

    public static final class DrawingFrame {
        public long durationMs = 100L;
        public final List<Stroke> strokes = new ArrayList<>();
        public DrawingFrame() { }
        public DrawingFrame(DrawingFrame source) {
            if (source == null) return;
            durationMs = source.durationMs;
            for (Stroke stroke : source.strokes) strokes.add(new Stroke(stroke));
        }
    }

    public static final class Stroke {
        public int color = 0xFFF5F7F6;
        public float width = 6f;
        public boolean erase;
        public final List<Point> points = new ArrayList<>();
        public Stroke() { }
        public Stroke(Stroke source) {
            if (source == null) return;
            color = source.color;
            width = source.width;
            erase = source.erase;
            for (Point point : source.points) points.add(new Point(point.x, point.y));
        }
    }

    public static final class Point {
        public float x;
        public float y;
        public Point(float x, float y) { this.x = x; this.y = y; }
    }

    public static final class AudioClip {
        public String id = newId();
        public String displayName = "Audio";
        public String uri;
        public long startMs;
        public long trimStartMs;
        public long trimEndMs = -1L;
        public float volume = 1f;
    }
}
