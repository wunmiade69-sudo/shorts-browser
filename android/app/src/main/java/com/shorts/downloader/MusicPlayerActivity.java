package com.shorts.downloader;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/** Offline music player with a real library queue, transport controls and native playback. */
public final class MusicPlayerActivity extends Activity {
    private static final int BG = Color.rgb(11, 13, 19);
    private static final int INK = Color.rgb(242, 243, 248);
    private static final int MUTED = Color.rgb(148, 157, 174);
    private static final int GOLD = Color.rgb(236, 187, 75);
    private static final int SURFACE = Color.rgb(30, 35, 47);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<String> uris = new ArrayList<>();
    private final ArrayList<String> names = new ArrayList<>();
    private int index;
    private MediaPlayer player;
    private boolean prepared;
    private boolean seeking;
    private boolean destroyed;
    private SeekBar timeline;
    private TextView elapsed;
    private TextView total;
    private TextView title;
    private TextView caption;
    private TextView play;
    private TextView previous;
    private TextView next;

    private final Runnable progressTicker = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            if (prepared && player != null) {
                try {
                    int duration = Math.max(0, player.getDuration());
                    int position = Math.max(0, player.getCurrentPosition());
                    if (!seeking) timeline.setProgress(Math.min(position, timeline.getMax()));
                    elapsed.setText(clock(position));
                    total.setText(clock(duration));
                } catch (IllegalStateException ignored) { }
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        ArrayList<String> queue = getIntent().getStringArrayListExtra("queueUris");
        ArrayList<String> labels = getIntent().getStringArrayListExtra("queueNames");
        if (queue != null && labels != null && queue.size() == labels.size() && !queue.isEmpty()) {
            for (int i = 0; i < queue.size() && i < 120; i++) {
                Uri uri = Uri.parse(queue.get(i));
                if ("content".equalsIgnoreCase(uri.getScheme())) {
                    uris.add(queue.get(i)); names.add(labels.get(i));
                }
            }
        }
        index = getIntent().getIntExtra("queueIndex", 0);
        if (uris.isEmpty()) {
            Uri selected = getIntent().getData();
            if (selected == null) { finish(); return; }
            uris.add(selected.toString());
            names.add(getIntent().getStringExtra("displayName"));
            index = 0;
        }
        index = Math.max(0, Math.min(index, uris.size() - 1));
        buildLayout();
        handler.post(progressTicker);
        playAt(index);
    }

