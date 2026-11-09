package com.shorts.downloader;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native, offline animation export pipeline: Canvas -> H.264/AAC MP4 or RGB332 GIF. */
public final class AnimationExportManager {
    private static final int AUDIO_RATE = 44100;
    private static final int AUDIO_CHANNELS = 2;
    private static final int AUDIO_BYTES_PER_FRAME = 4;
    private static final long MAX_DURATION_MS = 600_000L;
    private static final int MAX_VIDEO_FRAMES = 36_000;

    public interface ProgressListener {
        void onProgress(String message, int percent);
    }

    private AnimationExportManager() { }

    public static void exportGif(Context context, AnimationProject project, File destination,
                                 ProgressListener listener, AtomicBoolean cancelled) throws IOException {
        if (project == null) throw new IOException("No animation project is open");
        validateProject(project);
        int fps = Math.max(1, Math.min(20, project.fps));
        long frameStepMs = Math.max(20L, Math.round(100f / fps) * 10L);
        long frameCountLong = Math.max(1L, (project.durationMs + frameStepMs - 1L) / frameStepMs);
        if (frameCountLong > 1200L) {
            throw new IOException("GIF export is limited to 1,200 frames. Shorten the animation or reduce its frame rate.");
        }
        int[] size = outputSize(project.canvasWidth, project.canvasHeight, 640, 640, 640 * 640);
        int width = size[0], height = size[1];
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        int[] pixels = new int[width * height];
        AnimationRenderer renderer = new AnimationRenderer();
        ContentResolver resolver = context.getContentResolver();
        AnimationRenderer.ImageResolver images = uri -> decodeImage(resolver, uri, Math.max(width, height));
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not create the export folder");
        try (AnimationGifWriter writer = new AnimationGifWriter(destination, width, height, fps)) {
            int frameCount = (int) frameCountLong;
            for (int i = 0; i < frameCount; i++) {
                checkCancelled(cancelled);
                long timeMs = Math.min(project.durationMs, i * frameStepMs);
                renderer.draw(canvas, project, timeMs, width, height, false, images);
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
                writer.addFrame(pixels);
                report(listener, "Rendering GIF frames", Math.max(1, Math.min(94, (int) ((i + 1L) * 94L / frameCount))));
            }
        } catch (IOException | RuntimeException ex) {
            if (destination.exists()) destination.delete();
            if (ex instanceof IOException) throw (IOException) ex;
            throw new IOException("GIF export failed. Try a shorter animation or a smaller canvas.", ex);
        } finally {
            bitmap.recycle(); renderer.clearImageCache();
        }
        report(listener, "GIF saved", 100);
    }

    public static void exportMp4(Context context, AnimationProject project, File destination,
                                 ProgressListener listener, AtomicBoolean cancelled) throws IOException {
        if (project == null) throw new IOException("No animation project is open");
        validateProject(project);
        File work = new File(context.getCacheDir(), "animation-export-" + UUID.randomUUID());
        if (!work.mkdirs()) throw new IOException("Could not create temporary export storage");
        File videoOnly = new File(work, "video-only.mp4");
        File audioOnly = new File(work, "audio-only.m4a");
        File mixedPcm = new File(work, "mix.pcm");
        List<File> temporaryFiles = new ArrayList<>();
        try {
            renderVideoTrack(context, project, videoOnly, listener, cancelled);
            List<AnimationProject.AudioClip> audio = project.firstScene().audioClips;
            if (audio.isEmpty()) {
                copyFile(videoOnly, destination, cancelled);
            } else {
                report(listener, "Preparing audio tracks", 72);
                List<ClipPcm> clips = new ArrayList<>();
                int index = 0;
                for (AnimationProject.AudioClip clip : audio) {
                    checkCancelled(cancelled);
                    if (clip.uri == null || clip.uri.trim().isEmpty()) continue;
                    if (clips.size() >= 8) throw new IOException("MP4 export supports up to 8 audio clips in one scene. Remove extra tracks and retry.");
                    File raw = new File(work, "source-" + index + ".pcm");
                    File normalized = new File(work, "normalized-" + index + ".pcm");
                    PcmInfo source = decodeAudioToPcm(context, clip, raw, cancelled);
                    if (source.frameCount > 0) {
                        normalizePcm(raw, source, normalized, cancelled);
                        ClipPcm normalizedClip = new ClipPcm(clip, normalized,
                                normalized.length() / AUDIO_BYTES_PER_FRAME);
                        clips.add(normalizedClip);
                        temporaryFiles.add(raw); temporaryFiles.add(normalized);
                    } else {
                        raw.delete(); normalized.delete();
                    }
                    index++;
                    report(listener, "Decoded audio clip " + index, 72 + Math.min(8, index * 2));
                }
                if (clips.isEmpty()) {
                    copyFile(videoOnly, destination, cancelled);
                } else {
                    mixAudio(project.durationMs, clips, mixedPcm, cancelled, listener);
                    encodeAac(mixedPcm, project.durationMs, audioOnly, cancelled, listener);
                    muxTracks(videoOnly, audioOnly, destination, cancelled, listener);
                }
            }
            report(listener, "MP4 saved", 100);
        } catch (IOException | RuntimeException ex) {
            if (destination.exists()) destination.delete();
            if (ex instanceof IOException) throw (IOException) ex;
            throw new IOException("MP4 export failed. Your editable animation project has not been changed.", ex);
        } finally {
            for (File temp : temporaryFiles) if (temp.exists()) temp.delete();
            deleteTree(work);
        }
    }

