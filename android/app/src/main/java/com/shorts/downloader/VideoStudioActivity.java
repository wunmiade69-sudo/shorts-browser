package com.shorts.downloader;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lightweight local video utility: preview and keyframe-aligned stream-copy trims. */
public final class VideoStudioActivity extends Activity {
    private static final int PICK_VIDEO = 820;
    private static final int SAVE_VIDEO = 821;
    private static final long MAX_CLIP_MS = 30L * 60L * 1000L;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private VideoView videoView;
    private TextView selectedLabel;
    private TextView status;
    private EditText startSeconds;
    private EditText endSeconds;
    private CheckBox muteAudio;
    private Uri selectedVideo;
    private long durationMs;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(StudioUi.BG);
        getWindow().setNavigationBarColor(StudioUi.BG);
        LinearLayout content = StudioUi.root(this);
        TextView back = StudioUi.text(this, "‹   Media Studio", 14, StudioUi.GOLD, true);
        back.setPadding(0, 0, 0, StudioUi.dp(this, 8)); back.setOnClickListener(v -> finish()); content.addView(back);
        StudioUi.add(content, StudioUi.heading(this, "Video Studio"), this, 1);
        StudioUi.add(content, StudioUi.paragraph(this,
                "Choose a video, preview it, select a time range and save a new MP4. Processing stays on your phone."), this, 10);

