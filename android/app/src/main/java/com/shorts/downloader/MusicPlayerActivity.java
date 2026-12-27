package com.shorts.downloader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.media.audiofx.AudioEffect;
import android.widget.ImageView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.Locale;

/** UI for local music, with playback owned by MusicPlaybackService while the app is backgrounded. */
public final class MusicPlayerActivity extends EdgeToEdgeActivity {
    private static final int BG = Color.rgb(15, 17, 21);
    private static final int INK = Color.rgb(245, 247, 250);
    private static final int MUTED = Color.rgb(167, 176, 188);
    private static final int GOLD = Color.rgb(212, 168, 79);
    private static final int SURFACE = Color.rgb(34, 40, 51);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean closed;
    private boolean seeking;
    private boolean startedByThisScreen;
    private SeekBar timeline;
    private TextView elapsed;
    private TextView total;
    private TextView title;
    private TextView caption;
    private TextView play;
    private TextView previous;
    private TextView next;
    private TextView shuffle;
    private TextView repeat;
    private TextView sleep;
    private TextView favorite;
    private ImageView coverImage;
    private TextView coverNote;
    private final ExecutorService artWorker = Executors.newSingleThreadExecutor();
    private int artRequest;
    private int shownIndex = -1;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (closed) return;
            updateFromService();
            handler.postDelayed(this, 450);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        buildLayout();
        startProvidedTrack(getIntent());
        handler.post(ticker);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 67);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        startProvidedTrack(intent);
        updateFromService();
    }

    private void startProvidedTrack(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        ArrayList<String> queue = intent.getStringArrayListExtra("queueUris");
        ArrayList<String> names = intent.getStringArrayListExtra("queueNames");
        Intent service = new Intent(this, MusicPlaybackService.class)
                .setAction(MusicPlaybackService.ACTION_PLAY_QUEUE)
                .setData(intent.getData());
        service.putExtra("displayName", intent.getStringExtra("displayName"));
        service.putExtra("queueIndex", intent.getIntExtra("queueIndex", 0));
        if (queue != null && names != null && queue.size() == names.size()) {
            service.putStringArrayListExtra("queueUris", queue);
            service.putStringArrayListExtra("queueNames", names);
        }
        try {
            ClipData grants = ClipData.newRawUri("Audio", intent.getData());
            if (queue != null) for (String uri : queue) {
                Uri item = Uri.parse(uri);
                if ("content".equalsIgnoreCase(item.getScheme())) grants.addItem(new ClipData.Item(item));
            }
            service.setClipData(grants);
            service.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            startedByThisScreen = true;
        } catch (Exception e) { toast("Music could not start. Check file access and try again."); }
    }

    private void send(String action) {
        try {
            startService(new Intent(this, MusicPlaybackService.class).setAction(action));
        } catch (Exception e) { toast("Music controls aren't available yet."); }
    }
    private void sendWithInt(String action, String field, int value) {
        try { startService(new Intent(this, MusicPlaybackService.class).setAction(action).putExtra(field, value)); }
        catch (Exception e) { toast("Music controls aren't available yet."); }
    }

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
        back.setOnClickListener(v -> { haptic(v); finish(); });
        TextView heading = label("Now playing", 18, INK, true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0, -2, 1);
        headingParams.setMargins(dp(14), 0, 0, 0);
        toolbar.addView(heading, headingParams);
        screen.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));
        android.content.res.Configuration window = getResources().getConfiguration();
        boolean wide = window.screenWidthDp >= 640;
        LinearLayout player = new LinearLayout(this);
        player.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        player.setGravity(Gravity.CENTER);
        screen.addView(player, new LinearLayout.LayoutParams(-1, 0, 1f));

        ScrollView coverScroll = new ScrollView(this);
        coverScroll.setFillViewport(true);
        coverScroll.setVerticalScrollBarEnabled(false);
        player.addView(coverScroll, wide ? new LinearLayout.LayoutParams(0, -1, .85f)
                : new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout coverColumn = new LinearLayout(this);
        coverColumn.setOrientation(LinearLayout.VERTICAL);
        coverColumn.setGravity(Gravity.CENTER);
        coverColumn.setPadding(dp(24), dp(10), dp(24), dp(10));
        coverScroll.addView(coverColumn, new ScrollView.LayoutParams(-1, -1));

        FrameLayout cover = new FrameLayout(this);
        GradientDrawable artBackground = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(247, 210, 119), Color.rgb(197, 145, 43)});
        artBackground.setCornerRadius(dp(28));
        cover.setBackground(artBackground);
        cover.setClipToOutline(true);
        cover.setContentDescription("Album art. Swipe left for next song, right for previous song.");
        cover.setClickable(true);
        TextView note = label("♫", 72, Color.rgb(22, 23, 31), true);
        note.setGravity(Gravity.CENTER);
        cover.addView(note, new FrameLayout.LayoutParams(-1, -1));
        coverNote = note;
        coverImage = new ImageView(this);
        coverImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(coverImage, new FrameLayout.LayoutParams(-1, -1));
        int w = dp(window.screenWidthDp), h = dp(window.screenHeightDp);
        int art = Math.min(dp(380), Math.min(Math.round(w * (wide ? .36f : .68f)),
                Math.max(dp(112), Math.round(h * (wide ? .44f : .30f)))));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(art, art);
        cp.setMargins(0, dp(8), 0, dp(24));
        coverColumn.addView(cover, cp);
        installCoverSwipe(cover);

        title = label("Ready to play", 21, INK, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        coverColumn.addView(title, new LinearLayout.LayoutParams(-1, -2));
        caption = label("Local music", 12, MUTED, false);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, dp(28));
        captionParams.topMargin = dp(6);
        coverColumn.addView(caption, captionParams);

        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.VERTICAL);
        dock.setPadding(dp(16), dp(12), dp(16), dp(13));
        GradientDrawable dockBackground = shape(Color.rgb(18, 22, 31), 24);
        dock.setBackground(dockBackground);
        if (wide) {
            ScrollView controlScroll = new ScrollView(this);
            controlScroll.addView(dock);
            player.addView(controlScroll, new LinearLayout.LayoutParams(0, -2, 1f));
        } else if (window.screenHeightDp < 500 || window.fontScale > 1.4f) {
            coverColumn.addView(dock, new LinearLayout.LayoutParams(-1, -2));
            coverColumn.setPadding(dp(4), 0, dp(4), dp(8));
        } else player.addView(dock, new LinearLayout.LayoutParams(-1, -2));

        timeline = new SeekBar(this);
        timeline.setContentDescription("Music timeline");
        timeline.setProgressTintList(ColorStateList.valueOf(GOLD));
        timeline.setThumbTintList(ColorStateList.valueOf(GOLD));
        timeline.setProgressBackgroundTintList(ColorStateList.valueOf(Color.rgb(74, 81, 97)));
        timeline.setContentDescription("Seek in track");
        dock.addView(timeline, new LinearLayout.LayoutParams(-1, dp(48)));
        timeline.setEnabled(false);
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { seeking = true; }
            @Override public void onProgressChanged(SeekBar bar, int amount, boolean user) { if (user) elapsed.setText(clock(amount)); }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                sendWithInt(MusicPlaybackService.ACTION_SEEK, MusicPlaybackService.EXTRA_POSITION, bar.getProgress());
                seeking = false;
            }
        });
        LinearLayout times = new LinearLayout(this);
        elapsed = label("0:00", 12, MUTED, false);
        total = label("0:00", 12, MUTED, false);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(total);
        elapsed.setFontFeatureSettings("tnum");
        total.setFontFeatureSettings("tnum");
        dock.addView(times, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout transport = new LinearLayout(this);
        transport.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(64));
        rowParams.topMargin = dp(7);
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
            int height = button == play ? 62 : 50;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(height), button == play ? 1.2f : 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            transport.addView(button, lp);
        }
        previous.setOnClickListener(v -> { send(MusicPlaybackService.ACTION_PREVIOUS); haptic(v); });
        rewind.setOnClickListener(v -> { skip(-10_000); haptic(v); });
        play.setOnClickListener(v -> { send(MusicPlaybackService.ACTION_TOGGLE); haptic(v); });
        forward.setOnClickListener(v -> { skip(10_000); haptic(v); });
        next.setOnClickListener(v -> { send(MusicPlaybackService.ACTION_NEXT); haptic(v); });

        LinearLayout utilities = new LinearLayout(this);
        utilities.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams utilitiesParams = new LinearLayout.LayoutParams(-1, -2);
        utilitiesParams.topMargin = dp(12);
        dock.addView(utilities, utilitiesParams);
        shuffle = control("Shuffle", "Toggle shuffle", 48);
        repeat = control("Repeat off", "Cycle repeat mode", 48);
        TextView queue = control("Queue", "Open music queue", 48);
        TextView extra = control("More ···", "More music actions", 48);
        for (TextView button : new TextView[]{shuffle, repeat, queue, extra}) {
            button.setTextSize(12);
            button.setMinHeight(dp(48));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            utilities.addView(button, lp);
        }
        shuffle.setOnClickListener(v -> { send(MusicPlaybackService.ACTION_SHUFFLE); haptic(v); });
        repeat.setOnClickListener(v -> { send(MusicPlaybackService.ACTION_REPEAT); haptic(v); });
        queue.setOnClickListener(v -> { haptic(v); showQueue(); });
        extra.setOnClickListener(v -> { haptic(v); showMusicActions(); });
    }

    private void showMusicActions() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        boolean loved = state != null && state.index >= 0 && state.index < state.uris.size()
                && MusicCollections.favourite(this, state.uris.get(state.index));
        String[] options = {loved ? "♥ Remove from favourites" : "♡ Add to favourites",
                "Save current queue", "Saved playlists", "Sleep timer", "Device equalizer", "Stop music"};
        new AlertDialog.Builder(this).setTitle("Music tools")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: toggleFavorite(); break;
                        case 1: promptSavePlaylist(); break;
                        case 2: showPlaylists(); break;
                        case 3: showTimer(); break;
                        case 4: showEqualizer(); break;
                        case 5:
                            stopService(new Intent(this, MusicPlaybackService.class));
                            finish();
                            break;
                        default: break;
                    }
                }).setNegativeButton("Close", null).show();
    }

    private void installCoverSwipe(View cover) {
        final float[] x = {0}, y = {0};
        cover.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: x[0] = event.getX(); y[0] = event.getY(); return true;
                case MotionEvent.ACTION_UP:
                    float dx = event.getX() - x[0], dy = event.getY() - y[0];
                    if (Math.abs(dx) >= dp(55) && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                        send(dx < 0 ? MusicPlaybackService.ACTION_NEXT : MusicPlaybackService.ACTION_PREVIOUS);
                        haptic(v);
                    } else if (Math.abs(dx) < dp(16) && Math.abs(dy) < dp(16)) v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL: return true;
                default: return true;
            }
        });
        cover.setOnClickListener(v -> send(MusicPlaybackService.ACTION_TOGGLE));
    }

    private void skip(int amount) {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null || !state.ready) return;
        int position = PlaybackMath.seek(state.position, amount, state.duration);
        sendWithInt(MusicPlaybackService.ACTION_SEEK, MusicPlaybackService.EXTRA_POSITION, position);
    }

    private void showQueue() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null || state.titles.isEmpty()) { toast("Nothing in the queue yet."); return; }
        final AlertDialog dialog = new AlertDialog.Builder(this).create();
        ScrollView scrolling = new ScrollView(this);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(14), dp(12), dp(14), dp(12));
        scrolling.addView(rows);
        TextView instruction = label("Tap a song to play · swipe up/down to change order", 12, MUTED, false);
        instruction.setPadding(dp(8), dp(10), dp(8), dp(14));
        rows.addView(instruction);
        for (int i = 0; i < state.titles.size(); i++) {
            final int from = i;
            TextView row = control((i == state.index ? "▶  " : "≡  ") + cleanTitle(state.titles.get(i)),
                    "Track " + (i + 1) + ". Swipe vertically to reorder", 48);
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
            row.setTextSize(14);
            row.setPadding(dp(16), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
            lp.bottomMargin = dp(6);
            rows.addView(row, lp);
            final float[] downY = {0};
            row.setOnTouchListener((view, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY[0] = event.getY();
                        view.getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case MotionEvent.ACTION_MOVE: return true;
                    case MotionEvent.ACTION_UP:
                        float move = event.getY() - downY[0];
                        if (Math.abs(move) > dp(24)) {
                            int slots = Math.max(1, Math.round(Math.abs(move) / dp(54)));
                            int target = Math.max(0, Math.min(state.titles.size() - 1, from + (move < 0 ? -slots : slots)));
                            Intent command = new Intent(this, MusicPlaybackService.class).setAction(MusicPlaybackService.ACTION_MOVE);
                            command.putExtra("from", from); command.putExtra("to", target);
                            startService(command);
                            dialog.dismiss();
                            handler.postDelayed(this::showQueue, 220);
                        } else {
                            sendWithInt(MusicPlaybackService.ACTION_INDEX, "queueIndex", from);
                            dialog.dismiss();
                        }
                        haptic(view);
                        return true;
                    case MotionEvent.ACTION_CANCEL: return true;
                }
                return false;
            });
        }
        dialog.setTitle("Up next · " + state.titles.size() + " tracks");
        dialog.setView(scrolling);
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "Done", (d, w) -> {});
        dialog.show();
    }
    private void toggleFavorite() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null || state.index >= state.uris.size()) return;
        boolean added = MusicCollections.toggleFavourite(this,
                state.uris.get(state.index), state.titles.get(state.index));
        toast(added ? "Added to favourites" : "Removed from favourites");
        updateFromService();
    }

    private void promptSavePlaylist() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null || state.uris.isEmpty()) { toast("No songs to save."); return; }
        EditText name = new EditText(this);
        name.setSingleLine(true); name.setHint("Playlist name");
        name.setText("My playlist");
        new AlertDialog.Builder(this).setTitle("Save playlist").setView(name)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    MusicCollections.savePlaylist(this, name.getText().toString(), state.uris, state.titles);
                    toast("Playlist saved on this device.");
                }).show();
    }

    private void showEqualizer() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null || !state.ready || state.audioSessionId <= 0) {
            toast("Start a song to open audio settings."); return;
        }
        try {
            Intent audio = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
            audio.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, state.audioSessionId);
            audio.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
            audio.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
            startActivityForResult(audio, 341);
        } catch (Exception e) { toast("This device has no built-in equalizer panel."); }
    }

    private void showPlaylists() {
        ArrayList<MusicCollections.Playlist> saved = MusicCollections.playlists(this);
        if (saved.isEmpty()) { toast("No saved playlists yet."); return; }
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(10), dp(14), dp(10));
        EditText search = new EditText(this);
        search.setSingleLine(true); search.setHint("Find playlist"); search.setTextSize(14);
        panel.addView(search, new LinearLayout.LayoutParams(-1, dp(50)));
        ScrollView scroll = new ScrollView(this);
        LinearLayout items = new LinearLayout(this); items.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(items);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, dp(280)));
        Runnable render = () -> {
            items.removeAllViews();
            String filter = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (MusicCollections.Playlist playlist : saved) {
                if (!playlist.name.toLowerCase(Locale.ROOT).contains(filter)) continue;
                TextView entry = control(playlist.name + " · " + playlist.tracks.size() + " songs", "Play playlist", 48);
                entry.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
                entry.setPadding(dp(12), 0, dp(12), 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
                lp.bottomMargin = dp(7);
                items.addView(entry, lp);
                entry.setOnClickListener(v -> {
                    ArrayList<String> uris = new ArrayList<>(), titles = new ArrayList<>();
                    for (MusicCollections.Track track : playlist.tracks) {
                        uris.add(track.uri); titles.add(track.title);
                    }
                    dialog.dismiss(); playCollection(uris, titles);
                });
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
        render.run();
        dialog.setTitle("Saved playlists");
        dialog.setView(panel);
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "Close", (d, w) -> {});
        dialog.show();
    }

    private void playCollection(ArrayList<String> uris, ArrayList<String> names) {
        if (uris.isEmpty()) return;
        Intent intent = new Intent(this, MusicPlayerActivity.class);
        intent.setData(Uri.parse(uris.get(0)));
        intent.putExtra("displayName", names.get(0));
        intent.putStringArrayListExtra("queueUris", uris);
        intent.putStringArrayListExtra("queueNames", names);
        intent.putExtra("queueIndex", 0);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        onNewIntent(intent);
    }

    private void showTimer() {
        String[] labels = {"Off", "15 minutes", "30 minutes", "60 minutes"};
        int[] minutes = {0, 15, 30, 60};
        new AlertDialog.Builder(this).setTitle("Sleep timer")
                .setItems(labels, (dialog, which) -> sendWithInt(MusicPlaybackService.ACTION_SLEEP, "minutes", minutes[which]))
                .setNegativeButton("Cancel", null).show();
    }

    private void updateFromService() {
        MusicPlaybackService.Snapshot state = MusicPlaybackService.snapshot();
        if (state == null || state.titles.isEmpty()) {
            if (startedByThisScreen) caption.setText("Music stopped");
            timeline.setEnabled(false); play.setEnabled(false);
            return;
        }
        if (state.index != shownIndex) {
            shownIndex = state.index;
            title.setText(cleanTitle(state.titles.get(state.index)));
            caption.setText("Track " + (state.index + 1) + " of " + state.titles.size());
            if (state.index < state.uris.size()) loadCoverAndArtist(state.uris.get(state.index), shownIndex);
        }
        if (!seeking) {
            timeline.setMax(Math.max(1, state.duration));
            timeline.setProgress(Math.min(state.position, timeline.getMax()));
            elapsed.setText(clock(state.position));
        }
        total.setText(clock(state.duration));
        timeline.setEnabled(state.ready);
        play.setEnabled(state.ready);
        play.setText(state.playing ? "Ⅱ" : "▶");
        play.setContentDescription(state.playing ? "Pause music" : "Play music");
        previous.setAlpha(state.index > 0 || state.position > 0 ? 1f : .5f);
        next.setAlpha(state.titles.size() > 1 ? 1f : .5f);
        shuffle.setTextColor(state.shuffle ? GOLD : INK);
        repeat.setText(state.repeat == 2 ? "Repeat 1" : state.repeat == 1 ? "Repeat all" : "Repeat off");
        repeat.setTextColor(state.repeat > 0 ? GOLD : INK);
        if (sleep != null) sleep.setText(state.sleepEndsAt > SystemClock.elapsedRealtime() ? "Timer on" : "Timer");
        if (sleep != null) sleep.setTextColor(state.sleepEndsAt > SystemClock.elapsedRealtime() ? GOLD : INK);
        if (favorite != null && state.index < state.uris.size()) {
            boolean loved = MusicCollections.favourite(this, state.uris.get(state.index));
            favorite.setText(loved ? "♥ Favourite" : "♡ Favourite");
            favorite.setTextColor(loved ? GOLD : INK);
        }
    }

    /** Uses the same bounded artwork cache as Library and Downloads. Artist text is separate. */
    private void loadCoverAndArtist(String uriText, int forIndex) {
        final int request = ++artRequest;
        coverImage.setImageDrawable(null);
        coverNote.setVisibility(View.VISIBLE); // remains behind the image when no embedded art exists
        MediaPreviewCache.bind(this, coverImage, Uri.parse(uriText), "audio", 0, 0);
        artWorker.execute(() -> {
            String artist = "";
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, Uri.parse(uriText));
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            } catch (Exception ignored) { }
            finally { try { retriever.release(); } catch (Exception ignored) {} }
            final String by = artist;
            runOnUiThread(() -> {
                if (closed || request != artRequest || forIndex != shownIndex) return;
                if (by != null && !by.trim().isEmpty()) caption.setText(by.trim());
            });
        });
    }

    private static String cleanTitle(String original) {
        if (original == null || original.trim().isEmpty()) return "Untitled track";
        String result = original.replaceFirst("(?i)\\.(mp3|m4a|aac|wav|ogg|opus|flac|amr)$", "")
                .replace('_', ' ').replaceAll("\\s+", " ").trim();
        if (result.matches("(?i)AUD[- ]?[0-9]{8}[- ]?WA[0-9]+")) return "Audio recording";
        return result.isEmpty() ? "Untitled track" : result;
    }
    private TextView label(String text, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private TextView control(String text, String description, int minDp) {
        TextView view = label(text, 19, INK, true);
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(description);
        view.setBackground(shape(SURFACE, 16));
        view.setMinWidth(dp(minDp));
        view.setFocusable(true); view.setClickable(true);
        return view;
    }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(radius)); return shape;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private static String clock(int ms) {
        int seconds = Math.max(0, ms) / 1000;
        if (seconds >= 3600) return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60);
    }
    private void haptic(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    @Override protected void onDestroy() {
        artRequest++;
        artWorker.shutdownNow();
        closed = true;
        handler.removeCallbacksAndMessages(null);
        // The service owns the MediaPlayer, so leaving this screen does not stop music.
        super.onDestroy();
    }
}
