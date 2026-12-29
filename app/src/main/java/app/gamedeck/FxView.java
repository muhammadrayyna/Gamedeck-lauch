package app.gamedeck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/**
 * Latar animasi: 1 gelombang, 2 piksel, 3 hujan, 4 blok, 5 glitch, 6 grid.
 * Digambar langsung dengan Canvas supaya ringan dan tidak butuh WebView.
 */
public class FxView extends View {
    private int mode;
    private int c1 = 0xFFFF2D4A;
    private int c2 = 0xFFFF7A5B;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random rnd = new Random(7);
    private long last;
    private float time;
    private final float density;

    // piksel
    private float[] cells;
    private int cols, rows, cell;
    // hujan
    private float[] rx, ry, rs, rl;
    // blok
    private float[] bx, by, bw, bh, bs, ba;
    // glitch
    private float gNext;
    private final float[] gy = new float[6], gh = new float[6], gs = new float[6], gl = new float[6];

    public FxView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void config(int mode, int a, int b) {
        this.mode = mode;
        c1 = a;
        c2 = b;
        cells = null;
        rx = null;
        bx = null;
        invalidate();
    }

    private int al(int color, float a) {
        return (color & 0x00FFFFFF) | (((int) (Math.max(0f, Math.min(1f, a)) * 255)) << 24);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cells = null;
        rx = null;
        bx = null;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0 || mode == 0) return;
        int cl = Cool.level();
        if (cl >= 2) { last = 0; return; }
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.08f, (now - last) / 1e9f);
        last = now;
        time += dt;
        switch (mode) {
            case 1: waves(c, w, h); break;
            case 2: pixels(c, w, h, dt); break;
            case 3: rain(c, w, h, dt); break;
            case 4: blocks(c, w, h, dt); break;
            case 5: glitch(c, w, h, dt); break;
            case 6: grid(c, w, h); break;
            default: break;
        }
        if (cl == 1) postInvalidateDelayed(66);
        else postInvalidateOnAnimation();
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

    private void waves(Canvas c, int w, int h) {
        for (int k = 0; k < 5; k++) {
            float base = h * (0.34f + 0.11f * k);
            float amp = h * (0.05f + 0.012f * k);
            float len = w * (0.55f + 0.18f * k);
            float sp = (k % 2 == 0 ? 1f : -1f) * (0.35f + 0.12f * k);
            path.reset();
            path.moveTo(0, h);
            for (int x = 0; x <= w; x += 12) {
                float y = base + (float) Math.sin((x / len) * 6.2832f + time * sp) * amp
                        + (float) Math.sin((x / (len * 0.43f)) * 6.2832f - time * sp * 1.3f) * amp * 0.35f;
                if (x == 0) path.lineTo(0, y);
                else path.lineTo(x, y);
            }
            path.lineTo(w, h);
            path.close();
            int col = k % 2 == 0 ? c1 : c2;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, base - amp, 0, h, al(col, 0.13f), al(col, 0f), Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(density * 1.2f);
            p.setColor(al(col, 0.38f));
            // garis atas gelombang
            path.reset();
            for (int x = 0; x <= w; x += 12) {
                float y = base + (float) Math.sin((x / len) * 6.2832f + time * sp) * amp
                        + (float) Math.sin((x / (len * 0.43f)) * 6.2832f - time * sp * 1.3f) * amp * 0.35f;
                if (x == 0) path.moveTo(0, y);
                else path.lineTo(x, y);
            }
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void pixels(Canvas c, int w, int h, float dt) {
        if (cells == null) {
            cell = (int) (density * 18);
            cols = w / cell + 1;
            rows = h / cell + 1;
            cells = new float[cols * rows];
        }
        int spawn = Math.max(1, (int) (dt * 90));
        for (int i = 0; i < spawn; i++) {
            int idx = rnd.nextInt(cells.length);
            cells[idx] = 0.15f + rnd.nextFloat() * 0.35f;
        }
        p.setStyle(Paint.Style.FILL);
        int gap = Math.max(1, (int) density);
        for (int r = 0; r < rows; r++) {
            for (int q = 0; q < cols; q++) {
                int idx = r * cols + q;
                float a = cells[idx];
                if (a <= 0.01f) continue;
                p.setColor(al(((q + r) & 1) == 0 ? c1 : c2, a));
                c.drawRect(q * cell + gap, r * cell + gap, (q + 1) * cell - gap, (r + 1) * cell - gap, p);
                cells[idx] = a - dt * 0.28f;
            }
        }
    }

    private void rain(Canvas c, int w, int h, float dt) {
        if (rx == null) {
            int n = Math.max(30, w / (int) (density * 11));
            rx = new float[n];
            ry = new float[n];
            rs = new float[n];
            rl = new float[n];
            for (int i = 0; i < n; i++) {
                rx[i] = rnd.nextFloat() * w;
                ry[i] = rnd.nextFloat() * h;
                rs[i] = h * (0.35f + rnd.nextFloat() * 0.6f);
                rl[i] = density * (24 + rnd.nextFloat() * 70);
            }
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(density * 1.4f);
        for (int i = 0; i < rx.length; i++) {
            ry[i] += rs[i] * dt;
            if (ry[i] - rl[i] > h) {
                ry[i] = -rnd.nextFloat() * h * 0.3f;
                rx[i] = rnd.nextFloat() * w;
            }
            int col = (i & 1) == 0 ? c1 : c2;
            p.setShader(new LinearGradient(rx[i], ry[i] - rl[i], rx[i], ry[i], al(col, 0f), al(col, 0.55f), Shader.TileMode.CLAMP));
            c.drawLine(rx[i], ry[i] - rl[i], rx[i], ry[i], p);
        }
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    private void blocks(Canvas c, int w, int h, float dt) {
        if (bx == null) {
            int n = 14;
            bx = new float[n];
            by = new float[n];
            bw = new float[n];
            bh = new float[n];
            bs = new float[n];
            ba = new float[n];
            for (int i = 0; i < n; i++) respawnBlock(i, w, h, true);
        }
        for (int i = 0; i < bx.length; i++) {
            by[i] -= bs[i] * dt;
            ba[i] += dt * 0.5f;
            if (by[i] + bh[i] < 0) respawnBlock(i, w, h, false);
            float life = (float) Math.sin(Math.min(1f, (by[i] + bh[i]) / h) * 3.1416f);
            int col = (i & 1) == 0 ? c1 : c2;
            p.setStyle(Paint.Style.FILL);
            p.setColor(al(col, 0.06f + 0.10f * life));
            c.drawRect(bx[i], by[i], bx[i] + bw[i], by[i] + bh[i], p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(density * 1.2f);
            p.setColor(al(col, 0.20f + 0.25f * life));
            c.drawRect(bx[i], by[i], bx[i] + bw[i], by[i] + bh[i], p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void respawnBlock(int i, int w, int h, boolean any) {
        int u = (int) (density * 14);
        bw[i] = u * (3 + rnd.nextInt(8));
        bh[i] = u * (2 + rnd.nextInt(6));
        bx[i] = ((int) (rnd.nextFloat() * (w - bw[i])) / u) * u;
        by[i] = any ? rnd.nextFloat() * h : h + rnd.nextFloat() * h * 0.3f;
        bs[i] = h * (0.04f + rnd.nextFloat() * 0.07f);
        ba[i] = 0;
    }

    private void glitch(Canvas c, int w, int h, float dt) {
        p.setStyle(Paint.Style.FILL);
        // garis pindai halus
        p.setColor(0x08FFFFFF);
        int step = (int) (density * 4);
        for (int y = 0; y < h; y += step) c.drawRect(0, y, w, y + Math.max(1, density * 1f), p);
        gNext -= dt;
        if (gNext <= 0) {
            gNext = 0.12f + rnd.nextFloat() * 0.5f;
            for (int i = 0; i < gy.length; i++) {
                gy[i] = rnd.nextFloat() * h;
                gh[i] = density * (2 + rnd.nextFloat() * 22);
                gs[i] = (rnd.nextFloat() - 0.5f) * w * 0.3f;
                gl[i] = rnd.nextFloat() < 0.55f ? 0.22f : 0f;
            }
        }
        for (int i = 0; i < gy.length; i++) {
            if (gl[i] <= 0f) continue;
            p.setColor(al(i % 2 == 0 ? c1 : c2, gl[i]));
            float x0 = Math.max(0, gs[i] + w * 0.2f);
            c.drawRect(x0, gy[i], Math.min(w, x0 + w * (0.25f + 0.4f * ((i * 37) % 10) / 10f)), gy[i] + gh[i], p);
        }
        // satu garis menyapu pelan
        float sy = (time * h * 0.12f) % (h + 80f) - 40f;
        p.setShader(new LinearGradient(0, sy - 30, 0, sy + 30, al(c1, 0f), al(c1, 0.10f), Shader.TileMode.MIRROR));
        c.drawRect(0, sy - 30, w, sy + 30, p);
        p.setShader(null);
    }

    private void grid(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(density);
        float horizon = h * 0.42f;
        // garis mendatar bergerak mendekat
        for (int i = 0; i < 12; i++) {
            float t = ((i + (time * 0.35f) % 1f) / 12f);
            float y = horizon + (h - horizon) * t * t;
            p.setColor(al(c1, 0.04f + 0.30f * t));
            c.drawLine(0, y, w, y, p);
        }
        // garis menuju titik hilang
        for (int i = -10; i <= 10; i++) {
            float x = w / 2f + i * w * 0.11f;
            float top = w / 2f + i * w * 0.012f;
            p.setColor(al(c2, 0.07f + 0.10f * (1f - Math.abs(i) / 10f)));
            c.drawLine(top, horizon, x, h, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, horizon - h * 0.12f, 0, horizon, al(c1, 0f), al(c1, 0.12f), Shader.TileMode.CLAMP));
        c.drawRect(0, horizon - h * 0.12f, w, horizon, p);
        p.setShader(null);
    }
}
