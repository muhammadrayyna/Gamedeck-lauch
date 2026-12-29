package app.gamedeck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** latar aurora: tiga gumpalan cahaya lembut yang bergerak pelan */
final class AuroraView extends View {
    private final Paint[] ps = new Paint[3];
    private final int base;
    private float r;
    private final int[] cols;

    AuroraView(Context c, int base, int c1, int c2) {
        super(c);
        this.base = base;
        this.cols = new int[]{c1, c2, 0xFF2B6BFF};
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        r = Math.max(w, h) * 0.55f;
        for (int i = 0; i < 3; i++) {
            ps[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
            int col = cols[i] & 0xFFFFFF;
            ps[i].setShader(new RadialGradient(0, 0, r, (0x66 << 24) | col, col, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(Canvas cv) {
        cv.drawColor(base);
        if (ps[0] == null) return;
        float t = SystemClock.uptimeMillis() / 1000f;
        int w = getWidth();
        int h = getHeight();
        for (int i = 0; i < 3; i++) {
            float x = w * (0.5f + 0.42f * (float) Math.sin(t * (0.11f + 0.05f * i) + i * 2.1f));
            float y = h * (0.5f + 0.40f * (float) Math.cos(t * (0.09f + 0.04f * i) + i * 1.3f));
            cv.save();
            cv.translate(x, y);
            cv.drawCircle(0, 0, r, ps[i]);
            cv.restore();
        }
        int cl = Cool.level();
        if (cl == 0) postInvalidateOnAnimation();
        else if (cl == 1) postInvalidateDelayed(66);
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
