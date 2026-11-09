package com.shorts.downloader;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Random;

/** Keeps local music playing when its Activity is no longer visible. No network service. */
public final class MusicPlaybackService extends Service {
    static final String ACTION_PLAY_QUEUE = "com.shorts.downloader.music.PLAY_QUEUE";
    static final String ACTION_TOGGLE = "com.shorts.downloader.music.TOGGLE";
    static final String ACTION_NEXT = "com.shorts.downloader.music.NEXT";
    static final String ACTION_PREVIOUS = "com.shorts.downloader.music.PREVIOUS";
    static final String ACTION_SEEK = "com.shorts.downloader.music.SEEK";
    static final String ACTION_MOVE = "com.shorts.downloader.music.MOVE";
    static final String ACTION_INDEX = "com.shorts.downloader.music.INDEX";
    static final String ACTION_SHUFFLE = "com.shorts.downloader.music.SHUFFLE";
    static final String ACTION_REPEAT = "com.shorts.downloader.music.REPEAT";
    static final String ACTION_SLEEP = "com.shorts.downloader.music.SLEEP";
    static final String ACTION_STOP = "com.shorts.downloader.music.STOP";
    static final String EXTRA_POSITION = "position";
    private static final String CHANNEL = "shorts_music_playback";
    private static final int NOTIFICATION_ID = 8701;

    static final class Snapshot {
        final ArrayList<String> titles;
        final ArrayList<String> uris;
        final int index;
        final boolean ready;
        final boolean playing;
        final boolean shuffle;
        final int repeat; // 0 off, 1 all, 2 one
        final int position;
        final int duration;
        final long sleepEndsAt;
        final int audioSessionId;
        Snapshot(ArrayList<String> titles, ArrayList<String> uris, int index, boolean ready, boolean playing,
                 boolean shuffle, int repeat, int position, int duration, long sleepEndsAt, int audioSessionId) {
            this.titles = titles; this.uris = uris; this.index = index; this.ready = ready; this.playing = playing;
            this.shuffle = shuffle; this.repeat = repeat; this.position = position;
            this.duration = duration; this.sleepEndsAt = sleepEndsAt;
            this.audioSessionId = audioSessionId;
        }
    }

    private static MusicPlaybackService current;
    private final ArrayList<String> uris = new ArrayList<>();
    private final ArrayList<String> names = new ArrayList<>();
    private final ArrayDeque<Integer> history = new ArrayDeque<>();
    private final HashSet<Integer> shuffledTracks = new HashSet<>();
    private final Random random = new Random();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private MediaSession session;
    private AudioManager audio;
    private final AudioManager.OnAudioFocusChangeListener focusListener = focus -> {
        if (focus <= 0) pause();
    };
    private boolean ready;
    private boolean shuffle;
    private int repeat;
    private int index;
    private long sleepEndsAt;
    private Runnable stopAtSleep;

    static Snapshot snapshot() {
        MusicPlaybackService service = current;
        if (service == null) return null;
        int position = 0, duration = 0;
        boolean playing = false;
        try {
            if (service.ready && service.player != null) {
                position = Math.max(0, service.player.getCurrentPosition());
                duration = Math.max(0, service.player.getDuration());
                playing = service.player.isPlaying();
            }
        } catch (IllegalStateException ignored) { }
        int audioSessionId = -1;
        try { if (service.player != null) audioSessionId = service.player.getAudioSessionId(); }
        catch (IllegalStateException ignored) { }
        return new Snapshot(new ArrayList<>(service.names), new ArrayList<>(service.uris), service.index, service.ready,
                playing, service.shuffle, service.repeat, position, duration, service.sleepEndsAt,
                audioSessionId);
    }

