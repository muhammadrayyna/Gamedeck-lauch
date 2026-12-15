package app.gamedeck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.InputStream;
import java.util.Calendar;

/**
 * Latar kamar yang mengikuti jam HP: pagi, siang, sore, malam.
 * Pergantian memudar pelan selama sekitar satu jam di sekitar batas waktu.
 * Gambar diisi penuh ke layar (cover), bagian atas dipotong lebih banyak daripada lantai.
 */
final class RoomBg extends View {
    private static final String[] NAMES = {"pagi", "siang", "sore", "malam"};
    // batas waktu (menit sejak 00:00): malam->pagi, pagi->siang, siang->sore, sore->malam
    private static final int[] EDGE = {300, 600, 900, 1110};
    private static final int[] FROM = {3, 0, 1, 2};
    private static final int[] TO = {0, 1, 2, 3};
    private static final int HALF = 30; // menit memudar di tiap sisi batas

    private final Bitmap[] bm = new Bitmap[4];
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint scrim = new Paint();
    private final Paint fade = new Paint();
    private final Handler hd = new Handler(Looper.getMainLooper());
    private int a = 3, b = 3;
    private float mix = 0f;
    private boolean on;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            hd.postDelayed(this, 60000);
        }
    };

    RoomBg(Context c) {
        super(c);
        scrim.setColor(0x26000000);
        setBackgroundColor(0xFF0B0D18);
    }

    private void update() {
        Calendar cal = Calendar.getInstance();
        int m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        int cur = m < EDGE[0] ? 3 : m < EDGE[1] ? 0 : m < EDGE[2] ? 1 : m < EDGE[3] ? 2 : 3;
        a = cur; b = cur; mix = 0f;
        for (int i = 0; i < EDGE.length; i++) {
            if (Math.abs(m - EDGE[i]) <= HALF) {
                a = FROM[i]; b = TO[i];
                mix = (m - EDGE[i] + HALF) / (2f * HALF);
                break;
            }
        }
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        on = true;
        final android.content.res.AssetManager am = getContext().getAssets();
        new Thread(() -> {
            for (int i = 0; i < 4 && on; i++) {
                try (InputStream is = am.open("room/" + NAMES[i] + ".jpg")) {
                    final Bitmap x = BitmapFactory.decodeStream(is);
                    final int k = i;
                    hd.post(() -> { bm[k] = x; invalidate(); });
                } catch (Exception ignored) { }
            }
        }).start();
        update();
        hd.postDelayed(tick, 60000);
    }

    @Override
    protected void onDetachedFromWindow() {
        on = false;
        hd.removeCallbacksAndMessages(null);
        for (int i = 0; i < 4; i++) bm[i] = null;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        fade.setShader(new LinearGradient(0, h * 0.5f, 0, h, 0x00000000, 0x77000000, Shader.TileMode.CLAMP));
    }

    private void draw(Canvas cv, Bitmap x, int alpha) {
        int w = getWidth(), h = getHeight();
        float s = Math.max(w / (float) x.getWidth(), h / (float) x.getHeight());
        float dx = (w - x.getWidth() * s) / 2f;
        float dy = (h - x.getHeight() * s) * 0.6f; // lebih banyak atap terpotong, lantai tetap terlihat
        cv.save();
        cv.translate(dx, dy);
        cv.scale(s, s);
        p.setAlpha(alpha);
        cv.drawBitmap(x, 0, 0, p);
        cv.restore();
    }

    @Override
    protected void onDraw(Canvas cv) {
        Bitmap x = bm[a], y = bm[b];
        if (x == null && y == null) return;
        if (x == null) { x = y; }
        draw(cv, x, 255);
        if (y != null && b != a && mix > 0f) draw(cv, y, Math.round(mix * 255));
        // peredam supaya teks tetap terbaca di kamar yang terang
        cv.drawRect(0, 0, getWidth(), getHeight(), scrim);
        cv.drawRect(0, 0, getWidth(), getHeight(), fade);
    }
}