    /** Stable top app bar, centred album art and a bottom-anchored playback dock. */
    private void buildLayout() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BG);
        setContentView(screen);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(18), dp(12), dp(18), dp(6));
        TextView back = control("‹", "Back to library", 48);
        back.setTextSize(32);
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        back.setOnClickListener(v -> finish());
        TextView heading = label("Now playing", 18, INK, true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0, -2, 1);
        headingParams.setMargins(dp(14), 0, 0, 0);
        toolbar.addView(heading, headingParams);
        screen.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(76)));

        // Album/title remain vertically centred in the space above the bottom controls.
        ScrollView coverScroll = new ScrollView(this);
        coverScroll.setFillViewport(true);
        coverScroll.setVerticalScrollBarEnabled(false);
        screen.addView(coverScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout coverColumn = new LinearLayout(this);
        coverColumn.setOrientation(LinearLayout.VERTICAL);
        coverColumn.setGravity(Gravity.CENTER);
        coverColumn.setPadding(dp(24), dp(10), dp(24), dp(10));
        coverScroll.addView(coverColumn, new ScrollView.LayoutParams(-1, -1));

        FrameLayout cover = new FrameLayout(this);
        GradientDrawable artBackground = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(247, 210, 119), Color.rgb(197, 145, 43)});
        artBackground.setCornerRadius(dp(28));
        cover.setBackground(artBackground);
        cover.setClipToOutline(true);
        cover.setContentDescription("Album art. Swipe left for next song, right for previous song.");
        cover.setClickable(true);
        cover.setFocusable(true);
        TextView note = label("♫", 72, Color.rgb(22, 23, 31), true);
        note.setGravity(Gravity.CENTER);
        cover.addView(note, new FrameLayout.LayoutParams(-1, -1));
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int artSize = Math.min(dp(248), Math.min(Math.round(screenWidth * .64f),
                Math.max(dp(132), Math.round(screenHeight * .26f))));
        LinearLayout.LayoutParams coverParams = new LinearLayout.LayoutParams(artSize, artSize);
        coverParams.setMargins(0, dp(10), 0, dp(26));
        coverColumn.addView(cover, coverParams);
        installCoverSwipe(cover);

        title = label("Loading music", 21, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        coverColumn.addView(title, new LinearLayout.LayoutParams(-1, -2));
        caption = label("Your library", 12, MUTED, false);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, dp(28));
        captionParams.topMargin = dp(6);
        coverColumn.addView(caption, captionParams);

        // This playback dock always sits at the bottom of the usable screen.
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(dp(16), dp(16), dp(16), dp(18));
        GradientDrawable dockBackground = new GradientDrawable();
        dockBackground.setColor(Color.rgb(18, 22, 31));
        dockBackground.setCornerRadii(new float[]{dp(24),dp(24),dp(24),dp(24),0,0,0,0});
        dock.setBackground(dockBackground);
        screen.addView(dock, new LinearLayout.LayoutParams(-1, -2));

        timeline = new SeekBar(this);
        timeline.setContentDescription("Music timeline");
        timeline.setProgressTintList(ColorStateList.valueOf(GOLD));
        timeline.setThumbTintList(ColorStateList.valueOf(GOLD));
        timeline.setProgressBackgroundTintList(ColorStateList.valueOf(Color.rgb(74, 81, 97)));
        dock.addView(timeline, new LinearLayout.LayoutParams(-1, dp(40)));
        timeline.setEnabled(false);
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { seeking = true; }
            @Override public void onProgressChanged(SeekBar bar, int amount, boolean user) {
                if (user) elapsed.setText(clock(amount));
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (prepared && player != null) {
                    try { player.seekTo(bar.getProgress()); } catch (IllegalStateException ignored) { }
                }
                seeking = false;
            }
        });
        LinearLayout times = new LinearLayout(this);
        times.setGravity(Gravity.CENTER_VERTICAL);
        elapsed = label("0:00", 12, MUTED, false);
        total = label("0:00", 12, MUTED, false);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(total);
        dock.addView(times, new LinearLayout.LayoutParams(-1, dp(26)));

        LinearLayout transport = new LinearLayout(this);
        transport.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(70));
        rowParams.topMargin = dp(12);
        dock.addView(transport, rowParams);
        previous = control("|◀", "Previous song", 48);
        TextView rewind = control("−10", "Rewind 10 seconds", 48);
        play = control("▶", "Play music", 64);
        play.setTextColor(BG);
        play.setTextSize(27);
        play.setBackground(shape(GOLD, 50));
        TextView forward = control("+10", "Forward 10 seconds", 48);
        next = control("▶|", "Next song", 48);
        for (TextView button : new TextView[]{previous, rewind, play, forward, next}) {
            int height = button == play ? 64 : 50;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(height), button == play ? 1.2f : 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            transport.addView(button, lp);
        }
        previous.setOnClickListener(v -> { previousSong(); v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); });
        rewind.setOnClickListener(v -> { skip(-10_000); v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); });
        play.setOnClickListener(v -> { toggle(); v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); });
        forward.setOnClickListener(v -> { skip(10_000); v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); });
        next.setOnClickListener(v -> { nextSong(); v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); });
        previous.setEnabled(false); next.setEnabled(false); play.setEnabled(false);
        TextView hint = label("Swipe album art to change tracks", 11, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, dp(23));
        hintParams.topMargin = dp(7);
        dock.addView(hint, hintParams);
    }

    private void installCoverSwipe(View cover) {
        final float[] startX = {0};
        final float[] startY = {0};
        cover.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX[0] = event.getX(); startY[0] = event.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                    float dx = event.getX() - startX[0];
                    float dy = event.getY() - startY[0];
                    if (Math.abs(dx) >= dp(55) && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                        if (dx < 0) nextSong(); else previousSong();
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    } else if (Math.abs(dx) < dp(16) && Math.abs(dy) < dp(16)) {
                        v.performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL: return true;
                default: return true;
            }
        });
        cover.setOnClickListener(v -> toggle());
    }

    private void playAt(int track) {
        if (destroyed || track < 0 || track >= uris.size()) return;
        index = track;
        prepared = false;
        seeking = false;
        releasePlayer();
        title.setText(cleanTitle(names.get(index)));
        caption.setText(uris.size() > 1 ? "Track " + (index + 1) + " / " + uris.size() : "Your library");
        timeline.setProgress(0); timeline.setEnabled(false);
        elapsed.setText("0:00"); total.setText("0:00");
        play.setEnabled(false); play.setText("▶");
        previous.setEnabled(index > 0);
        next.setEnabled(index < uris.size() - 1);
        try {
            final MediaPlayer instance = new MediaPlayer();
            player = instance;
            instance.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            instance.setDataSource(this, Uri.parse(uris.get(index)));
            instance.setOnPreparedListener(mp -> {
                if (destroyed || mp != player) return;
                prepared = true;
                timeline.setEnabled(true);
                timeline.setMax(Math.max(1, mp.getDuration()));
                total.setText(clock(mp.getDuration()));
                play.setEnabled(true);
                mp.start(); updatePlayButton();
            });
            instance.setOnCompletionListener(mp -> {
                if (mp != player || destroyed) return;
                if (index + 1 < uris.size()) nextSong();
                else { mp.seekTo(0); timeline.setProgress(0); updatePlayButton(); }
            });
            instance.setOnErrorListener((mp, what, extra) -> {
                if (mp == player && !destroyed) {
                    prepared = false;
                    play.setEnabled(false);
                    toast("This audio file couldn't be played.");
                }
                return true;
            });
            instance.prepareAsync();
        } catch (Exception e) { releasePlayer(); toast("Couldn't open this music file."); }
    }

    private void previousSong() { if (index > 0) playAt(index - 1); }
    private void nextSong() { if (index + 1 < uris.size()) playAt(index + 1); }
    private void toggle() {
        if (!prepared || player == null) return;
        try {
            if (player.isPlaying()) player.pause(); else player.start();
            updatePlayButton();
        } catch (IllegalStateException e) { toast("Playback isn't ready."); }
    }
    private void skip(int ms) {
        if (!prepared || player == null) return;
        try {
            int position = PlaybackMath.seek(player.getCurrentPosition(), ms, player.getDuration());
            player.seekTo(position);
            timeline.setProgress(position);
            elapsed.setText(clock(position));
        } catch (IllegalStateException e) { toast("Cannot seek in this file."); }
    }
    private void updatePlayButton() {
        boolean playing = prepared && player != null && player.isPlaying();
        play.setText(playing ? "Ⅱ" : "▶");
        play.setContentDescription(playing ? "Pause music" : "Play music");
    }
    private void releasePlayer() {
        if (player != null) {
            try { player.reset(); } catch (Exception ignored) { }
            player.release(); player = null;
        }
    }
    private String cleanTitle(String original) {
        if (original == null || original.trim().isEmpty()) return "Untitled track";
        String result = original.replaceFirst("(?i)\\.(mp3|m4a|aac|wav|ogg|opus|flac|amr)$", "");
        result = result.replace('_', ' ').replaceAll("\\s+", " ").trim();
        // WhatsApp-style audio IDs are not useful as titles; use a concise readable label.
        if (result.matches("(?i)AUD[- ]?[0-9]{8}[- ]?WA[0-9]+")) return "Audio recording";
        return result.isEmpty() ? "Untitled track" : result;
    }
    private TextView label(String name, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(name); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private TextView control(String glyph, String description, int widthDp) {
        TextView view = label(glyph, 19, INK, true);
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(description);
        view.setBackground(shape(SURFACE, 16));
        view.setFocusable(true); view.setClickable(true);
        view.setMinWidth(dp(widthDp));
        return view;
    }
    private GradientDrawable shape(int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(radiusDp));
        return shape;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private String clock(int ms) {
        int seconds = Math.max(0, ms) / 1000;
        if (seconds >= 3600) return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    @Override protected void onDestroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }
}
