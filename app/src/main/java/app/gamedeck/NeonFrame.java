package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Bingkai neon di sudut layar, berdenyut pelan. Tidak menangkap sentuhan. */
public class NeonFrame extends View {
    private int c1 = 0xFF4CC3FF, c2 = 0xFF7BE05A;
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator anim;
    private int il, it, ir, ib;

    public NeonFrame(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        glow.setStyle(Paint.Style.STROKE);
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

    public void setColors(int a, int b) {
        c1 = a;
        c2 = b;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0.6f, 1f);
        anim.setDuration(2400);
        anim.setRepeatMode(ValueAnimator.REVERSE);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.addUpdateListener(a -> setAlpha((float) a.getAnimatedValue()));
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        float inset = 3 * d;
        RectF r = new RectF(il + inset, it + inset, w - ir - inset, h - ib - inset);
        float rad = 30 * d;
        Shader sh = new LinearGradient(r.left, 0, r.right, 0, c1, c2, Shader.TileMode.CLAMP);
        glow.setShader(sh);
        glow.setStrokeWidth(9 * d);
        glow.setAlpha(110);
        glow.setMaskFilter(new BlurMaskFilter(10 * d, BlurMaskFilter.Blur.NORMAL));
        line.setShader(sh);
        line.setStrokeWidth(4 * d);
        float arm = Math.min(w, h) * 0.24f;
        float e = 6 * d;
        float[][] clips = {
                {r.left - e, r.top - e, r.left + arm, r.top + arm},
                {r.right - arm, r.top - e, r.right + e, r.top + arm},
                {r.left - e, r.bottom - arm, r.left + arm, r.bottom + e},
                {r.right - arm, r.bottom - arm, r.right + e, r.bottom + e}
        };
        for (float[] k : clips) {
            c.save();
            c.clipRect(k[0], k[1], k[2], k[3]);
            c.drawRoundRect(r, rad, rad, glow);
            c.drawRoundRect(r, rad, rad, line);
            c.restore();
        }
    }
}
