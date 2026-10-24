package com.shorts.downloader;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.graphics.Matrix;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;

import java.io.IOException;

/**
 * TextureView-backed local video preview. Unlike SurfaceView, its pixels stay in the view
 * hierarchy, making it safer inside a scrolling/clipped editor layout on older Android phones.
 */
public final class StudioVideoPreview extends TextureView implements TextureView.SurfaceTextureListener {
    private Uri sourceUri;
    private Surface surface;
    private MediaPlayer player;
    private boolean surfaceReady;
    private boolean prepared;
    private boolean startWhenReady;
    private long pendingSeekMs;
    private long resumePositionMs;
    private int videoWidth;
    private int videoHeight;
    private MediaPlayer.OnPreparedListener preparedListener;
    private MediaPlayer.OnCompletionListener completionListener;
    private MediaPlayer.OnErrorListener errorListener;
    private Runnable firstFrameRenderedListener;
    private boolean firstFrameRendered;

    public StudioVideoPreview(Context context) {
        super(context);
        setSurfaceTextureListener(this);
        setOpaque(false);
        setFocusable(true);
        setContentDescription("Video preview");
    }

    public void setOnPreparedListener(MediaPlayer.OnPreparedListener listener) { preparedListener = listener; }
    public void setOnCompletionListener(MediaPlayer.OnCompletionListener listener) { completionListener = listener; }
    public void setOnErrorListener(MediaPlayer.OnErrorListener listener) { errorListener = listener; }
    public void setOnFirstFrameRenderedListener(Runnable listener) { firstFrameRenderedListener = listener; }

    public void setVideoURI(Uri uri) {
        sourceUri = uri;
        resumePositionMs = 0L;
        pendingSeekMs = 0L;
        startWhenReady = false;
        firstFrameRendered = false;
        releasePlayer();
        if (uri != null && surfaceReady) preparePlayer();
    }

    private void preparePlayer() {
        if (!surfaceReady || surface == null || sourceUri == null || player != null) return;
        try {
            MediaPlayer next = new MediaPlayer();
            player = next;
            prepared = false;
            next.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build());
            next.setSurface(surface);
            next.setOnPreparedListener(mp -> {
                if (player != mp) return;
                prepared = true;
                videoWidth = mp.getVideoWidth();
                videoHeight = mp.getVideoHeight();
                applyFitTransform();
                long seekTo = pendingSeekMs > 0L ? pendingSeekMs : resumePositionMs;
                if (seekTo > 0L) {
                    try { mp.seekTo((int)Math.min(Integer.MAX_VALUE, seekTo)); } catch (Exception ignored) { }
                }
                if (preparedListener != null) preparedListener.onPrepared(mp);
                if (startWhenReady) {
                    startWhenReady = false;
                    try { mp.start(); } catch (Exception ignored) { }
                }
            });
            next.setOnInfoListener((mp, what, extra) -> {
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) notifyFirstFrameRendered();
                return false;
            });
            next.setOnVideoSizeChangedListener((mp, width, height) -> {
                videoWidth = width;
                videoHeight = height;
                applyFitTransform();
            });
            next.setOnCompletionListener(mp -> {
                startWhenReady = false;
                if (completionListener != null) completionListener.onCompletion(mp);
            });
            next.setOnErrorListener((mp, what, extra) -> {
                prepared = false;
                startWhenReady = false;
                return errorListener != null && errorListener.onError(mp, what, extra);
            });
            next.setDataSource(getContext(), sourceUri);
            next.prepareAsync();
        } catch (IOException | RuntimeException e) {
            MediaPlayer failed = player;
            player = null;
            prepared = false;
            if (failed != null) try { failed.release(); } catch (Exception ignored) { }
            if (errorListener != null) errorListener.onError(null, MediaPlayer.MEDIA_ERROR_UNKNOWN, 0);
        }
    }

    public void start() {
        if (!prepared || player == null) { startWhenReady = true; return; }
        try { player.start(); } catch (IllegalStateException ignored) { }
    }

    public void pause() {
        startWhenReady = false;
        if (prepared && player != null) {
            try { if (player.isPlaying()) player.pause(); } catch (IllegalStateException ignored) { }
        }
    }

    public boolean isPlaying() {
        if (!prepared || player == null) return false;
        try { return player.isPlaying(); } catch (IllegalStateException ignored) { return false; }
    }

    public int getCurrentPosition() {
        if (!prepared || player == null) return (int)Math.min(Integer.MAX_VALUE, pendingSeekMs);
        try { return Math.max(0, player.getCurrentPosition()); } catch (IllegalStateException ignored) { return 0; }
    }

    public void seekTo(int positionMs) {
        pendingSeekMs = Math.max(0L, positionMs);
        if (prepared && player != null) {
            try { player.seekTo(positionMs); } catch (IllegalStateException ignored) { }
        }
    }

    public void stopPlayback() {
        startWhenReady = false;
        pendingSeekMs = 0L;
        resumePositionMs = 0L;
        releasePlayer();
    }

    private void releasePlayer() {
        MediaPlayer old = player;
        player = null;
        prepared = false;
        if (old != null) {
            try { old.setOnPreparedListener(null); old.setOnCompletionListener(null); old.setOnErrorListener(null); } catch (Exception ignored) { }
            try { old.stop(); } catch (Exception ignored) { }
            try { old.release(); } catch (Exception ignored) { }
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        surfaceReady = true;
        if (surface != null) try { surface.release(); } catch (Exception ignored) { }
        surface = new Surface(texture);
        preparePlayer();
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
        applyFitTransform();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        applyFitTransform();
    }

    private void applyFitTransform() {
        int viewWidth = getWidth();
        int viewHeight = getHeight();
        if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return;
        float scale = Math.min(viewWidth / (float) videoWidth, viewHeight / (float) videoHeight);
        float targetWidth = videoWidth * scale;
        float targetHeight = videoHeight * scale;
        float scaleX = targetWidth / viewWidth;
        float scaleY = targetHeight / viewHeight;
        Matrix matrix = new Matrix();
        matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f);
        setTransform(matrix);
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        if (prepared && player != null) {
            try { resumePositionMs = Math.max(0, player.getCurrentPosition()); } catch (Exception ignored) { }
        }
        releasePlayer();
        surfaceReady = false;
        if (surface != null) {
            try { surface.release(); } catch (Exception ignored) { }
            surface = null;
        }
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {
        // MEDIA_INFO_VIDEO_RENDERING_START is the preferred signal; this is a fallback for
        // devices that update the texture without forwarding that info code.
        if (prepared && player != null && player.isPlaying()) notifyFirstFrameRendered();
    }

    private void notifyFirstFrameRendered() {
        if (firstFrameRendered) return;
        firstFrameRendered = true;
        if (firstFrameRenderedListener != null) firstFrameRenderedListener.run();
    }
}
