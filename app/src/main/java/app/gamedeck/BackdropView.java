package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

/** Latar penuh layar: banner game (atau pendar warna ikon) dengan transisi silang. */
public class BackdropView extends View {
    private Bitmap prev, cur;
    private int prevTint, curTint;
    private float t = 1f;
    private ValueAnimator anim;
    private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint gp = new Paint();
    private final Paint sp = new Paint();
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private Shader scrimL, scrimB;

    public BackdropView(Context c) {
        super(c);
    }

    public void show(Bitmap b, int tint, boolean animate) {
        prev = cur;
        prevTint = curTint;
        cur = b;
        curTint = tint;
        if (anim != null) anim.cancel();
        if (!animate) {
            t = 1f;
            invalidate();
            return;
        }
        t = 0f;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(420);
        anim.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        scrimL = new LinearGradient(0, 0, w * 0.75f, 0, 0xD0000000, 0x00000000, Shader.TileMode.CLAMP);
        scrimB = new LinearGradient(0, h * 0.45f, 0, h, 0x00000000, 0xE0000000, Shader.TileMode.CLAMP);
    }

    private void layer(Canvas c, Bitmap b, int tint, float a, int w, int h) {
        int al = (int) (255 * a);
        if (b != null) {
            float s = Math.max((float) w / b.getWidth(), (float) h / b.getHeight());
            int sw = (int) (w / s);
            int sh = (int) (h / s);
            src.set((b.getWidth() - sw) / 2, (b.getHeight() - sh) / 2,
                    (b.getWidth() + sw) / 2, (b.getHeight() + sh) / 2);
            dst.set(0, 0, w, h);
            bp.setAlpha(al);
            c.drawBitmap(b, src, dst, bp);
        } else if (tint != 0) {
            int rgb = tint & 0x00FFFFFF;
            gp.setShader(new RadialGradient(w * 0.72f, h * 0.38f, Math.max(w, h) * 0.7f,
                    rgb | 0x99000000, rgb, Shader.TileMode.CLAMP));
            gp.setAlpha(al);
            c.drawRect(0, 0, w, h, gp);
        } else {
            return;
        }
        sp.setShader(scrimL);
        sp.setAlpha(al);
        c.drawRect(0, 0, w, h, sp);
        sp.setShader(scrimB);
        sp.setAlpha(al);
        c.drawRect(0, 0, w, h, sp);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        if (t < 1f) layer(c, prev, prevTint, 1f, w, h);
        layer(c, cur, curTint, t, w, h);
    }
}
