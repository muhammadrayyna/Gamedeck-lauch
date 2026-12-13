package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** pemutar titik berputar ala layar boot: lima titik mengitari lingkaran dengan jeda bergantian */
final class BootView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float t;
    private ValueAnimator anim;
    private final int color;

    BootView(Context c, int color) {
        super(c);
        this.color = color;
        p.setColor(color);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(1700);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.78f;
        float dot = Math.min(cx, cy) * 0.11f;
        for (int i = 0; i < 5; i++) {
            float k = t - i * 0.075f;
            k -= (float) Math.floor(k);
            // lambat di awal dan akhir putaran, cepat di tengah
            float e = k < 0.5f ? 2f * k * k : 1f - 2f * (1f - k) * (1f - k);
            double a = -Math.PI / 2 + e * 2 * Math.PI;
            float vis = k > 0.82f ? 0f : 1f;
            p.setAlpha((int) (255 * vis));
            cv.drawCircle(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, dot * (1f - i * 0.08f), p);
        }
    }
}