    @Override public void onCreate() {
        super.onCreate();
        current = this;
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Music playback", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Playback controls for your local music");
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) manager.createNotificationChannel(channel);
        }
        session = new MediaSession(this, "Shorts Music");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resume(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { next(); }
            @Override public void onSkipToPrevious() { previous(); }
            @Override public void onSeekTo(long position) { seekTo((int) position); }
            @Override public void onStop() { stopSelf(); }
        });
        session.setActive(true);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) { stopSelf(); return START_NOT_STICKY; }
        if (ACTION_PLAY_QUEUE.equals(action)) {
            // Android O+ requires the notification immediately when started as a foreground service.
            startForeground(NOTIFICATION_ID, notification());
            setQueue(intent);
        } else if (ACTION_TOGGLE.equals(action)) {
            if (isPlaying()) pause(); else resume();
        } else if (ACTION_NEXT.equals(action)) next();
        else if (ACTION_PREVIOUS.equals(action)) previous();
        else if (ACTION_INDEX.equals(action)) {
            int target = intent.getIntExtra("queueIndex", index);
            if (target >= 0 && target < uris.size()) {
                if (target != index) history.push(index);
                playAt(target);
            }
        } else if (ACTION_MOVE.equals(action)) {
            moveTrack(intent.getIntExtra("from", -1), intent.getIntExtra("to", -1));
        } else if (ACTION_SEEK.equals(action)) seekTo(intent.getIntExtra(EXTRA_POSITION, 0));
        else if (ACTION_SHUFFLE.equals(action)) {
            shuffle = !shuffle;
            shuffledTracks.clear();
            if (shuffle) shuffledTracks.add(index);
            updateNotification();
        }
        else if (ACTION_REPEAT.equals(action)) { repeat = (repeat + 1) % 3; updateNotification(); }
        else if (ACTION_SLEEP.equals(action)) setSleep(intent.getIntExtra("minutes", 0));
        return START_NOT_STICKY;
    }

    private void moveTrack(int from, int to) {
        if (from < 0 || to < 0 || from >= uris.size() || to >= uris.size() || from == to) return;
        String movedUri = uris.remove(from);
        String movedName = names.remove(from);
        uris.add(to, movedUri);
        names.add(to, movedName);
        if (index == from) index = to;
        else if (from < index && to >= index) index--;
        else if (from > index && to <= index) index++;
        history.clear();
        shuffledTracks.clear();
        updateNotification();
    }

    private void setQueue(Intent intent) {
        ArrayList<String> queue = intent.getStringArrayListExtra("queueUris");
        ArrayList<String> titles = intent.getStringArrayListExtra("queueNames");
        uris.clear(); names.clear(); history.clear(); shuffledTracks.clear();
        if (queue != null && titles != null && queue.size() == titles.size()) {
            for (int i = 0; i < queue.size() && i < 120; i++) {
                try {
                    Uri file = Uri.parse(queue.get(i));
                    if (!"content".equalsIgnoreCase(file.getScheme())) continue;
                    uris.add(file.toString()); names.add(titles.get(i));
                } catch (Exception ignored) { }
            }
        }
        if (uris.isEmpty() && intent.getData() != null) {
            uris.add(intent.getData().toString());
            names.add(intent.getStringExtra("displayName"));
        }
        if (uris.isEmpty()) { stopSelf(); return; }
        index = Math.max(0, Math.min(intent.getIntExtra("queueIndex", 0), uris.size() - 1));
        shuffle = false; repeat = 0;
        playAt(index);
    }

    private void playAt(int target) {
        if (target < 0 || target >= uris.size()) return;
        releasePlayer();
        ready = false;
        index = target;
        if (shuffle) shuffledTracks.add(index);
        updateNotification();
        try {
            final MediaPlayer next = new MediaPlayer();
            next.setWakeMode(getApplicationContext(), android.os.PowerManager.PARTIAL_WAKE_LOCK);
            player = next;
            next.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            next.setDataSource(this, Uri.parse(uris.get(index)));
            next.setOnPreparedListener(mp -> {
                if (mp != player) return;
                ready = true;
                requestFocus();
                mp.start();
                if (index < uris.size() && index < names.size())
                    MusicCollections.remember(this, uris.get(index), names.get(index));
                updateNotification();
            });
            next.setOnCompletionListener(mp -> {
                if (mp != player) return;
                if (repeat == 2) { mp.seekTo(0); mp.start(); updateNotification(); }
                else if (uris.size() > 1 && (shuffle || index + 1 < uris.size() || repeat == 1)) next();
                else { mp.seekTo(0); updateNotification(); }
            });
            next.setOnErrorListener((mp, what, extra) -> {
                if (mp == player) { ready = false; updateNotification(); }
                return true;
            });
            next.prepareAsync();
        } catch (Exception ignored) {
            releasePlayer(); updateNotification();
        }
    }

    private void next() {
        if (uris.isEmpty()) return;
        int target;
        if (shuffle && uris.size() > 1) {
            ArrayList<Integer> remaining = new ArrayList<>();
            for (int i = 0; i < uris.size(); i++) {
                if (i != index && !shuffledTracks.contains(i)) remaining.add(i);
            }
            if (remaining.isEmpty() && repeat == 1) {
                shuffledTracks.clear();
                shuffledTracks.add(index);
                for (int i = 0; i < uris.size(); i++) if (i != index) remaining.add(i);
            }
            if (remaining.isEmpty()) { updateNotification(); return; }
            target = remaining.get(random.nextInt(remaining.size()));
        } else target = index + 1;
        if (target >= uris.size()) { if (repeat == 1) target = 0; else return; }
        history.push(index);
        playAt(target);
    }
    private void previous() {
        if (!history.isEmpty()) { playAt(history.pop()); return; }
        if (index > 0) playAt(index - 1);
        else seekTo(0);
    }
    private void resume() { if (ready && player != null) { try { requestFocus(); player.start(); updateNotification(); } catch (Exception ignored) {} } }
    private void pause() { if (ready && player != null) { try { player.pause(); updateNotification(); } catch (Exception ignored) {} } }
    private void seekTo(int value) { if (ready && player != null) { try { player.seekTo(Math.max(0, Math.min(value, player.getDuration()))); updateNotification(); } catch (Exception ignored) {} } }
    private boolean isPlaying() { try { return ready && player != null && player.isPlaying(); } catch (Exception ignored) { return false; } }
    private void requestFocus() { if (audio != null) audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN); }

    private void setSleep(int minutes) {
        if (stopAtSleep != null) handler.removeCallbacks(stopAtSleep);
        sleepEndsAt = 0;
        if (minutes > 0) {
            sleepEndsAt = android.os.SystemClock.elapsedRealtime() + minutes * 60_000L;
            stopAtSleep = () -> { pause(); stopSelf(); };
            handler.postDelayed(stopAtSleep, minutes * 60_000L);
        }
        updateNotification();
    }

    private PendingIntent actionIntent(String action, int requestCode) {
        Intent intent = new Intent(this, MusicPlaybackService.class).setAction(action);
        return PendingIntent.getService(this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification() {
        String title = index >= 0 && index < names.size() ? names.get(index) : "Music";
        if (TextUtils.isEmpty(title)) title = "Music";
        boolean playing = isPlaying();
        Intent open = new Intent(this, MusicPlayerActivity.class)
                .setAction("com.shorts.downloader.music.OPEN")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent launch = PendingIntent.getActivity(this, 60, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(playing ? "Playing · Shorts Browser" : "Paused · Shorts Browser")
                .setContentIntent(launch)
                .setOnlyAlertOnce(true)
                .setOngoing(playing)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(android.R.drawable.ic_media_previous, "Previous", actionIntent(ACTION_PREVIOUS, 61))
                .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? "Pause" : "Play", actionIntent(ACTION_TOGGLE, 62))
                .addAction(android.R.drawable.ic_media_next, "Next", actionIntent(ACTION_NEXT, 63))
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop music", actionIntent(ACTION_STOP, 64))
                .setStyle(new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2).setMediaSession(session.getSessionToken()));
        return builder.build();
    }
    private void updateNotification() {
        if (session == null) return;
        boolean playing = isPlaying();
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO;
        int position = 0, duration = 0;
        try { if (ready && player != null) { position = player.getCurrentPosition(); duration = player.getDuration(); } }
        catch (Exception ignored) {}
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions).setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        position, playing ? 1f : 0f).build());
        String title = names.isEmpty() ? "Music" : names.get(index);
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title == null ? "Music" : title)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, Math.max(0, duration)).build());
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIFICATION_ID, notification());
    }
    private void releasePlayer() {
        ready = false;
        if (player != null) { try { player.reset(); } catch (Exception ignored) {} player.release(); player = null; }
    }
    @Override public void onDestroy() {
        if (stopAtSleep != null) handler.removeCallbacks(stopAtSleep);
        releasePlayer();
        if (session != null) { session.setActive(false); session.release(); session = null; }
        if (audio != null) audio.abandonAudioFocus(focusListener);
        current = null;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
