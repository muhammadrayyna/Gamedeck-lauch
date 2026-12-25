package app.gamedeck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Grafik 24 batang: seberapa sering bermain pada tiap jam. Jam tersibuk memakai warna aksen penuh. */
public class HourChartView extends View {
    private long[] vals = new long[24];
    private float prog = 1f;
    private int accent = 0xFFFF8A3D;
    private int textColor = 0xFFA39484;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public HourChartView(Context c) {
        super(c);
    }

    public void setProgress(float p) {
        prog = p;
        invalidate();
    }

    public void setData(long[] v, int accent, int textColor) {
        this.vals = v;
        this.accent = accent;
        this.textColor = textColor;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        float labelH = 18 * d;
        float chartH = h - labelH;
        long max = 1;
        int peak = 0;
        for (int i = 0; i < 24; i++) {
            if (vals[i] > max) { max = vals[i]; peak = i; }
        }
        float slot = w / 24f;
        float bw = slot * 0.62f;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(10 * d);
        for (int i = 0; i < 24; i++) {
            float cx = slot * i + slot / 2f;
            float bh = vals[i] <= 0 ? 2 * d : Math.max(2 * d, chartH * vals[i] / max);
            bh = 2 * d + (bh - 2 * d) * prog;
            p.setColor(0x14FFFFFF);
            r.set(cx - bw / 2f, 0, cx + bw / 2f, chartH);
            c.drawRoundRect(r, 3 * d, 3 * d, p);
            p.setColor(i == peak && vals[i] > 0 ? accent : ((accent & 0x00FFFFFF) | 0x88000000));
            r.set(cx - bw / 2f, chartH - bh, cx + bw / 2f, chartH);
            c.drawRoundRect(r, 3 * d, 3 * d, p);
        }
        p.setColor(textColor);
        int[] marks = {0, 6, 12, 18, 23};
        for (int m : marks) c.drawText(String.valueOf(m), slot * m + slot / 2f, h - 3 * d, p);
    }
}