    private static void validateProject(AnimationProject project) throws IOException {
        if (project.durationMs < 1L || project.durationMs > MAX_DURATION_MS) throw new IOException("Animation duration must be between 1 ms and 10 minutes for export.");
        if (project.canvasWidth < 2 || project.canvasHeight < 2) throw new IOException("Canvas size is invalid");
        if (project.fps < 1 || project.fps > 60) throw new IOException("Frame rate must be between 1 and 60 FPS");
        long frames = (project.durationMs * project.fps + 999L) / 1000L;
        if (frames > MAX_VIDEO_FRAMES) throw new IOException("This export exceeds the safe frame limit. Reduce the duration or frame rate.");
    }

    private static void renderVideoTrack(Context context, AnimationProject project, File videoFile,
                                         ProgressListener listener, AtomicBoolean cancelled) throws IOException {
        int[] size = outputSize(project.canvasWidth, project.canvasHeight, 1920, 1920, 1920 * 1080);
        final int width = Math.max(2, size[0] & ~1);
        final int height = Math.max(2, size[1] & ~1);
        int fps = project.fps;
        VideoEncoderChoice encoderChoice = findVideoEncoder();
        if (encoderChoice == null) throw new IOException("This phone's video encoder does not expose a supported YUV420 input format.");
        int colorFormat = encoderChoice.colorFormat;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        Bitmap bitmap = null;
        AnimationRenderer renderer = new AnimationRenderer();
        boolean encoderStarted = false;
        VideoMuxerState muxerState = new VideoMuxerState();
        try {
            MediaFormat format = MediaFormat.createVideoFormat("video/avc", width, height);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat);
            long requestedBitrate = (long) width * height * fps / 6L;
            int bitrate = (int) Math.max(800_000L, Math.min(16_000_000L, requestedBitrate));
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
            format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
            encoder = MediaCodec.createByCodecName(encoderChoice.codecName);
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start(); encoderStarted = true;
            muxer = new MediaMuxer(videoFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            muxerState.muxer = muxer;
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            int[] pixels = new int[width * height];
            ByteBuffer converted = ByteBuffer.allocateDirect(width * height * 3 / 2);
            ContentResolver resolver = context.getContentResolver();
            AnimationRenderer.ImageResolver images = uri -> decodeImage(resolver, uri, Math.max(width, height));
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long frameCount = Math.max(1L, (project.durationMs * fps + 999L) / 1000L);
            boolean outputDone = false;
            for (long frame = 0; frame < frameCount; frame++) {
                checkCancelled(cancelled);
                long timeMs = frame * 1000L / fps;
                renderer.draw(canvas, project, Math.min(project.durationMs, timeMs), width, height, false, images);
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
                rgbToYuv420(pixels, width, height, colorFormat, converted);
                int inputIndex;
                while ((inputIndex = encoder.dequeueInputBuffer(10_000L)) < 0) {
                    outputDone = drainVideoOutput(encoder, info, muxerState, false);
                    if (outputDone) throw new IOException("Video encoder ended unexpectedly");
                    checkCancelled(cancelled);
                }
                ByteBuffer input = encoder.getInputBuffer(inputIndex);
                if (input == null) throw new IOException("Video encoder returned no input buffer");
                input.clear(); converted.position(0);
                if (converted.remaining() > input.remaining()) throw new IOException("Video frame is too large for this phone's encoder");
                input.put(converted);
                long pts = frame * 1_000_000L / fps;
                encoder.queueInputBuffer(inputIndex, 0, converted.limit(), pts, 0);
                drainVideoOutput(encoder, info, muxerState, false);
                if (frame == frameCount - 1L || frame % Math.max(1L, frameCount / 100L) == 0L) {
                    report(listener, "Rendering MP4 frames", (int) ((frame + 1L) * 65L / frameCount));
                }
            }
            int eosInput;
            while ((eosInput = encoder.dequeueInputBuffer(10_000L)) < 0) {
                drainVideoOutput(encoder, info, muxerState, false);
                checkCancelled(cancelled);
            }
            encoder.queueInputBuffer(eosInput, 0, 0, frameCount * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            while (!outputDone) {
                outputDone = drainVideoOutput(encoder, info, muxerState, true);
                checkCancelled(cancelled);
            }
            if (!muxerState.started || muxerState.trackIndex < 0) throw new IOException("The phone's H.264 encoder did not produce a video track");
        } catch (IOException | RuntimeException ex) {
            if (videoFile.exists()) videoFile.delete();
            if (ex instanceof IOException) throw (IOException) ex;
            throw new IOException("Could not encode MP4 video on this Android device", ex);
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            renderer.clearImageCache();
            if (encoder != null) {
                if (encoderStarted) try { encoder.stop(); } catch (RuntimeException ignored) { }
                try { encoder.release(); } catch (RuntimeException ignored) { }
            }
            if (muxer != null) {
                if (muxerState.started) try { muxer.stop(); } catch (RuntimeException ignored) { }
                try { muxer.release(); } catch (RuntimeException ignored) { }
            }
        }
    }

    private static boolean drainVideoOutput(MediaCodec encoder, MediaCodec.BufferInfo info,
                                            VideoMuxerState state, boolean waitForOutput) throws IOException {
        while (true) {
            int outputIndex = encoder.dequeueOutputBuffer(info, waitForOutput ? 10_000L : 0L);
            if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) return false;
            if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (state.started) throw new IOException("Video encoder changed format during export");
                state.trackIndex = state.muxer.addTrack(encoder.getOutputFormat());
                state.muxer.start();
                state.started = true;
                return false;
            }
            if (outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) continue;
            if (outputIndex < 0) return false;
            ByteBuffer output = encoder.getOutputBuffer(outputIndex);
            if (output == null) {
                encoder.releaseOutputBuffer(outputIndex, false);
                continue;
            }
            boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
            try {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    if (!state.started || state.trackIndex < 0) throw new IOException("Video encoder output arrived before its format was ready");
                    output.position(info.offset); output.limit(info.offset + info.size);
                    state.muxer.writeSampleData(state.trackIndex, output, info);
                }
            } finally {
                encoder.releaseOutputBuffer(outputIndex, false);
            }
            if (eos) return true;
        }
    }

    private static final class VideoMuxerState {
        MediaMuxer muxer;
        int trackIndex = -1;
        boolean started;
    }

    private static VideoEncoderChoice findVideoEncoder() {
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            VideoEncoderChoice planarFallback = null;
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!"video/avc".equalsIgnoreCase(type)) continue;
                    MediaCodecInfo.CodecCapabilities caps = info.getCapabilitiesForType(type);
                    boolean semi = false, planar = false;
                    for (int color : caps.colorFormats) {
                        if (color == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar) semi = true;
                        if (color == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar) planar = true;
                    }
                    if (semi) return new VideoEncoderChoice(info.getName(), MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar);
                    if (planar && planarFallback == null) planarFallback = new VideoEncoderChoice(info.getName(), MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar);
                }
            }
            return planarFallback;
        } catch (RuntimeException ignored) { return null; }
    }

    private static final class VideoEncoderChoice {
        final String codecName; final int colorFormat;
        VideoEncoderChoice(String codecName, int colorFormat) { this.codecName = codecName; this.colorFormat = colorFormat; }
    }

    private static void rgbToYuv420(int[] argb, int width, int height, int colorFormat, ByteBuffer output) throws IOException {
        int expected = width * height * 3 / 2;
        output.clear();
        if (output.capacity() < expected) throw new IOException("Insufficient temporary buffer for a video frame");
        int ySize = width * height;
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                int c = argb[row + x]; int r = (c >> 16) & 255; int g = (c >> 8) & 255; int b = c & 255;
                int yy = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                output.put((byte) clamp(yy, 0, 255));
            }
        }
        boolean planar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar;
        int chromaSize = ySize / 4;
        int chromaIndex = 0;
        for (int y = 0; y < height; y += 2) {
            for (int x = 0; x < width; x += 2) {
                int r = 0, g = 0, b = 0;
                for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) {
                    int c = argb[(y + dy) * width + x + dx]; r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255;
                }
                r >>= 2; g >>= 2; b >>= 2;
                byte u = (byte) clamp(((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128, 0, 255);
                byte v = (byte) clamp(((112 * r - 94 * g - 18 * b + 128) >> 8) + 128, 0, 255);
                if (planar) {
                    output.put(ySize + chromaIndex, u);
                    output.put(ySize + chromaSize + chromaIndex, v);
                } else {
                    output.put(ySize + chromaIndex * 2, u);
                    output.put(ySize + chromaIndex * 2 + 1, v);
                }
                chromaIndex++;
            }
        }
        output.position(0); output.limit(expected);
    }

    private static PcmInfo decodeAudioToPcm(Context context, AnimationProject.AudioClip clip, File destination,
                                             AtomicBoolean cancelled) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        boolean started = false;
        int sampleRate = 0, channels = 0;
        long bytesWritten = 0L;
        try (OutputStream pcm = new BufferedOutputStream(new FileOutputStream(destination), 64 * 1024)) {
            extractor.setDataSource(context, Uri.parse(clip.uri), null);
            int track = -1;
            MediaFormat sourceFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { track = i; sourceFormat = candidate; break; }
            }
            if (track < 0 || sourceFormat == null) throw new IOException("No supported audio track was found in " + clip.displayName);
            String mime = sourceFormat.getString(MediaFormat.KEY_MIME);
            extractor.selectTrack(track);
            decoder = MediaCodec.createDecoderByType(mime);
            decoder.configure(sourceFormat, null, null, 0);
            decoder.start(); started = true;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputEos = false, outputEos = false;
            while (!outputEos) {
                checkCancelled(cancelled);
                if (!inputEos) {
                    int inputIndex = decoder.dequeueInputBuffer(10_000L);
                    if (inputIndex >= 0) {
                        ByteBuffer input = decoder.getInputBuffer(inputIndex);
                        if (input == null) throw new IOException("Audio decoder returned no input buffer");
                        input.clear();
                        int sampleSize = extractor.readSampleData(input, 0);
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputEos = true;
                        } else {
                            long pts = extractor.getSampleTime();
                            decoder.queueInputBuffer(inputIndex, 0, sampleSize, Math.max(0L, pts), 0);
                            extractor.advance();
                        }
                    }
                }
                int outputIndex = decoder.dequeueOutputBuffer(info, 10_000L);
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat decoded = decoder.getOutputFormat();
                    if (decoded.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (decoded.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if (Build.VERSION.SDK_INT >= 24 && decoded.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            && decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT) {
                        throw new IOException("This audio format did not decode to 16-bit PCM. Try converting the source to a common audio format.");
                    }
                } else if (outputIndex >= 0) {
                    ByteBuffer output = decoder.getOutputBuffer(outputIndex);
                    try {
                        if (output != null && info.size > 0) {
                            if (sampleRate <= 0) sampleRate = sourceFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? sourceFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) : AUDIO_RATE;
                            if (channels <= 0) channels = sourceFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? sourceFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
                            if (channels < 1 || channels > 8) throw new IOException("Audio channel layout is not supported");
                            output.position(info.offset); output.limit(info.offset + info.size);
                            byte[] bytes = new byte[output.remaining()]; output.get(bytes); pcm.write(bytes); bytesWritten += bytes.length;
                        }
                        outputEos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    } finally { decoder.releaseOutputBuffer(outputIndex, false); }
                }
            }
            pcm.flush();
        } catch (IOException ex) {
            destination.delete(); throw ex;
        } catch (Exception ex) {
            destination.delete(); throw new IOException("Could not decode audio clip " + clip.displayName + ". The source may be unsupported or no longer available.", ex);
        } finally {
            if (decoder != null) {
                if (started) try { decoder.stop(); } catch (RuntimeException ignored) { }
                try { decoder.release(); } catch (RuntimeException ignored) { }
            }
            try { extractor.release(); } catch (RuntimeException ignored) { }
        }
        if (sampleRate <= 0 || channels <= 0) { destination.delete(); throw new IOException("Audio clip has no usable PCM format: " + clip.displayName); }
        long frames = bytesWritten / (2L * channels);
        return new PcmInfo(destination, sampleRate, channels, frames);
    }

    private static void normalizePcm(File source, PcmInfo info, File destination, AtomicBoolean cancelled) throws IOException {
        long outputFrames = info.frameCount * AUDIO_RATE / info.sampleRate;
        if (outputFrames <= 0L) { destination.createNewFile(); return; }
        try (PcmFrameReader reader = new PcmFrameReader(source, info.channels);
             OutputStream output = new BufferedOutputStream(new FileOutputStream(destination), 64 * 1024)) {
            short[] current = new short[info.channels];
            short[] next = new short[info.channels];
            if (!reader.readFrame(current)) throw new IOException("Audio clip decoded to an empty stream");
            boolean hasNext = reader.readFrame(next);
            if (!hasNext) System.arraycopy(current, 0, next, 0, info.channels);
            long sourceIndex = 0L;
            ByteBuffer buffer = ByteBuffer.allocate(32 * 1024).order(ByteOrder.LITTLE_ENDIAN);
            for (long outFrame = 0; outFrame < outputFrames; outFrame++) {
                if ((outFrame & 0x3FFF) == 0) checkCancelled(cancelled);
                double sourcePosition = outFrame * (double) info.sampleRate / AUDIO_RATE;
                long wantedBase = Math.min(info.frameCount - 1L, (long) sourcePosition);
                while (sourceIndex < wantedBase) {
                    System.arraycopy(next, 0, current, 0, info.channels);
                    boolean read = reader.readFrame(next);
                    if (!read) System.arraycopy(current, 0, next, 0, info.channels);
                    sourceIndex++;
                }
                double fraction = Math.min(1d, Math.max(0d, sourcePosition - wantedBase));
                int aLeft = stereoSample(current, info.channels, 0);
                int aRight = stereoSample(current, info.channels, 1);
                int bLeft = stereoSample(next, info.channels, 0);
                int bRight = stereoSample(next, info.channels, 1);
                int left = clamp((int) Math.round(aLeft + (bLeft - aLeft) * fraction), -32768, 32767);
                int right = clamp((int) Math.round(aRight + (bRight - aRight) * fraction), -32768, 32767);
                if (buffer.remaining() < 4) { output.write(buffer.array(), 0, buffer.position()); buffer.clear(); }
                buffer.putShort((short) left); buffer.putShort((short) right);
            }
            if (buffer.position() > 0) output.write(buffer.array(), 0, buffer.position());
        }
    }

    private static void mixAudio(long durationMs, List<ClipPcm> clips, File destination,
                                 AtomicBoolean cancelled, ProgressListener listener) throws IOException {
        final long totalFrames = durationMs * AUDIO_RATE / 1000L;
        final int chunkFrames = 4096;
        List<java.io.RandomAccessFile> readers = new ArrayList<>();
        try (OutputStream output = new BufferedOutputStream(new FileOutputStream(destination), 64 * 1024)) {
            for (ClipPcm clip : clips) readers.add(new java.io.RandomAccessFile(clip.file, "r"));
            long offset = 0L;
            while (offset < totalFrames) {
                checkCancelled(cancelled);
                int count = (int) Math.min(chunkFrames, totalFrames - offset);
                float[] mix = new float[count * AUDIO_CHANNELS];
                for (int i = 0; i < clips.size(); i++) {
                    ClipPcm clip = clips.get(i);
                    long trimStart = clipFrames(clip.clip.trimStartMs);
                    long requestedEnd = clip.clip.trimEndMs > 0L ? clipFrames(clip.clip.trimEndMs) : clip.frameCount;
                    long sourceEnd = Math.min(clip.frameCount, requestedEnd);
                    if (trimStart >= sourceEnd) continue;
                    long clipStart = clipFrames(clip.clip.startMs);
                    long clipLength = sourceEnd - trimStart;
                    long overlapStart = Math.max(offset, clipStart);
                    long overlapEnd = Math.min(offset + count, clipStart + clipLength);
                    if (overlapEnd <= overlapStart) continue;
                    long sourceFrame = trimStart + overlapStart - clipStart;
                    int frames = (int) (overlapEnd - overlapStart);
                    long byteOffset = sourceFrame * AUDIO_BYTES_PER_FRAME;
                    java.io.RandomAccessFile reader = readers.get(i);
                    if (byteOffset >= reader.length()) continue;
                    frames = (int) Math.min(frames, (reader.length() - byteOffset) / AUDIO_BYTES_PER_FRAME);
                    byte[] bytes = new byte[frames * AUDIO_BYTES_PER_FRAME];
                    reader.seek(byteOffset); reader.readFully(bytes);
                    ByteBuffer pcm = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                    int destinationSample = (int) (overlapStart - offset) * 2;
                    for (int f = 0; f < frames; f++) {
                        mix[destinationSample + f * 2] += pcm.getShort() * clip.clip.volume;
                        mix[destinationSample + f * 2 + 1] += pcm.getShort() * clip.clip.volume;
                    }
                }
                ByteBuffer bytes = ByteBuffer.allocate(count * AUDIO_BYTES_PER_FRAME).order(ByteOrder.LITTLE_ENDIAN);
                for (float sample : mix) bytes.putShort((short) clamp(Math.round(sample), -32768, 32767));
                output.write(bytes.array());
                offset += count;
                report(listener, "Mixing audio", 80 + (int) (offset * 7L / Math.max(1L, totalFrames)));
            }
        } finally {
            for (java.io.RandomAccessFile reader : readers) try { reader.close(); } catch (IOException ignored) { }
        }
    }

    private static void encodeAac(File pcmFile, long durationMs, File destination,
                                  AtomicBoolean cancelled, ProgressListener listener) throws IOException {
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        boolean codecStarted = false, muxerStarted = false;
        byte[] inputChunk = new byte[16 * 1024];
        try (InputStream pcm = new BufferedInputStream(new FileInputStream(pcmFile), 64 * 1024)) {
            MediaFormat format = MediaFormat.createAudioFormat("audio/mp4a-latm", AUDIO_RATE, AUDIO_CHANNELS);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, 128_000);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024);
            encoder = MediaCodec.createEncoderByType("audio/mp4a-latm");
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start(); codecStarted = true;
            muxer = new MediaMuxer(destination.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputEos = false, outputEos = false;
            int track = -1;
            long totalInputBytes = 0L;
            long totalBytes = pcmFile.length();
            while (!outputEos) {
                checkCancelled(cancelled);
                if (!inputEos) {
                    int inputIndex = encoder.dequeueInputBuffer(10_000L);
                    if (inputIndex >= 0) {
                        ByteBuffer input = encoder.getInputBuffer(inputIndex);
                        if (input == null) throw new IOException("AAC encoder returned no input buffer");
                        input.clear();
                        int maxRead = Math.min(input.remaining(), inputChunk.length);
                        int read = pcm.read(inputChunk, 0, maxRead);
                        if (read > 0) input.put(inputChunk, 0, read);
                        if (read <= 0) {
                            long pts = totalInputBytes / AUDIO_BYTES_PER_FRAME * 1_000_000L / AUDIO_RATE;
                            encoder.queueInputBuffer(inputIndex, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputEos = true;
                        } else {
                            read -= read % AUDIO_BYTES_PER_FRAME;
                            input.position(0); input.limit(read);
                            long pts = totalInputBytes / AUDIO_BYTES_PER_FRAME * 1_000_000L / AUDIO_RATE;
                            encoder.queueInputBuffer(inputIndex, 0, read, pts, 0);
                            totalInputBytes += read;
                        }
                    }
                }
                int outputIndex = encoder.dequeueOutputBuffer(info, 10_000L);
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) throw new IOException("AAC encoder changed output format unexpectedly");
                    track = muxer.addTrack(encoder.getOutputFormat()); muxer.start(); muxerStarted = true;
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED || outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    // Try again while input and output pipelines progress.
                } else if (outputIndex >= 0) {
                    ByteBuffer output = encoder.getOutputBuffer(outputIndex);
                    try {
                        if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (!muxerStarted || track < 0) throw new IOException("AAC output arrived before encoder format was ready");
                            output.position(info.offset); output.limit(info.offset + info.size);
                            muxer.writeSampleData(track, output, info);
                        }
                        outputEos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    } finally { encoder.releaseOutputBuffer(outputIndex, false); }
                }
                if (totalBytes > 0L) report(listener, "Encoding AAC audio", 87 + (int) Math.min(5L, totalInputBytes * 5L / totalBytes));
            }
            if (!muxerStarted) throw new IOException("AAC encoder did not produce an audio track");
        } catch (IOException | RuntimeException ex) {
            if (destination.exists()) destination.delete();
            if (ex instanceof IOException) throw (IOException) ex;
            throw new IOException("Could not encode mixed audio to AAC", ex);
        } finally {
            if (encoder != null) {
                if (codecStarted) try { encoder.stop(); } catch (RuntimeException ignored) { }
                try { encoder.release(); } catch (RuntimeException ignored) { }
            }
            if (muxer != null) {
                if (muxerStarted) try { muxer.stop(); } catch (RuntimeException ignored) { }
                try { muxer.release(); } catch (RuntimeException ignored) { }
            }
        }
    }

    private static void muxTracks(File videoFile, File audioFile, File destination,
                                  AtomicBoolean cancelled, ProgressListener listener) throws IOException {
        MediaExtractor video = new MediaExtractor(), audio = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean started = false;
        try {
            video.setDataSource(videoFile.getAbsolutePath()); audio.setDataSource(audioFile.getAbsolutePath());
            int videoSourceTrack = findTrack(video, "video/");
            int audioSourceTrack = findTrack(audio, "audio/");
            if (videoSourceTrack < 0 || audioSourceTrack < 0) throw new IOException("Could not combine the encoded video and audio tracks");
            video.selectTrack(videoSourceTrack); audio.selectTrack(audioSourceTrack);
            if (destination.exists() && !destination.delete()) throw new IOException("Could not replace the previous export file");
            muxer = new MediaMuxer(destination.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int videoTrack = muxer.addTrack(video.getTrackFormat(videoSourceTrack));
            int audioTrack = muxer.addTrack(audio.getTrackFormat(audioSourceTrack));
            muxer.start(); started = true;
            ByteBuffer videoBuffer = ByteBuffer.allocate(initialSampleBufferSize(video.getTrackFormat(videoSourceTrack), 2 * 1024 * 1024));
            ByteBuffer audioBuffer = ByteBuffer.allocate(initialSampleBufferSize(audio.getTrackFormat(audioSourceTrack), 512 * 1024));
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean videoHas = video.getSampleTime() >= 0L;
            boolean audioHas = audio.getSampleTime() >= 0L;
            long totalDurationUs = Math.max(1L, video.getTrackFormat(videoSourceTrack).containsKey(MediaFormat.KEY_DURATION)
                    ? video.getTrackFormat(videoSourceTrack).getLong(MediaFormat.KEY_DURATION) : 1L);
            while (videoHas || audioHas) {
                checkCancelled(cancelled);
                boolean takeVideo = videoHas && (!audioHas || video.getSampleTime() <= audio.getSampleTime());
                MediaExtractor source = takeVideo ? video : audio;
                ByteBuffer buffer = takeVideo ? videoBuffer : audioBuffer;
                long sampleSize = -1L;
                // getSampleSize() was added in API 28. Keep the direct call behind a
                // version check and grow the buffer by retrying readSampleData on API 24-27.
                if (Build.VERSION.SDK_INT >= 28) sampleSize = source.getSampleSize();
                if (sampleSize > 16L * 1024L * 1024L) throw new IOException("Encoded sample exceeds the safe remux limit");
                if (sampleSize > buffer.capacity()) buffer = ByteBuffer.allocate((int) sampleSize + 4096);
                int size;
                while (true) {
                    buffer.clear();
                    try {
                        size = source.readSampleData(buffer, 0);
                        break;
                    } catch (IllegalArgumentException tooSmall) {
                        if (buffer.capacity() >= 16 * 1024 * 1024) {
                            throw new IOException("Encoded sample exceeds the safe remux limit", tooSmall);
                        }
                        int grown = Math.min(16 * 1024 * 1024, Math.max(buffer.capacity() + 4096, buffer.capacity() * 2));
                        buffer = ByteBuffer.allocate(grown);
                    }
                }
                if (takeVideo) videoBuffer = buffer; else audioBuffer = buffer;
                if (size < 0) {
                    if (takeVideo) videoHas = false; else audioHas = false;
                    continue;
                }
                int sampleFlags = source.getSampleFlags();
                if ((sampleFlags & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0) {
                    throw new IOException("Encrypted media samples cannot be remuxed into this export.");
                }
                if (Build.VERSION.SDK_INT >= 26
                        && (sampleFlags & MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                    throw new IOException("The device returned a partial encoded sample that cannot be safely remuxed.");
                }
                info.offset = 0; info.size = size; info.presentationTimeUs = source.getSampleTime();
                info.flags = (sampleFlags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                muxer.writeSampleData(takeVideo ? videoTrack : audioTrack, buffer, info);
                source.advance();
                if (takeVideo) videoHas = video.getSampleTime() >= 0L; else audioHas = audio.getSampleTime() >= 0L;
                report(listener, "Combining audio and video", 92 + (int) Math.min(7L, Math.max(0L, info.presentationTimeUs) * 7L / totalDurationUs));
            }
        } catch (IOException | RuntimeException ex) {
            if (destination.exists()) destination.delete();
            if (ex instanceof IOException) throw (IOException) ex;
            throw new IOException("Could not combine MP4 audio and video tracks", ex);
        } finally {
            if (muxer != null) {
                if (started) try { muxer.stop(); } catch (RuntimeException ignored) { }
                try { muxer.release(); } catch (RuntimeException ignored) { }
            }
            try { video.release(); } catch (RuntimeException ignored) { }
            try { audio.release(); } catch (RuntimeException ignored) { }
        }
    }


    private static int initialSampleBufferSize(MediaFormat format, int fallback) {
        int size = fallback;
        if (format != null && format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            try { size = Math.max(size, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)); }
            catch (RuntimeException ignored) { }
        }
        return Math.max(64 * 1024, Math.min(16 * 1024 * 1024, size));
    }

    private static int findTrack(MediaExtractor extractor, String prefix) {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(prefix)) return i;
        }
        return -1;
    }

    private static Bitmap decodeImage(ContentResolver resolver, String uriText, int maxSide) {
        if (uriText == null) return null;
        try {
            Uri uri = Uri.parse(uriText);
            BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
            try (InputStream in = resolver.openInputStream(uri)) { if (in == null) return null; BitmapFactory.decodeStream(in, null, bounds); }
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            if (largest < 1) return null;
            int sample = 1; while (largest / sample > Math.max(128, maxSide * 2)) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize = sample; options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream in = resolver.openInputStream(uri)) { return in == null ? null : BitmapFactory.decodeStream(in, null, options); }
        } catch (Exception ignored) { return null; }
    }

    private static int[] outputSize(int sourceWidth, int sourceHeight, int maxWidth, int maxHeight, int maxPixels) {
        double scale = Math.min(1d, Math.min(maxWidth / (double) Math.max(1, sourceWidth), maxHeight / (double) Math.max(1, sourceHeight)));
        scale = Math.min(scale, Math.sqrt(maxPixels / (double) (Math.max(1, sourceWidth) * (long) Math.max(1, sourceHeight))));
        int width = Math.max(2, (int) Math.floor(sourceWidth * scale));
        int height = Math.max(2, (int) Math.floor(sourceHeight * scale));
        if ((width & 1) != 0) width--;
        if ((height & 1) != 0) height--;
        return new int[]{Math.max(2, width), Math.max(2, height)};
    }

    private static int stereoSample(short[] frame, int channels, int side) {
        if (frame == null || frame.length == 0) return 0;
        if (channels == 1) return frame[0];
        if (channels == 2) return frame[Math.min(side, frame.length - 1)];
        int sum = 0, count = 0;
        for (int i = side; i < Math.min(channels, frame.length); i += 2) { sum += frame[i]; count++; }
        if (count == 0) return frame[0];
        return sum / count;
    }

    private static long clipFrames(long milliseconds) { return Math.max(0L, milliseconds) * AUDIO_RATE / 1000L; }
    private static void checkCancelled(AtomicBoolean cancelled) throws IOException {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.get())) throw new IOException("Export cancelled");
    }
    private static void report(ProgressListener listener, String message, int percent) {
        if (listener != null) listener.onProgress(message, Math.max(0, Math.min(100, percent)));
    }
    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static void copyFile(File source, File destination, AtomicBoolean cancelled) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not create the export folder");
        try (InputStream input = new BufferedInputStream(new FileInputStream(source)); OutputStream output = new BufferedOutputStream(new FileOutputStream(destination))) {
            byte[] buffer = new byte[64 * 1024]; int count;
            while ((count = input.read(buffer)) != -1) {
                checkCancelled(cancelled);
                output.write(buffer, 0, count);
            }
            output.flush();
        } catch (IOException ex) {
            if (destination.exists()) destination.delete();
            throw ex;
        }
    }
    private static void deleteTree(File root) {
        if (root == null || !root.exists()) return;
        File[] children = root.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        root.delete();
    }

    private static final class PcmInfo {
        final File file; final int sampleRate, channels; final long frameCount;
        PcmInfo(File file, int rate, int channels, long frames) { this.file = file; this.sampleRate = rate; this.channels = channels; this.frameCount = frames; }
    }
    private static final class ClipPcm {
        final AnimationProject.AudioClip clip; final File file; final long frameCount;
        ClipPcm(AnimationProject.AudioClip clip, File file, long frames) { this.clip = clip; this.file = file; this.frameCount = frames; }
    }

    private static final class PcmFrameReader implements AutoCloseable {
        private final InputStream input;
        private final int channels;
        PcmFrameReader(File file, int channels) throws IOException {
            this.input = new BufferedInputStream(new FileInputStream(file), 64 * 1024);
            this.channels = channels;
        }
        boolean readFrame(short[] frame) throws IOException {
            if (frame == null || frame.length < channels) throw new IOException("PCM frame buffer is too small");
            for (int i = 0; i < channels; i++) {
                int low = input.read(); if (low < 0) return false;
                int high = input.read(); if (high < 0) return false;
                frame[i] = (short) ((high << 8) | low);
            }
            return true;
        }
        @Override public void close() throws IOException { input.close(); }
    }
}
