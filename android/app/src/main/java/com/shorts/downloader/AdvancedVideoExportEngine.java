package com.shorts.downloader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.ChannelMixingAudioProcessor;
import androidx.media3.common.audio.ChannelMixingMatrix;
import androidx.media3.common.audio.DefaultGainProvider;
import androidx.media3.common.audio.GainProcessor;
import androidx.media3.common.audio.SpeedProvider;
import androidx.media3.common.audio.ToInt16PcmAudioProcessor;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Brightness;
import androidx.media3.effect.CanvasOverlay;
import androidx.media3.effect.Contrast;
import androidx.media3.effect.HslAdjustment;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.RgbMatrix;
import androidx.media3.effect.TextureOverlay;
import androidx.media3.effect.TimestampWrapper;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.Transformer.Listener;
import androidx.media3.transformer.VideoEncoderSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native multi-track export pipeline for Video Studio.
 * Transformer runs asynchronously; callers must build/start/cancel it on the main thread.
 */
@UnstableApi
final class AdvancedVideoExportEngine {
    private AdvancedVideoExportEngine() { }

    static final class Segment {
        final long startMs;
        final long endMs;
        Segment(long start, long end) {
            if (start < 0 || end <= start) throw new IllegalArgumentException("Invalid clip range.");
            startMs = start;
            endMs = end;
        }
        long lengthMs() { return endMs - startMs; }
    }

    static final class CaptionCue {
        final long startMs;
        final long endMs;
        final String text;
        CaptionCue(long start, long end, String value) {
            startMs = start;
            endMs = end;
            text = value == null ? "" : value.trim();
        }
    }

    static final class Config {
        Uri sourceVideo;
        final List<Segment> segments = new ArrayList<>();
        final List<Uri> extraVideoClips = new ArrayList<>();
        final List<Long> extraVideoClipDurationsMs = new ArrayList<>();
        Uri soundtrack;
        final List<Uri> extraAudioTracks = new ArrayList<>();
        final List<Integer> extraAudioTrackVolumes = new ArrayList<>();
        int soundtrackVolumePercent = 100;
        boolean muteOriginalAudio;
        float videoSpeed = 1f;
        float musicVolume = .72f;
        int fadeInMs;
        int fadeOutMs;
        boolean fadeThroughBlack;
        String filter = "Original";
        String aspect = "Original";
        int resolutionShortSide = 720;
        int bitrate = 4_000_000;
        String titleText = "";
        List<CaptionCue> captions = Collections.emptyList();
        long totalTimelineDurationMs;
    }

    static Composition buildComposition(Context context, Config config) {
        if (config == null || config.sourceVideo == null) {
            throw new IllegalArgumentException("Choose a source video first.");
        }
        if (config.segments.isEmpty()) throw new IllegalArgumentException("Add at least one video segment.");
        if (config.extraVideoClips.size() > 8) throw new IllegalArgumentException("A project can contain up to eight extra video clips.");
        if (config.extraAudioTracks.size() + (config.soundtrack == null ? 0 : 1) > 4) {
            throw new IllegalArgumentException("A project can contain up to four audio layers.");
        }
        float speed = Math.max(.25f, Math.min(4f, config.videoSpeed));

        List<EditedMediaItem> videoItems = new ArrayList<>();
        List<Long> videoDurationsUs = new ArrayList<>();
        for (Segment segment : config.segments) {
            MediaItem clipped = new MediaItem.Builder()
                    .setUri(config.sourceVideo)
                    .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(segment.startMs)
                            .setEndPositionMs(segment.endMs)
                            .build())
                    .build();
            long durationUs = Math.max(1L, Math.round(segment.lengthMs() * 1000d / speed));
            videoItems.add(buildVideoItem(clipped, speed, durationUs,
                    config.fadeThroughBlack, videoItems.size(),
                    config.segments.size() + config.extraVideoClips.size(), config.muteOriginalAudio));
            videoDurationsUs.add(durationUs);
        }
        if (config.extraVideoClipDurationsMs.size() != config.extraVideoClips.size()) {
            throw new IllegalArgumentException("The duration of every added video clip must be read before export.");
        }
        for (int i = 0; i < config.extraVideoClips.size(); i++) {
            Uri extra = config.extraVideoClips.get(i);
            long sourceDurationMs = config.extraVideoClipDurationsMs.get(i);
            if (sourceDurationMs <= 0L || sourceDurationMs > 30L * 60L * 1000L) {
                throw new IllegalArgumentException("An added clip has no valid duration or is longer than 30 minutes.");
            }
            MediaItem item = MediaItem.fromUri(extra);
            long durationUs = Math.max(1L, Math.round(sourceDurationMs * 1000d / speed));
            videoItems.add(buildVideoItem(item, speed, durationUs,
                    config.fadeThroughBlack, videoItems.size(),
                    config.segments.size() + config.extraVideoClips.size(), false));
            videoDurationsUs.add(durationUs);
        }
        EditedMediaItemSequence videoSequence = EditedMediaItemSequence.withAudioAndVideoFrom(videoItems);
        List<EditedMediaItemSequence> sequences = new ArrayList<>();
        sequences.add(videoSequence);

