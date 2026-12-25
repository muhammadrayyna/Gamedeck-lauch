package app.gamedeck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Grafik batang 7 hari terakhir. Batang terakhir (hari ini) memakai warna aksen penuh. */
public class BarChartView extends View {
    private long[] vals = new long[7];
    private String[] labs = new String[7];
    private float prog = 1f;
    private int accent = 0xFFFF8A3D;
    private int textColor = 0xFFA39484;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public BarChartView(Context c) {
        super(c);
    }

    public void setProgress(float p) {
        prog = p;
        invalidate();
    }

    public void setData(long[] v, String[] l, int accent, int textColor) {
        this.vals = v;
        this.labs = l;
        this.accent = accent;
        this.textColor = textColor;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        float labelH = 22 * d;
        float topH = 18 * d;
        float chartH = h - labelH - topH;
        long max = 1;
        for (long v : vals) max = Math.max(max, v);
        float slot = w / 7f;
        float bw = slot * 0.5f;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(11 * d);

        for (int i = 0; i < 7; i++) {
            float cx = slot * i + slot / 2f;
            float bh = vals[i] == 0 ? 3 * d : Math.max(3 * d, chartH * vals[i] / max);
            bh = 3 * d + (bh - 3 * d) * prog;

            p.setColor(0x22FFFFFF);
            r.set(cx - bw / 2f, topH, cx + bw / 2f, topH + chartH);
            c.drawRoundRect(r, 6 * d, 6 * d, p);

            p.setColor(i == 6 ? accent : ((accent & 0x00FFFFFF) | 0x99000000));
            r.set(cx - bw / 2f, topH + chartH - bh, cx + bw / 2f, topH + chartH);
            c.drawRoundRect(r, 6 * d, 6 * d, p);

            p.setColor(textColor);
            c.drawText(labs[i] == null ? "" : labs[i], cx, h - 6 * d, p);
            if (vals[i] > 0) {
                c.drawText(Fmt.shortDur(vals[i]), cx, topH + chartH - bh - 4 * d, p);
            }
        }
    }
}
