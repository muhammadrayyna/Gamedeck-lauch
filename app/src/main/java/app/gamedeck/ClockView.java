package app.gamedeck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Jam dengan beberapa model: digital, digital + tanggal, analog, besar + detik, minimal. */
public class ClockView extends View {
    private int style, accent, text, muted;
    private float sc = 1f, d = 1f;
    private boolean compact;
    private boolean left;

    /** rata kiri (untuk widget); bawaan rata kanan */
    public void setLeft(boolean l) { left = l; invalidate(); }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEE, d MMM", I18n.locale());

    public ClockView(Context c) {
        super(c);
    }

    public void setup(int style, int accent, int text, int muted, float scale, Typeface face,
                      float density, boolean compact) {
        this.style = style;
        this.accent = accent;
        this.text = text;
        this.muted = muted;
        this.sc = scale;
        this.d = density;
        this.compact = compact;
        p.setTypeface(face);
        requestLayout();
        invalidate();
    }

    private float t() {
        return d * sc * (compact ? 0.72f : 1f);
    }

    private float timeSize() {
        switch (style) {
            case 1:
                return 26 * t();
            case 3:
                return 34 * t();
            case 4:
                return 15 * t();
            default:
                return 30 * t();
        }
    }

    @Override
    protected void onMeasure(int wms, int hms) {
        if (style == 2) {
            int s = (int) (64 * t());
            setMeasuredDimension(s, s);
            return;
        }
        p.setTextSize(timeSize());
        p.setLetterSpacing(style == 4 ? 0.2f : 0f);
        float w = p.measureText("00:00");
        if (style == 3) w += 40 * t();
        if (style == 1) {
            p.setTextSize(11 * t());
            w = Math.max(w, p.measureText("Mmm, 00 Mmm"));
        }
        int h = (int) (timeSize() * 1.25f + (style == 1 ? 16 * t() : 0));
        setMeasuredDimension((int) w + (int) (6 * d), h);
    }

    @Override
    protected void onDraw(Canvas c) {
        Calendar cal = Calendar.getInstance();
        int hh = cal.get(Calendar.HOUR_OF_DAY);
        int mm = cal.get(Calendar.MINUTE);
        int ss = cal.get(Calendar.SECOND);
        int ms = cal.get(Calendar.MILLISECOND);
        int w = getWidth();
        int h = getHeight();
        if (style == 2) {
            boolean cool = Cool.level() > 0;
            drawAnalog(c, hh, mm, ss, cool ? 0 : ms, w, h);
            postInvalidateDelayed(cool ? Math.max(60, 1000 - ms + 5) : 33);
            return;
        }
        boolean colon = style == 4 || ss % 2 == 0;
        p.setStyle(Paint.Style.FILL);
        p.setShadowLayer(8f, 0f, 2f, 0xAA000000);
        p.setLetterSpacing(style == 4 ? 0.2f : 0f);
        p.setTextSize(timeSize());
        p.setTextAlign(Paint.Align.LEFT);
        String a = String.format(Locale.US, "%02d", hh);
        String b = String.format(Locale.US, "%02d", mm);
        String sep = style == 4 ? "." : ":";
        float wa = p.measureText(a);
        float ws = p.measureText(sep);
        float wb = p.measureText(b);
        float secW = 0;
        String sec = String.format(Locale.US, ":%02d", ss);
        float secSize = timeSize() * 0.42f;
        if (style == 3) {
            p.setTextSize(secSize);
            secW = p.measureText(sec) + 3 * d;
            p.setTextSize(timeSize());
        }
        float total = wa + ws + wb + secW;
        float x = left ? 0 : w - total;
        float base = timeSize() * 1.0f;
        p.setColor(style == 4 ? muted : text);
        c.drawText(a, x, base, p);
        p.setAlpha(colon ? 255 : 70);
        p.setColor(style == 4 ? muted : accent);
        if (colon) p.setAlpha(255);
        else p.setAlpha(70);
        c.drawText(sep, x + wa, base, p);
        p.setAlpha(255);
        p.setColor(style == 4 ? muted : text);
        c.drawText(b, x + wa + ws, base, p);
        if (style == 3) {
            p.setTextSize(secSize);
            p.setColor(accent);
            c.drawText(sec, x + wa + ws + wb + 3 * d, base, p);
        }
        if (style == 1) {
            p.setTextSize(11 * t());
            p.setColor(muted);
            p.setTextAlign(left ? Paint.Align.LEFT : Paint.Align.RIGHT);
            c.drawText(dateFmt.format(new Date()), left ? 0 : w, base + 15 * t(), p);
        }
        p.clearShadowLayer();
        postInvalidateDelayed(1000 - ms + 5);
    }

    private void drawAnalog(Canvas c, int hh, int mm, int ss, int ms, int w, int h) {
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f - 2 * d;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x44000000);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f * d);
        p.setColor((text & 0x00FFFFFF) | 0x99000000);
        c.drawCircle(cx, cy, r, p);
        for (int i = 0; i < 12; i++) {
            c.save();
            c.rotate(i * 30f, cx, cy);
            p.setStrokeWidth((i % 3 == 0 ? 2.2f : 1.2f) * d);
            c.drawLine(cx, cy - r + 2 * d, cx, cy - r + (i % 3 == 0 ? 9 : 6) * d, p);
            c.restore();
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        c.save();
        c.rotate((hh % 12 + mm / 60f) * 30f, cx, cy);
        p.setColor(text);
        p.setStrokeWidth(3.2f * d);
        c.drawLine(cx, cy, cx, cy - r * 0.5f, p);
        c.restore();
        c.save();
        c.rotate((mm + ss / 60f) * 6f, cx, cy);
        p.setStrokeWidth(2.2f * d);
        c.drawLine(cx, cy, cx, cy - r * 0.75f, p);
        c.restore();
        c.save();
        c.rotate((ss + ms / 1000f) * 6f, cx, cy);
        p.setColor(accent);
        p.setStrokeWidth(1.4f * d);
        c.drawLine(cx, cy + r * 0.15f, cx, cy - r * 0.85f, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, 3 * d, p);
    }
}