        List<Uri> audioUris = new ArrayList<>();
        if (config.soundtrack != null) audioUris.add(config.soundtrack);
        audioUris.addAll(config.extraAudioTracks);
        for (int audioIndex = 0; audioIndex < audioUris.size(); audioIndex++) {
            Uri audioUri = audioUris.get(audioIndex);
            int trackVolume = 100;
            if (config.soundtrack != null && audioIndex == 0) {
                trackVolume = config.soundtrackVolumePercent;
            } else {
                int extraIndex = audioIndex - (config.soundtrack == null ? 0 : 1);
                if (extraIndex >= 0 && extraIndex < config.extraAudioTrackVolumes.size()) {
                    trackVolume = config.extraAudioTrackVolumes.get(extraIndex);
                }
            }
            float effectiveGain = config.musicVolume * Math.max(0, Math.min(100, trackVolume)) / 100f;
            DefaultGainProvider musicGain = new DefaultGainProvider.Builder(effectiveGain).build();
            List<androidx.media3.common.audio.AudioProcessor> musicProcessors =
                    buildCompatibleStereoAudioProcessors(new GainProcessor(musicGain));
            Effects musicEffects = new Effects(musicProcessors, Collections.emptyList());
            EditedMediaItem musicItem = new EditedMediaItem.Builder(MediaItem.fromUri(audioUri))
                    .setEffects(musicEffects)
                    .build();
            EditedMediaItemSequence musicSequence = EditedMediaItemSequence
                    .withAudioFrom(Collections.singletonList(musicItem))
                    .buildUpon()
                    .setIsLooping(true)
                    .build();
            sequences.add(musicSequence);
        }

        List<androidx.media3.common.audio.AudioProcessor> masterAudio = new ArrayList<>();
        long timelineDurationUs = 0L;
        for (Long clipDuration : videoDurationsUs) timelineDurationUs += clipDuration;
        DefaultGainProvider.Builder masterGain = new DefaultGainProvider.Builder(1f);
        boolean hasFade = false;
        if (config.fadeInMs > 0) {
            long duration = Math.min(timelineDurationUs, config.fadeInMs * 1000L);
            if (duration > 0) {
                masterGain.addFadeAt(0L, duration, DefaultGainProvider.FADE_IN_LINEAR);
                hasFade = true;
            }
        }
        if (config.fadeOutMs > 0 && timelineDurationUs > 0) {
            long duration = Math.min(timelineDurationUs, config.fadeOutMs * 1000L);
            masterGain.addFadeAt(Math.max(0L, timelineDurationUs - duration), duration,
                    DefaultGainProvider.FADE_OUT_LINEAR);
            hasFade = true;
        }
        if (hasFade) masterAudio.add(new GainProcessor(masterGain.build()));

