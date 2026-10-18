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
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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

    private void buildLayout() {
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(BG);
        setContentView(screen);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setPadding(dp(14), dp(10), dp(18), dp(6));
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = control("‹", "Back to library", 44);
        back.setTextSize(31);
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        back.setOnClickListener(v -> finish());
        TextView heading = label("Music player", 18, INK, true);
        toolbar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        screen.addView(toolbar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout body = new LinearLayout(this);
        body.setPadding(dp(26), dp(22), dp(26), dp(32));
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -1));

        TextView art = label("♫", 64, Color.rgb(22, 23, 31), true);
        art.setGravity(Gravity.CENTER);
        GradientDrawable artwork = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(245, 207, 116), Color.rgb(194, 143, 38)});
        artwork.setCornerRadius(dp(24));
        art.setBackground(artwork);
        int width = getResources().getDisplayMetrics().widthPixels;
        int coverSize = Math.min(dp(180), Math.round(width * .45f));
        LinearLayout.LayoutParams artParams = new LinearLayout.LayoutParams(coverSize, coverSize);
        artParams.setMargins(0, dp(12), 0, dp(26));
        body.addView(art, artParams);

        title = label("Loading music", 20, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        body.addView(title, new LinearLayout.LayoutParams(-1, -2));
        caption = label("Your library", 12, MUTED, false);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams c = new LinearLayout.LayoutParams(-1, dp(34));
        c.topMargin = dp(6);
        body.addView(caption, c);

        timeline = new SeekBar(this);
        timeline.setContentDescription("Music timeline");
        timeline.setProgressTintList(ColorStateList.valueOf(GOLD));
        timeline.setThumbTintList(ColorStateList.valueOf(GOLD));
        timeline.setProgressBackgroundTintList(ColorStateList.valueOf(Color.rgb(74, 81, 97)));
        LinearLayout.LayoutParams timelineParams = new LinearLayout.LayoutParams(-1, dp(44));
        timelineParams.topMargin = dp(13);
        body.addView(timeline, timelineParams);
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
        body.addView(times, new LinearLayout.LayoutParams(-1, dp(30)));

        LinearLayout transport = new LinearLayout(this);
        transport.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams transportParams = new LinearLayout.LayoutParams(-1, dp(66));
        transportParams.setMargins(0, dp(17), 0, dp(14));
        body.addView(transport, transportParams);
        previous = control("|‹", "Previous song", 44);
        TextView rewind = control("−10", "Rewind 10 seconds", 44);
        play = control("▶", "Play music", 58);
        play.setTextColor(BG);
        play.setTextSize(29);
        play.setBackground(shape(GOLD, 50));
        TextView forward = control("+10", "Forward 10 seconds", 44);
        next = control("›|", "Next song", 44);
        for (TextView button : new TextView[]{previous, rewind, play, forward, next}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, button == play ? dp(62) : dp(52), 1);
            lp.setMargins(dp(3), 0, dp(3), 0);
            transport.addView(button, lp);
        }
        previous.setOnClickListener(v -> previousSong());
        rewind.setOnClickListener(v -> skip(-10_000));
        play.setOnClickListener(v -> toggle());
        forward.setOnClickListener(v -> skip(10_000));
        next.setOnClickListener(v -> nextSong());
        previous.setEnabled(false); next.setEnabled(false);
        play.setEnabled(false);
        TextView hint = label("Use the timeline to seek · Volume keys adjust sound", 11, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        body.addView(hint, new LinearLayout.LayoutParams(-1, -2));
    }

    private void playAt(int track) {
        if (destroyed || track < 0 || track >= uris.size()) return;
        index = track;
        prepared = false;
        seeking = false;
        releasePlayer();
        title.setText(cleanTitle(names.get(index)));
        caption.setText(uris.size() > 1 ? "Track " + (index + 1) + " of " + uris.size() + " · Your library" : "Playing from your library");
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

    private void previousSong() {
        if (prepared && player != null && player.getCurrentPosition() > 3_000) skip(-player.getCurrentPosition());
        else if (index > 0) playAt(index - 1);
    }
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
