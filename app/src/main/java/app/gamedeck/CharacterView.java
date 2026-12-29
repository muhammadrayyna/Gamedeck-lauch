package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/**
 * Karakter pendamping buatan sendiri (gambar kode, bukan dari aplikasi lain).
 * Jenis 0 Nova (robot), 1 Kiko (kucing), 2 Bolt (kotak), 3 Pudding (agar-agar), 4 gambar sendiri.
 */
final class CharacterView extends View implements Avatar {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final Random rnd = new Random();
    private int kind = 0;
    private int accent = 0xFFFF3B5C;
    private Bitmap custom;
    private float phase;
    private long tapAt = -10000;
    private long blinkAt = 0, nextBlink = 1500, nextLook = 0;
    private float lookX, lookY, lookTX, lookTY;
    private boolean talking;
    private ValueAnimator anim;
    private Runnable onTap;
    private boolean longDone;
    private final Runnable longTap = () -> { longDone = true; performLongClick(); };

    CharacterView(Context c) {
        super(c);
        setClickable(true);
    }

    void set(int kind, Bitmap custom, int accent) {
        this.kind = kind;
        this.custom = custom;
        this.accent = accent;
        invalidate();
    }

    @Override public void setTalking(boolean t) { talking = t; }
    @Override public View view() { return this; }
    @Override public void emote(String e) { bounce(); }
    @Override public int[] size(int base) { return new int[]{base, base}; }

    @Override public void setOnTapListener(Runnable r) { onTap = r; }
    @Override public void setOnLongListener(Runnable r) { setOnLongClickListener(r == null ? null : v -> { r.run(); return true; }); }

