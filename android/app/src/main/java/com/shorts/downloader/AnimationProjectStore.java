package com.shorts.downloader;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Local-only, versioned project persistence with atomic replacement and a backup file. */
public final class AnimationProjectStore {
    private static final int MAX_PROJECT_BYTES = 32 * 1024 * 1024;
    private static final long MAX_PACKAGE_BYTES = 200L * 1024L * 1024L;
    private static final long MAX_SINGLE_ASSET_BYTES = 96L * 1024L * 1024L;
    private final Context appContext;
    private final File directory;

    public AnimationProjectStore(Context context) {
        appContext = context.getApplicationContext();
        directory = new File(appContext.getFilesDir(), "animation-projects");
    }

    public synchronized void save(AnimationProject project) throws IOException {
        if (project == null) throw new IOException("Project is missing");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not create project storage");
        if (project.id == null || !project.id.matches("[A-Za-z0-9_-]{1,80}")) project.id = AnimationProject.newId();
        project.schemaVersion = AnimationProject.SCHEMA_VERSION;
        project.updatedAtMs = System.currentTimeMillis();
        byte[] bytes;
        try {
            bytes = encode(project).toString().getBytes(StandardCharsets.UTF_8);
        } catch (JSONException | RuntimeException ex) {
            throw new IOException("Could not prepare project data", ex);
        }
        if (bytes.length > MAX_PROJECT_BYTES) throw new IOException("Project is too large to save safely. Split the animation into shorter scenes.");
        File target = fileFor(project.id);
        File temp = new File(directory, target.getName() + ".tmp");
        File backup = new File(directory, target.getName() + ".bak");
        if (!target.exists() && backup.exists() && !backup.renameTo(target)) {
            throw new IOException("Could not recover the previous project save");
        }
        try (FileOutputStream output = new FileOutputStream(temp, false)) {
            output.write(bytes);
            output.flush();
            output.getFD().sync();
        }
        if (backup.exists() && !backup.delete()) throw new IOException("Could not clear previous project backup");
        if (target.exists() && !target.renameTo(backup)) throw new IOException("Could not protect the previous project save");
        if (!temp.renameTo(target)) {
            if (backup.exists()) backup.renameTo(target);
            throw new IOException("Could not finish saving the project");
        }
        if (backup.exists()) backup.delete();
    }

