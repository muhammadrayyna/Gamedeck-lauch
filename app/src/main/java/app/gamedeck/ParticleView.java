package app.gamedeck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Shader;
import android.graphics.Paint;
import android.view.View;

import java.util.Random;

/** Titik cahaya yang melayang pelan, di atas wallpaper. */
public class ParticleView extends View {
    private static final int N = 38;
    private final float[] x = new float[N], y = new float[N], r = new float[N], v = new float[N],
            ph = new float[N], a = new float[N];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random(5);
    private int color = 0xFFFFFFFF;
    private final Paint texPaint = new Paint();
    private boolean hasTex;
    private long last;
    private boolean ready;

    public ParticleView(Context c) {
        super(c);
        setWillNotDraw(false);
    }

    public void setTexture(Bitmap b) {
        if (b == null) return;
        texPaint.setShader(new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        hasTex = true;
    }

    public void setColor(int c) {
        color = c;
    }

    private void init(int w, int h) {
        for (int i = 0; i < N; i++) spawn(i, w, h, true);
        ready = true;
    }

    private void spawn(int i, int w, int h, boolean anywhere) {
        x[i] = rnd.nextFloat() * w;
        y[i] = anywhere ? rnd.nextFloat() * h : h + 20;
        r[i] = 1.5f + rnd.nextFloat() * 3.5f;
        v[i] = 12f + rnd.nextFloat() * 28f;
        ph[i] = rnd.nextFloat() * 6.28f;
        a[i] = 0.25f + rnd.nextFloat() * 0.55f;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        if (Cool.level() >= 1) { last = 0; return; }
        if (!ready) init(w, h);
        if (hasTex) c.drawRect(0, 0, w, h, texPaint);
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < N; i++) {
            y[i] -= v[i] * d * dt;
            ph[i] += dt * 0.8f;
            if (y[i] < -20) spawn(i, w, h, false);
            float fade = Math.min(1f, Math.min(y[i] + 20, h - y[i]) / (h * 0.25f));
            paint.setColor(color);
            paint.setAlpha((int) (255 * a[i] * Math.max(0f, fade) * (0.7f + 0.3f * (float) Math.sin(ph[i] * 2))));
            c.drawCircle(x[i] + (float) Math.sin(ph[i]) * 14 * d, y[i], r[i] * d * 0.6f, paint);
        }
        postInvalidateOnAnimation();
    }

    private final Runnable coolCb = this::invalidate;

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Cool.listen(coolCb);
    }

    @Override
    protected void onDetachedFromWindow() {
        Cool.unlisten(coolCb);
        super.onDetachedFromWindow();
    }
}
