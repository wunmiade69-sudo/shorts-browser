package com.shorts.downloader;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.util.Rational;
import android.os.Build;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.util.ArrayList;
import java.util.Locale;

/** Native offline film player. Controls use platform media APIs; no network or JS runtime. */
public final class VideoPlayerActivity extends EdgeToEdgeActivity {
    private static final int GOLD = Color.rgb(213, 168, 78);
    private static final int WHITE = Color.rgb(245, 246, 249);
    private static final int MUTED = Color.rgb(170, 180, 194);
    private static final int SEEK_STEP_MS = 10_000;
    private static final long CONTROLS_TIMEOUT_MS = 4000;
    private static final long DOUBLE_TAP_MS = 280;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout frame;
    private LinearLayout header;
    private LinearLayout controls;
    private VideoView video;
    private ImageView videoPoster;
    private int posterGeneration;
    private SeekBar progress;
    private ImageButton playButton;
    private TextView timeLabel;
    private TextView durationLabel;
    private TextView feedback;
    private TextView speedButton;
    private ImageButton rotateButton;
    private ImageButton previousButton;
    private ImageButton nextButton;
    private TextView subtitleLabel;
    private static final int PICK_SUBTITLE = 213;
    private boolean choosingSubtitle;

    private final ArrayList<String> uris = new ArrayList<>();
    private final ArrayList<String> names = new ArrayList<>();
    private int index;
    private AudioManager audio;
    private boolean prepared;
    private boolean portraitControls = false;
    private boolean controlsVisible = true;
    private boolean scrubbing;
    private boolean screenLocked;
    private ImageButton lockButton;
    private TextView lockAction;
    private long lastPositionSave;
    private float playbackSpeed = 1f;
    private float gestureX;
    private float gestureY;
    private float originalBrightness;
    private int originalVolume;
    private int proposedSeek;
    private long lastTapAt;
    private boolean gestureMoved;
    private int gestureType; // 0: tap, 1: seek, 2: volume, 3: brightness
    private final Runnable hideControls = () -> setControlsVisible(false);
    private final Runnable updateProgress = new Runnable() {
        @Override public void run() {
            if (prepared && video != null) {
                if (!scrubbing) {
                    int total = safeDuration();
                    progress.setMax(Math.max(total, 1));
                    progress.setProgress(Math.min(video.getCurrentPosition(), Math.max(total, 1)));
                    timeLabel.setText(formatTime(video.getCurrentPosition()));
                    durationLabel.setText(formatTime(total));
                }
                playButton.setImageResource(video.isPlaying() ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
                if (android.os.SystemClock.uptimeMillis() - lastPositionSave > 5000) {
                    lastPositionSave = android.os.SystemClock.uptimeMillis();
                    rememberPosition(false);
                }
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        ArrayList<String> queue = getIntent().getStringArrayListExtra("queueUris");
        ArrayList<String> labels = getIntent().getStringArrayListExtra("queueNames");
        if (queue != null && labels != null && queue.size() == labels.size() && !queue.isEmpty()) {
            for (int i = 0; i < queue.size() && i < 120; i++) {
                Uri item = Uri.parse(queue.get(i));
                String scheme = item.getScheme();
                if (scheme != null && ("content".equalsIgnoreCase(scheme) || "file".equalsIgnoreCase(scheme))) {
                    uris.add(queue.get(i));
                    names.add(labels.get(i));
                }
            }
        }
        index = getIntent().getIntExtra("queueIndex", 0);
        if (uris.isEmpty()) {
            Uri selected = getIntent().getData();
            if (selected == null) { finish(); return; }
            uris.add(selected.toString());
            String label = getIntent().getStringExtra("displayName");
            names.add(TextUtils.isEmpty(label) ? "Local video" : label);
            index = 0;
        }
        index = Math.max(0, Math.min(index, uris.size() - 1));

        frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.rgb(8, 10, 15));
        // Configuration changes can arrive before the new measured dimensions are ready.
        frame.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                frame.post(this::updateLayoutForOrientation);
            }
        });
        setContentView(frame);
        video = new VideoView(this);
        frame.addView(video, new FrameLayout.LayoutParams(-1, -1));
        video.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b != ob && !controlsVisible) positionSubtitles();
        });
        // A real frame while the local player prepares. Reuses Library thumbnail cache.
        videoPoster = new ImageView(this);
        videoPoster.setScaleType(ImageView.ScaleType.FIT_CENTER);
        videoPoster.setBackgroundColor(Color.rgb(8, 10, 15));
        videoPoster.setContentDescription("Video preview while loading");
        frame.addView(videoPoster, new FrameLayout.LayoutParams(-1, -1));
        buildTouchLayer();
        buildHeader(names.isEmpty() ? getIntent().getStringExtra("displayName") : names.get(index));
        buildControls();
        controls.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) positionSubtitles();
        });
        buildFeedback();
        subtitleLabel = label("", 16, WHITE);
        subtitleLabel.setGravity(Gravity.CENTER);
        subtitleLabel.setPadding(dp(14), dp(8), dp(14), dp(8));
        subtitleLabel.setBackground(rounded(Color.argb(218, 0, 0, 0), 12));
        subtitleLabel.setVisibility(View.GONE);
        FrameLayout.LayoutParams subtitleParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        subtitleParams.setMargins(dp(16), 0, dp(16), dp(18));
        frame.addView(subtitleLabel, subtitleParams);
        lockButton = iconButton(R.drawable.ic_player_lock, "Lock video controls");
        lockButton.setBackground(outlined(Color.argb(230, 27, 32, 43), 15, Color.rgb(59, 66, 82)));
        // Unlock affordance floats over the video only WHILE locked.
        lockButton.setVisibility(View.GONE);
        FrameLayout.LayoutParams lockParams = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        lockParams.rightMargin = dp(16);
        frame.addView(lockButton, lockParams);
        lockButton.setOnClickListener(v -> { feedback(v); toggleScreenLock(); });

        video.setOnPreparedListener(this::onVideoPrepared);
        video.setOnCompletionListener(mp -> {
            rememberPosition(true);
            if (hasNextVideo()) {
                playAt(index + 1);
            } else {
                updatePlayingState();
                setControlsVisible(true);
                showFeedback("Playback finished");
            }
        });
        video.setOnErrorListener((mp, what, extra) -> {
            prepared = false;
            if (videoPoster != null) videoPoster.setVisibility(View.GONE);
            handler.removeCallbacks(hideControls);
            new AlertDialog.Builder(this)
                    .setTitle("Unable to play video")
                    .setMessage("The file may be unavailable, damaged, or encoded in a format not supported on this device.")
                    .setPositiveButton("Close", (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish())
                    .show();
            return true;
        });
        loadCurrentVideo();
        handler.post(updateProgress);
        updateLayoutForOrientation();
    }

    private void buildHeader(String title) {
        header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(7), dp(4), dp(7), dp(4));
        header.setBackground(outlined(Color.argb(200, 21, 26, 35), 15, Color.argb(120, 65, 73, 88)));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, dp(54), Gravity.TOP);
        params.setMargins(dp(12), dp(9), dp(12), 0);
        frame.addView(header, params);
        ImageButton back = iconButton(R.drawable.ic_nav_back, "Back to library");
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(42), dp(42)));
        String displayTitle = TextUtils.isEmpty(title) ? "Now playing" : title.replace('_', ' ').replaceFirst("(?i)\\.(mp4|mkv|webm|mov|m4v|avi)$", "");
        if (displayTitle.matches("(?i)VID[- ]?[0-9]{8}[- ]?WA[0-9]+") ||
                displayTitle.matches("(?i)[0-9a-f]{22,}")) displayTitle = "Local video";
        TextView name = label(displayTitle, 14, WHITE);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setTypeface(null, 1);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1);
        titleParams.setMargins(dp(7), 0, dp(8), 0);
        header.addView(name, titleParams);
        rotateButton = iconButton(R.drawable.ic_player_rotate, "Rotate video");
        rotateButton.setOnClickListener(v -> { feedback(v); toggleOrientation(); });
        header.addView(rotateButton, new LinearLayout.LayoutParams(dp(42), dp(42)));
        if (Build.VERSION.SDK_INT >= 26) {
            ImageButton pip = iconButton(R.drawable.ic_player_pip, "Picture-in-Picture");
            pip.setOnClickListener(v -> { feedback(v); enterMiniVideo(); });
            header.addView(pip, new LinearLayout.LayoutParams(dp(42), dp(42)));
        }
    }

    private void buildControls() {
        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(14), dp(10), dp(14), dp(11));
        controls.setBackground(outlined(Color.argb(239, 22, 27, 36), 18, Color.rgb(46, 53, 67)));
        FrameLayout.LayoutParams boxParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        boxParams.setMargins(dp(12), 0, dp(12), dp(14));
        frame.addView(controls, boxParams);

        LinearLayout timeline = new LinearLayout(this);
        timeline.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(timeline, new LinearLayout.LayoutParams(-1, dp(48)));
        timeLabel = label("0:00", 12, WHITE);
        timeLabel.setMinWidth(dp(38));
        timeline.addView(timeLabel);
        progress = new SeekBar(this);
        progress.setContentDescription("Video timeline");
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        progress.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(87, 94, 108)));
        progress.setContentDescription("Seek in video");
        timeLabel.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(0, dp(48), 1);
        seekParams.setMargins(dp(5), 0, dp(5), 0);
        timeline.addView(progress, seekParams);
        durationLabel = label("0:00", 12, MUTED);
        durationLabel.setGravity(Gravity.RIGHT);
        durationLabel.setMinWidth(dp(38));
        timeline.addView(durationLabel);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                scrubbing = true;
                handler.removeCallbacks(hideControls);
            }
            @Override public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser) {
                if (fromUser) timeLabel.setText(formatTime(value));
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                if (prepared) video.seekTo(Math.min(seekBar.getProgress(), safeDuration()));
                scrubbing = false;
                scheduleHide();
            }
        });

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setGravity(Gravity.CENTER);
        controls.addView(actionRow, new LinearLayout.LayoutParams(-1, dp(57)));
        previousButton = iconButton(R.drawable.ic_player_previous, "Previous video");
        previousButton.setOnClickListener(v -> { feedback(v); previousVideo(); });
        addWeighted(actionRow, previousButton);
        TextView rewind = controlButton("−10", "Rewind 10 seconds", 42);
        rewind.setTextSize(15);
        rewind.setOnClickListener(v -> { feedback(v); skip(-SEEK_STEP_MS); });
        addWeighted(actionRow, rewind);
        playButton = iconButton(R.drawable.ic_player_play, "Play or pause");
        playButton.setColorFilter(Color.BLACK);
        playButton.setBackground(rounded(GOLD, 26));
        playButton.setPadding(dp(10), dp(10), dp(10), dp(10));
        playButton.setOnClickListener(v -> { feedback(v); togglePlayback(); });
        addWeighted(actionRow, playButton);
        TextView forward = controlButton("+10", "Forward 10 seconds", 42);
        forward.setTextSize(15);
        forward.setOnClickListener(v -> { feedback(v); skip(SEEK_STEP_MS); });
        addWeighted(actionRow, forward);
        nextButton = iconButton(R.drawable.ic_player_next, "Next video");
        nextButton.setOnClickListener(v -> { feedback(v); nextVideo(); });
        addWeighted(actionRow, nextButton);

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER);
        controls.addView(footer, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView hint = label("Swipe controls", 11, MUTED);
        footer.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));
        speedButton = controlButton("1×", "Playback speed", 40);
        speedButton.setTextSize(12);
        speedButton.setOnClickListener(v -> { feedback(v); chooseSpeed(); });
        footer.addView(speedButton, new LinearLayout.LayoutParams(dp(60), dp(48)));
        TextView subtitle = controlButton("CC", "Select a subtitle file", 38);
        subtitle.setTextSize(13);
        subtitle.setOnClickListener(v -> { feedback(v); pickSubtitle(); });
        footer.addView(subtitle, new LinearLayout.LayoutParams(dp(48), dp(48)));
        lockAction = controlButton("Lock", "Lock video controls", 36);
        lockAction.setTextSize(11);
        lockAction.setOnClickListener(v -> { feedback(v); toggleScreenLock(); });
        LinearLayout.LayoutParams lockParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        lockParams.leftMargin = dp(5);
        footer.addView(lockAction, lockParams);
    }

    private void buildFeedback() {
        feedback = label("", 15, WHITE);
        feedback.setGravity(Gravity.CENTER);
        feedback.setPadding(dp(20), dp(13), dp(20), dp(13));
        feedback.setBackground(rounded(Color.argb(225, 20, 25, 33), 16));
        feedback.setVisibility(View.GONE);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        frame.addView(feedback, params);
    }

    private void buildTouchLayer() {
        View surface = new View(this);
        surface.setContentDescription("Video gestures: swipe left or right to seek; swipe up or down on the sides to adjust brightness or volume; double tap the edges to skip 10 seconds");
        surface.setOnTouchListener((view, event) -> handleGesture(event));
        frame.addView(surface, new FrameLayout.LayoutParams(-1, -1));
    }

    private boolean handleGesture(MotionEvent event) {
        if (screenLocked) return true;
        if (!prepared) return true;
        float width = Math.max(1, frame.getWidth());
        float height = Math.max(1, frame.getHeight());
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gestureX = event.getX();
                gestureY = event.getY();
                originalBrightness = currentBrightness();
                originalVolume = audio == null ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                proposedSeek = video.getCurrentPosition();
                gestureType = 0;
                gestureStartPosition = video.getCurrentPosition();
                gestureMoved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - gestureX;
                float dy = event.getY() - gestureY;
                if (gestureType == 0 && (Math.abs(dx) > dp(24) || Math.abs(dy) > dp(24))) {
                    gestureType = Math.abs(dx) > Math.abs(dy) ? 1 : (gestureX < width / 2f ? 3 : 2);
                    gestureMoved = true;
                    handler.removeCallbacks(hideControls);
                }
                if (gestureType == 1) {
                    int total = safeDuration();
                    proposedSeek = PlaybackMath.swipeSeek(gestureStartPosition, dx, width, total);
                    showFeedback("Seek to " + formatTime(proposedSeek));
                } else if (gestureType == 2 && audio != null) {
                    int maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    int amount = clamp(originalVolume + Math.round(-dy / height * maximum), 0, maximum);
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, amount, 0);
                    showFeedback("Volume " + (maximum == 0 ? 0 : Math.round(100f * amount / maximum)) + "%");
                } else if (gestureType == 3) {
                    float level = clampFloat(originalBrightness - dy / height, 0.05f, 1f);
                    setBrightness(level);
                    showFeedback("Brightness " + Math.round(level * 100) + "%");
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (gestureType == 1) {
                    video.seekTo(proposedSeek);
                    showFeedback("Jumped to " + formatTime(proposedSeek));
                } else if (!gestureMoved) {
                    long now = android.os.SystemClock.uptimeMillis();
                    if (now - lastTapAt <= DOUBLE_TAP_MS) {
                        handler.removeCallbacks(pendingSingleTap);
                        lastTapAt = 0;
                        if (gestureX < width * .34f) skip(-SEEK_STEP_MS);
                        else if (gestureX > width * .66f) skip(SEEK_STEP_MS);
                        else togglePlayback();
                    } else {
                        lastTapAt = now;
                        handler.removeCallbacks(pendingSingleTap);
                        handler.postDelayed(pendingSingleTap, DOUBLE_TAP_MS);
                    }
                }
                scheduleHide();
                return true;
            case MotionEvent.ACTION_CANCEL:
                scheduleHide();
                return true;
            default: return true;
        }
    }

    private int gestureStartPosition;
    private final Runnable pendingSingleTap = () -> {
        lastTapAt = 0;
        setControlsVisible(!controlsVisible);
    };

    private void onVideoPrepared(MediaPlayer player) {
        final int currentPoster = posterGeneration;
        player.setOnInfoListener((mp, what, extra) -> {
            if (currentPoster == posterGeneration && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START
                    && videoPoster != null)
                videoPoster.setVisibility(View.GONE);
            return false;
        });
        // Some OEM VideoView implementations never emit VIDEO_RENDERING_START.
        handler.postDelayed(() -> {
            if (prepared && currentPoster == posterGeneration && videoPoster != null)
                videoPoster.setVisibility(View.GONE);
        }, 1200);
        prepared = true;
        mediaPlayer = player;
        PlaybackHistory.Item last = PlaybackHistory.find(this, Uri.parse(uris.get(index)));
        if (last != null && last.position > 5000 && last.position < safeDuration() - 10_000) {
            video.seekTo(last.position);
            showFeedback("Resumed at " + formatTime(last.position));
        }
        video.start();
        updateLayoutForOrientation();
        frame.post(this::updateLayoutForOrientation);
        updatePlayingState();
        progress.setMax(Math.max(safeDuration(), 1));
        durationLabel.setText(formatTime(safeDuration()));
        setControlsVisible(true);
        scheduleHide();
        scheduleHide();
    }

    private void loadCurrentVideo() {
        if (video == null || uris.isEmpty()) return;
        if (subtitleLabel != null) { subtitleLabel.setText(""); subtitleLabel.setVisibility(View.GONE); }
        prepared = false;
        posterGeneration++;
        Uri current = Uri.parse(uris.get(index));
        videoPoster.setVisibility(View.VISIBLE);
        MediaPreviewCache.bind(this, videoPoster, current, "video", 0, R.drawable.ic_file_video);
        video.setVideoURI(current);
        String label = index < names.size() ? names.get(index) : getIntent().getStringExtra("displayName");
        updateDisplayedTitle(label);
        updateQueueButtons();
    }

    private void playAt(int targetIndex) {
        if (targetIndex < 0 || targetIndex >= uris.size()) return;
        rememberPosition(false);
        index = targetIndex;
        if (video != null) {
            video.stopPlayback();
            loadCurrentVideo();
        }
    }

    private void rememberPosition(boolean finished) {
        if (!prepared || video == null || uris.isEmpty()) return;
        Uri current = Uri.parse(uris.get(index));
        int total = safeDuration();
        int elapsed = finished ? total : Math.max(0, video.getCurrentPosition());
        PlaybackHistory.save(this, current, names.get(index), elapsed, total);
    }

    private void toggleScreenLock() {
        screenLocked = !screenLocked;
        lockButton.setImageResource(screenLocked ? R.drawable.ic_player_unlock : R.drawable.ic_player_lock);
        lockButton.setContentDescription(screenLocked ? "Unlock video controls" : "Lock video controls");
        handler.removeCallbacks(hideControls);
        if (lockButton != null) lockButton.setVisibility(screenLocked ? View.VISIBLE : View.GONE);
        if (screenLocked) {
            controls.setVisibility(View.GONE);
            header.setVisibility(View.GONE);
            showFeedback("Controls locked");
        } else {
            showFeedback("Controls unlocked");
            setControlsVisible(true);
            scheduleHide();
        }
    }

    private boolean hasPreviousVideo() { return index > 0; }
    private boolean hasNextVideo() { return index + 1 < uris.size(); }

    private void previousVideo() {
        if (!hasPreviousVideo()) {
            showFeedback("This is the first video");
            return;
        }
        playAt(index - 1);
        showFeedback("Previous video");
    }

    private void nextVideo() {
        if (!hasNextVideo()) {
            showFeedback("This is the last video");
            return;
        }
        playAt(index + 1);
        showFeedback("Next video");
    }

    private void updateDisplayedTitle(String title) {
        if (header == null || header.getChildCount() < 2) return;
        String displayTitle = TextUtils.isEmpty(title) ? "Now playing" : title.replace('_', ' ').replaceFirst("(?i)\\.(mp4|mkv|webm|mov|m4v|avi)$", "");
        if (displayTitle.matches("(?i)VID[- ]?[0-9]{8}[- ]?WA[0-9]+") ||
                displayTitle.matches("(?i)[0-9a-f]{22,}")) displayTitle = "Local video";
        View maybeTitle = header.getChildAt(1);
        if (maybeTitle instanceof TextView) ((TextView) maybeTitle).setText(displayTitle);
    }

    private void updateQueueButtons() {
        if (previousButton != null) {
            previousButton.setEnabled(hasPreviousVideo());
            previousButton.setAlpha(hasPreviousVideo() ? 1f : .45f);
        }
        if (nextButton != null) {
            nextButton.setEnabled(hasNextVideo());
            nextButton.setAlpha(hasNextVideo() ? 1f : .45f);
        }
    }

    private void togglePlayback() {
        if (!prepared) return;
        if (video.isPlaying()) video.pause();
        else video.start();
        updatePlayingState();
        setControlsVisible(true);
        scheduleHide();
    }

    private void updatePlayingState() {
        if (playButton == null || video == null) return;
        boolean playing = prepared && video.isPlaying();
        playButton.setImageResource(playing ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
        playButton.setContentDescription(playing ? "Pause video" : "Play video");
        if (playing) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void skip(int amountMs) {
        if (!prepared) return;
        int target = PlaybackMath.seek(video.getCurrentPosition(), amountMs, safeDuration());
        video.seekTo(target);
        showFeedback(amountMs > 0 ? "+10 seconds" : "−10 seconds");
        setControlsVisible(true);
        scheduleHide();
    }

    private void chooseSpeed() {
        String[] names = {"0.75×", "1×", "1.25×", "1.5×", "2×"};
        float[] speeds = {0.75f, 1f, 1.25f, 1.5f, 2f};
        new AlertDialog.Builder(this).setTitle("Playback speed")
                .setSingleChoiceItems(names, speedIndex(speeds), (dialog, which) -> {
                    setPlaybackSpeed(speeds[which]);
                    dialog.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    private int speedIndex(float[] speeds) {
        for (int i = 0; i < speeds.length; i++) if (speeds[i] == playbackSpeed) return i;
        return 1;
    }

    private void setPlaybackSpeed(float speed) {
        if (!prepared) return;
        try {
            // VideoView does not expose its MediaPlayer; retain it from onPrepared.
            if (mediaPlayer != null) {
                boolean wasPlaying = video.isPlaying();
                mediaPlayer.setPlaybackParams(new PlaybackParams().setSpeed(speed));
                if (!wasPlaying) video.pause();
            }
            playbackSpeed = speed;
            speedButton.setText(String.format(Locale.US, "%s×", speed == (int) speed ? Integer.toString((int) speed) : Float.toString(speed)));
            showFeedback("Speed " + speedButton.getText());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            showFeedback("Playback speed unavailable for this file");
        }
    }

    private MediaPlayer mediaPlayer;

    private void feedback(View v) { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); }

    private void toggleOrientation() {
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        setRequestedOrientation(landscape ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (frame != null) frame.post(this::updateLayoutForOrientation);
    }

    private void updateLayoutForOrientation() {
        if (controls == null || header == null || video == null) return;
        if (Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode()) {
            video.setLayoutParams(new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            if (videoPoster != null) videoPoster.setVisibility(View.GONE);
            return;
        }
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        portraitControls = !landscape;
        int side = Math.max(dp(8), (frame.getWidth() - dp(680)) / 2);
        int inset = frame.getWidth() < dp(380) ? dp(6) : dp(14);
        controls.setPadding(inset, dp(4), inset, dp(4));
        rotateButton.setContentDescription(landscape ? "Return to portrait" : "Rotate video to landscape");
        if (landscape) {
            video.setLayoutParams(new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            videoPoster.setLayoutParams(new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            FrameLayout.LayoutParams headerParams = new FrameLayout.LayoutParams(-1, dp(54), Gravity.TOP);
            headerParams.setMargins(dp(12), dp(9), dp(12), 0);
            header.setLayoutParams(headerParams);
            FrameLayout.LayoutParams controlParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            controlParams.setMargins(side, 0, side, dp(8));
            controls.setLayoutParams(controlParams);
        } else {
            int width = frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight();
            int height = frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom();
            if (width <= 0 || height <= 0) return;
            int movieWidth = mediaPlayer == null ? 0 : mediaPlayer.getVideoWidth();
            int movieHeight = mediaPlayer == null ? 0 : mediaPlayer.getVideoHeight();
            float aspect = movieWidth > 0 && movieHeight > 0 ? (float) movieWidth / movieHeight : 16f / 9f;

            // A tall video must be fitted and CENTERED, rather than left-aligned in an
            // overly wide VideoView. Keep room for the transport dock on short screens.
            int top = height >= dp(440) ? dp(70) : 0;
            int bottomSpace = top > 0 ? dp(178) : 0;
            int availableHeight = height - top - bottomSpace;
            int stage = Math.max(1, Math.min(Math.round(width / aspect), availableHeight));
            int renderedWidth = Math.max(1, Math.min(width, Math.round(stage * aspect)));
            FrameLayout.LayoutParams videoParams = new FrameLayout.LayoutParams(
                    renderedWidth, stage, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            videoParams.topMargin = top + Math.max(0, (availableHeight - stage) / 2);
            video.setLayoutParams(videoParams);
            FrameLayout.LayoutParams posterParams = new FrameLayout.LayoutParams(
                    renderedWidth, stage, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            posterParams.topMargin = videoParams.topMargin;
            videoPoster.setLayoutParams(posterParams);

            FrameLayout.LayoutParams headerParams = new FrameLayout.LayoutParams(-1, dp(54), Gravity.TOP);
            headerParams.setMargins(dp(12), dp(9), dp(12), 0);
            header.setLayoutParams(headerParams);
            FrameLayout.LayoutParams controlParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            controlParams.setMargins(side, 0, side, dp(12));
            controls.setLayoutParams(controlParams);
        }
        positionSubtitles();
    }

    private void enterMiniVideo() {
        if (Build.VERSION.SDK_INT < 26 || video == null || !prepared || !video.isPlaying()) {
            showFeedback("Start the video before opening the mini-player");
            return;
        }
        try {
            int w = mediaPlayer == null ? 0 : mediaPlayer.getVideoWidth();
            int h = mediaPlayer == null ? 0 : mediaPlayer.getVideoHeight();
            if (w <= 0 || h <= 0) { w = 16; h = 9; }
            float ratio = Math.max(.45f, Math.min(2.3f, (float) w / h));
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(Math.round(ratio * 1000), 1000)).build();
            enterPictureInPictureMode(params);
        } catch (Exception e) { showFeedback("Mini-player unavailable on this device"); }
    }
    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT >= 26 && !choosingSubtitle && video != null && prepared && video.isPlaying() && !isInPictureInPictureMode()) {
            enterMiniVideo();
        }
    }
    @Override public void onPictureInPictureModeChanged(boolean inPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig);
        if (frame == null || video == null) return;
        if (inPictureInPictureMode) {
            handler.removeCallbacks(hideControls);
            controls.setVisibility(View.GONE);
            header.setVisibility(View.GONE);
            lockButton.setVisibility(View.GONE);
            subtitleLabel.setVisibility(View.GONE);
            video.setLayoutParams(new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        } else {
            lockButton.setVisibility(screenLocked ? View.VISIBLE : View.GONE);
            updateLayoutForOrientation();
            setControlsVisible(!screenLocked);
        }
    }
    private void pickSubtitle() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/x-subrip", "text/plain", "application/octet-stream"});
        choosingSubtitle = true;
        try { startActivityForResult(intent, PICK_SUBTITLE); }
        catch (Exception e) { choosingSubtitle = false; showFeedback("Subtitle picker unavailable"); }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_SUBTITLE) {
            choosingSubtitle = false;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) attachSubtitles(data.getData());
        }
    }
    private void attachSubtitles(Uri file) {
        if (mediaPlayer == null || !prepared) { showFeedback("Play a video before adding subtitles"); return; }
        try {
            mediaPlayer.addTimedTextSource(this, file, MediaPlayer.MEDIA_MIMETYPE_TEXT_SUBRIP);
            mediaPlayer.setOnTimedTextListener((player, timed) -> runOnUiThread(() -> {
                String line = timed == null ? "" : timed.getText();
                subtitleLabel.setText(line);
                subtitleLabel.setVisibility(line.isEmpty() || (Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode()) ? View.GONE : View.VISIBLE);
            }));
            MediaPlayer.TrackInfo[] tracks = mediaPlayer.getTrackInfo();
            for (int i = tracks.length - 1; i >= 0; i--) {
                if (tracks[i].getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT) {
                    mediaPlayer.selectTrack(i);
                    showFeedback("Subtitles loaded"); return;
                }
            }
            showFeedback("Subtitle track unavailable");
        } catch (Exception e) { showFeedback("Could not read subtitles. Choose an SRT file."); }
    }

    private void showAdjustmentDialog(boolean volume) {
        SeekBar slider = new SeekBar(this);
        slider.setPadding(dp(18), dp(14), dp(18), dp(14));
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));
        if (volume) {
            int maximum = audio == null ? 0 : audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            slider.setMax(Math.max(1, maximum));
            slider.setProgress(audio == null ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        } else {
            slider.setMax(100);
            slider.setProgress(Math.round(currentBrightness() * 100));
        }
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { scheduleHide(); }
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (!user) return;
                if (volume && audio != null) audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
                if (!volume) setBrightness(Math.max(.05f, value / 100f));
            }
        });
        handler.removeCallbacks(hideControls);
        new AlertDialog.Builder(this).setTitle(volume ? "Volume" : "Screen brightness")
                .setView(slider).setPositiveButton("Done", (d, w) -> scheduleHide())
                .setOnCancelListener(d -> scheduleHide()).show();
    }

    private float currentBrightness() {
        float value = getWindow().getAttributes().screenBrightness;
        if (value < 0) {
            try { value = android.provider.Settings.System.getInt(getContentResolver(),
                    android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f; }
            catch (android.provider.Settings.SettingNotFoundException e) { value = .5f; }
        }
        return clampFloat(value, .05f, 1f);
    }

    private void setBrightness(float brightness) {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = brightness;
        getWindow().setAttributes(params);
    }

    private void showFeedback(String message) {
        feedback.setText(message);
        feedback.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideFeedback);
        handler.postDelayed(hideFeedback, 900);
    }
    private final Runnable hideFeedback = () -> { if (feedback != null) feedback.setVisibility(View.GONE); };

    private void setControlsVisible(boolean visible) {
        if (Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode()) visible = false;
        else if (screenLocked) visible = false;
        controlsVisible = visible;
        if (controls != null) controls.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (header != null) header.setVisibility(visible ? View.VISIBLE : View.GONE);
        positionSubtitles();
        handler.removeCallbacks(hideControls);
    }

    private void positionSubtitles() {
        if (subtitleLabel == null || controls == null) return;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) subtitleLabel.getLayoutParams();
        int bottom = dp(18);
        if (controlsVisible) {
            FrameLayout.LayoutParams dock = (FrameLayout.LayoutParams) controls.getLayoutParams();
            bottom = controls.getMeasuredHeight() + dock.bottomMargin + dp(8);
        } else if (video != null && video.getHeight() > 0) {
            // Follow the picture rather than the bottom of the letterbox.
            bottom += Math.max(0, frame.getHeight() - frame.getPaddingBottom() - video.getBottom());
        }
        if (params.bottomMargin == bottom) return;
        params.bottomMargin = bottom;
        subtitleLabel.setLayoutParams(params);
    }
    private void scheduleHide() {
        handler.removeCallbacks(hideControls);
        if (controlsVisible && video != null && video.isPlaying() && !scrubbing && !screenLocked) {
            handler.postDelayed(hideControls, CONTROLS_TIMEOUT_MS);
        }
    }

    private void addWeighted(LinearLayout parent, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(view, params);
    }
    private ImageButton iconButton(int drawable, String contentDescription) {
        ImageButton view = new ImageButton(this);
        view.setImageResource(drawable);
        view.setColorFilter(WHITE);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setPadding(dp(12), dp(12), dp(12), dp(12));
        view.setContentDescription(contentDescription);
        view.setBackground(rounded(Color.rgb(38, 45, 57), 12));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }
    private TextView controlButton(String title, String contentDescription, int widthDp) {
        TextView view = label(title, 18, WHITE);
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(contentDescription);
        view.setBackground(rounded(Color.rgb(38, 45, 57), 12));
        view.setClickable(true);
        view.setFocusable(true);
        view.setMinWidth(dp(widthDp));
        return view;
    }
    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(text); view.setTextSize(sp); view.setTextColor(color);
        return view;
    }
    private GradientDrawable outlined(int color, int radiusDp, int borderColor) {
        GradientDrawable result = rounded(color, radiusDp);
        result.setStroke(dp(1), borderColor);
        return result;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }
    private int safeDuration() { return video == null || !prepared ? 0 : Math.max(0, video.getDuration()); }
    private static int clamp(int n, int min, int max) { return Math.max(min, Math.min(max, n)); }
    private static float clampFloat(float n, float min, float max) { return Math.max(min, Math.min(max, n)); }
    private static String formatTime(int milliseconds) { return PlaybackMath.formatTime(milliseconds); }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onPause() {
        super.onPause();
        rememberPosition(false);
        if (!(Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode()) && video != null && prepared && video.isPlaying()) video.pause();
        updatePlayingState();
        setControlsVisible(true);
    }
    @Override protected void onDestroy() {
        rememberPosition(false);
        handler.removeCallbacksAndMessages(null);
        if (video != null) video.stopPlayback();
        super.onDestroy();
    }
}