    public synchronized AnimationProject load(String id) throws IOException {
        File file = fileFor(id);
        File backup = new File(directory, file.getName() + ".bak");
        if (!file.exists() && backup.exists()) backup.renameTo(file);
        if (!file.isFile()) throw new IOException("Project not found");
        if (file.length() <= 0 || file.length() > MAX_PROJECT_BYTES) throw new IOException("Project size is invalid or exceeds the safe 32 MB limit");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int offset = 0;
            while (offset < data.length) {
                int read = input.read(data, offset, data.length - offset);
                if (read < 0) break;
                offset += read;
            }
            if (offset != data.length) throw new IOException("Project file was incomplete");
            JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
            int schema = root.optInt("schemaVersion", 0);
            if (schema < 1 || schema > AnimationProject.SCHEMA_VERSION) {
                throw new IOException("This project uses an unsupported format version");
            }
            return decode(root);
        } catch (JSONException | RuntimeException ex) {
            throw new IOException("This project could not be read", ex);
        }
    }

    public synchronized List<ProjectSummary> list() {
        List<ProjectSummary> result = new ArrayList<>();
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return result;
        for (File file : files) {
            if (file.length() <= 0 || file.length() > MAX_PROJECT_BYTES) continue;
            try (FileInputStream input = new FileInputStream(file)) {
                byte[] data = new byte[(int) file.length()];
                int offset = 0;
                while (offset < data.length) {
                    int read = input.read(data, offset, data.length - offset);
                    if (read < 0) break;
                    offset += read;
                }
                JSONObject root = new JSONObject(new String(data, 0, offset, StandardCharsets.UTF_8));
                String id = root.optString("id", file.getName().replace(".json", ""));
                String name = root.optString("name", "Untitled animation");
                long updated = root.optLong("updatedAtMs", file.lastModified());
                result.add(new ProjectSummary(id, name, updated));
            } catch (Exception ignored) {
                // A damaged project is omitted from the list but is not deleted.
            }
        }
        result.sort(Comparator.comparingLong((ProjectSummary p) -> p.updatedAtMs).reversed());
        return result;
    }

    public synchronized boolean delete(String id) {
        try {
            File target = fileFor(id);
            File backup = new File(directory, target.getName() + ".bak");
            File temp = new File(directory, target.getName() + ".tmp");
            boolean success = true;
            for (File candidate : new File[]{target, backup, temp}) {
                if (candidate.exists() && !candidate.delete()) success = false;
            }
            File assets = new File(new File(directory, "assets"), id);
            if (assets.exists() && !deleteTree(assets)) success = false;
            return success;
        } catch (IOException invalidId) {
            return false;
        }
    }

    /** Export a portable editable ZIP package, embedding referenced image/audio assets. */
    public synchronized void exportPackage(AnimationProject project, File destination) throws IOException {
        if (project == null || destination == null) throw new IOException("Project and destination are required");
        JSONObject root;
        try { root = encode(project); }
        catch (JSONException | RuntimeException ex) { throw new IOException("Could not prepare project package", ex); }
        Map<String, String> assets = new LinkedHashMap<>();
        try {
            JSONArray scenes = root.optJSONArray("scenes");
            if (scenes != null) for (int i = 0; i < scenes.length(); i++) {
                JSONObject scene = scenes.optJSONObject(i); if (scene == null) continue;
                JSONArray layers = scene.optJSONArray("layers");
                if (layers != null) for (int j = 0; j < layers.length(); j++) {
                    JSONObject layer = layers.optJSONObject(j); if (layer == null) continue;
                    JSONArray objects = layer.optJSONArray("objects");
                    if (objects != null) for (int k = 0; k < objects.length(); k++) {
                        JSONObject object = objects.optJSONObject(k); if (object == null) continue;
                        String uri = object.optString("imageUri", "");
                        if (!uri.isEmpty() && !"null".equals(uri)) object.put("imageUri", archiveAssetName(uri, assets));
                    }
                }
                JSONArray audio = scene.optJSONArray("audioClips");
                if (audio != null) for (int j = 0; j < audio.length(); j++) {
                    JSONObject clip = audio.optJSONObject(j); if (clip == null) continue;
                    String uri = clip.optString("uri", "");
                    if (!uri.isEmpty() && !"null".equals(uri)) clip.put("uri", archiveAssetName(uri, assets));
                }
            }
        } catch (JSONException ex) {
            throw new IOException("Could not prepare referenced assets for the project package", ex);
        }
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not access project storage");
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not create package output directory");
        long total = 0L;
        try (ZipOutputStream zip = new ZipOutputStream(new java.io.BufferedOutputStream(new FileOutputStream(destination)))) {
            zip.putNextEntry(new ZipEntry("project.json"));
            byte[] json = root.toString().getBytes(StandardCharsets.UTF_8);
            if (json.length > MAX_PROJECT_BYTES) throw new IOException("Project metadata exceeds the safe package limit");
            zip.write(json); zip.closeEntry(); total += json.length;
            for (Map.Entry<String, String> entry : assets.entrySet()) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Package export was cancelled");
                zip.putNextEntry(new ZipEntry(entry.getValue()));
                long copied;
                try (InputStream input = appContext.getContentResolver().openInputStream(Uri.parse(entry.getKey()))) {
                    if (input == null) throw new IOException("Could not read a referenced asset. Re-open the project and restore access to " + entry.getKey());
                    copied = copyBounded(input, zip, MAX_SINGLE_ASSET_BYTES);
                } catch (SecurityException ex) {
                    throw new IOException("Android no longer grants access to an imported asset. Re-import it before packaging.", ex);
                }
                zip.closeEntry(); total += copied;
                if (total > MAX_PACKAGE_BYTES) throw new IOException("Project package would exceed 200 MB. Remove large assets and try again.");
            }
        } catch (IOException ex) {
            if (destination.exists()) destination.delete();
            throw ex;
        }
    }

    /** Import a ZIP package into a new project ID and its own private asset directory. */
    public synchronized AnimationProject importPackage(Uri source) throws IOException {
        if (source == null) throw new IOException("Choose an animation project package first");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not create project storage");
        String importId = AnimationProject.newId();
        File assetRoot = new File(new File(directory, "assets"), importId);
        byte[] projectJson = null;
        long total = 0L;
        boolean assetsCreated = false;
        InputStream opened = appContext.getContentResolver().openInputStream(source);
        if (opened == null) throw new IOException("Could not open the selected package");
        try (InputStream raw = opened;
             ZipInputStream zip = new ZipInputStream(new java.io.BufferedInputStream(raw))) {
            ZipEntry entry;
            byte[] buffer = new byte[16 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) { zip.closeEntry(); continue; }
                String name = entry.getName();
                if ("project.json".equals(name)) {
                    if (projectJson != null) throw new IOException("Package contains duplicate project metadata");
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    int count; while ((count = zip.read(buffer)) != -1) {
                        total += count; if (total > MAX_PACKAGE_BYTES || bytes.size() + count > MAX_PROJECT_BYTES) throw new IOException("Package exceeds the safe size limit");
                        bytes.write(buffer, 0, count);
                    }
                    projectJson = bytes.toByteArray();
                } else if (name.startsWith("assets/") && name.length() > 7) {
                    String child = name.substring(7);
                    if (!child.matches("[A-Za-z0-9_.-]{1,180}") || child.equals(".") || child.equals("..")) throw new IOException("Package contains an unsafe asset path");
                    if (!assetRoot.exists() && !assetRoot.mkdirs()) throw new IOException("Could not create package asset storage");
                    assetsCreated = true;
                    File target = new File(assetRoot, child);
                    try (OutputStream output = new FileOutputStream(target, false)) {
                        int count; long assetTotal = 0L;
                        while ((count = zip.read(buffer)) != -1) {
                            total += count; assetTotal += count;
                            if (assetTotal > MAX_SINGLE_ASSET_BYTES || total > MAX_PACKAGE_BYTES) throw new IOException("Package contains an asset that exceeds the safe size limit");
                            output.write(buffer, 0, count);
                        }
                    }
                } else {
                    throw new IOException("Package contains an unsupported or unsafe entry: " + name);
                }
                zip.closeEntry();
            }
        } catch (SecurityException ex) {
            if (assetsCreated) deleteTree(assetRoot);
            throw new IOException("Android could not read the selected package", ex);
        } catch (IOException ex) {
            if (assetsCreated) deleteTree(assetRoot);
            throw ex;
        }
        if (projectJson == null) { if (assetsCreated) deleteTree(assetRoot); throw new IOException("This ZIP does not contain project.json"); }
        AnimationProject imported;
        try {
            JSONObject root = new JSONObject(new String(projectJson, StandardCharsets.UTF_8));
            int schema = root.optInt("schemaVersion", 0);
            if (schema < 1 || schema > AnimationProject.SCHEMA_VERSION) throw new IOException("This package uses an unsupported project version");
            imported = decode(root);
            imported.id = importId;
            if (!imported.name.endsWith(" (Imported)")) imported.name += " (Imported)";
            remapPackageAssets(imported, assetRoot);
            save(imported);
            return imported;
        } catch (JSONException | RuntimeException ex) {
            if (assetsCreated) deleteTree(assetRoot);
            throw new IOException("The animation project package is invalid", ex);
        } catch (IOException ex) {
            if (assetsCreated) deleteTree(assetRoot);
            throw ex;
        }
    }

    private static String archiveAssetName(String uri, Map<String, String> assets) {
        String existing = assets.get(uri);
        if (existing != null) return existing;
        Uri parsed = Uri.parse(uri);
        String path = parsed.getLastPathSegment();
        String extension = "bin";
        if (path != null) {
            int dot = path.lastIndexOf('.');
            if (dot >= 0 && dot + 1 < path.length()) {
                String candidate = path.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
                if (candidate.matches("[a-z0-9]{1,8}")) extension = candidate;
            }
        }
        String result = "assets/asset_" + (assets.size() + 1) + "." + extension;
        assets.put(uri, result);
        return result;
    }

    private void remapPackageAssets(AnimationProject project, File assetRoot) throws IOException {
        for (AnimationProject.Scene scene : project.scenes) {
            for (AnimationProject.Layer layer : scene.layers) for (AnimationProject.AnimObject object : layer.objects) {
                if (object.imageUri != null && object.imageUri.startsWith("assets/")) object.imageUri = resolvePackageAsset(object.imageUri, assetRoot);
            }
            for (AnimationProject.AudioClip clip : scene.audioClips) {
                if (clip.uri != null && clip.uri.startsWith("assets/")) clip.uri = resolvePackageAsset(clip.uri, assetRoot);
            }
        }
    }

    private String resolvePackageAsset(String archivePath, File assetRoot) throws IOException {
        String child = archivePath.substring("assets/".length());
        if (!child.matches("[A-Za-z0-9_.-]{1,180}") || child.equals(".") || child.equals("..")) throw new IOException("Invalid asset reference in project");
        File asset = new File(assetRoot, child).getCanonicalFile();
        if (!asset.getPath().startsWith(assetRoot.getCanonicalPath() + File.separator) || !asset.isFile()) throw new IOException("A required project asset is missing: " + child);
        return Uri.fromFile(asset).toString();
    }

    private static long copyBounded(InputStream input, OutputStream output, long maxBytes) throws IOException {
        byte[] buffer = new byte[16 * 1024]; long total = 0L; int count;
        while ((count = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Package export was cancelled");
            total += count; if (total > maxBytes) throw new IOException("A project asset exceeds the safe 96 MB limit");
            output.write(buffer, 0, count);
        }
        return total;
    }

    private static boolean deleteTree(File file) {
        if (file == null || !file.exists()) return true;
        File[] children = file.listFiles(); boolean ok = true;
        if (children != null) for (File child : children) if (!deleteTree(child)) ok = false;
        return file.delete() && ok;
    }

    private File fileFor(String id) throws IOException {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,80}")) throw new IOException("Invalid project identifier");
        return new File(directory, id + ".json");
    }

    private static JSONObject encode(AnimationProject project) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("schemaVersion", AnimationProject.SCHEMA_VERSION);
        root.put("id", project.id);
        root.put("name", project.name);
        root.put("canvasWidth", project.canvasWidth);
        root.put("canvasHeight", project.canvasHeight);
        root.put("fps", project.fps);
        root.put("durationMs", project.durationMs);
        root.put("backgroundColor", project.backgroundColor);
        root.put("updatedAtMs", project.updatedAtMs);
        JSONArray scenes = new JSONArray();
        for (AnimationProject.Scene scene : project.scenes) {
            JSONObject item = new JSONObject();
            item.put("id", scene.id); item.put("name", scene.name);
            item.put("durationMs", scene.durationMs); item.put("backgroundColor", scene.backgroundColor);
            JSONArray layers = new JSONArray();
            for (AnimationProject.Layer layer : scene.layers) {
                JSONObject layerJson = new JSONObject();
                layerJson.put("id", layer.id); layerJson.put("name", layer.name);
                layerJson.put("visible", layer.visible); layerJson.put("locked", layer.locked);
                JSONArray objects = new JSONArray();
                for (AnimationProject.AnimObject object : layer.objects) objects.put(encodeObject(object));
                layerJson.put("objects", objects); layers.put(layerJson);
            }
            item.put("layers", layers);
            JSONArray audio = new JSONArray();
            for (AnimationProject.AudioClip clip : scene.audioClips) {
                JSONObject clipJson = new JSONObject();
                clipJson.put("id", clip.id); clipJson.put("displayName", clip.displayName);
                clipJson.put("uri", clip.uri); clipJson.put("startMs", clip.startMs);
                clipJson.put("trimStartMs", clip.trimStartMs); clipJson.put("trimEndMs", clip.trimEndMs);
                clipJson.put("volume", clip.volume); audio.put(clipJson);
            }
            item.put("audioClips", audio);
            scenes.put(item);
        }
        root.put("scenes", scenes);
        return root;
    }

    private static JSONObject encodeObject(AnimationProject.AnimObject object) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("id", object.id); item.put("type", object.type); item.put("name", object.name);
        item.put("text", object.text); item.put("shape", object.shape); item.put("parentId", object.parentId);
        item.put("imageUri", object.imageUri); item.put("color", object.color);
        item.put("x", object.x); item.put("y", object.y); item.put("width", object.width); item.put("height", object.height);
        item.put("scaleX", object.scaleX); item.put("scaleY", object.scaleY); item.put("rotation", object.rotation);
        item.put("opacity", object.opacity); item.put("strokeWidth", object.strokeWidth);
        item.put("startMs", object.startMs); item.put("durationMs", object.durationMs); item.put("visible", object.visible);
        JSONArray keys = new JSONArray();
        for (AnimationProject.Keyframe key : object.keyframes) {
            JSONObject k = new JSONObject(); k.put("property", key.property); k.put("timeMs", key.timeMs);
            k.put("value", key.value); k.put("easing", key.easing); keys.put(k);
        }
        item.put("keyframes", keys);
        JSONArray frames = new JSONArray();
        for (AnimationProject.DrawingFrame frame : object.drawingFrames) {
            JSONObject f = new JSONObject(); f.put("durationMs", frame.durationMs);
            JSONArray strokes = new JSONArray();
            for (AnimationProject.Stroke stroke : frame.strokes) {
                JSONObject s = new JSONObject(); s.put("color", stroke.color); s.put("width", stroke.width); s.put("erase", stroke.erase);
                JSONArray points = new JSONArray();
                for (AnimationProject.Point point : stroke.points) {
                    JSONArray p = new JSONArray(); p.put(point.x); p.put(point.y); points.put(p);
                }
                s.put("points", points); strokes.put(s);
            }
            f.put("strokes", strokes); frames.put(f);
        }
        item.put("drawingFrames", frames);
        return item;
    }

    private static AnimationProject decode(JSONObject root) throws JSONException {
        AnimationProject project = new AnimationProject(root.optString("name", "Untitled animation"));
        project.id = root.optString("id", project.id);
        project.schemaVersion = root.optInt("schemaVersion", 1);
        project.canvasWidth = positive(root.optInt("canvasWidth", AnimationProject.DEFAULT_WIDTH), AnimationProject.DEFAULT_WIDTH, 4096);
        project.canvasHeight = positive(root.optInt("canvasHeight", AnimationProject.DEFAULT_HEIGHT), AnimationProject.DEFAULT_HEIGHT, 4096);
        project.fps = positive(root.optInt("fps", AnimationProject.DEFAULT_FPS), 12, 60);
        project.durationMs = clamp(root.optLong("durationMs", AnimationProject.DEFAULT_DURATION_MS), 100L, 600_000L);
        project.backgroundColor = root.optInt("backgroundColor", 0xFF101A23);
        project.updatedAtMs = root.optLong("updatedAtMs", System.currentTimeMillis());
        project.scenes.clear();
        JSONArray scenes = root.optJSONArray("scenes");
        if (scenes != null) {
            for (int i = 0; i < Math.min(scenes.length(), 100); i++) {
                JSONObject sourceScene = scenes.optJSONObject(i);
                if (sourceScene == null) continue;
                AnimationProject.Scene scene = new AnimationProject.Scene(sourceScene.optString("name", "Scene " + (i + 1)));
                scene.id = sourceScene.optString("id", scene.id);
                scene.durationMs = clamp(sourceScene.optLong("durationMs", project.durationMs), 100L, 600_000L);
                scene.backgroundColor = sourceScene.optInt("backgroundColor", project.backgroundColor);
                JSONArray layers = sourceScene.optJSONArray("layers");
                if (layers != null) for (int j = 0; j < Math.min(layers.length(), 100); j++) {
                    JSONObject sourceLayer = layers.optJSONObject(j);
                    if (sourceLayer == null) continue;
                    AnimationProject.Layer layer = new AnimationProject.Layer(sourceLayer.optString("name", "Layer " + (j + 1)));
                    layer.id = sourceLayer.optString("id", layer.id);
                    layer.visible = sourceLayer.optBoolean("visible", true);
                    layer.locked = sourceLayer.optBoolean("locked", false);
                    JSONArray objects = sourceLayer.optJSONArray("objects");
                    if (objects != null) for (int k = 0; k < Math.min(objects.length(), 1000); k++) {
                        JSONObject sourceObject = objects.optJSONObject(k);
                        if (sourceObject != null) layer.objects.add(decodeObject(sourceObject));
                    }
                    scene.layers.add(layer);
                }
                if (scene.layers.isEmpty()) scene.layers.add(new AnimationProject.Layer("Artwork"));
                JSONArray clips = sourceScene.optJSONArray("audioClips");
                if (clips != null) for (int j = 0; j < Math.min(clips.length(), 64); j++) {
                    JSONObject c = clips.optJSONObject(j); if (c == null) continue;
                    AnimationProject.AudioClip clip = new AnimationProject.AudioClip();
                    clip.id = c.optString("id", clip.id); clip.displayName = c.optString("displayName", "Audio");
                    clip.uri = c.optString("uri", null); clip.startMs = Math.max(0L, c.optLong("startMs", 0L));
                    clip.trimStartMs = Math.max(0L, c.optLong("trimStartMs", 0L));
                    clip.trimEndMs = c.optLong("trimEndMs", -1L); clip.volume = clamp(c.optDouble("volume", 1d) > 1d ? 1f : (float)c.optDouble("volume", 1d), 0f, 1f);
                    scene.audioClips.add(clip);
                }
                project.scenes.add(scene);
            }
        }
        if (project.scenes.isEmpty()) project.scenes.add(new AnimationProject.Scene("Scene 1"));
        return project;
    }

    private static AnimationProject.AnimObject decodeObject(JSONObject source) throws JSONException {
        AnimationProject.AnimObject object = new AnimationProject.AnimObject();
        object.id = source.optString("id", object.id); object.type = source.optString("type", "SHAPE");
        object.name = source.optString("name", "Object"); object.text = source.optString("text", "");
        object.shape = source.optString("shape", "RECT"); object.parentId = source.optString("parentId", null);
        object.imageUri = source.optString("imageUri", null); object.color = source.optInt("color", object.color);
        object.x = finite(source.optDouble("x", 0d), 0f); object.y = finite(source.optDouble("y", 0d), 0f);
        object.width = positiveFloat(source.optDouble("width", 160d), 160f); object.height = positiveFloat(source.optDouble("height", 100d), 100f);
        object.scaleX = finite(source.optDouble("scaleX", 1d), 1f); object.scaleY = finite(source.optDouble("scaleY", 1d), 1f);
        object.rotation = finite(source.optDouble("rotation", 0d), 0f); object.opacity = clamp(finite(source.optDouble("opacity", 1d), 1f), 0f, 1f);
        object.strokeWidth = positiveFloat(source.optDouble("strokeWidth", 6d), 6f);
        object.startMs = Math.max(0L, source.optLong("startMs", 0L)); object.durationMs = clamp(source.optLong("durationMs", AnimationProject.DEFAULT_DURATION_MS), 100L, 600_000L);
        object.visible = source.optBoolean("visible", true);
        JSONArray keys = source.optJSONArray("keyframes");
        if (keys != null) for (int i = 0; i < Math.min(keys.length(), 10000); i++) {
            JSONObject k = keys.optJSONObject(i); if (k == null) continue;
            object.keyframes.add(new AnimationProject.Keyframe(k.optString("property", "x"), Math.max(0L, k.optLong("timeMs", 0L)), finite(k.optDouble("value", 0d), 0f), k.optString("easing", "LINEAR")));
        }
        JSONArray frames = source.optJSONArray("drawingFrames");
        if (frames != null) for (int i = 0; i < Math.min(frames.length(), 10000); i++) {
            JSONObject f = frames.optJSONObject(i); if (f == null) continue;
            AnimationProject.DrawingFrame frame = new AnimationProject.DrawingFrame(); frame.durationMs = clamp(f.optLong("durationMs", 100L), 1L, 60_000L);
            JSONArray strokes = f.optJSONArray("strokes");
            if (strokes != null) for (int j = 0; j < Math.min(strokes.length(), 10000); j++) {
                JSONObject s = strokes.optJSONObject(j); if (s == null) continue;
                AnimationProject.Stroke stroke = new AnimationProject.Stroke(); stroke.color = s.optInt("color", stroke.color);
                stroke.width = positiveFloat(s.optDouble("width", 6d), 6f); stroke.erase = s.optBoolean("erase", false);
                JSONArray points = s.optJSONArray("points");
                if (points != null) for (int k = 0; k < Math.min(points.length(), 20000); k++) {
                    JSONArray p = points.optJSONArray(k); if (p != null && p.length() >= 2) stroke.points.add(new AnimationProject.Point(finite(p.optDouble(0), 0f), finite(p.optDouble(1), 0f)));
                }
                frame.strokes.add(stroke);
            }
            object.drawingFrames.add(frame);
        }
        return object;
    }

    private static int positive(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static long clamp(long value, long min, long max) { return Math.max(min, Math.min(max, value)); }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
    private static float finite(double value, float fallback) { return Double.isFinite(value) && value >= -1_000_000_000d && value <= 1_000_000_000d ? (float)value : fallback; }
    private static float positiveFloat(double value, float fallback) { float result = finite(value, fallback); return result > 0f ? Math.min(result, 1_000_000f) : fallback; }

    public static final class ProjectSummary {
        public final String id, name;
        public final long updatedAtMs;
        ProjectSummary(String id, String name, long updatedAtMs) { this.id = id; this.name = name; this.updatedAtMs = updatedAtMs; }
    }
}