        List<androidx.media3.common.Effect> videoEffects = buildVisualEffects(config);
        Effects compositionEffects = new Effects(masterAudio, videoEffects);
        return new Composition.Builder(sequences).setEffects(compositionEffects).build();
    }

    private static EditedMediaItem buildVideoItem(MediaItem item, float speed, long durationUs,
                                                   boolean transition, int index, int itemCount,
                                                   boolean removeAudio) {
        List<androidx.media3.common.Effect> effects = new ArrayList<>();
        List<androidx.media3.common.audio.AudioProcessor> audioProcessors = removeAudio
                ? Collections.emptyList() : buildCompatibleStereoAudioProcessors(null);
        if (transition && itemCount > 1) {
            long fadeUs = Math.min(350_000L, Math.max(1L, durationUs / 3L));
            if (index > 0) {
                effects.add(new TimestampWrapper(new TimedFadeMatrix(0L, fadeUs, true), 0L, fadeUs));
            }
            if (index < itemCount - 1 && durationUs > fadeUs) {
                long start = durationUs - fadeUs;
                effects.add(new TimestampWrapper(new TimedFadeMatrix(start, durationUs, false), start, durationUs));
            }
        }
        EditedMediaItem.Builder builder = new EditedMediaItem.Builder(item)
                .setSpeed(new ConstantSpeedProvider(speed))
                .setRemoveAudio(removeAudio);
        if (!effects.isEmpty() || !audioProcessors.isEmpty()) {
            builder.setEffects(new Effects(audioProcessors, effects));
        }
        return builder.build();
    }

    /**
     * Normalizes every audio source to 16-bit stereo before it enters a multi-sequence mix.
     * Media3 compositions require audio items to use a compatible PCM encoding and channel
     * count. This prevents common mono/stereo and codec-decoder mismatches from failing export.
     */
    private static List<androidx.media3.common.audio.AudioProcessor> buildCompatibleStereoAudioProcessors(
            GainProcessor gainProcessor) {
        List<androidx.media3.common.audio.AudioProcessor> processors = new ArrayList<>();
        processors.add(new ToInt16PcmAudioProcessor());
        if (gainProcessor != null) processors.add(gainProcessor);
        ChannelMixingAudioProcessor channelMixer = new ChannelMixingAudioProcessor();
        for (int inputChannels = 1; inputChannels <= 6; inputChannels++) {
            channelMixer.putChannelMixingMatrix(
                    ChannelMixingMatrix.createForConstantPower(inputChannels, 2));
        }
        // Standard 6.1/7.1 layouts are uncommon but valid inputs; fold center/LFE/rear channels
        // into stereo rather than letting a surround file poison an otherwise stereo mix.
        channelMixer.putChannelMixingMatrix(new ChannelMixingMatrix(7, 2, new float[]{
                1f, 0f, 0f, 1f, .5f, .5f, .25f, .25f, .5f, .5f, .7f, 0f, 0f, .7f
        }));
        channelMixer.putChannelMixingMatrix(new ChannelMixingMatrix(8, 2, new float[]{
                1f, 0f, 0f, 1f, .5f, .5f, .25f, .25f,
                .7f, 0f, 0f, .7f, .7f, 0f, 0f, .7f
        }));
        processors.add(channelMixer);
        return processors;
    }

    private static List<androidx.media3.common.Effect> buildVisualEffects(Config config) {
        List<androidx.media3.common.Effect> effects = new ArrayList<>();
        int side = Math.max(240, Math.min(2160, config.resolutionShortSide));
        String aspect = config.aspect == null ? "Original" : config.aspect;
        if ("9:16 Vertical".equals(aspect)) {
            effects.add(Presentation.createForAspectRatio(9f / 16f, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
            effects.add(Presentation.createForShortSide(side));
        } else if ("16:9 Landscape".equals(aspect)) {
            effects.add(Presentation.createForAspectRatio(16f / 9f, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
            effects.add(Presentation.createForShortSide(side));
        } else if ("1:1 Square".equals(aspect)) {
            effects.add(Presentation.createForAspectRatio(1f, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP));
            effects.add(Presentation.createForShortSide(side));
        } else {
            effects.add(Presentation.createForShortSide(side));
        }

        String filter = config.filter == null ? "Original" : config.filter;
        HslAdjustment.Builder hsl = new HslAdjustment.Builder();
        if ("Black & white".equals(filter)) {
            hsl.adjustSaturation(-100f);
            effects.add(hsl.build());
        } else if ("Warm".equals(filter)) {
            hsl.adjustHue(8f).adjustSaturation(10f).adjustLightness(2f);
            effects.add(hsl.build());
            effects.add(new Brightness(.025f));
        } else if ("Cool".equals(filter)) {
            hsl.adjustHue(-8f).adjustSaturation(6f).adjustLightness(1f);
            effects.add(hsl.build());
        } else if ("Vivid".equals(filter)) {
            hsl.adjustSaturation(24f);
            effects.add(hsl.build());
            effects.add(new Contrast(.12f));
        } else if ("Cinema".equals(filter)) {
            hsl.adjustSaturation(-12f).adjustLightness(-2f);
            effects.add(hsl.build());
            effects.add(new Contrast(.16f));
        } else if ("Bright".equals(filter)) {
            effects.add(new Brightness(.10f));
        }

        if ((config.titleText != null && !config.titleText.trim().isEmpty())
                || (config.captions != null && !config.captions.isEmpty())) {
            TextureOverlay overlay = new CaptionsOverlay(config.titleText, config.captions);
            effects.add(new OverlayEffect(Collections.singletonList(overlay)));
        }
        return effects;
    }

    static Transformer createTransformer(Context context, int bitrate, Listener listener) {
        int safeBitrate = Math.max(350_000, Math.min(24_000_000, bitrate));
        DefaultEncoderFactory encoderFactory = new DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
                .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder()
                        .setBitrate(safeBitrate)
                        .build())
                .build();
        return new Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .setEnsureFileStartsOnVideoFrameEnabled(true)
                .addListener(listener)
                .build();
    }

    static long clipDurationMs(Context context, Uri uri) {
        android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
        try {
            retriever.setDataSource(context, uri);
            String duration = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            long value = duration == null ? 0L : Long.parseLong(duration);
            if (value <= 0L || value > 30L * 60L * 1000L) {
                throw new IllegalArgumentException("An added clip has no valid duration or is longer than 30 minutes.");
            }
            return value;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("An added video clip could not be read.", e);
        } finally {
            try { retriever.release(); } catch (Exception ignored) { }
        }
    }

    static List<CaptionCue> parseSrt(String srt) {
        List<CaptionCue> cues = new ArrayList<>();
        if (srt == null || srt.trim().isEmpty()) return cues;
        String normalised = srt.replace("\r", "").replace('\uFEFF', ' ').trim();
        String[] blocks = normalised.split("\\n\\s*\\n");
        Pattern timestamp = Pattern.compile("(\\d{1,2}):(\\d{2}):(\\d{2})[,\\.](\\d{1,3})\\s*-->\\s*(\\d{1,2}):(\\d{2}):(\\d{2})[,\\.](\\d{1,3})");
        for (String block : blocks) {
            String[] lines = block.split("\\n");
            int timeLine = -1;
            Matcher matcher = null;
            for (int i = 0; i < lines.length; i++) {
                Matcher candidate = timestamp.matcher(lines[i].trim());
                if (candidate.find()) { timeLine = i; matcher = candidate; break; }
            }
            if (timeLine < 0 || matcher == null) continue;
            long start = parseTimestamp(matcher, 1);
            long end = parseTimestamp(matcher, 5);
            if (end <= start) continue;
            StringBuilder text = new StringBuilder();
            for (int i = timeLine + 1; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) continue;
                if (text.length() > 0) text.append('\n');
                text.append(line.replaceAll("<[^>]+>", "").replaceAll("&amp;", "&")
                        .replaceAll("&lt;", "<").replaceAll("&gt;", ">"));
            }
            if (text.length() > 0 && cues.size() < 5000) cues.add(new CaptionCue(start, end, text.toString()));
        }
        Collections.sort(cues, (a, b) -> Long.compare(a.startMs, b.startMs));
        return cues;
    }

    private static long parseTimestamp(Matcher matcher, int group) {
        long h = Long.parseLong(matcher.group(group));
        long m = Long.parseLong(matcher.group(group + 1));
        long s = Long.parseLong(matcher.group(group + 2));
        String msText = matcher.group(group + 3);
        long ms = Long.parseLong(msText.length() == 1 ? msText + "00" : (msText.length() == 2 ? msText + "0" : msText));
        return (((h * 60L + m) * 60L + s) * 1000L) + ms;
    }

    private static final class ConstantSpeedProvider implements SpeedProvider {
        private final float speed;
        ConstantSpeedProvider(float value) { speed = value; }
        @Override public long getNextSpeedChangeTimeUs(long timeUs) { return C.TIME_UNSET; }
        @Override public float getSpeed(long timeUs) { return speed; }
    }

    /** 4x4 RGB gain matrix that fades the image toward black inside a TimestampWrapper. */
    private static final class TimedFadeMatrix implements RgbMatrix {
        private final long startUs;
        private final long endUs;
        private final boolean fadeIn;
        TimedFadeMatrix(long start, long end, boolean in) { startUs = start; endUs = end; fadeIn = in; }
        @Override public float[] getMatrix(long presentationTimeUs, boolean useHdr) {
            float progress = (float) Math.max(0d, Math.min(1d,
                    (double) (presentationTimeUs - startUs) / Math.max(1L, endUs - startUs)));
            float gain = fadeIn ? progress : 1f - progress;
            return new float[]{gain, 0f, 0f, 0f,
                    0f, gain, 0f, 0f,
                    0f, 0f, gain, 0f,
                    0f, 0f, 0f, 1f};
        }
    }

    private static final class CaptionsOverlay extends CanvasOverlay {
        private final String title;
        private final List<CaptionCue> cues;
        private final Paint panel = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);

        CaptionsOverlay(String titleText, List<CaptionCue> captionCues) {
            super(true);
            title = titleText == null ? "" : titleText.trim();
            cues = captionCues == null ? Collections.emptyList() : new ArrayList<>(captionCues);
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            outline.setColor(0xCC000000);
            outline.setStyle(Paint.Style.STROKE);
            outline.setStrokeJoin(Paint.Join.ROUND);
            outline.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override public void onDraw(Canvas canvas, long presentationTimeUs) {
            if (canvas == null) return;
            String active = null;
            long positionMs = Math.max(0L, presentationTimeUs / 1000L);
            for (CaptionCue cue : cues) {
                if (positionMs >= cue.startMs && positionMs <= cue.endMs) { active = cue.text; break; }
                if (cue.startMs > positionMs) break;
            }
            boolean isTitle = false;
            if (active == null && !title.isEmpty() && positionMs < 4500L) {
                active = title;
                isTitle = true;
            }
            if (active == null || active.trim().isEmpty()) return;

            float width = canvas.getWidth();
            float height = canvas.getHeight();
            if (width <= 0 || height <= 0) return;
            float textSize = Math.max(24f, height * (isTitle ? .055f : .043f));
            textPaint.setTextSize(textSize);
            outline.setTextSize(textSize);
            float alpha = isTitle ? Math.min(1f, Math.max(0f, positionMs / 420f)) : 1f;
            int alphaInt = Math.round(255f * alpha);
            textPaint.setAlpha(alphaInt);
            outline.setAlpha(Math.round(225f * alpha));
            String[] lines = wrap(active, textPaint, width * .84f, 3);
            float lineHeight = textSize * 1.24f;
            float blockHeight = lines.length * lineHeight;
            float bottom = height * .885f + (isTitle ? (1f - alpha) * height * .025f : 0f);
            float left = width * .06f;
            float right = width * .94f;
            float top = bottom - blockHeight - height * .028f;
            panel.setColor(0x99000000);
            panel.setAlpha(Math.round(153f * alpha));
            canvas.drawRoundRect(new RectF(left, top, right, bottom + height * .018f),
                    height * .018f, height * .018f, panel);
            float y = bottom - (blockHeight - lineHeight) / 2f;
            for (String line : lines) {
                canvas.drawText(line, width / 2f, y, outline);
                canvas.drawText(line, width / 2f, y, textPaint);
                y -= lineHeight;
            }
        }

        private static String[] wrap(String value, Paint paint, float maxWidth, int maxLines) {
            List<String> lines = new ArrayList<>();
            for (String paragraph : value.split("\\n")) {
                String remaining = paragraph.trim();
                while (!remaining.isEmpty() && lines.size() < maxLines) {
                    int count = paint.breakText(remaining, true, maxWidth, null);
                    if (count <= 0) break;
                    int split = count;
                    if (count < remaining.length()) {
                        int space = remaining.lastIndexOf(' ', count);
                        if (space > Math.max(0, count / 2)) split = space;
                    }
                    lines.add(remaining.substring(0, split).trim());
                    remaining = remaining.substring(split).trim();
                }
                if (lines.size() >= maxLines) break;
            }
            if (lines.isEmpty()) lines.add("");
            return lines.toArray(new String[0]);
        }
    }
}