    @Override public void bounce() { tapAt = SystemClock.uptimeMillis(); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            longDone = false;
            if (hasOnClickListeners() || isLongClickable()) postDelayed(longTap, 550);
        } else if (a == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(longTap);
        } else if (a == MotionEvent.ACTION_UP) {
            removeCallbacks(longTap);
            if (!longDone) {
                bounce();
                if (onTap != null) onTap.run();
                performClick();
            }
        }
        return true;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(2600);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        going = false;
        Cool.listen(coolCb);
        sync();
    }

    private boolean going;
    private final Runnable coolCb = this::sync;

    /** animasi hanya jalan bila layar terlihat dan Mode Adem mati */
    private void sync() {
        if (anim == null) return;
        boolean run = Cool.level() == 0 && getWindowVisibility() == VISIBLE && isAttachedToWindow();
        if (run && !going) {
            if (anim.isStarted()) anim.resume(); else anim.start();
            going = true;
        } else if (!run && going) {
            anim.pause();
            going = false;
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        sync();
    }

    @Override
    protected void onDetachedFromWindow() {
        Cool.unlisten(coolCb);
        if (anim != null) anim.cancel();
        going = false;
        super.onDetachedFromWindow();
    }

    // ---------------------------------------------------------------- gambar

    private void oval(float cx, float cy, float rx, float ry, int col) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        rf.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawOval(rf, p);
    }

    private void ring(float cx, float cy, float rx, float ry, int col, float w) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setColor(col);
        rf.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawOval(rf, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void rr(float l, float t, float r, float b, float rad, int col) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        rf.set(l, t, r, b);
        canvas.drawRoundRect(rf, rad, rad, p);
    }

    private void line(float x1, float y1, float x2, float y2, int col, float w) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(col);
        canvas.drawLine(x1, y1, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    private Canvas canvas;
    private float blink = 1f;

    private void eye(float cx, float cy, float r, int col) {
        float ex = cx + lookX * 2f, ey = cy + lookY * 1.5f;
        oval(ex, ey, r, r * blink, col);
        if (blink > 0.5f) oval(ex - r * 0.3f, ey - r * 0.35f * blink, r * 0.3f, r * 0.3f, 0xCCFFFFFF);
    }

    @Override
    protected void onDraw(Canvas cv) {
        canvas = cv;
        long now = SystemClock.uptimeMillis();
        // kedip
        if (now > nextBlink) {
            blinkAt = now;
            nextBlink = now + 2200 + rnd.nextInt(2600);
        }
        long bd = now - blinkAt;
        blink = bd < 150 ? 1f - 0.9f * (float) Math.sin(Math.PI * bd / 150f) : 1f;
        // arah pandang
        if (now > nextLook) {
            lookTX = rnd.nextFloat() * 2f - 1f;
            lookTY = (rnd.nextFloat() * 2f - 1f) * 0.6f;
            nextLook = now + 1400 + rnd.nextInt(2200);
        }
        lookX += (lookTX - lookX) * 0.1f;
        lookY += (lookTY - lookY) * 0.1f;
        // ketukan: loncat dan memipih
        float tt = (now - tapAt) / 480f;
        float jump = 0, sy = 1f, sx = 1f;
        if (tt >= 0 && tt < 1f) {
            jump = (float) Math.sin(Math.PI * tt) * 12f;
            sy = 1f + 0.08f * (float) Math.sin(2 * Math.PI * tt);
            sx = 2f - sy;
        }
        float bob = (float) Math.sin(phase * 2 * Math.PI) * 2.2f;
        float s = Math.min(getWidth(), getHeight()) / 100f;
        cv.save();
        cv.translate(getWidth() / 2f, getHeight() / 2f);
        cv.scale(s, s);
        // bayangan
        oval(0, 47, 26 - bob * 0.8f, 4.5f, 0x44000000);
        cv.translate(0, bob - jump);
        cv.scale(sx, sy, 0, 45);
        switch (kind) {
            case 1: cat(); break;
            case 2: bolt(); break;
            case 3: pudding(); break;
            case 4: photo(); break;
            default: nova(); break;
        }
        cv.restore();
    }

    private void mouth(float cx, float cy, float w, int col) {
        if (talking) {
            float open = 2f + 2.5f * Math.abs((float) Math.sin(SystemClock.uptimeMillis() / 90.0));
            rr(cx - w * 0.5f, cy, cx + w * 0.5f, cy + open, 2f, col);
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(col);
            rf.set(cx - w * 0.5f, cy - 2.5f, cx + w * 0.5f, cy + 3f);
            canvas.drawArc(rf, 20, 140, false, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private void nova() {
        rr(-15, 14, 15, 42, 9, 0xFFDDE1EE);
        oval(-20, 27, 4, 7, 0xFFC4CADD);
        oval(20, 27, 4, 7, 0xFFC4CADD);
        rr(-6, 24, 6, 34, 3, accent);
        line(0, -35, 0, -46, 0xFFBFC5D8, 2.5f);
        oval(0, -49, 4f + (float) Math.sin(phase * 6.28) * 0.7f, 4f + (float) Math.sin(phase * 6.28) * 0.7f, accent);
        oval(0, -8, 31, 28, 0xFFF3F5FB);
        ring(0, -8, 31, 28, accent, 3f);
        rr(-23, -21, 23, 5, 10, 0xFF10121A);
        eye(-10, -8, 5.2f, accent);
        eye(10, -8, 5.2f, accent);
        mouth(0, 13, 8, 0xFF10121A);
        oval(-24, 8, 4, 2.6f, (accent & 0xFFFFFF) | 0x66000000);
        oval(24, 8, 4, 2.6f, (accent & 0xFFFFFF) | 0x66000000);
    }

    private void cat() {
        int fur = 0xFFF6E8D9;
        float wag = (float) Math.sin(phase * 6.28) * 7f;
        path.reset();
        path.moveTo(18, 38);
        path.quadTo(44, 36, 40 + wag, 12);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(7);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(fur);
        canvas.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        oval(0, 28, 22, 18, fur);
        oval(-9, 44, 7, 4, fur);
        oval(9, 44, 7, 4, fur);
        // telinga
        for (int sd = -1; sd <= 1; sd += 2) {
            path.reset();
            path.moveTo(sd * 30, -14);
            path.lineTo(sd * 25, -43);
            path.lineTo(sd * 7, -30);
            path.close();
            p.setColor(fur);
            canvas.drawPath(path, p);
            path.reset();
            path.moveTo(sd * 25, -19);
            path.lineTo(sd * 22, -37);
            path.lineTo(sd * 11, -28);
            path.close();
            p.setColor((accent & 0xFFFFFF) | 0xAA000000);
            canvas.drawPath(path, p);
        }
        oval(0, -4, 31, 27, fur);
        eye(-11, -5, 4.2f, 0xFF1B1D2A);
        eye(11, -5, 4.2f, 0xFF1B1D2A);
        oval(-20, 6, 5, 3.2f, (accent & 0xFFFFFF) | 0x77000000);
        oval(20, 6, 5, 3.2f, (accent & 0xFFFFFF) | 0x77000000);
        path.reset();
        path.moveTo(-2.5f, 2);
        path.lineTo(2.5f, 2);
        path.lineTo(0, 5);
        path.close();
        p.setColor(accent);
        canvas.drawPath(path, p);
        mouth(0, 9, 8, 0xFF1B1D2A);
        for (int sd = -1; sd <= 1; sd += 2) {
            line(sd * 22, 2, sd * 36, -1, 0x66000000, 1f);
            line(sd * 22, 5, sd * 36, 6, 0x66000000, 1f);
        }
    }

    private void bolt() {
        int shell = 0xFF2A2F44;
        rr(-17, 18, 17, 43, 7, shell);
        rr(-6, 23, 6, 29, 3, accent);
        rr(-23, 22, -17, 38, 3, shell);
        rr(17, 22, 23, 38, 3, shell);
        path.reset();
        path.moveTo(2, -31);
        path.lineTo(-5, -41);
        path.lineTo(0, -41);
        path.lineTo(-3, -50);
        path.lineTo(6, -39);
        path.lineTo(1, -39);
        path.close();
        p.setColor(accent);
        p.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, p);
        rr(-30, -31, 30, 19, 12, shell);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.6f);
        p.setColor(accent);
        rf.set(-30, -31, 30, 19);
        canvas.drawRoundRect(rf, 12, 12, p);
        p.setStyle(Paint.Style.FILL);
        rr(-23, -24, 23, 12, 7, 0xFF0D0F18);
        float eh = 7f * blink;
        rr(-15 + lookX * 2, -9 - eh, -5 + lookX * 2, -9 + eh, 2.5f, accent);
        rr(5 + lookX * 2, -9 - eh, 15 + lookX * 2, -9 + eh, 2.5f, accent);
        if (talking) rr(-6, 4, 6, 4 + 2.5f + 2.5f * Math.abs((float) Math.sin(SystemClock.uptimeMillis() / 90.0)), 1.5f, accent);
        else for (int i = 0; i < 4; i++) rr(-6 + i * 3.5f, 5, -4.2f + i * 3.5f, 8, 0.6f, accent);
    }

    private void pudding() {
        int body = blend(accent, 0xFFFFFFFF, 0.45f);
        float w = (float) Math.sin(phase * 6.28) * 1.2f;
        oval(0, -4, 29 + w, 27, body);
        rr(-29 - w, -4, 29 + w, 33, 4, body);
        for (int i = -1; i <= 1; i++) oval(i * 19.3f, 33, 9.7f, 8, body);
        oval(-12, -18, 8, 4.5f, 0x88FFFFFF);
        eye(-10, -2, 5.6f, 0xFF1B1D2A);
        eye(10, -2, 5.6f, 0xFF1B1D2A);
        oval(-20, 8, 5, 3.2f, (accent & 0xFFFFFF) | 0x88000000);
        oval(20, 8, 5, 3.2f, (accent & 0xFFFFFF) | 0x88000000);
        mouth(0, 9, 8, 0xFF1B1D2A);
    }

    private void photo() {
        if (custom == null) {
            nova();
            return;
        }
        float bw = custom.getWidth(), bh = custom.getHeight();
        float k = 92f / Math.max(bw, bh);
        float dw = bw * k, dh = bh * k;
        rf.set(-dw / 2f, 46 - dh, dw / 2f, 46);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setFilterBitmap(true);
        canvas.drawBitmap(custom, null, rf, p);
    }

    private static int blend(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
