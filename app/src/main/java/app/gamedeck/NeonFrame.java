package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;

/** Bingkai LED/RGB di tepi layar dengan beberapa model. Tidak menangkap sentuhan. */
public class NeonFrame extends View {
    /** Pengaturan bingkai. mode: 0 sudut, 1 penuh, 2 garis, 3 pelangi, 4 napas, 5 kejar. */
    public static class Cfg {
        public int mode = 0, c1 = 0xFF4CC3FF, c2 = 0xFF7BE05A;
        public int thick = 4, glow = 60, radius = 30, inset = 3, arm = 24, speed = 1, sides = 15;
    }

    private static final int[] RAINBOW = {
            0xFFFF3B3B, 0xFFFFC53B, 0xFF7BE05A, 0xFF2EC4B6, 0xFF4C7BFF, 0xFFB45CFF, 0xFFFF3B3B
    };

    private Cfg cfg = new Cfg();
    private int il, it, ir, ib;
    private float phase;
    private ValueAnimator rot, pulse;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path clip = new Path();
    private final Matrix mx = new Matrix();

    public NeonFrame(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setInsets(int l, int t, int r, int b) {
        il = l;
        it = t;
        ir = r;
        ib = b;
        invalidate();
    }

    public void setConfig(Cfg c) {
        cfg = c;
        if (isAttachedToWindow()) restart();
        invalidate();
    }

    private void restart() {
        if (rot != null) rot.cancel();
        if (pulse != null) pulse.cancel();
        rot = null;
        pulse = null;
        long dur = new long[]{9000, 5200, 2600}[Math.max(0, Math.min(2, cfg.speed))];
        if (cfg.mode == 3 || cfg.mode == 5) {
            setAlpha(1f);
            rot = ValueAnimator.ofFloat(0f, 1f);
            rot.setDuration(dur);
            rot.setInterpolator(null);
            rot.setRepeatCount(ValueAnimator.INFINITE);
            rot.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            rot.start();
        } else {
            float lo = cfg.mode == 4 ? 0.15f : 0.6f;
            pulse = ValueAnimator.ofFloat(lo, 1f);
            pulse.setDuration(cfg.mode == 4 ? dur / 3 + 600 : dur / 3 + 1200);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.addUpdateListener(a -> setAlpha((float) a.getAnimatedValue()));
            pulse.start();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        restart();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (rot != null) rot.cancel();
        if (pulse != null) pulse.cancel();
        super.onDetachedFromWindow();
    }

    private boolean side(int bit) {
        return (cfg.sides & bit) != 0;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        float d = getResources().getDisplayMetrics().density;
        float thick = cfg.thick * d;
        float inset = cfg.inset * d + thick / 2f;
        float rad = cfg.radius * d;
        RectF r = new RectF(il + inset, it + inset, w - ir - inset, h - ib - inset);

        Shader sh;
        if (cfg.mode == 3) {
            SweepGradient sg = new SweepGradient(r.centerX(), r.centerY(), RAINBOW, null);
            mx.setRotate(phase * 360f, r.centerX(), r.centerY());
            sg.setLocalMatrix(mx);
            sh = sg;
        } else {
            sh = new LinearGradient(r.left, 0, r.right, 0, cfg.c1, cfg.c2, Shader.TileMode.CLAMP);
        }
        line.setShader(sh);

        path.reset();
        if (cfg.mode == 2) {
            if (side(1)) {
                path.moveTo(r.left + rad, r.top);
                path.lineTo(r.right - rad, r.top);
            }
            if (side(2)) {
                path.moveTo(r.left + rad, r.bottom);
                path.lineTo(r.right - rad, r.bottom);
            }
            if (side(4)) {
                path.moveTo(r.left, r.top + rad);
                path.lineTo(r.left, r.bottom - rad);
            }
            if (side(8)) {
                path.moveTo(r.right, r.top + rad);
                path.lineTo(r.right, r.bottom - rad);
            }
        } else {
            path.addRoundRect(r, rad, rad, Path.Direction.CW);
        }

        c.save();
        clip.reset();
        boolean clipped = false;
        if (cfg.mode == 0) {
            float arm = Math.min(w, h) * cfg.arm / 100f;
            float e = 8 * d;
            if (side(1) || side(4)) clip.addRect(r.left - e, r.top - e, r.left + arm, r.top + arm, Path.Direction.CW);
            if (side(1) || side(8)) clip.addRect(r.right - arm, r.top - e, r.right + e, r.top + arm, Path.Direction.CW);
            if (side(2) || side(4)) clip.addRect(r.left - e, r.bottom - arm, r.left + arm, r.bottom + e, Path.Direction.CW);
            if (side(2) || side(8)) clip.addRect(r.right - arm, r.bottom - arm, r.right + e, r.bottom + e, Path.Direction.CW);
            clipped = true;
        } else if (cfg.mode != 2 && cfg.sides != 15) {
            float e = 8 * d;
            if (side(1)) clip.addRect(0, 0, w, r.top + rad + e, Path.Direction.CW);
            if (side(2)) clip.addRect(0, r.bottom - rad - e, w, h, Path.Direction.CW);
            if (side(4)) clip.addRect(0, 0, r.left + rad + e, h, Path.Direction.CW);
            if (side(8)) clip.addRect(r.right - rad - e, 0, w, h, Path.Direction.CW);
            clipped = true;
        }
        if (clipped) c.clipPath(clip);

        if (cfg.mode == 5) {
            PathMeasure pm = new PathMeasure(path, false);
            float len = Math.max(1f, pm.getLength());
            line.setPathEffect(new DashPathEffect(new float[]{len * 0.22f, len * 0.78f}, -phase * len));
        } else {
            line.setPathEffect(null);
        }

        float gl = cfg.glow / 100f;
        float[] mult = {4.4f, 3.0f, 1.9f};
        float[] al = {0.10f, 0.16f, 0.28f};
        for (int k = 0; k < 3; k++) {
            line.setStrokeWidth(thick * mult[k]);
            line.setAlpha((int) (255 * al[k] * gl));
            c.drawPath(path, line);
        }
        line.setStrokeWidth(thick);
        line.setAlpha(255);
        c.drawPath(path, line);
        c.restore();
    }
}