        LinearLayout previewCard = StudioUi.card(this);
        videoView = new VideoView(this);
        videoView.setBackgroundColor(0xff090b10);
        previewCard.addView(videoView, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 210)));
        selectedLabel = StudioUi.text(this, "No video selected", 13, StudioUi.TEXT, true);
        selectedLabel.setPadding(0, StudioUi.dp(this, 9), 0, StudioUi.dp(this, 2));
        previewCard.addView(selectedLabel);
        StudioUi.add(content, previewCard, this, 12);

        android.widget.Button choose = StudioUi.button(this, "Choose video", true);
        choose.setOnClickListener(v -> pickVideo()); StudioUi.add(content, choose, this, 12);

        StudioUi.add(content, StudioUi.label(this, "TRIM RANGE · SECONDS"), this, 2);
        LinearLayout times = StudioUi.row(this);
        startSeconds = new EditText(this); startSeconds.setSingleLine(true); startSeconds.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED); startSeconds.setText("0"); startSeconds.setHint("Start");
        endSeconds = new EditText(this); endSeconds.setSingleLine(true); endSeconds.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL); endSeconds.setHint("End");
        styleField(startSeconds); styleField(endSeconds);
        StudioUi.equalWeight(times, startSeconds, this, 8); StudioUi.equalWeight(times, endSeconds, this, 0);
        StudioUi.add(content, times, this, 10);

        muteAudio = new CheckBox(this); muteAudio.setText("Mute the original audio"); muteAudio.setTextColor(StudioUi.TEXT); muteAudio.setButtonTintList(android.content.res.ColorStateList.valueOf(StudioUi.GOLD));
        content.addView(muteAudio, new LinearLayout.LayoutParams(-1, StudioUi.dp(this, 46)));
        StudioUi.add(content, StudioUi.paragraph(this,
                "To keep the original audio, leave Mute off. This first version trims at a nearby video keyframe; very precise frame-level cuts and added music arrive in a later upgrade."), this, 8);
        android.widget.Button export = StudioUi.button(this, "Trim & export MP4", true);
        export.setOnClickListener(v -> requestOutput()); StudioUi.add(content, export, this, 10);
        status = StudioUi.paragraph(this, "Nothing exported yet. Make sure you have enough free space before editing a large clip.");
        StudioUi.add(content, status, this, 4);
        setContentView(StudioUi.scroll(this, content));
        for (int i = 1; i < content.getChildCount(); i++) StudioUi.animateIn(this, content.getChildAt(i), Math.min(150, i * 23));
    }

    private void styleField(EditText field) {
        field.setTextColor(StudioUi.TEXT); field.setHintTextColor(StudioUi.MUTED);
        field.setTextSize(15); field.setPadding(StudioUi.dp(this, 12), 0, StudioUi.dp(this, 12), 0);
        field.setBackgroundColor(StudioUi.CARD_ALT); field.setSelectAllOnFocus(true);
    }

    private void pickVideo() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/*"); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_VIDEO);
    }

    private void loadVideo(Uri uri) {
        selectedVideo = uri; status.setText("Reading video details…");
        worker.execute(() -> {
            long foundDuration = 0; int width = 0, height = 0; String error = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, uri);
                String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (duration != null) foundDuration = Long.parseLong(duration);
                String w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                String h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                if (w != null) width = Integer.parseInt(w); if (h != null) height = Integer.parseInt(h);
                if (foundDuration <= 0) throw new IllegalArgumentException("This file has no readable video duration.");
            } catch (Exception e) { error = e.getMessage() == null ? "This video could not be read." : e.getMessage(); }
            finally { try { retriever.release(); } catch (Exception ignored) { } }
            final long d = foundDuration; final int ww = width, hh = height; final String issue = error;
            runOnUiThread(() -> {
                if (issue != null) { selectedVideo = null; status.setText(issue); toast(issue); return; }
                durationMs = d;
                selectedLabel.setText(queryName(uri) + "\n" + ww + " × " + hh + " · " + time(d));
                startSeconds.setText("0"); endSeconds.setText(String.format(Locale.ROOT, "%.2f", d / 1000d));
                android.widget.MediaController controller = new android.widget.MediaController(this);
                controller.setAnchorView(videoView);
                videoView.setMediaController(controller);
                videoView.setVideoURI(uri); videoView.setOnPreparedListener(mp -> { mp.setLooping(false); });
                status.setText("Video ready. Use the preview controls to check the clip.");
            });
        });
    }

    private String queryName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) { int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (i >= 0) return c.getString(i); }
        } catch (Exception ignored) { }
        return "Selected video";
    }

    private void requestOutput() {
        if (busy) { toast("An export is already running."); return; }
        if (selectedVideo == null || durationMs <= 0) { toast("Choose a video first."); return; }
        double start, end;
        try { start = Double.parseDouble(startSeconds.getText().toString().trim()); end = Double.parseDouble(endSeconds.getText().toString().trim()); }
        catch (Exception e) { toast("Enter start and end times in seconds."); return; }
        long startMs = Math.max(0, Math.round(start * 1000)); long endMs = Math.round(end * 1000);
        if (endMs <= startMs) { toast("End time must be after start time."); return; }
        if (endMs > durationMs) endMs = durationMs;
        if (endMs - startMs > MAX_CLIP_MS) { toast("This lightweight editor currently exports clips up to 30 minutes. Choose a shorter range."); return; }
        if (startMs >= endMs) { toast("The selected time range is outside the video."); return; }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/mp4"); intent.putExtra(Intent.EXTRA_TITLE, "shorts-edited.mp4");
        startMsPending = startMs; endMsPending = endMs;
        startActivityForResult(intent, SAVE_VIDEO);
    }

    private long startMsPending;
    private long endMsPending;

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == PICK_VIDEO) {
            try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) { }
            loadVideo(uri);
        } else if (request == SAVE_VIDEO) exportVideo(uri, startMsPending, endMsPending, muteAudio.isChecked());
    }

    private void exportVideo(Uri destination, long startMs, long endMs, boolean mute) {
        busy = true; status.setText("Exporting MP4… keep the app open. Large videos can take several minutes.");
        worker.execute(() -> {
            File temp = new File(getCacheDir(), "shorts_video_" + System.currentTimeMillis() + ".mp4");
            String error = null;
            try {
                trimToFile(selectedVideo, temp, startMs * 1000L, endMs * 1000L, mute);
                try (FileInputStream in = new FileInputStream(temp); OutputStream out = getContentResolver().openOutputStream(destination, "w")) {
                    if (out == null) throw new IllegalStateException("The save destination is not writable.");
                    byte[] buffer = new byte[64 * 1024]; int n; while ((n = in.read(buffer)) >= 0) out.write(buffer, 0, n);
                }
            } catch (Exception e) { error = e.getMessage() == null ? "Could not export this video. Try a shorter clip." : e.getMessage(); }
            finally { if (temp.exists()) temp.delete(); }
            final String issue = error;
            runOnUiThread(() -> {
                busy = false;
                if (issue == null) status.setText("Export completed. A new MP4 was saved; your original video is unchanged.");
                else status.setText("Export failed: " + issue);
                toast(issue == null ? "Edited video saved." : issue);
            });
        });
    }

    private void trimToFile(Uri inputUri, File output, long startUs, long endUs, boolean mute) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        int[] outputTrack = new int[0];
        try {
            extractor.setDataSource(this, inputUri, null);
            int count = extractor.getTrackCount();
            int[] mapping = new int[count]; java.util.Arrays.fill(mapping, -1);
            int videoInput = -1; int rotation = 0; int maxBuffer = 4 * 1024 * 1024;
            for (int i = 0; i < count; i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                boolean video = mime.startsWith("video/"); boolean audio = mime.startsWith("audio/");
                if (!video && !audio) continue;
                if (audio && mute) continue;
                extractor.selectTrack(i);
                mapping[i] = i;
                if (video && videoInput < 0) {
                    videoInput = i;
                    if (fmt.containsKey(MediaFormat.KEY_ROTATION)) rotation = fmt.getInteger(MediaFormat.KEY_ROTATION);
                }
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxBuffer = Math.max(maxBuffer, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) + 65536);
            }
            if (videoInput < 0) throw new IllegalArgumentException("This file has no supported video track.");
            if (maxBuffer > 32 * 1024 * 1024) throw new IllegalArgumentException("This video's encoded frames are too large for this phone.");
            if (startUs < 0 || endUs <= startUs) throw new IllegalArgumentException("Invalid time range.");
            if (output.exists()) output.delete();
            muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            for (int i = 0; i < count; i++) {
                if (mapping[i] != i) continue;
                MediaFormat fmt = extractor.getTrackFormat(i);
                mapping[i] = muxer.addTrack(fmt);
            }
            if (rotation != 0) muxer.setOrientationHint(((rotation % 360) + 360) % 360);
            muxer.start(); muxerStarted = true;
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_NEXT_SYNC);
            java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocateDirect(maxBuffer);
            android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
            long written = 0; int samples = 0;
            while (true) {
                int track = extractor.getSampleTrackIndex();
                if (track < 0) break;
                long pts = extractor.getSampleTime();
                if (pts < 0) break;
                if (pts >= endUs) break;
                if (pts < startUs) { if (!extractor.advance()) break; continue; }
                int mapped = track < mapping.length ? mapping[track] : -1;
                if (mapped >= 0) {
                    // MediaExtractor.getSampleSize was added in API 28. Guard it so Android 7/8 devices
                    // can still use the editor; older devices start with KEY_MAX_INPUT_SIZE or 4 MB.
                    if (android.os.Build.VERSION.SDK_INT >= 28) {
                        long sampleSize = extractor.getSampleSize();
                        if (sampleSize < 0) { if (!extractor.advance()) break; continue; }
                        if (sampleSize > 32L * 1024 * 1024) throw new IllegalArgumentException("An encoded video frame is too large to process.");
                        if (sampleSize > buffer.capacity()) buffer = java.nio.ByteBuffer.allocateDirect((int) sampleSize + 65536);
                    }
                    int size;
                    while (true) {
                        try { buffer.clear(); size = extractor.readSampleData(buffer, 0); break; }
                        catch (IllegalArgumentException tooSmall) {
                            if (buffer.capacity() >= 32 * 1024 * 1024) throw new IllegalArgumentException("An encoded video frame is too large for this phone.");
                            int nextCapacity = Math.min(32 * 1024 * 1024, buffer.capacity() * 2);
                            buffer = java.nio.ByteBuffer.allocateDirect(nextCapacity);
                        }
                    }
                    if (size > 0) {
                        info.offset = 0; info.size = size; info.presentationTimeUs = pts - startUs; info.flags = extractor.getSampleFlags();
                        if (info.presentationTimeUs >= 0) { muxer.writeSampleData(mapped, buffer, info); written += size; samples++; }
                    } else if (size < 0) {
                        if (!extractor.advance()) break;
                        continue;
                    }
                }
                if (!extractor.advance()) break;
            }
            if (samples < 2 || written == 0) throw new IllegalArgumentException("No usable frames found in that time range. Try a different start time.");
            if (output.length() <= 0) throw new IllegalArgumentException("Android did not produce an MP4 file.");
        } finally {
            if (muxer != null) {
                try { if (muxerStarted) muxer.stop(); } catch (Exception ignored) { }
                try { muxer.release(); } catch (Exception ignored) { }
            }
            try { extractor.release(); } catch (Exception ignored) { }
        }
    }

    private String time(long duration) {
        long total = Math.max(0, duration / 1000); long mins = total / 60; long secs = total % 60;
        return String.format(Locale.ROOT, "%d:%02d", mins, secs);
    }
    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        if (videoView != null) { try { videoView.stopPlayback(); } catch (Exception ignored) { } }
        super.onDestroy();
    }
}
