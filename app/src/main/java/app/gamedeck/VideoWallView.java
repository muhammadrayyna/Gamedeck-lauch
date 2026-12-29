package app.gamedeck;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;

/** wallpaper video: diputar berulang tanpa suara, memenuhi layar (potong tepi), berhenti saat layar mati */
final class VideoWallView extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final TextureView tv;
    private final File file;
    private MediaPlayer mp;
    private Surface surface;
    private int vw, vh;
    private boolean prepared, wantPlay = true;
    private float vol = 0f;

    /** volume 0..1; bawaan bisu */
    void setVolume(float v) {
        vol = Math.max(0f, Math.min(1f, v));
        try { if (mp != null) mp.setVolume(vol, vol); } catch (Exception ignored) { }
    }

    VideoWallView(Context c, File f) {
        super(c);
        file = f;
        setBackgroundColor(0xFF000000);
        tv = new TextureView(c);
        tv.setSurfaceTextureListener(this);
        addView(tv, new LayoutParams(-1, -1));
    }

    private void start(SurfaceTexture st) {
        release();
        try {
            surface = new Surface(st);
            mp = new MediaPlayer();
            mp.setDataSource(file.getAbsolutePath());
            mp.setSurface(surface);
            mp.setLooping(true);
            mp.setVolume(vol, vol);
            mp.setOnVideoSizeChangedListener((m, w, h) -> { vw = w; vh = h; fit(); });
            mp.setOnPreparedListener(m -> {
                prepared = true;
                vw = m.getVideoWidth();
                vh = m.getVideoHeight();
                fit();
                if (wantPlay) m.start();
                if (Cool.level() > 0) postDelayed(this::applyPlay, 300);
            });
            mp.setOnErrorListener((m, w, e) -> true);
            mp.prepareAsync();
        } catch (Exception e) {
            release();
        }
    }

    private void fit() {
        int w = tv.getWidth(), h = tv.getHeight();
        if (w <= 0 || h <= 0 || vw <= 0 || vh <= 0) return;
        float k = Math.max((float) w / vw, (float) h / vh);
        Matrix m = new Matrix();
        m.setScale(vw * k / w, vh * k / h, w / 2f, h / 2f);
        tv.setTransform(m);
    }

    private void release() {
        prepared = false;
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        if (surface != null) { surface.release(); surface = null; }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { start(st); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { fit(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { release(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    /** diputar hanya bila terlihat dan Mode Adem mati; selain itu berhenti di bingkai terakhir */
    private void applyPlay() {
        try {
            if (mp == null || !prepared) return;
            if (wantPlay && Cool.level() == 0) { if (!mp.isPlaying()) mp.start(); }
            else if (mp.isPlaying()) mp.pause();
        } catch (Exception ignored) { }
    }

    private final Runnable coolCb = this::applyPlay;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Cool.listen(coolCb);
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        wantPlay = v == View.VISIBLE;
        applyPlay();
    }

    @Override
    protected void onDetachedFromWindow() {
        Cool.unlisten(coolCb);
        release();
        super.onDetachedFromWindow();
    }
}
