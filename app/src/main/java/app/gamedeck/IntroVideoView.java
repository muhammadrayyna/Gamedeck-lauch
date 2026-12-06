package app.gamedeck;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;

/** Memutar video dari res/raw memenuhi seluruh layar (dipotong di tepi, tanpa pita hitam). */
public class IntroVideoView extends TextureView implements TextureView.SurfaceTextureListener {
    private final int raw;
    private final Runnable done;
    private MediaPlayer mp;
    private Surface surface;
    private int vw, vh;

    public IntroVideoView(Context c, int rawId, Runnable onDone) {
        super(c);
        raw = rawId;
        done = onDone;
        setSurfaceTextureListener(this);
    }

    private void crop() {
        int w = getWidth();
        int h = getHeight();
        if (vw == 0 || vh == 0 || w == 0 || h == 0) return;
        float va = vw / (float) vh;
        float ra = w / (float) h;
        float sx = 1f;
        float sy = 1f;
        if (ra > va) sy = ra / va;
        else sx = va / ra;
        Matrix m = new Matrix();
        m.setScale(sx, sy, w / 2f, h / 2f);
        setTransform(m);
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        try {
            mp = new MediaPlayer();
            AssetFileDescriptor fd = getResources().openRawResourceFd(raw);
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            surface = new Surface(st);
            mp.setSurface(surface);
            mp.setVolume(0f, 0f);
            mp.setOnVideoSizeChangedListener((m, a, b) -> {
                vw = a;
                vh = b;
                crop();
            });
            mp.setOnPreparedListener(m -> {
                vw = m.getVideoWidth();
                vh = m.getVideoHeight();
                crop();
                m.start();
            });
            mp.setOnCompletionListener(m -> done.run());
            mp.setOnErrorListener((m, a, b) -> {
                done.run();
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            done.run();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        crop();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        release();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture st) {
    }

    public void release() {
        try {
            if (mp != null) {
                mp.release();
                mp = null;
            }
            if (surface != null) {
                surface.release();
                surface = null;
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }
}
