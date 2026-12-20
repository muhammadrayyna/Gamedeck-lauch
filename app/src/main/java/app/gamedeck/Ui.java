package app.gamedeck;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** pembantu tampilan kecil untuk wizard, menu cepat, dan pengaturan */
final class Ui {
    final Context c;
    final float d;
    final int accent, bg, panel, text, muted;

    Ui(Context c, int accent, int bg, int panel, int text, int muted) {
        this.c = c;
        this.d = c.getResources().getDisplayMetrics().density;
        this.accent = accent;
        this.bg = bg;
        this.panel = panel;
        this.text = text;
        this.muted = muted;
    }

    int dp(float v) { return Math.round(v * d); }

    GradientDrawable rr(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new I18nTextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    LinearLayout vbox() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout hbox() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    LinearLayout.LayoutParams lp(int w, int h, float wt) {
        return new LinearLayout.LayoutParams(w, h, wt);
    }

    LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** umpan balik sentuh: mengecil sedikit lalu memantul kembali (tidak menelan klik) */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    <T extends View> T press(T v) {
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                x.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start();
            } else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                x.animate().scaleX(1f).scaleY(1f).setDuration(280)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
            }
            return false;
        });
        return v;
    }

    /** tombol bulat: utama (aksen) atau biasa (panel) */
    TextView button(String s, boolean primary) {
        TextView t = tv(s, 14, primary ? 0xFF05060A : text, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), dp(11), dp(22), dp(11));
        GradientDrawable g = rr(primary ? accent : panel, 22);
        if (!primary) g.setStroke(dp(1), 0x33FFFFFF);
        t.setBackground(g);
        return press(t);
    }

    /** kartu pilihan: judul, deskripsi, tanda terpilih */
    LinearLayout choice(String glyph, String title, String sub, boolean on) {
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = rr(on ? (accent & 0xFFFFFF) | 0x26000000 : panel, 14);
        g.setStroke(dp(on ? 2 : 1), on ? accent : 0x26FFFFFF);
        row.setBackground(g);
        TextView ic = tv(glyph, 18, on ? accent : muted, true);
        ic.setGravity(Gravity.CENTER);
        row.addView(ic, lpm(dp(36), dp(36), 0, 0, 12, 0));
        LinearLayout tx = vbox();
        tx.addView(tv(title, 14, text, true));
        if (sub != null) tx.addView(tv(sub, 11, muted, false));
        row.addView(tx, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tv(on ? "●" : "○", 16, on ? accent : muted, true));
        return press(row);
    }

    /** baris saklar (hidup/mati) */
    LinearLayout toggle(String title, String sub, boolean on, final java.util.function.Consumer<Boolean> cb) {
        final boolean[] st = {on};
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = rr(panel, 14);
        g.setStroke(dp(1), 0x26FFFFFF);
        row.setBackground(g);
        LinearLayout tx = vbox();
        tx.addView(tv(title, 14, text, true));
        if (sub != null) tx.addView(tv(sub, 11, muted, false));
        row.addView(tx, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView sw = tv("", 12, 0xFF05060A, true);
        sw.setGravity(Gravity.CENTER);
        sw.setPadding(dp(14), dp(6), dp(14), dp(6));
        final Runnable paint = () -> {
            sw.setText(st[0] ? "HIDUP" : "MATI");
            sw.setTextColor(st[0] ? 0xFF05060A : muted);
            sw.setBackground(rr(st[0] ? accent : 0x22FFFFFF, 14));
        };
        paint.run();
        row.setOnClickListener(v -> {
            st[0] = !st[0];
            paint.run();
            cb.accept(st[0]);
        });
        row.addView(sw);
        return press(row);
    }

    /** versi ringkas untuk kartu sempit: judul satu baris, tombol kecil */
    LinearLayout toggleCompact(String title, boolean on, final java.util.function.Consumer<Boolean> cb) {
        final boolean[] st = {on};
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(8), dp(8));
        GradientDrawable g = rr(panel, 12);
        g.setStroke(dp(1), 0x26FFFFFF);
        row.setBackground(g);
        TextView t = tv(title, 12, text, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView sw = tv("", 10, 0xFF05060A, true);
        sw.setGravity(Gravity.CENTER);
        sw.setPadding(dp(8), dp(4), dp(8), dp(4));
        final Runnable paint = () -> {
            sw.setText(st[0] ? "ON" : "OFF");
            sw.setTextColor(st[0] ? 0xFF05060A : muted);
            sw.setBackground(rr(st[0] ? accent : 0x22FFFFFF, 10));
        };
        paint.run();
        row.setOnClickListener(v -> { st[0] = !st[0]; paint.run(); cb.accept(st[0]); });
        row.addView(sw, lpm(-2, -2, 6, 0, 0, 0));
        return press(row);
    }

    // ---------------------------------------------------------- kontrol kompak untuk Studio

    /** judul bagian kecil */
    TextView sec(String s) {
        TextView t = tv(s.toUpperCase(), 10, muted, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(2), dp(10), 0, dp(5));
        return t;
    }

    /** deretan chip pilihan tunggal */
    android.widget.HorizontalScrollView chips(final String[] labels, int sel, final java.util.function.IntConsumer cb) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = hbox();
        hs.addView(row);
        final int[] cur = {sel};
        final Runnable paint = () -> {
            for (int i = 0; i < row.getChildCount(); i++) {
                TextView t = (TextView) row.getChildAt(i);
                boolean on = i == cur[0];
                t.setTextColor(on ? 0xFF05060A : text);
                GradientDrawable g = rr(on ? accent : panel, 16);
                if (!on) g.setStroke(dp(1), 0x26FFFFFF);
                t.setBackground(g);
            }
        };
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            TextView t = tv(labels[i], 12, text, true);
            t.setPadding(dp(14), dp(7), dp(14), dp(7));
            t.setOnClickListener(v -> {
                cur[0] = k;
                paint.run();
                cb.accept(k);
            });
            press(t);
            row.addView(t, lpm(-2, -2, 0, 0, 8, 0));
        }
        paint.run();
        return hs;
    }

    /** penggeser dengan label dan nilai */
    LinearLayout slider(String label, final int min, int max, int val, final String unit, final java.util.function.IntConsumer cb) {
        LinearLayout box = vbox();
        LinearLayout top = hbox();
        top.addView(tv(label, 12, text, true), lp(0, -2, 1f));
        final TextView vt = tv(val + unit, 12, muted, true);
        top.addView(vt);
        box.addView(top);
        android.widget.SeekBar sb = new android.widget.SeekBar(c);
        sb.setMax(max - min);
        sb.setProgress(val - min);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                vt.setText((p + min) + unit);
                if (user) cb.accept(p + min);
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { }
            public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        box.addView(sb, lpm(-1, -2, 0, 0, 0, 0));
        return box;
    }

    /** bulatan warna */
    android.widget.HorizontalScrollView swatches(final int[] cols, int selColor, final java.util.function.IntConsumer cb) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        hs.addView(row);
        for (final int col : cols) {
            View v = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(col);
            if (col == selColor) g.setStroke(dp(3), text);
            v.setBackground(g);
            v.setOnClickListener(x -> cb.accept(col));
            press(v);
            row.addView(v, lpm(dp(32), dp(32), 0, 0, 10, 0));
        }
        return hs;
    }
}
