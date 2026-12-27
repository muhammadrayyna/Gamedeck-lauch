package app.gamedeck;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Mode Konsol: layar penuh bergaya konsol game (pilih pengguna, rak game, pustaka).
 * Pengaturannya terpisah dari Desktop: semua kunci diawali "con_".
 * Kontrol: sentuh, atau gamepad (D-pad, A, B, X, Y, L1, R1, Start).
 */
final class ConsoleMode extends FrameLayout {
    private static final int ST_USER = 0, ST_HOME = 1, ST_LIB = 2;
    private static final String[] TABS = {"Semua", "Favorit", "Terakhir"};
    private static final int MAX_CATS = 6;
    private static final String[] WALLN = {"Ungu", "Biru", "Hijau", "Indigo", "Merah", "Abu"};

    private final DeskHost.Host host;
    private final Store store;
    private Ui u;
    private final Ui baseUi;

    private final ImageView bgImg;
    private final BokehView bokeh;
    private final FrameLayout stageBox;
    private FrameLayout settingsSheet;

    private int stage = ST_USER;
    private int tab = 0;
    private int sel = 0;
    private List<GameInfo> cur = new ArrayList<>();
    private final List<View> cards = new ArrayList<>();
    private Shelf shelf;
    private FrameLayout vidSlot;
    private java.io.File curVid;
    private ImageView heroLogo;
    private final java.util.HashMap<String, android.graphics.Bitmap> bmCache = new java.util.HashMap<>();
    private FrameLayout popSheet;
    private final List<Runnable> popActs = new ArrayList<>();
    private final List<TextView> popRows = new ArrayList<>();
    private int popIdx;
    private TextView heroTag;
    private int shelfCs, shelfGap;
    private ScrollView libScroll;
    private TextView heroTitle, heroSub;
    private TextView clockTv;
    private final List<TextView> tabViews = new ArrayList<>();
    private int libCols = 5;
    private final Runnable tickClock = new Runnable() {
        @Override public void run() {
            if (clockTv != null) clockTv.setText(clockText());
            postDelayed(this, 15000);
        }
    };

    ConsoleMode(Context c, Ui ui, Store store, DeskHost.Host host) { this(c, ui, store, host, false); }

    ConsoleMode(Context c, Ui ui, Store store, DeskHost.Host host, boolean instant) { this(c, ui, store, host, instant, false); }

    /** resume = true: kembali ke rak terakhir (setelah game ditutup atau aplikasi dibuat ulang) tanpa layar pilih pengguna */
    ConsoleMode(Context c, Ui ui, Store store, DeskHost.Host host, boolean instant, boolean resume) {
        super(c);
        this.baseUi = ui;
        this.u = ui;
        this.store = store;
        this.u = themedUi();
        this.host = host;
        setClickable(true);
        setFocusable(false);

        setBackground(wallGradient());
        bgImg = new ImageView(c);
        bgImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgImg.setAlpha(0f);
        addView(bgImg, new LayoutParams(-1, -1));
        vidSlot = new FrameLayout(c);
        addView(vidSlot, new LayoutParams(-1, -1));

        View scrim = new View(c);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x88000000, 0x00000000, 0x55000000, 0xDD000000});
        scrim.setBackground(sg);
        addView(scrim, new LayoutParams(-1, -1));

        bokeh = new BokehView(c);
        bokeh.setVisibility(store.getb("con_bokeh", false) ? VISIBLE : GONE);
        addView(bokeh, new LayoutParams(-1, -1));

        stageBox = new FrameLayout(c);
        addView(stageBox, new LayoutParams(-1, -1));

        if (!instant) {
            setAlpha(0f);
            animate().alpha(1f).setDuration(260).start();
        }

        tab = Math.max(0, Math.min(tabCount() - 1, store.geti("con_tab", 0)));
        if (resume) {
            tab = Math.max(0, Math.min(tabCount() - 1, store.geti("con_curtab", tab)));
            String lp = store.gets("con_lastpkg", "");
            List<GameInfo> l = listFor(tab);
            for (int i = 0; i < l.size(); i++) if (l.get(i).pkg.equals(lp)) sel = i;
            goHome();
        } else if (store.getb("con_skipuser", false)) goHome(); else showUser();
    }

    // ------------------------------------------------------------ dasar
    static java.io.File dir(Context c) { java.io.File d = new java.io.File(c.getFilesDir(), "console"); if (!d.exists()) d.mkdirs(); return d; }
    private static String safe(String pkg) { return pkg.replaceAll("[^A-Za-z0-9._]", "_"); }
    static java.io.File bannerImg(Context c, String pkg) { return new java.io.File(dir(c), safe(pkg) + "_bn.jpg"); }
    static java.io.File bannerVid(Context c, String pkg) { return new java.io.File(dir(c), safe(pkg) + "_bv.mp4"); }
    static java.io.File logoFile(Context c, String pkg) { return new java.io.File(dir(c), safe(pkg) + "_logo.png"); }

    private android.graphics.Bitmap decode(java.io.File f, int max) {
        String key = f.getAbsolutePath() + "@" + f.lastModified();
        android.graphics.Bitmap c = bmCache.get(key);
        if (c != null) return c;
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sm = 1;
            while (o.outWidth / sm > max || o.outHeight / sm > max) sm *= 2;
            android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options();
            o2.inSampleSize = sm;
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
            if (b != null) {
                if (bmCache.size() >= 6) bmCache.clear();
                bmCache.put(key, b);
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** dipanggil setelah banner atau logo kustom disimpan atau dihapus */
    /** daftar game berubah (ganti nama, keluarkan dari rak, dan sebagainya): bangun ulang dari data terbaru */
    void reloadGames() {
        bmCache.clear();
        curVid = null;
        if (entering) return;
        rebuildStage();
    }

    void refresh() {
        bmCache.clear();
        curVid = null;
        post(this::checkAch);
        if (stage != ST_USER) focusSel(false); else showUser();
    }

    private int dp(int v) { return u.dp(v); }
    private int sw() { android.util.DisplayMetrics m = getResources().getDisplayMetrics(); return Math.max(m.widthPixels, m.heightPixels); }
    private int sh() { android.util.DisplayMetrics m = getResources().getDisplayMetrics(); return Math.min(m.widthPixels, m.heightPixels); }
    private int cardPx() { return Math.round(sw() * 0.05f * cardMul()); }
    private int focusPx() { return Math.round(sw() * 0.094f); }
    private float cardMul() { int s = store.geti("con_card", 1); return s == 0 ? 0.85f : s == 2 ? 1.2f : 1f; }
    private LayoutParams fp(int w, int h, int g, float l, float t, float r, float b) {
        LayoutParams p = new LayoutParams(w, h, g);
        p.setMargins(Math.round(sw() * l), Math.round(sh() * t), Math.round(sw() * r), Math.round(sh() * b));
        return p;
    }

    static final String[] THEME_N = {"Merah", "Ruby", "Mawar", "Fuchsia", "Ungu", "Violet", "Indigo", "Biru Tua", "Biru", "Langit", "Cyan", "Tosca", "Teal", "Hijau", "Zamrud", "Lime", "Chartreuse", "Kuning", "Emas", "Jingga Muda", "Jingga", "Tembaga", "Koral", "Peach", "Cokelat", "Perak", "Abu Biru", "Es", "Lavender", "Mint"};
    static final int[] THEME_C = {0xFFFF4D5E, 0xFFD81B60, 0xFFFF7AA8, 0xFFE040FB, 0xFF9C5CFF, 0xFF7C4DFF, 0xFF536DFE, 0xFF2F6BFF, 0xFF3D9BFF, 0xFF4FC3F7, 0xFF18D8E8, 0xFF1DE9B6, 0xFF14B8A6, 0xFF2ECC71, 0xFF00C853, 0xFFA6E22E, 0xFFC0F030, 0xFFFFD93D, 0xFFFFC107, 0xFFFFA64D, 0xFFFF7A1A, 0xFFC8693A, 0xFFFF7F6B, 0xFFFFB38A, 0xFFA1704F, 0xFFB8C4D6, 0xFF7E8CA8, 0xFFE8F4FF, 0xFFC3A6FF, 0xFF9FF2C6};

    private boolean themed() { int t = store.geti("con_theme", 0); return t > 0 && t <= THEME_C.length; }
    private int tintA(int alpha, int dflt) { return themed() ? ((u.accent & 0xFFFFFF) | (alpha << 24)) : dflt; }
    private int onAccent() {
        int a = u.accent;
        double l = (0.299 * ((a >> 16) & 255) + 0.587 * ((a >> 8) & 255) + 0.114 * (a & 255)) / 255.0;
        return l > 0.62 ? 0xFF05060A : 0xFFFFFFFF;
    }

    private Ui themedUi() {
        int t = store.geti("con_theme", 0);
        if (t <= 0 || t > THEME_C.length) return baseUi;
        return new Ui(getContext(), THEME_C[t - 1], baseUi.bg, baseUi.panel, baseUi.text, baseUi.muted);
    }

    private static int dim(int c, float f) {
        return 0xFF000000 | (Math.round(((c >> 16) & 255) * f) << 16) | (Math.round(((c >> 8) & 255) * f) << 8) | Math.round((c & 255) * f);
    }

    /** menerapkan warna tema: aksen di seluruh Konsol dan, bila dipilih, latar yang ikut berwarna */
    private void applyTheme() {
        u = themedUi();
        setBackground(wallGradient());
        rebuildStage();
        if (settingsSheet != null) reopenSettings();
    }

    private void reopenSettings() {
        final int sy = settingsSv == null ? 0 : settingsSv.getScrollY();
        final int ci = ctlIdx;
        final View old = settingsSheet;
        settingsSheet = null;
        if (old != null) removeView(old);
        toggleSettings();
        ctlIdx = Math.min(ci, ctls.size() - 1);
        paintCtl();
        if (settingsSv != null) settingsSv.post(() -> settingsSv.scrollTo(0, sy));
    }

    private View sThemeRow() {
        final Ctl c = new Ctl();
        c.kind = 0;
        c.n = THEME_C.length + 1;
        c.idx = Math.max(0, Math.min(THEME_C.length, store.geti("con_theme", 0)));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = u.hbox();
        row.setPadding(dp(2), dp(4), dp(2), dp(4));
        for (int i = 0; i < c.n; i++) {
            final int ti = i;
            View sw = new View(getContext());
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (i == 0) { g.setColors(new int[]{0xFF7C5CFF, 0xFF18D8E8}); g.setOrientation(GradientDrawable.Orientation.TL_BR); }
            else g.setColor(THEME_C[i - 1]);
            if (i == c.idx) g.setStroke(dp(3), 0xFFFFFFFF); else g.setStroke(dp(1), 0x33FFFFFF);
            sw.setBackground(g);
            sw.setScaleX(i == c.idx ? 1.12f : 1f);
            sw.setScaleY(i == c.idx ? 1.12f : 1f);
            sw.setOnClickListener(v -> {
                host.tick();
                c.idx = ti;
                store.puti("con_theme", ti);
                Achievements.theme(store, ti);
                applyTheme();
            });
            row.addView(sw, u.lpm(dp(34), dp(34), 0, 0, 8, 0));
        }
        hs.addView(row);
        c.v = hs;
        c.row = row;
        ctls.add(c);
        return hs;
    }

    private GradientDrawable wallGradient() {
        int th = store.geti("con_theme", 0);
        if (th > 0 && th <= THEME_C.length && store.getb("con_wallfollow", true)) {
            int a = THEME_C[th - 1];
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{dim(a, 0.34f), dim(a, 0.17f), dim(a, 0.07f)});
        }
        return plainWall();
    }

    private GradientDrawable plainWall() {
        int w = Math.max(0, Math.min(DeskHost.WALLS.length - 1, store.geti("con_wall", 3)));
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, DeskHost.WALLS[w]);
    }

    private String clockText() {
        boolean h24 = store.getb("con_clock24", true);
        return new SimpleDateFormat(h24 ? "HH:mm" : "h:mm a", I18n.locale()).format(new Date());
    }

    private int battery() {
        try {
            Intent i = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return -1;
            int l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            return l < 0 ? -1 : l * 100 / Math.max(1, s);
        } catch (Exception e) { return -1; }
    }

    private String userName() {
        String n = NameGate.get(store);
        return n.isEmpty() ? "Pemain" : n;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Achievements.onOpen(store);
        postDelayed(this::checkAch, 2200);
        store.putb("conOpen", true);
        post(tickClock);
    }
    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(tickClock);
        if (pulse != null) { pulse.cancel(); pulse = null; }
    }

    private void swap(View v) {
        if (pulse != null) { pulse.cancel(); pulse = null; }
        stageBox.removeAllViews();
        stageBox.addView(v, new LayoutParams(-1, -1));
        if (revealCx >= 0) {
            final int cx = revealCx, cy = revealCy;
            revealCx = -1;
            v.setVisibility(INVISIBLE);
            v.post(() -> {
                float w = Math.max(cx, getWidth() - cx), h = Math.max(cy, getHeight() - cy);
                v.setVisibility(VISIBLE);
                try {
                    android.animation.Animator a = android.view.ViewAnimationUtils.createCircularReveal(v, cx, cy, 0f, (float) Math.hypot(w, h));
                    a.setDuration(700);
                    a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
                    a.start();
                } catch (Exception e) { }
            });
            return;
        }
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(220).start();
    }

    private int revealCx = -1, revealCy;
    private boolean entering;
    private View avRef;

    private View ringView(int size, int color, int strokeDp, boolean filled) {
        View r = new View(getContext());
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (filled) g.setColor(color); else g.setStroke(dp(strokeDp), color);
        r.setBackground(g);
        r.setLayoutParams(new LayoutParams(size, size));
        return r;
    }

    /** masuk ke daftar game: gelombang lingkaran membesar ke tepi layar, cincin pemuatan, lalu rak terbuka melebar dari foto profil */
    private void enterHome() {
        if (entering) return;
        if (stage != ST_USER || avRef == null) { goHome(); return; }
        entering = true;
        host.tick();
        int[] a = new int[2], me = new int[2];
        avRef.getLocationOnScreen(a);
        getLocationOnScreen(me);
        final int cx = a[0] - me[0] + avRef.getWidth() / 2, cy = a[1] - me[1] + avRef.getHeight() / 2;
        final int base = dp(92);
        final float maxR = (float) Math.hypot(Math.max(cx, getWidth() - cx), Math.max(cy, getHeight() - cy));
        final float maxScale = 2f * maxR / base;

        final FrameLayout wave = new FrameLayout(getContext());
        wave.setClipChildren(false);
        addView(wave, new LayoutParams(-1, -1));

        // gelombang air: riak bergelombang yang melebar dari foto
        WaterRippleView water = new WaterRippleView(getContext(), cx, cy, base / 2f, maxR, u.accent);
        wave.addView(water, new LayoutParams(-1, -1));
        water.start(1900);

        // cincin pemuatan berputar mengelilingi foto
        int sp = dp(112);
        final ArcSpinner spin = new ArcSpinner(getContext(), u.accent);
        spin.setX(cx - sp / 2f);
        spin.setY(cy - sp / 2f);
        spin.setLayoutParams(new LayoutParams(sp, sp));
        spin.setAlpha(0f);
        wave.addView(spin);
        spin.animate().alpha(1f).setDuration(200).start();
        avRef.animate().scaleX(1.1f).scaleY(1.1f).setDuration(260).start();

        // bilah pemuatan di bawah
        LinearLayout ld = u.vbox();
        ld.setGravity(Gravity.CENTER_HORIZONTAL);
        ld.addView(u.tv("Memuat game\u2026", 11, 0xCCFFFFFF, true), u.lpm(-2, -2, 0, 0, 0, 6));
        final int bw = Math.round(sw() * 0.22f);
        FrameLayout track = new FrameLayout(getContext());
        track.setBackground(u.rr(0x33FFFFFF, 3));
        final View bar = new View(getContext());
        bar.setBackground(u.rr(0xFFFFFFFF, 3));
        track.addView(bar, new LayoutParams(1, -1));
        ld.addView(track, new LinearLayout.LayoutParams(bw, dp(3)));
        wave.addView(ld, fp(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0.1f));
        ld.setAlpha(0f);
        ld.animate().alpha(1f).setDuration(240).start();
        android.animation.ValueAnimator pb = android.animation.ValueAnimator.ofFloat(0f, 1f);
        pb.setDuration(1400);
        pb.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        pb.addUpdateListener(an -> {
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            lp.width = Math.max(1, Math.round(bw * (float) an.getAnimatedValue()));
            bar.setLayoutParams(lp);
        });
        pb.start();

        // isi layar lama meredup
        stageBox.animate().alpha(0.25f).setDuration(500).start();

        postDelayed(() -> {
            revealCx = cx;
            revealCy = cy;
            stageBox.setAlpha(1f);
            stage = ST_HOME;
            buildHome();
            wave.animate().alpha(0f).setDuration(420).withEndAction(() -> {
                removeView(wave);
                entering = false;
            }).start();
            spin.stop();
        }, 1450);
    }

    /** riak air: beberapa gelombang dengan tepi bergelombang, puncak terang, lembah gelap, memudar saat melebar */
    private static final class WaterRippleView extends View {
        private final float cx, cy, r0, maxR;
        private final int accent;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        private final android.animation.ValueAnimator an = android.animation.ValueAnimator.ofFloat(0f, 1f);
        private float t;

        WaterRippleView(Context c, float cx, float cy, float r0, float maxR, int accent) {
            super(c);
            this.cx = cx; this.cy = cy; this.r0 = r0; this.maxR = maxR; this.accent = accent;
            p.setStyle(Paint.Style.STROKE);
        }

        void start(long ms) {
            an.setDuration(ms);
            an.setInterpolator(new android.view.animation.LinearInterpolator());
            an.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
            an.start();
        }

        private void ring(Canvas c, float r, float amp, float ph, int lobes, float w, int col) {
            path.reset();
            final int n = 120;
            for (int i = 0; i <= n; i++) {
                double th = i * 2 * Math.PI / n;
                float rr = r * (1f + amp * (float) (Math.sin(lobes * th + ph) + 0.5 * Math.sin((lobes + 3) * th - ph * 1.3)));
                float x = cx + rr * (float) Math.cos(th), y = cy + rr * (float) Math.sin(th);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            p.setStrokeWidth(w);
            p.setColor(col);
            c.drawPath(path, p);
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            for (int i = 0; i < 5; i++) {
                float lt = (t * 1.0f - i * 0.11f) / 0.62f;
                if (lt <= 0f || lt >= 1f) continue;
                float e = 1f - (1f - lt) * (1f - lt) * (1f - lt);
                float r = r0 + (maxR - r0) * e;
                float fade = (1f - lt) * Math.min(1f, lt * 8f);
                float amp = 0.028f * (1f - lt * 0.6f);
                float ph = t * 9f + i * 1.7f;
                int lobes = 5 + (i % 3);
                float w = (10f + 14f * lt) * d;
                ring(c, r, amp, ph, lobes, w * 1.6f, ((int) (fade * 40) << 24) | (accent & 0xFFFFFF));
                ring(c, r * 0.965f, amp, ph + 0.4f, lobes, w * 0.9f, ((int) (fade * 70) << 24) | 0x0A2A5A);
                ring(c, r, amp, ph, lobes, w * 0.6f, ((int) (fade * 120) << 24) | 0x7FE3FF);
                ring(c, r * 1.012f, amp, ph, lobes, 2.2f * d, ((int) (fade * 230) << 24) | 0xFFFFFF);
            }
        }
    }

    /** cincin pemuatan: busur berputar di atas jejak tipis */
    private static final class ArcSpinner extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.animation.ValueAnimator an;
        private float ang;

        ArcSpinner(Context c, int color) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(color);
            an = android.animation.ValueAnimator.ofFloat(0f, 360f);
            an.setDuration(900);
            an.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            an.setInterpolator(new android.view.animation.LinearInterpolator());
            an.addUpdateListener(a -> { ang = (float) a.getAnimatedValue(); invalidate(); });
            an.start();
        }

        void stop() { an.cancel(); }

        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); an.cancel(); }

        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            float sw = Math.max(3f, s * 0.04f);
            p.setStrokeWidth(sw);
            float m = sw;
            p.setAlpha(60);
            c.drawArc(m, m, s - m, s - m, 0f, 360f, false, p);
            p.setAlpha(255);
            c.drawArc(m, m, s - m, s - m, ang, 100f, false, p);
        }
    }

    private TextView clockView(int sp) {
        clockTv = u.tv(clockText(), sp, 0xFFFFFFFF, false);
        return clockTv;
    }

    private View circle(String glyph, int sizeDp, int fill, int color) {
        TextView t = u.tv(glyph, sizeDp * 0.42f, color, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(u.rr(fill, sizeDp));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return t;
    }

    private TextView pill(String t) {
        TextView v = u.tv(t, 9, 0xBBFFFFFF, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable g = u.rr(0x00000000, 10);
        g.setStroke(dp(1), 0x88FFFFFF);
        v.setBackground(g);
        return v;
    }

    private View hint(String key, String label) {
        LinearLayout h = u.hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = u.tv(key, 10, themed() ? onAccent() : 0xFF05060A, true);
        k.setGravity(Gravity.CENTER);
        k.setBackground(u.rr(tintA(0xFF, 0xFFE8EAF2), 12));
        h.addView(k, new LinearLayout.LayoutParams(dp(22), dp(22)));
        h.addView(u.tv(label.toUpperCase(Locale.getDefault()), 10, 0xDDFFFFFF, true), u.lpm(-2, -2, 6, 0, 0, 0));
        return h;
    }

    private View hintBar(String[][] items, Runnable... acts) {
        if (!store.getb("con_hints", true)) return new View(getContext());
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        for (int i = 0; i < items.length; i++) {
            View h = hint(items[i][0], items[i][1]);
            final Runnable a = i < acts.length ? acts[i] : null;
            if (a != null) {
                h.setPadding(dp(6), dp(6), dp(6), dp(6));
                h.setOnClickListener(v -> { host.tick(); a.run(); });
            }
            row.addView(h, u.lpm(-2, -2, 8, 0, 0, 0));
        }
        return row;
    }

    private void detailSel() { infoSheet(); }

    /** detail game: info pemakaian, favorit, kategori, info aplikasi, hapus game */
    private void infoSheet() {
        if (sel < 0 || sel >= cur.size()) return;
        final GameInfo g = cur.get(sel);
        closePop(true);
        popRows.clear();
        popActs.clear();
        popIdx = 0;
        final FrameLayout ov = new FrameLayout(getContext());
        ov.setBackgroundColor(0x88000000);
        ov.setOnClickListener(v -> closePop());
        LinearLayout col = u.vbox();
        col.setPadding(dp(12), dp(14), dp(12), dp(12));
        col.setBackground(u.rr(0xF2151821, 16));
        col.setOnClickListener(v -> { });
        col.addView(u.tv(g.label, 15, 0xFFFFFFFF, true), u.lpm(-2, -2, 14, 0, 0, 4));
        long lp = store.lastPlayed(g.pkg);
        String last = lp > 0 ? I18n.t("Terakhir dimainkan") + " " + new SimpleDateFormat("d MMM, HH:mm", I18n.locale()).format(new Date(lp)) : I18n.t("Belum pernah dimainkan");
        col.addView(u.tv(last, 11, 0xAAFFFFFF, false), u.lpm(-2, -2, 14, 0, 0, 0));
        col.addView(u.tv(I18n.t("Dibuka") + " " + store.launchCount(g.pkg) + "x", 11, 0xAAFFFFFF, false), u.lpm(-2, -2, 14, 0, 0, 0));
        col.addView(u.tv(g.pkg, 10, 0x77FFFFFF, false), u.lpm(-2, -2, 14, 0, 0, 8));
        final boolean fav = host.favs().contains(g.pkg);
        addPop(col, fav ? "Hapus dari favorit" : "Tambah ke favorit", () -> { store.toggle("favs", g.pkg); closePop(); refresh(); });
        addPop(col, "Kategori", () -> catSheet(g));
        if (!IsoLib.isIso(g.pkg)) addPop(col, "Info aplikasi", () -> {
            closePop();
            try {
                getContext().startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + g.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignore) { }
        });
        addPop(col, IsoLib.isIso(g.pkg) ? "Sembunyikan dari rak" : "Hapus game", () -> {
            closePop();
            if (IsoLib.isIso(g.pkg)) {
                IsoLib.hide(store, g.pkg);
                host.reloadGames();
                return;
            }
            try {
                getContext().startActivity(new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + g.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignore) { }
        });
        ov.addView(col, new LayoutParams(Math.round(sw() * 0.4f), -2, Gravity.CENTER));
        addView(ov, new LayoutParams(-1, -1));
        popSheet = ov;
        paintPop();
        ov.setAlpha(0f);
        ov.animate().alpha(1f).setDuration(140).start();
    }

    private void addPop(LinearLayout col, String label, Runnable r) {
        TextView t = u.tv(label, 13, 0xFFFFFFFF, false);
        t.setPadding(dp(14), dp(11), dp(14), dp(11));
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        popRows.add(t);
        popActs.add(r);
        col.addView(t, u.lpm(-1, -2, 0, 2, 0, 0));
    }

    private void paintPop() {
        for (int i = 0; i < popRows.size(); i++) popRows.get(i).setBackground(i == popIdx ? u.rr(0x33FFFFFF, 10) : null);
    }

    private boolean catDirty;

    private void closePop() { closePop(false); }

    private void closePop(boolean quiet) {
        if (catDirty && !quiet) { catDirty = false; rebuildStage(); }
        if (popSheet == null) return;
        final View v = popSheet;
        popSheet = null;
        popRows.clear();
        popActs.clear();
        v.animate().alpha(0f).setDuration(120).withEndAction(() -> removeView(v)).start();
    }

    /** menu kecil untuk game terpilih: banner (gambar atau video) dan logo judul PNG */
    private void gameSheet() {
        if (sel < 0 || sel >= cur.size()) return;
        final GameInfo g = cur.get(sel);
        closePop(true);
        popRows.clear();
        popActs.clear();
        popIdx = 0;
        final FrameLayout ov = new FrameLayout(getContext());
        ov.setBackgroundColor(0x88000000);
        ov.setOnClickListener(v -> closePop());
        LinearLayout col = u.vbox();
        col.setPadding(dp(12), dp(14), dp(12), dp(12));
        col.setBackground(u.rr(0xF2151821, 16));
        col.setOnClickListener(v -> { });
        col.addView(u.tv(g.label, 15, 0xFFFFFFFF, true), u.lpm(-2, -2, 14, 0, 0, 8));
        addPop(col, "Ganti banner (gambar atau video)", () -> { closePop(); host.conPick(g.pkg, 0); });
        if (bannerImg(getContext(), g.pkg).exists() || bannerVid(getContext(), g.pkg).exists()) {
            addPop(col, "Hapus banner kustom", () -> {
                bannerImg(getContext(), g.pkg).delete();
                bannerVid(getContext(), g.pkg).delete();
                closePop();
                refresh();
            });
        }
        addPop(col, "Ganti logo judul (PNG)", () -> { closePop(); host.conPick(g.pkg, 1); });
        if (logoFile(getContext(), g.pkg).exists()) {
            addPop(col, "Hapus logo judul", () -> { logoFile(getContext(), g.pkg).delete(); closePop(); refresh(); });
        }
        addPop(col, "Kategori", () -> catSheet(g));
        addPop(col, "Menu game lainnya", () -> { closePop(); host.gameMenu(g); });
        ov.addView(col, new LayoutParams(Math.round(sw() * 0.4f), -2, Gravity.CENTER));
        addView(ov, new LayoutParams(-1, -1));
        popSheet = ov;
        paintPop();
        ov.setAlpha(0f);
        ov.animate().alpha(1f).setDuration(140).start();
    }

    // ------------------------------------------------------------ layar pilih pengguna
    private static final String USER_KEY = "__user__";

    private void applyUserBackdrop() {
        java.io.File vf = bannerVid(getContext(), USER_KEY);
        java.io.File bi = bannerImg(getContext(), USER_KEY);
        if (vf.exists()) {
            bgImg.animate().alpha(0f).setDuration(600).start();
            if (!vf.equals(curVid)) {
                curVid = vf;
                final VideoWallView v = makeVideo(vf);
                v.setAlpha(0f);
                vidSlot.addView(v, new LayoutParams(-1, -1));
                v.animate().alpha(1f).setDuration(600).withEndAction(() -> {
                    for (int i = vidSlot.getChildCount() - 1; i >= 0; i--) {
                        View c = vidSlot.getChildAt(i);
                        if (c != v) vidSlot.removeViewAt(i);
                    }
                }).start();
            }
            vidSlot.setAlpha(1f);
        } else if (bi.exists()) {
            clearVideo();
            android.graphics.Bitmap bm = decode(bi, 1600);
            if (bm != null) {
                bgImg.setImageDrawable(new android.graphics.drawable.BitmapDrawable(getResources(), bm));
                bgImg.setAlpha(0.15f);
                ObjectAnimator.ofFloat(bgImg, View.ALPHA, 0.15f, 0.9f).setDuration(420).start();
            }
        } else {
            clearVideo();
            bgImg.animate().alpha(0f).setDuration(200).start();
        }
    }

    private View iconBtn(int kind, int sizeDp, int fill) {
        FrameLayout f = new FrameLayout(getContext());
        f.setBackground(u.rr(fill == 0x26FFFFFF ? tintA(0x44, fill) : fill, sizeDp));
        int pad = dp(sizeDp / 4);
        f.addView(new IconView(getContext(), kind), new LayoutParams(-1, -1));
        f.setPadding(pad, pad, pad, pad);
        return f;
    }

    private View pillBtn(int kind, String label, Runnable r) {
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(7), dp(13), dp(7));
        row.setBackground(u.rr(tintA(0x44, 0x26FFFFFF), 20));
        row.addView(new IconView(getContext(), kind), new LinearLayout.LayoutParams(dp(14), dp(14)));
        row.addView(u.tv(label, 11, 0xDDFFFFFF, true), u.lpm(-2, -2, 6, 0, 0, 0));
        row.setOnClickListener(v -> { host.tick(); r.run(); });
        return row;
    }

    private void menuSheet(String title, String[] labels, Runnable[] acts) {
        closePop(true);
        popRows.clear();
        popActs.clear();
        popIdx = 0;
        final FrameLayout ov = new FrameLayout(getContext());
        ov.setBackgroundColor(0x88000000);
        ov.setOnClickListener(v -> closePop());
        LinearLayout col = u.vbox();
        col.setPadding(dp(12), dp(14), dp(12), dp(12));
        col.setBackground(u.rr(0xF2151821, 16));
        col.setOnClickListener(v -> { });
        col.addView(u.tv(title, 15, 0xFFFFFFFF, true), u.lpm(-2, -2, 14, 0, 0, 8));
        for (int i = 0; i < labels.length; i++) addPop(col, labels[i], acts[i]);
        ov.addView(col, new LayoutParams(Math.round(sw() * 0.4f), -2, Gravity.CENTER));
        addView(ov, new LayoutParams(-1, -1));
        popSheet = ov;
        paintPop();
        ov.setAlpha(0f);
        ov.animate().alpha(1f).setDuration(140).start();
    }

    private void catSheet(final GameInfo g) {
        final List<String> cs = cats();
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        for (int i = 0; i < cs.size(); i++) {
            final int k = i;
            final Set<String> m = members(i);
            labels.add((m.contains(g.pkg) ? "\u25CF  " : "\u25CB  ") + cs.get(i));
            acts.add(() -> {
                Set<String> mm = members(k);
                if (!mm.remove(g.pkg)) mm.add(g.pkg);
                saveMembers(k, mm);
                catDirty = true;
                catSheet(g);
            });
        }
        if (cs.size() < MAX_CATS) {
            labels.add("+  Kategori baru");
            acts.add(() -> askCategory(() -> { catDirty = true; catSheet(g); }));
        }
        if (cs.isEmpty() && cs.size() >= MAX_CATS) return;
        menuSheet("Kategori: " + g.label, labels.toArray(new String[0]), acts.toArray(new Runnable[0]));
    }

    private void askCategory(final Runnable after) {
        final android.widget.EditText et = new I18nEditText(getContext());
        et.setSingleLine(true);
        et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(14)});
        new android.app.AlertDialog.Builder(getContext())
                .setTitle(I18n.t("Kategori baru"))
                .setView(et)
                .setPositiveButton(I18n.t("Simpan"), (d, w) -> {
                    String n = et.getText().toString().replace("\u0001", "").replace(";", "").trim();
                    List<String> l = cats();
                    if (!n.isEmpty() && l.size() < MAX_CATS && !l.contains(n)) {
                        l.add(n);
                        saveCats(l);
                    }
                    after.run();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private void deleteCategory(final int idx) {
        new android.app.AlertDialog.Builder(getContext())
                .setTitle(I18n.t("Hapus kategori?"))
                .setMessage(I18n.t("Game tidak ikut terhapus, hanya kategorinya."))
                .setPositiveButton(I18n.t("Hapus"), (d, w) -> {
                    List<String> l = cats();
                    if (idx >= l.size()) return;
                    List<Set<String>> ms = new ArrayList<>();
                    for (int i = 0; i < l.size(); i++) ms.add(members(i));
                    l.remove(idx);
                    ms.remove(idx);
                    for (int i = 0; i < 8; i++) store.puts("con_cm_" + i, "");
                    saveCats(l);
                    for (int i = 0; i < ms.size(); i++) saveMembers(i, ms.get(i));
                    int dead = TABS.length + idx;
                    if (tab == dead) tab = 0; else if (tab > dead) tab--;
                    sel = 0;
                    if (settingsSheet != null) { closeSettings(); toggleSettings(); }
                    rebuildStage();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private void photoMenu() {
        java.io.File pf = logoFile(getContext(), USER_KEY);
        if (pf.exists()) {
            menuSheet("Foto profil", new String[]{"Pilih foto baru", "Hapus foto"}, new Runnable[]{
                    () -> { closePop(); host.conPick(USER_KEY, 1); },
                    () -> { pf.delete(); closePop(); refresh(); }});
        } else {
            menuSheet("Foto profil", new String[]{"Pilih foto"}, new Runnable[]{() -> { closePop(); host.conPick(USER_KEY, 1); }});
        }
    }

    private void bgMenu() {
        final java.io.File vf = bannerVid(getContext(), USER_KEY), bi = bannerImg(getContext(), USER_KEY);
        if (vf.exists() || bi.exists()) {
            menuSheet("Latar layar ini", new String[]{"Pilih gambar atau video baru", "Kembali ke latar bawaan"}, new Runnable[]{
                    () -> { closePop(); host.conPick(USER_KEY, 0); },
                    () -> { vf.delete(); bi.delete(); closePop(); refresh(); }});
        } else {
            menuSheet("Latar layar ini", new String[]{"Pilih gambar atau video"}, new Runnable[]{() -> { closePop(); host.conPick(USER_KEY, 0); }});
        }
    }

    private void showUser() {
        stage = ST_USER;
        clockTv = null;
        heroTitle = null;
        heroSub = null;
        heroTag = null;
        heroLogo = null;
        setBackground(wallGradient());
        bokeh.setVisibility(VISIBLE);
        applyUserBackdrop();
        FrameLayout f = new FrameLayout(getContext());

        // cahaya lembut dari sudut kiri atas
        View ray = new View(getContext());
        GradientDrawable rg = new GradientDrawable();
        rg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        rg.setGradientRadius(sw() * 0.55f);
        rg.setGradientCenter(0.12f, 0f);
        rg.setColors(new int[]{0x55FFE2B0, 0x00FFE2B0});
        ray.setBackground(rg);
        f.addView(ray, new LayoutParams(-1, -1));

        f.addView(clockView(16), fp(-2, -2, Gravity.TOP | Gravity.END, 0, 0.05f, 0.035f, 0));

        final LinearLayout col = u.vbox();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t1 = u.tv("Selamat datang kembali", 24, 0xFFFFFFFF, false);
        t1.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        col.addView(t1, u.lpm(-2, -2, 0, 0, 0, 4));
        col.addView(u.tv("Siapa yang bermain?", 12, 0x99FFFFFF, false), u.lpm(-2, -2, 0, 0, 0, 14));

        // foto profil dengan cincin berdenyut dan lencana kamera
        int box = dp(112), avs = dp(92);
        FrameLayout avBox = new FrameLayout(getContext());
        final View pulseRing = new View(getContext());
        GradientDrawable pg = new GradientDrawable();
        pg.setShape(GradientDrawable.OVAL);
        pg.setStroke(dp(2), 0x99FFFFFF);
        pulseRing.setBackground(pg);
        avBox.addView(pulseRing, new LayoutParams(avs, avs, Gravity.CENTER));
        pulse = android.animation.ValueAnimator.ofFloat(0f, 1f);
        pulse.setDuration(2200);
        pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        pulse.addUpdateListener(a -> {
            float v = (float) a.getAnimatedValue();
            pulseRing.setScaleX(1f + v * 0.22f);
            pulseRing.setScaleY(1f + v * 0.22f);
            pulseRing.setAlpha(0.4f * (1f - v));
        });
        pulse.start();

        java.io.File pf = logoFile(getContext(), USER_KEY);
        android.graphics.Bitmap pb = pf.exists() ? decode(pf, 700) : null;
        View av;
        if (pb != null) {
            ImageView iv = new ImageView(getContext());
            iv.setImageBitmap(pb);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            iv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
            });
            av = iv;
        } else {
            TextView tv = u.tv(userName().substring(0, 1).toUpperCase(Locale.getDefault()), 38, 0xFFFFFFFF, true);
            tv.setGravity(Gravity.CENTER);
            tv.setBackground(u.rr(u.accent, 100));
            av = tv;
        }
        avBox.addView(av, new LayoutParams(avs, avs, Gravity.CENTER));
        View ring = new View(getContext());
        GradientDrawable rg2 = new GradientDrawable();
        rg2.setShape(GradientDrawable.OVAL);
        rg2.setStroke(dp(3), 0xFFFFFFFF);
        ring.setBackground(rg2);
        avBox.addView(ring, new LayoutParams(avs, avs, Gravity.CENTER));
        col.addView(avBox, new LinearLayout.LayoutParams(box, box));
        avRef = avBox;
        avBox.setOnClickListener(v -> enterHome());
        av.setOnClickListener(v -> enterHome());

        col.addView(u.tv(userName(), 16, 0xFFFFFFFF, true), u.lpm(-2, -2, 0, 6, 0, 0));
        f.addView(col, fp(-2, -2, Gravity.CENTER, 0, 0, 0, 0));

        // tombol ganti foto dan latar, kecil di kiri bawah
        LinearLayout acts = u.hbox();
        acts.setGravity(Gravity.CENTER_VERTICAL);
        acts.addView(pillBtn(1, "Foto", this::photoMenu), u.lpm(-2, -2, 0, 0, 8, 0));
        acts.addView(pillBtn(2, "Latar", this::bgMenu));
        f.addView(acts, fp(-2, -2, Gravity.BOTTOM | Gravity.START, 0.03f, 0, 0, 0.05f));

        // animasi masuk bertahap
        for (int i = 0; i < col.getChildCount(); i++) {
            View c = col.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(18));
            c.animate().alpha(1f).translationY(0f).setStartDelay(60L * i).setDuration(360).start();
        }

        View power = iconBtn(0, 34, 0x26FFFFFF);
        power.setOnClickListener(v -> { host.tick(); powerMenu(); });
        f.addView(power, fp(dp(34), dp(34), Gravity.TOP | Gravity.START, 0.03f, 0.05f, 0, 0));

        View hb = hintBar(new String[][]{{"A", "Pilih"}, {"B", "Keluar"}}, this::enterHome, this::powerMenu);
        f.addView(hb, fp(-2, -2, Gravity.BOTTOM | Gravity.END, 0, 0, 0.055f, 0.035f));
        swap(f);
    }

    private android.animation.ValueAnimator pulse;

    /** ikon sederhana yang digambar sendiri: 0 daya, 1 kamera, 2 gambar */
    private static final class IconView extends View {
        private final int kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        int level = 100;
        int tint = 0xFFFFFFFF;

        IconView(Context c, int kind) {
            super(c);
            this.kind = kind;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(0xFFFFFFFF);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h);
            float cx = w / 2f, cy = h / 2f;
            p.setStrokeWidth(Math.max(2f, s * 0.09f));
            if (kind == 0) {
                float r = s * 0.34f;
                c.drawArc(cx - r, cy - r, cx + r, cy + r, 305f, 290f, false, p);
                c.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.05f, p);
            } else if (kind == 1) {
                float l = cx - s * 0.42f, r = cx + s * 0.42f, t = cy - s * 0.26f, b = cy + s * 0.34f;
                android.graphics.Path path = new android.graphics.Path();
                path.moveTo(l, t + s * 0.1f);
                path.lineTo(l, b);
                path.lineTo(r, b);
                path.lineTo(r, t + s * 0.1f);
                path.lineTo(cx + s * 0.18f, t + s * 0.1f);
                path.lineTo(cx + s * 0.1f, t - s * 0.06f);
                path.lineTo(cx - s * 0.1f, t - s * 0.06f);
                path.lineTo(cx - s * 0.18f, t + s * 0.1f);
                path.close();
                c.drawPath(path, p);
                c.drawCircle(cx, cy + s * 0.1f, s * 0.15f, p);
            } else if (kind == 7) {
                // gelembung obrolan dengan tiga titik
                float l = cx - s * 0.44f, r = cx + s * 0.44f, t = cy - s * 0.36f, b = cy + s * 0.2f;
                android.graphics.Path bp = new android.graphics.Path();
                bp.addRoundRect(l, t, r, b, s * 0.16f, s * 0.16f, android.graphics.Path.Direction.CW);
                bp.moveTo(cx - s * 0.2f, b);
                bp.lineTo(cx - s * 0.3f, cy + s * 0.4f);
                bp.lineTo(cx - s * 0.02f, b);
                c.drawPath(bp, p);
                p.setStyle(Paint.Style.FILL);
                for (int i = -1; i <= 1; i++) c.drawCircle(cx + i * s * 0.2f, cy - s * 0.08f, s * 0.05f, p);
                p.setStyle(Paint.Style.STROKE);
            } else if (kind == 3) {
                // bintang piala
                p.setStyle(Paint.Style.FILL);
                p.setColor(tint);
                android.graphics.Path st = new android.graphics.Path();
                float R = s * 0.46f, r2 = s * 0.2f;
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float rr = i % 2 == 0 ? R : r2;
                    float px = cx + rr * (float) Math.cos(a), py = cy + s * 0.03f + rr * (float) Math.sin(a);
                    if (i == 0) st.moveTo(px, py); else st.lineTo(px, py);
                }
                st.close();
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeWidth(s * 0.1f);
                c.drawPath(st, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFFFFFFFF);
            } else if (kind == 4) {
                float r = s * 0.27f;
                c.drawCircle(cx - s * 0.06f, cy - s * 0.06f, r, p);
                c.drawLine(cx + r * 0.62f, cy + r * 0.62f, cx + s * 0.4f, cy + s * 0.4f, p);
            } else if (kind == 5) {
                // roda gigi: lingkaran, lubang tengah, delapan gigi
                float r = s * 0.25f;
                p.setStrokeWidth(Math.max(2f, s * 0.085f));
                c.drawCircle(cx, cy, r, p);
                c.drawCircle(cx, cy, s * 0.09f, p);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
                    c.drawLine(cx + cs * (r + s * 0.02f), cy + sn * (r + s * 0.02f), cx + cs * s * 0.4f, cy + sn * s * 0.4f, p);
                }
            } else if (kind == 6) {
                // baterai dengan isi sesuai level
                float l = cx - s * 0.46f, r = cx + s * 0.38f, t = cy - s * 0.22f, b = cy + s * 0.22f;
                p.setStrokeWidth(Math.max(1.5f, s * 0.07f));
                c.drawRoundRect(l, t, r, b, s * 0.09f, s * 0.09f, p);
                c.drawLine(r + s * 0.06f, cy - s * 0.08f, r + s * 0.06f, cy + s * 0.08f, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(level <= 20 ? 0xFFFF6B6B : 0xFFFFFFFF);
                float pad = s * 0.07f, fw = (r - l - 2 * pad) * Math.max(0.06f, Math.min(1f, level / 100f));
                c.drawRoundRect(l + pad, t + pad, l + pad + fw, b - pad, s * 0.04f, s * 0.04f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFFFFFFFF);
            } else {
                float l = cx - s * 0.42f, r = cx + s * 0.42f, t = cy - s * 0.34f, b = cy + s * 0.34f;
                c.drawRoundRect(l, t, r, b, s * 0.1f, s * 0.1f, p);
                c.drawCircle(cx - s * 0.16f, cy - s * 0.1f, s * 0.07f, p);
                android.graphics.Path m = new android.graphics.Path();
                m.moveTo(l + s * 0.06f, b - s * 0.08f);
                m.lineTo(cx - s * 0.05f, cy + s * 0.06f);
                m.lineTo(cx + s * 0.1f, cy + s * 0.2f);
                m.lineTo(cx + s * 0.2f, cy + s * 0.1f);
                m.lineTo(r - s * 0.06f, b - s * 0.1f);
                c.drawPath(m, p);
            }
        }
    }

    // ------------------------------------------------------------ data game
    private List<String> cats() {
        List<String> l = new ArrayList<>();
        String sv = store.gets("con_cats", "");
        if (!sv.isEmpty()) for (String x : sv.split("\u0001")) if (!x.trim().isEmpty()) l.add(x);
        return l;
    }

    private void saveCats(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String x : l) { if (b.length() > 0) b.append('\u0001'); b.append(x); }
        store.puts("con_cats", b.toString());
        post(this::checkAch);
    }

    private Set<String> members(int i) {
        Set<String> m = new java.util.LinkedHashSet<>();
        String sv = store.gets("con_cm_" + i, "");
        if (!sv.isEmpty()) for (String x : sv.split(";")) if (!x.isEmpty()) m.add(x);
        return m;
    }

    private void saveMembers(int i, Set<String> m) {
        StringBuilder b = new StringBuilder();
        for (String x : m) { if (b.length() > 0) b.append(';'); b.append(x); }
        store.puts("con_cm_" + i, b.toString());
    }

    private int tabCount() { return TABS.length + cats().size(); }

    private String tabName(int i, boolean lib) {
        if (i < TABS.length) return lib && i == 0 ? "Terpasang" : TABS[i];
        List<String> c = cats();
        return i - TABS.length < c.size() ? c.get(i - TABS.length) : "";
    }

    private List<GameInfo> listFor(int t) {
        List<GameInfo> all = new ArrayList<>(host.games());
        int so = store.geti("con_sort", 0);
        if (so == 1) {
            Collections.sort(all, (a, b) -> a.label.compareToIgnoreCase(b.label));
        } else if (so == 2) {
            Collections.sort(all, (a, b) -> b.label.compareToIgnoreCase(a.label));
        } else if (so == 3) {
            Collections.sort(all, (a, b) -> Long.compare(store.launchCount(b.pkg), store.launchCount(a.pkg)));
        } else {
            Collections.sort(all, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        }
        if (t == 0) return all;
        List<GameInfo> out = new ArrayList<>();
        Set<String> cm = t >= TABS.length ? members(t - TABS.length) : null;
        Set<String> fav = host.favs();
        for (GameInfo g : all) {
            if (t == 1 && fav.contains(g.pkg)) out.add(g);
            else if (t == 2 && store.lastPlayed(g.pkg) > 0) out.add(g);
            else if (t >= TABS.length && cm != null && cm.contains(g.pkg)) out.add(g);
        }
        return out;
    }

    private VideoWallView makeVideo(java.io.File f) {
        VideoWallView v = new VideoWallView(getContext(), f);
        v.setBackgroundColor(0);
        v.setVolume(vidVol());
        return v;
    }

    private float vidVol() { return store.getb("con_vidsound", false) ? store.geti("con_vidvol", 60) / 100f : 0f; }

    private void applyVidVolume() {
        for (int i = 0; i < vidSlot.getChildCount(); i++) {
            View c = vidSlot.getChildAt(i);
            if (c instanceof VideoWallView) ((VideoWallView) c).setVolume(vidVol());
        }
    }

    private void clearVideo() {
        curVid = null;
        vidSlot.removeAllViews();
    }

    private void applyBackdrop(GameInfo g) {
        int mode = store.geti("con_bg", 0);
        float k = store.geti("con_bright", 100) / 100f;
        if (mode == 2 || g == null) {
            clearVideo();
            bgImg.animate().alpha(0f).setDuration(200).start();
            return;
        }
        java.io.File vf = bannerVid(getContext(), g.pkg);
        if (mode == 0 && store.getb("con_video", true) && vf.exists()) {
            bgImg.animate().alpha(0f).setDuration(200).start();
            if (!vf.equals(curVid)) {
                curVid = vf;
                vidSlot.removeAllViews();
                VideoWallView v = makeVideo(vf);
                v.setAlpha(0f);
                vidSlot.addView(v, new LayoutParams(-1, -1));
                v.animate().alpha(1f).setDuration(500).start();
            }
            vidSlot.setAlpha(k);
            return;
        }
        fadeOutVideo();
        Drawable d = null;
        float target = 0.95f;
        if (mode == 0) {
            java.io.File bi = bannerImg(getContext(), g.pkg);
            if (bi.exists()) {
                android.graphics.Bitmap bm = decode(bi, 1600);
                if (bm != null) d = new android.graphics.drawable.BitmapDrawable(getResources(), bm);
            }
            if (d == null) d = host.banner(g);
        }
        if (d == null) {
            d = ambient(host.cover(g));
            target = 0.8f;
        }
        if (d == null) {
            bgImg.animate().alpha(0f).setDuration(200).start();
            return;
        }
        Drawable old = bgImg.getDrawable();
        if (old != null && bgImg.getAlpha() > 0.05f) {
            android.graphics.drawable.TransitionDrawable td = new android.graphics.drawable.TransitionDrawable(new Drawable[]{old, d});
            td.setCrossFadeEnabled(true);
            bgImg.setImageDrawable(td);
            td.startTransition(500);
            bgImg.animate().alpha(target * k).setDuration(500).start();
        } else {
            bgImg.setImageDrawable(d);
            bgImg.setAlpha(0.15f * k);
            ObjectAnimator.ofFloat(bgImg, View.ALPHA, 0.15f * k, target * k).setDuration(500).start();
        }
    }

    /** video latar memudar pelan, bukan langsung hilang */
    private void fadeOutVideo() {
        curVid = null;
        for (int i = vidSlot.getChildCount() - 1; i >= 0; i--) {
            final View c = vidSlot.getChildAt(i);
            c.animate().alpha(0f).setDuration(500).withEndAction(() -> vidSlot.removeView(c)).start();
        }
    }

    /** latar suasana dari warna ikon game: gambar kecil diperbesar sehingga halus seperti buram */
    private Drawable ambient(Drawable cover) {
        if (cover == null) return null;
        try {
            android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(24, 14, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            cv.drawColor(0xFF10121A);
            android.graphics.Rect old = cover.copyBounds();
            cover.setBounds(-6, -14, 30, 28);
            cover.draw(cv);
            cover.setBounds(old);
            android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(getResources(), bm);
            bd.setFilterBitmap(true);
            return bd;
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------ layar utama
    private void goHome() {
        stage = ST_HOME;
        buildHome();
    }

    private void buildHome() {
        int lay = store.geti("con_layout", 0);
        sideOn = lay == 2;
        v3On = lay == 3;
        if (sideOn) { v2On = false; buildHomeSide(); return; }
        if (v3On) { buildHomeV3(); return; }
        tabViews.clear();
        cards.clear();
        cur = listFor(tab);
        if (sel >= cur.size()) sel = Math.max(0, cur.size() - 1);
        bokeh.setVisibility(store.getb("con_bokeh", false) ? VISIBLE : GONE);

        FrameLayout f = new FrameLayout(getContext());
        v2On = store.geti("con_layout", 0) == 1;

        // kiri atas: tab kategori
        LinearLayout tabs = u.hbox();
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        if (v2On) {
            TextView wm = u.tv("\u25C6 AQXO", 14, 0xFFFFFFFF, true);
            wm.setPadding(dp(2), dp(4), dp(18), dp(4));
            tabs.addView(wm);
        }
        for (int i = 0; i < tabCount(); i++) {
            final int ti = i;
            TextView t = u.tv(tabName(i, false), 13, 0xFFFFFFFF, false);
            t.setPadding(dp(6), dp(4), dp(14), dp(4));
            t.setOnClickListener(v -> { host.tick(); setTab(ti); });
            tabViews.add(t);
            tabs.addView(t);
        }
        paintTabs();
        HorizontalScrollView tabsSv = new HorizontalScrollView(getContext());
        tabsSv.setHorizontalScrollBarEnabled(false);
        tabsSv.addView(tabs);
        f.addView(tabsSv, fp(Math.round(sw() * 0.6f), -2, Gravity.TOP | Gravity.START, 0.054f, 0.035f, 0, 0));

        // kanan atas: cari (pustaka), pengaturan, pengguna, jam
        LinearLayout tr = u.hbox();
        tr.setGravity(Gravity.CENTER_VERTICAL);
        int ib = dp(32);
        View chat = iconBtn(7, 32, 0x30FFFFFF);
        chat.setOnClickListener(v -> { host.tick(); host.miru(); });
        tr.addView(chat, u.lpm(ib, ib, 0, 0, 8, 0));
        View trophy = iconBtn(3, 32, 0x30FFD76A);
        ((IconView) ((FrameLayout) trophy).getChildAt(0)).tint = 0xFFFFD76A;
        trophy.setOnClickListener(v -> { host.tick(); openAch(); });
        tr.addView(trophy, u.lpm(ib, ib, 0, 0, 8, 0));
        View search = iconBtn(4, 32, 0x26FFFFFF);
        search.setOnClickListener(v -> { host.tick(); openLib(); });
        tr.addView(search, u.lpm(ib, ib, 0, 0, 8, 0));
        tr.addView(new View(getContext()), u.lpm(dp(4), dp(1), 0, 0, 0, 0));

        // kapsul status: pengguna, baterai, jam
        LinearLayout cap = u.hbox();
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.setBackground(u.rr(tintA(0x40, 0x26FFFFFF), 20));
        cap.setPadding(dp(3), dp(3), dp(14), dp(3));
        FrameLayout avw = new FrameLayout(getContext());
        GradientDrawable ring = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFFFFFF, u.accent, 0xFFFFD76A});
        ring.setShape(GradientDrawable.OVAL);
        avw.setBackground(ring);
        avw.setPadding(dp(2), dp(2), dp(2), dp(2));
        File ph = logoFile(getContext(), "__user__");
        android.graphics.Bitmap pb = ph.exists() ? decode(ph, 160) : null;
        if (pb != null) {
            ImageView piv = new ImageView(getContext());
            piv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            piv.setImageBitmap(pb);
            piv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
            });
            piv.setClipToOutline(true);
            avw.addView(piv, new LayoutParams(-1, -1));
        } else {
            GradientDrawable inner = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A2D3A, 0xFF11131B});
            inner.setShape(GradientDrawable.OVAL);
            TextView av = u.tv(userName().substring(0, 1).toUpperCase(Locale.getDefault()), 13, 0xFFFFFFFF, true);
            av.setGravity(Gravity.CENTER);
            av.setBackground(inner);
            avw.addView(av, new LayoutParams(-1, -1));
        }
        View dot = new View(getContext());
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFF3DDC84);
        dg.setStroke(Math.max(1, dp(2)), 0xFF11131B);
        dot.setBackground(dg);
        avw.addView(dot, new LayoutParams(dp(9), dp(9), Gravity.BOTTOM | Gravity.END));
        avw.setOnClickListener(v -> { host.tick(); Achievements.flag(store, "userscr"); showUser(); checkAch(); });
        cap.addView(avw, u.lpm(dp(30), dp(30), 0, 0, 10, 0));
        if (store.getb("con_clock", true)) {
            int bt = battery();
            if (bt >= 0) {
                IconView bi = new IconView(getContext(), 6);
                bi.level = bt;
                cap.addView(bi, u.lpm(dp(20), dp(14), 0, 0, 3, 0));
                cap.addView(u.tv(bt + "%", 11, 0xCCFFFFFF, false), u.lpm(-2, -2, 0, 0, 10, 0));
            }
            cap.addView(clockView(13));
        }
        tr.addView(cap);
        f.addView(tr, fp(-2, -2, Gravity.TOP | Gravity.END, 0, 0.035f, 0.035f, 0));

        if (v2On) {
            buildShelfV2(f);
        } else {
        // deretan ikon game kecil di atas; kartu terpilih sedikit lebih besar
            int cs = cardPx();
            int gap = Math.max(dp(2), Math.round(sw() * 0.004f));
            shelf = new Shelf(getContext(), cs + gap, d -> {
                int ns = Math.max(0, Math.min(cur.size() - 1, sel + d));
                if (ns != sel) { sel = ns; focusSel(true); }
            });
            shelf.setClipChildren(false);
            shelfCs = cs;
            shelfGap = gap;
            for (int i = 0; i < cur.size(); i++) {
                View c = card(cur.get(i), i, cs);
                cards.add(c);
                shelf.addView(c, new LayoutParams(cs, cs, Gravity.TOP | Gravity.START));
            }
            // ubin pustaka di ujung kiri
            TextView lib = u.tv("\u25A6", cs * 0.3f / u.d, 0xFFFFFFFF, true);
            lib.setGravity(Gravity.CENTER);
            lib.setBackground(u.rr(tintA(0x66, 0x55222630), 9));
            lib.setOnClickListener(v -> { host.tick(); openLib(); });
            shelf.addView(lib, new LayoutParams(cs, cs, Gravity.TOP | Gravity.START));
            lib.setTranslationX(Math.round(sw() * 0.044f));
            if (cur.isEmpty()) {
                TextView em = u.tv(tab == 1 ? "Belum ada game favorit." : tab == 2 ? "Belum ada riwayat main." : "Belum ada game di AQXO. Tambahkan lewat Desktop.", 12, 0xAAFFFFFF, false);
                LayoutParams el = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
                el.leftMargin = focusPx();
                el.topMargin = cs / 3;
                shelf.addView(em, el);
            }
            LayoutParams sl = new LayoutParams(-1, Math.round(cs * 1.9f), Gravity.TOP);
            sl.topMargin = Math.round(sh() * 0.115f);
            f.addView(shelf, sl);
        }

        // judul besar, keterangan, tombol
        LinearLayout hero = u.vbox();
        heroLogo = new ImageView(getContext());
        heroLogo.setAdjustViewBounds(true);
        heroLogo.setScaleType(ImageView.ScaleType.FIT_START);
        heroLogo.setMaxHeight(Math.round(sh() * 0.17f));
        heroLogo.setMaxWidth(Math.round(sw() * 0.4f));
        heroLogo.setVisibility(GONE);
        hero.addView(heroLogo, new LinearLayout.LayoutParams(-2, -2));
        int tsz = store.geti("con_titlesz", 1);
        heroTitle = u.tv("", v2On ? (tsz == 0 ? 15 : tsz == 2 ? 22 : 18) : tsz == 0 ? 19 : tsz == 2 ? 30 : 24, 0xFFFFFFFF, false);
        heroTitle.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        heroTitle.setMaxLines(1);
        heroTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heroSub = u.tv("", v2On ? 10 : 12, 0xBBFFFFFF, false);
        heroSub.setMaxLines(2);
        heroSub.setVisibility(store.getb("con_showdesc", true) ? VISIBLE : GONE);
        hero.addView(heroTitle);
        hero.addView(heroSub, u.lpm(-2, -2, 0, Math.round(sh() * 0.035f / u.d), 0, 0));
        LinearLayout acts = u.hbox();
        acts.setGravity(Gravity.CENTER_VERTICAL);
        TextView play = u.tv("Main", 13, themed() ? onAccent() : 0xFFFFFFFF, true);
        play.setGravity(Gravity.CENTER);
        play.setBackground(u.rr(tintA(0xF2, 0x992A2F3A), 22));
        play.setOnClickListener(v -> { host.tick(); launchSel(); });
        acts.addView(play, new LinearLayout.LayoutParams(Math.round(sw() * (v2On ? 0.11f : 0.17f)), Math.round(sh() * (v2On ? 0.07f : 0.09f))));
        TextView more = u.tv("\u22EF", 16, 0xFFFFFFFF, true);
        more.setGravity(Gravity.CENTER);
        more.setBackground(u.rr(tintA(0x55, 0x992A2F3A), 22));
        more.setOnClickListener(v -> { host.tick(); gameSheet(); });
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(Math.round(sh() * (v2On ? 0.07f : 0.09f)), Math.round(sh() * (v2On ? 0.07f : 0.09f)));
        mp.leftMargin = dp(10);
        acts.addView(more, mp);
        acts.setVisibility(store.getb("con_showbtns", true) ? VISIBLE : GONE);
        hero.addView(acts, u.lpm(-2, -2, 0, Math.round(sh() * 0.05f / u.d), 0, 0));
        LayoutParams hl = new LayoutParams(Math.round(sw() * 0.55f), -2, Gravity.TOP | Gravity.START);
        hl.leftMargin = v2On ? v2X0 : focusPx() - dp(2);
        hl.topMargin = Math.round(sh() * (v2On ? 0.6f : 0.5f));
        f.addView(hero, hl);

        // status di kanan, sejajar tombol
        heroTag = u.tv("", 11, 0xFFFFFFFF, true);
        heroTag.setPadding(dp(10), dp(5), dp(10), dp(5));
        heroTag.setBackground(u.rr(tintA(0x55, 0x99222630), 14));
        heroTag.setVisibility(store.getb("con_showtag", true) && !v2On ? VISIBLE : GONE);
        f.addView(heroTag, fp(-2, -2, Gravity.TOP | Gravity.END, 0, 0.775f, 0.06f, 0));
        if (v2On) buildPanelsV2(f);

        View hb = hintBar(new String[][]{{"Y", "Pustaka"}, {"X", "Detail"}, {"A", "Main"}},
                this::openLib, this::detailSel, this::launchSel);
        f.addView(hb, fp(-2, -2, Gravity.BOTTOM | Gravity.END, 0, 0, 0.06f, 0.035f));

        swap(f);
        focusSel(false);
    }

    // ------------------------------------------------------------ tata letak V3 (simpel: deretan kartu + dok)
    private boolean v3On;
    private int v3Cs, v3Cw, v3Gap, v3X0, v3First, v3Vis, v3Bw, v3InfoW;
    private float v3Shift;
    private boolean v3BannerOn;
    private FrameLayout v3Banner;
    private ImageView v3BannerImg;
    private TextView v3BannerTitle, v3BannerSub;
    private LinearLayout v3Hero;
    private final Runnable v3Rest = this::v3ShowBanner;
    private String v3ThumbPkg = "";
    private LinearLayout v3Info;
    private TextView v3Pct;

    private final List<View> dockTabs = new ArrayList<>();

    private View dockSep() {
        View v = new View(getContext());
        v.setBackgroundColor(0x33FFFFFF);
        return v;
    }

    private View dockIcon(int kind, int color, boolean fill, boolean active, Runnable r) {
        FrameLayout fl = new FrameLayout(getContext());
        DockIcon di = new DockIcon(getContext(), kind, color, fill);
        fl.addView(di, new LayoutParams(dp(24), dp(24), Gravity.CENTER));
        if (active) {
            View d = new View(getContext());
            d.setBackground(u.rr(color, 4));
            fl.addView(d, new LayoutParams(dp(4), dp(4), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        }
        fl.setOnClickListener(v -> { host.tick(); r.run(); });
        return fl;
    }

    /** ikon dok gambar sendiri: 0 rumah, 1 hati, 2 jam, 3 kotak-kotak, 4 bintang, 5 obrolan, 6 putar, 7 dadu, 8 daya */
    private static final class DockIcon extends View {
        private final int kind, color;
        private final boolean fill;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        DockIcon(Context c, int kind, int color, boolean fill) { super(c); this.kind = kind; this.color = color; this.fill = fill; }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), m = w * 0.1f;
            p.setColor(color);
            p.setStrokeWidth(Math.max(2f, w * 0.085f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStyle(fill ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
            android.graphics.Path pa = new android.graphics.Path();
            switch (kind) {
                case 0:
                    pa.moveTo(m, h * 0.48f); pa.lineTo(w / 2f, m); pa.lineTo(w - m, h * 0.48f);
                    pa.moveTo(w * 0.2f, h * 0.42f); pa.lineTo(w * 0.2f, h - m); pa.lineTo(w * 0.8f, h - m); pa.lineTo(w * 0.8f, h * 0.42f);
                    cv.drawPath(pa, p);
                    break;
                case 1:
                    pa.moveTo(w / 2f, h * 0.88f);
                    pa.cubicTo(-w * 0.1f, h * 0.5f, w * 0.15f, h * 0.05f, w / 2f, h * 0.3f);
                    pa.cubicTo(w * 0.85f, h * 0.05f, w * 1.1f, h * 0.5f, w / 2f, h * 0.88f);
                    cv.drawPath(pa, p);
                    break;
                case 2:
                    cv.drawCircle(w / 2f, h / 2f, w / 2f - m, p);
                    cv.drawLine(w / 2f, h / 2f, w / 2f, h * 0.25f, p);
                    cv.drawLine(w / 2f, h / 2f, w * 0.7f, h * 0.6f, p);
                    break;
                case 3: {
                    float g = w * 0.08f, s2 = (w - 2 * m - g) / 2f;
                    for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                        float x = m + a * (s2 + g), y = m + b * (s2 + g);
                        cv.drawRoundRect(new android.graphics.RectF(x, y, x + s2, y + s2), w * 0.06f, w * 0.06f, p);
                    }
                    break;
                }
                case 4: {
                    float cx = w / 2f, cy = h * 0.54f, ro = w * 0.46f, ri = ro * 0.45f;
                    for (int i = 0; i < 10; i++) {
                        double an = -Math.PI / 2 + i * Math.PI / 5;
                        float r2 = i % 2 == 0 ? ro : ri;
                        float x = cx + (float) Math.cos(an) * r2, y = cy + (float) Math.sin(an) * r2;
                        if (i == 0) pa.moveTo(x, y); else pa.lineTo(x, y);
                    }
                    pa.close();
                    cv.drawPath(pa, p);
                    break;
                }
                case 5:
                    cv.drawRoundRect(new android.graphics.RectF(m, m, w - m, h * 0.72f), w * 0.2f, w * 0.2f, p);
                    pa.moveTo(w * 0.3f, h * 0.72f); pa.lineTo(w * 0.25f, h - m); pa.lineTo(w * 0.5f, h * 0.72f);
                    cv.drawPath(pa, p);
                    break;
                case 6:
                    pa.moveTo(w * 0.28f, m); pa.lineTo(w - m, h / 2f); pa.lineTo(w * 0.28f, h - m); pa.close();
                    cv.drawPath(pa, p);
                    break;
                case 7: {
                    cv.drawRoundRect(new android.graphics.RectF(m, m, w - m, h - m), w * 0.2f, w * 0.2f, p);
                    p.setStyle(Paint.Style.FILL);
                    float r2 = w * 0.06f;
                    cv.drawCircle(w * 0.32f, h * 0.32f, r2, p); cv.drawCircle(w * 0.68f, h * 0.32f, r2, p);
                    cv.drawCircle(w / 2f, h / 2f, r2, p);
                    cv.drawCircle(w * 0.32f, h * 0.68f, r2, p); cv.drawCircle(w * 0.68f, h * 0.68f, r2, p);
                    break;
                }
                default: {
                    float r2 = w * 0.36f;
                    cv.drawArc(new android.graphics.RectF(w / 2f - r2, h / 2f - r2 + h * 0.04f, w / 2f + r2, h / 2f + r2 + h * 0.04f), -55, 290, false, p);
                    cv.drawLine(w / 2f, m, w / 2f, h * 0.48f, p);
                }
            }
        }
    }

    private View dockBtn(String glyph, Runnable r) {
        TextView t = u.tv(glyph, 16, 0xFFFFFFFF, false);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        return t;
    }

    private void buildHomeV3() {
        tabViews.clear();
        cards.clear();
        cur = listFor(tab);
        if (sel >= cur.size()) sel = Math.max(0, cur.size() - 1);
        v2On = true;
        bokeh.setVisibility(store.getb("con_bokeh", false) ? VISIBLE : GONE);
        FrameLayout f = new FrameLayout(getContext());

        // lapisan gelap tipis agar latar yang bergerak tidak mengganggu
        View scrim = new View(getContext());
        scrim.setBackgroundColor(0x66000000);
        f.addView(scrim, new LayoutParams(-1, -1));

        // jam kecil di kanan atas
        TextView ck = clockView(15);
        f.addView(ck, fp(-2, -2, Gravity.TOP | Gravity.END, 0, 0.05f, 0.05f, 0));

        // karusel kartu potret di tengah layar
        v3Cs = Math.round(sh() * 0.5f * cardMul());
        v3Cw = Math.round(v3Cs / 1.42f);
        v3Gap = Math.round(v3Cs * 0.1f);
        v3X0 = (sw() - v3Cw) / 2;
        v3First = 0;
        v3Shift = 0f;
        v3BannerOn = false;
        v3MediaIdx = -1;
        v3Cards.clear();
        if (v3NeedCenter) { sel = cur.isEmpty() ? 0 : (cur.size() - 1) / 2; v3NeedCenter = false; }
        shelfCs = v3Cs;
        shelfGap = v3Gap;
        shelf = new Shelf(getContext(), Math.round(v3Cw * 0.85f), d -> {
            int ns = Math.max(0, Math.min(cur.size() - 1, sel + d));
            if (ns != sel) { sel = ns; focusSel(true); }
        });
        shelf.setClipChildren(false);
        for (int i = 0; i < cur.size(); i++) {
            V3Card vc = makeV3Card(cur.get(i), i);
            vc.root.setCameraDistance(sw() * 4f);
            v3Cards.add(vc);
            cards.add(vc.root);
            shelf.addView(vc.root, new LayoutParams(v3Cw, v3Cs, Gravity.TOP | Gravity.START));
        }
        if (cur.isEmpty()) {
            TextView em = u.tv(tab == 1 ? "Belum ada game favorit." : tab == 2 ? "Belum ada riwayat main." : "Belum ada game di AQXO. Tambahkan lewat Desktop.", 12, 0xAAFFFFFF, false);
            LayoutParams el = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            el.leftMargin = sw() / 2 - dp(100);
            el.topMargin = v3Cs / 2;
            shelf.addView(em, el);
        }
        LayoutParams sl = new LayoutParams(-1, Math.round(v3Cs * 1.2f), Gravity.TOP);
        sl.topMargin = Math.round(sh() * 0.4f - v3Cs * 0.6f);
        f.addView(shelf, sl);

        // judul disimpan di kartu; objek ini hanya agar logika umum tetap jalan
        heroLogo = new ImageView(getContext());
        heroLogo.setVisibility(GONE);
        heroTitle = u.tv("", 12, 0xFFFFFFFF, true);
        heroTitle.setVisibility(GONE);
        heroSub = null;
        heroTag = null;
        v3Hero = null;
        v3Pct = null;

        // dok tombol: ikon digambar sendiri, latar tipis
        LinearLayout dock = u.hbox();
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setBackground(u.rr(tintA(0x30, 0x55000000), 30));
        dock.setPadding(dp(14), dp(2), dp(14), dp(2));
        int bs = dp(46);
        int[] tk = {0, 1, 2};
        for (int i = 0; i < 3; i++) {
            final int ti = i;
            dock.addView(dockIcon(tk[i], i == tab ? u.accent : 0xFFFFFFFF, false, i == tab, () -> setTab(ti)), new LinearLayout.LayoutParams(bs, bs));
        }
        dock.addView(dockIcon(3, 0xFFFFFFFF, false, false, this::openLib), new LinearLayout.LayoutParams(bs, bs));
        dock.addView(dockSep(), u.lpm(dp(1), dp(22), 6, 0, 6, 0));
        dock.addView(dockIcon(4, 0xFFFFD76A, true, false, this::openAch), new LinearLayout.LayoutParams(bs, bs));
        dock.addView(dockIcon(5, 0xFFFFFFFF, false, false, () -> host.miru()), new LinearLayout.LayoutParams(bs, bs));
        dock.addView(dockIcon(6, 0xFFFFFFFF, true, false, this::launchSel), new LinearLayout.LayoutParams(bs, bs));
        dock.addView(dockIcon(7, 0xFFFFFFFF, false, false, () -> {
            if (cur.isEmpty()) return;
            sel = new java.util.Random().nextInt(cur.size());
            focusSel(true);
        }), new LinearLayout.LayoutParams(bs, bs));
        dock.addView(dockSep(), u.lpm(dp(1), dp(22), 6, 0, 6, 0));
        FrameLayout avw = new FrameLayout(getContext());
        File ph = logoFile(getContext(), "__user__");
        android.graphics.Bitmap pb2 = ph.exists() ? decode(ph, 120) : null;
        ImageView aiv = new ImageView(getContext());
        aiv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (pb2 != null) aiv.setImageBitmap(pb2);
        else aiv.setBackground(u.rr(u.accent, 40));
        aiv.setClipToOutline(true);
        aiv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        avw.addView(aiv, new LayoutParams(dp(30), dp(30), Gravity.CENTER));
        View dot = new View(getContext());
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFF3DDC84);
        dg.setStroke(dp(1), 0xFF11131B);
        dot.setBackground(dg);
        avw.addView(dot, new LayoutParams(dp(9), dp(9), Gravity.BOTTOM | Gravity.END));
        avw.setOnClickListener(v -> { host.tick(); Achievements.flag(store, "userscr"); showUser(); checkAch(); });
        dock.addView(avw, new LinearLayout.LayoutParams(bs, bs));
        dock.addView(dockIcon(8, 0xFFFFFFFF, false, false, this::powerMenu), new LinearLayout.LayoutParams(bs, bs));
        f.addView(dock, fp(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0.04f));

        swap(f);
        focusSel(false);
        // kartu muncul dari bawah seperti pop up, bergiliran dari tengah
        for (int i = 0; i < cards.size(); i++) {
            View c = cards.get(i);
            int ad = Math.abs(i - sel);
            c.setTranslationY(v3Cs * 0.1f + v3Cs * 0.45f);
            c.setAlpha(0f);
            placeV3(c, i, i == sel, true, 420);
            c.animate().setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).setDuration(420).setStartDelay(ad * 50L);
        }
        dock.setTranslationY(dp(90));
        dock.animate().translationY(0).setDuration(480).setStartDelay(200).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    // ------------------------------------------------------------ tata letak V3: rel ikon kiri, hero, daftar game di kanan
    private boolean sideOn, sideHidden, sideNeedStart = true;
    private LinearLayout sideHero;
    private int sideCs, sidePw;
    private View sideClock;
    private TextView sideChev;

    private void buildHomeSide() {
        tabViews.clear();
        cards.clear();
        cur = listFor(tab);
        if (sel >= cur.size()) sel = Math.max(0, cur.size() - 1);
        v3On = false;
        sideHero = null;
        if (sideNeedStart) { sel = cur.size() > 1 ? 1 : 0; sideNeedStart = false; }
        sideHidden = store.getb("con_sidehide", false);
        bokeh.setVisibility(store.getb("con_bokeh", false) ? VISIBLE : GONE);
        FrameLayout f = new FrameLayout(getContext());
        int railW = Math.round(sw() * 0.065f);
        sidePw = Math.round(sw() * 0.16f);
        sideCs = Math.round(sidePw * 0.74f * cardMul());

        // lapisan gelap agar teks terbaca
        View sc1 = new View(getContext());
        sc1.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xAA000000, 0x00000000}));
        f.addView(sc1, new LayoutParams(Math.round(sw() * 0.75f), -1, Gravity.START));
        View sc2 = new View(getContext());
        sc2.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xD0000000}));
        f.addView(sc2, new LayoutParams(-1, Math.round(sh() * 0.6f), Gravity.BOTTOM));

        // rel ikon di kiri
        LinearLayout rail = u.vbox();
        rail.setBackgroundColor(0xB30B0D12);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(0, dp(10), 0, dp(10));
        int bs = Math.min(dp(36), (sh() - dp(30)) / 8);
        FrameLayout avw = new FrameLayout(getContext());
        File ph = logoFile(getContext(), "__user__");
        android.graphics.Bitmap pb = ph.exists() ? decode(ph, 120) : null;
        ImageView aiv = new ImageView(getContext());
        aiv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (pb != null) aiv.setImageBitmap(pb); else aiv.setBackground(u.rr(u.accent, 40));
        aiv.setClipToOutline(true);
        aiv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        avw.addView(aiv, new LayoutParams(bs - dp(8), bs - dp(8), Gravity.CENTER));
        View dot = new View(getContext());
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFF3DDC84);
        dg.setStroke(dp(1), 0xFF0B0D12);
        dot.setBackground(dg);
        avw.addView(dot, new LayoutParams(dp(8), dp(8), Gravity.BOTTOM | Gravity.END));
        avw.setOnClickListener(v -> { host.tick(); Achievements.flag(store, "userscr"); showUser(); checkAch(); });
        rail.addView(avw, new LinearLayout.LayoutParams(bs, bs));
        rail.addView(new View(getContext()), new LinearLayout.LayoutParams(1, dp(8)));
        String[] tk = {"", "", ""};
        for (int i = 0; i < 3; i++) {
            final int ti = i;
            rail.addView(dockIcon(i, i == tab ? u.accent : 0xFFFFFFFF, false, i == tab, () -> setTab(ti)), new LinearLayout.LayoutParams(bs, bs));
        }
        rail.addView(dockIcon(3, 0xFFFFFFFF, false, false, this::openLib), new LinearLayout.LayoutParams(bs, bs));
        rail.addView(dockIcon(4, 0xFFFFD76A, true, false, this::openAch), new LinearLayout.LayoutParams(bs, bs));
        rail.addView(dockIcon(5, 0xFFFFFFFF, false, false, () -> host.miru()), new LinearLayout.LayoutParams(bs, bs));
        rail.addView(new View(getContext()), new LinearLayout.LayoutParams(1, 0, 1f));
        rail.addView(dockIcon(8, 0xFFFFFFFF, false, false, this::powerMenu), new LinearLayout.LayoutParams(bs, bs));
        f.addView(rail, new LayoutParams(railW, -1, Gravity.START));

        // kolom cari
        LinearLayout sp = u.hbox();
        sp.setGravity(Gravity.CENTER_VERTICAL);
        sp.setBackground(u.rr(0x55FFFFFF, 20));
        sp.setPadding(dp(12), dp(6), dp(18), dp(6));
        IconView si = new IconView(getContext(), 4);
        sp.addView(si, u.lpm(dp(14), dp(14), 0, 0, 8, 0));
        sp.addView(u.tv("Cari game\u2026", 11, 0xCCFFFFFF, false));
        sp.setOnClickListener(v -> { host.tick(); openLib(); });
        f.addView(sp, fp(-2, -2, Gravity.TOP | Gravity.START, 0.065f + 0.025f, 0.05f, 0, 0));

        // jam di sebelah panel kanan
        TextView ck = clockView(14);
        LayoutParams ckp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        ckp.rightMargin = sidePw + dp(16);
        ckp.topMargin = Math.round(sh() * 0.05f);
        f.addView(ck, ckp);
        sideClock = ck;

        // hero: judul, keterangan, tombol
        LinearLayout hero = u.vbox();
        heroLogo = new ImageView(getContext());
        heroLogo.setAdjustViewBounds(true);
        heroLogo.setScaleType(ImageView.ScaleType.FIT_START);
        heroLogo.setMaxHeight(Math.round(sh() * 0.18f));
        heroLogo.setMaxWidth(Math.round(sw() * 0.35f));
        heroLogo.setVisibility(GONE);
        hero.addView(heroLogo, new LinearLayout.LayoutParams(-2, -2));
        heroTitle = u.tv("", 26, 0xFFFFFFFF, true);
        heroTitle.setMaxLines(1);
        heroTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heroSub = u.tv("", 11, 0xDDFFFFFF, false);
        heroSub.setMaxLines(3);
        heroSub.setVisibility(store.getb("con_showdesc", true) ? VISIBLE : GONE);
        heroTag = null;
        hero.addView(heroTitle);
        hero.addView(heroSub, u.lpm(-2, -2, 0, 6, 0, 0));
        LinearLayout acts = u.hbox();
        acts.setGravity(Gravity.CENTER_VERTICAL);
        TextView play = u.tv("\u25B6  " + I18n.t("Main"), 13, 0xFFFFFFFF, true);
        play.setGravity(Gravity.CENTER);
        play.setBackground(u.rr(0xA0707680, 8));
        play.setOnClickListener(v -> { host.tick(); launchSel(); });
        acts.addView(play, new LinearLayout.LayoutParams(Math.round(sw() * 0.12f), Math.round(sh() * 0.075f)));
        TextView more = u.tv("\u22EF", 16, 0xFFFFFFFF, true);
        more.setGravity(Gravity.CENTER);
        more.setBackground(u.rr(0x66707680, 8));
        more.setOnClickListener(v -> { host.tick(); gameSheet(); });
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(Math.round(sh() * 0.075f), Math.round(sh() * 0.075f));
        mp.leftMargin = dp(8);
        acts.addView(more, mp);
        acts.setVisibility(store.getb("con_showbtns", true) ? VISIBLE : GONE);
        hero.addView(acts, u.lpm(-2, -2, 0, 12, 0, 0));
        LayoutParams hl = new LayoutParams(Math.round(sw() * 0.46f), -2, Gravity.BOTTOM | Gravity.START);
        hl.leftMargin = railW + Math.round(sw() * 0.035f);
        hl.bottomMargin = Math.round(sh() * 0.1f);
        f.addView(hero, hl);
        sideHero = hero;

        // panel daftar game di kanan (vertikal)
        shelf = new Shelf(getContext(), Math.round(sideCs * 0.8f), d -> {
            int ns = Math.max(0, Math.min(cur.size() - 1, sel + d));
            if (ns != sel) { sel = ns; focusSel(true); }
        });
        shelf.vertical = true;
        GradientDrawable pbg = new GradientDrawable();
        pbg.setColor(0xEB0E1014);
        float pr = dp(20);
        pbg.setCornerRadii(new float[]{pr, pr, 0, 0, 0, 0, pr, pr});
        shelf.setBackground(pbg);
        shelfCs = sideCs;
        for (int i = 0; i < cur.size(); i++) {
            View c = card(cur.get(i), i, sideCs);
            cards.add(c);
            shelf.addView(c, new LayoutParams(sideCs, sideCs, Gravity.TOP | Gravity.START));
        }
        if (cur.isEmpty()) {
            TextView em = u.tv(tab == 1 ? "Belum ada game favorit." : tab == 2 ? "Belum ada riwayat main." : "Belum ada game di AQXO. Tambahkan lewat Desktop.", 11, 0xAAFFFFFF, false);
            em.setPadding(dp(14), 0, dp(14), 0);
            LayoutParams el = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.START);
            shelf.addView(em, el);
        }
        f.addView(shelf, new LayoutParams(sidePw, -1, Gravity.END));
        final TextView chev = u.tv(sideHidden ? "\u2039" : "\u203A", 16, 0xFFFFFFFF, true);
        sideChev = chev;
        chev.setGravity(Gravity.CENTER);
        chev.setBackground(u.rr(0xFF14161B, 8));
        LayoutParams cvp = new LayoutParams(dp(20), dp(44), Gravity.END | Gravity.CENTER_VERTICAL);
        cvp.rightMargin = sidePw - dp(10);
        f.addView(chev, cvp);
        chev.setOnClickListener(v -> {
            host.tick();
            sideHidden = !sideHidden;
            store.putb("con_sidehide", sideHidden);
            applySideHidden(true);
        });

        swap(f);
        focusSel(false);
        if (sideHidden) applySideHidden(false);
        else {
            shelf.setTranslationX(sidePw);
            shelf.animate().translationX(0).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        }
    }

    /** tutup atau buka panel game di kanan */
    private void applySideHidden(boolean animate) {
        if (shelf == null || sideChev == null) return;
        float sx = sideHidden ? sidePw : 0f;
        float cx = sideHidden ? sidePw - dp(10) : 0f;
        sideChev.setText(sideHidden ? "\u2039" : "\u203A");
        if (animate) {
            android.view.animation.Interpolator ip = new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f);
            shelf.animate().translationX(sx).setDuration(320).setInterpolator(ip).start();
            sideChev.animate().translationX(cx).setDuration(320).setInterpolator(ip).start();
            if (sideClock != null) sideClock.animate().translationX(sideHidden ? sidePw : 0f).setDuration(320).setInterpolator(ip).start();
        } else {
            shelf.setTranslationX(sx);
            sideChev.setTranslationX(cx);
            if (sideClock != null) sideClock.setTranslationX(sideHidden ? sidePw : 0f);
        }
    }

    private void placeSide(View c, int i, boolean on, boolean animate) {
        int n = cur.size();
        int cc = n >= 3 ? Math.max(1, Math.min(n - 2, sel)) : sel;
        int d = i - cc, ad = Math.abs(d);
        float step = sideCs * 1.08f;
        float cy = sh() / 2f;
        float ty = cy - sideCs / 2f + d * step + Math.signum(d) * sideCs * 0.12f;
        float sc = on ? 1.12f : 0.9f;
        float al = ad <= 2 ? (on ? 1f : 0.85f) : ad == 3 ? 0.3f : 0f;
        float tx = (sidePw - sideCs) / 2f;
        c.setPivotX(sideCs / 2f);
        c.setPivotY(sideCs / 2f);
        c.setTranslationZ(on ? dp(8) : 0);
        if (animate) c.animate().translationX(tx).translationY(ty).scaleX(sc).scaleY(sc).alpha(al).setDuration(420).setInterpolator(new android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)).start();
        else { c.setTranslationX(tx); c.setTranslationY(ty); c.setScaleX(sc); c.setScaleY(sc); c.setAlpha(al); }
    }

    private void updateSide(GameInfo g, boolean animate) {
        if (g == null || heroSub == null) return;
        long tot = 0;
        for (GameInfo x : listFor(0)) tot += store.launchCount(x.pkg);
        long mine = store.launchCount(g.pkg);
        int pc = tot > 0 ? Math.round(100f * mine / tot) : 0;
        heroSub.setText(heroSub.getText() + "\n" + I18n.t("Dibuka") + " " + mine + "x  \u00B7  " + I18n.t("Porsi main") + " " + pc + "%");
        if (animate && sideHero != null) {
            sideHero.animate().cancel();
            sideHero.setAlpha(0f);
            sideHero.setTranslationY(dp(10));
            sideHero.animate().alpha(1f).translationY(0f).setDuration(380).setStartDelay(60).setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
        }
    }

    private static final class V3Card {
        FrameLayout root, slot;
        ImageView art;
        TextView title, sub, pct, play;
        View grad, bar;
        RingView ring;
    }

    private final List<V3Card> v3Cards = new ArrayList<>();
    private int v3MediaIdx = -1;
    private boolean v3NeedCenter = true;

    private V3Card makeV3Card(final GameInfo g, final int idx) {
        final V3Card vc = new V3Card();
        FrameLayout r = new FrameLayout(getContext());
        vc.root = r;
        r.setClipToOutline(true);
        final int rad = dp(18);
        r.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad); }
        });
        r.setBackground(u.rr(0xFF0E1118, 18));
        Drawable cv = host.cover(g);
        ImageView bg = new ImageView(getContext());
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setImageDrawable(cv);
        bg.setScaleX(1.6f);
        bg.setScaleY(1.6f);
        r.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        View dark = new View(getContext());
        dark.setBackgroundColor(0xB3000000);
        r.addView(dark, new FrameLayout.LayoutParams(-1, -1));
        int as = Math.round(v3Cw * 0.86f), am = Math.round(v3Cw * 0.07f);
        vc.art = new ImageView(getContext());
        vc.art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        vc.art.setImageDrawable(cv);
        vc.art.setClipToOutline(true);
        final int ar = dp(14);
        vc.art.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), ar); }
        });
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(as, as, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        alp.topMargin = am;
        r.addView(vc.art, alp);
        vc.slot = new FrameLayout(getContext());
        r.addView(vc.slot, new FrameLayout.LayoutParams(-1, -1));
        vc.grad = new View(getContext());
        vc.grad.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x00000000, 0xDD000000}));
        vc.grad.setAlpha(0f);
        r.addView(vc.grad, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout tx = u.vbox();
        tx.setGravity(Gravity.BOTTOM);
        tx.setPadding(dp(12), 0, dp(12), dp(9));
        vc.title = u.tv(g.label, 12, 0xFFFFFFFF, true);
        vc.title.setMaxLines(1);
        vc.title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(vc.title);
        long lp = store.lastPlayed(g.pkg);
        vc.sub = u.tv(lp > 0 ? new SimpleDateFormat("d MMM, HH:mm", I18n.locale()).format(new Date(lp)) : I18n.t("Belum pernah dimainkan"), 8, 0xBBFFFFFF, false);
        vc.sub.setMaxLines(1);
        tx.addView(vc.sub);
        LinearLayout br = u.hbox();
        br.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout rh = new FrameLayout(getContext());
        vc.ring = new RingView(getContext(), 0f, u.accent);
        rh.addView(vc.ring, new FrameLayout.LayoutParams(-1, -1));
        vc.pct = u.tv("", 8, 0xFFFFFFFF, true);
        vc.pct.setSingleLine(true);
        vc.pct.setGravity(Gravity.CENTER);
        rh.addView(vc.pct, new FrameLayout.LayoutParams(-1, -1));
        br.addView(rh, u.lpm(dp(34), dp(34), 0, 0, 8, 0));
        vc.play = u.tv("\u25B6 " + I18n.t("Main"), 10, 0xFFFFFFFF, true);
        vc.play.setPadding(dp(10), dp(3), dp(10), dp(3));
        vc.play.setSingleLine(true);
        vc.play.setBackground(u.rr(0x55FFFFFF, 12));
        vc.play.setOnClickListener(v -> { host.tick(); launchSel(); });
        br.addView(vc.play);
        br.setVisibility(GONE);
        vc.bar = br;
        tx.addView(br, u.lpm(-2, -2, 0, 5, 0, 0));
        r.addView(tx, new FrameLayout.LayoutParams(-1, -1));
        r.setOnClickListener(v -> {
            host.tick();
            if (sel == idx) launchSel(); else { sel = idx; focusSel(true); }
        });
        r.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        return vc;
    }

    private void updateV3(GameInfo g) {
        if (g == null) return;
        long tot = 0;
        for (GameInfo x : listFor(0)) tot += store.launchCount(x.pkg);
        long mine = store.launchCount(g.pkg);
        for (int i = 0; i < v3Cards.size(); i++) {
            V3Card vc = v3Cards.get(i);
            vc.bar.setVisibility(i == sel ? VISIBLE : GONE);
            if (i == sel) {
                int pc = tot > 0 ? Math.round(100f * mine / tot) : 0;
                vc.pct.setText(pc + "%");
                vc.ring.frac = pc / 100f;
                vc.ring.invalidate();
            }
        }
    }

    /** posisi satu kartu pada karusel: kartu terpilih di tengah, tetangga miring menghadap tengah */
    private void placeV3(View c, int i, boolean on, boolean animate, int dur) {
        int d = i - sel, ad = Math.abs(d);
        float center = sw() / 2f - v3Cw / 2f;
        float sg = Math.signum(d);
        float tx = d == 0 ? center : center + sg * (v3Cw * 1.1f + (ad - 1) * v3Cw * 0.88f);
        float al = ad == 0 ? 1f : ad == 1 ? 0.95f : ad == 2 ? 0.7f : ad == 3 ? 0.4f : 0f;
        float rot = d == 0 ? 0f : sg * (20f + (ad - 1) * 6f);
        float sc = d == 0 ? 1.05f : ad == 1 ? 0.9f : ad == 2 ? 0.82f : 0.75f;
        float ty = v3Cs * 0.1f;
        c.setPivotX(v3Cw / 2f);
        c.setPivotY(v3Cs / 2f);
        float tz = dp(40) - ad * dp(8);
        if (animate) c.animate().translationX(tx).translationY(ty).translationZ(tz).scaleX(sc).scaleY(sc).rotationY(rot).alpha(al).setDuration(320).setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f)).start();
        else { c.setTranslationZ(tz); c.setTranslationX(tx); c.setTranslationY(ty); c.setScaleX(sc); c.setScaleY(sc); c.setRotationY(rot); c.setAlpha(al); }
    }

    /** pilihan berubah: tutup banner di kartu sebelumnya */
    private void v3Reset() {
        removeCallbacks(v3Rest);
        if (v3MediaIdx >= 0 && v3MediaIdx < v3Cards.size()) {
            V3Card vc = v3Cards.get(v3MediaIdx);
            vc.slot.removeAllViews();
            vc.art.setAlpha(1f);
            vc.grad.setAlpha(0f);
        }
        v3MediaIdx = -1;
        v3BannerOn = false;
    }

    /** pilihan sudah berhenti: banner (video bila ada) tampil di dalam kartu terpilih */
    private void v3ShowBanner() {
        if (stage != ST_HOME || !v3On || sel < 0 || sel >= v3Cards.size() || sel >= cur.size()) return;
        GameInfo g = cur.get(sel);
        V3Card vc = v3Cards.get(sel);
        java.io.File bv = bannerVid(getContext(), g.pkg);
        java.io.File bi = bannerImg(getContext(), g.pkg);
        View media = null;
        if (store.getb("con_video", true) && bv.exists()) {
            VideoWallView vv = new VideoWallView(getContext(), bv);
            vv.setVolume(0f);
            media = vv;
        } else if (bi.exists()) {
            android.graphics.Bitmap bm = decode(bi, 900);
            if (bm != null) {
                ImageView iv = new ImageView(getContext());
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(bm);
                media = iv;
            }
        }
        if (media == null) return;
        vc.slot.removeAllViews();
        media.setAlpha(0f);
        vc.slot.addView(media, new FrameLayout.LayoutParams(-1, -1));
        media.animate().alpha(1f).setDuration(350).start();
        vc.art.animate().alpha(0f).setDuration(350).start();
        vc.grad.animate().alpha(1f).setDuration(350).start();
        v3MediaIdx = sel;
        v3BannerOn = true;
    }

    // ------------------------------------------------------------ tata letak V2
    private boolean v2On;
    private int v2X0, v2WW, v2WH, v2Cs, v2Gap;
    private FrameLayout v2Wide;
    private ImageView v2Bg, v2Cover;
    private TextView v2Title, v2Pct, v2Cnt;
    private RingView v2Ring;
    private TextView v2Act1, v2Act2;
    private LinearLayout v2Recent;

    private TextView v2Lbl(String t) {
        TextView x = u.tv(t, 8, 0x99FFFFFF, false);
        return x;
    }

    private void buildShelfV2(FrameLayout f) {
        v2Cs = Math.round(sw() * 0.062f * cardMul());
        v2Gap = Math.max(dp(4), Math.round(sw() * 0.008f));
        v2WH = Math.round(v2Cs * 1.55f);
        v2WW = Math.round(sw() * 0.33f);
        v2X0 = Math.round(sw() * 0.054f);
        shelfCs = v2Cs;
        shelfGap = v2Gap;
        shelf = new Shelf(getContext(), v2Cs + v2Gap, d -> {
            int ns = Math.max(0, Math.min(cur.size() - 1, sel + d));
            if (ns != sel) { sel = ns; focusSel(true); }
        });
        shelf.invert = true;
        shelf.setClipChildren(false);
        for (int i = 0; i < cur.size(); i++) {
            View c = card(cur.get(i), i, v2Cs);
            cards.add(c);
            shelf.addView(c, new LayoutParams(v2Cs, v2Cs, Gravity.TOP | Gravity.START));
        }
        // kartu lebar untuk game terpilih
        v2Wide = new FrameLayout(getContext());
        v2Wide.setClipToOutline(true);
        final int rad = dp(16);
        v2Wide.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad); }
        });
        v2Wide.setBackground(u.rr(0xFF10131B, 16));
        v2Bg = new ImageView(getContext());
        v2Bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v2Wide.addView(v2Bg, new FrameLayout.LayoutParams(-1, -1));
        View dim = new View(getContext());
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x66000000, 0xCC0B0E16}));
        v2Wide.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        v2Cover = new ImageView(getContext());
        v2Cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v2Cover.setClipToOutline(true);
        final int r2 = dp(12);
        v2Cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r2); }
        });
        int pad = dp(10), cvs = v2WH - 2 * pad;
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(cvs, cvs, Gravity.START | Gravity.CENTER_VERTICAL);
        cl.leftMargin = pad;
        v2Wide.addView(v2Cover, cl);
        LinearLayout info = u.vbox();
        info.setGravity(Gravity.CENTER_VERTICAL);
        v2Title = u.tv("", 13, 0xFFFFFFFF, true);
        v2Title.setMaxLines(2);
        v2Title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(v2Title);
        LinearLayout st = u.hbox();
        st.setGravity(Gravity.CENTER_VERTICAL);
        v2Ring = new RingView(getContext(), 0f, u.accent);
        st.addView(v2Ring, new LinearLayout.LayoutParams(dp(28), dp(28)));
        LinearLayout pc = u.vbox();
        pc.setPadding(dp(6), 0, dp(16), 0);
        v2Pct = u.tv("0%", 11, 0xFFFFFFFF, true);
        pc.addView(v2Pct);
        pc.addView(v2Lbl(I18n.t("Porsi main")));
        st.addView(pc);
        TextView ic = u.tv("\u25B6", 10, 0xFFFFD76A, true);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(u.rr(0x33FFD76A, 40));
        st.addView(ic, new LinearLayout.LayoutParams(dp(22), dp(22)));
        LinearLayout cc = u.vbox();
        cc.setPadding(dp(6), 0, 0, 0);
        v2Cnt = u.tv("0", 11, 0xFFFFFFFF, true);
        cc.addView(v2Cnt);
        cc.addView(v2Lbl(I18n.t("Dibuka")));
        st.addView(cc);
        info.addView(st, u.lpm(-2, -2, 0, 8, 0, 0));
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(-1, -1);
        il.leftMargin = v2WH + dp(4);
        il.rightMargin = dp(12);
        v2Wide.addView(info, il);
        v2Wide.setOnClickListener(v -> { host.tick(); launchSel(); });
        v2Wide.setOnLongClickListener(v -> { if (sel < cur.size()) host.gameMenu(cur.get(sel)); return true; });
        shelf.addView(v2Wide, new LayoutParams(v2WW, v2WH, Gravity.TOP | Gravity.START));
        v2Wide.setTranslationX(v2X0);
        if (cur.isEmpty()) {
            v2Wide.setVisibility(GONE);
            TextView em = u.tv(tab == 1 ? "Belum ada game favorit." : tab == 2 ? "Belum ada riwayat main." : "Belum ada game di AQXO. Tambahkan lewat Desktop.", 12, 0xAAFFFFFF, false);
            LayoutParams el = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            el.leftMargin = v2X0;
            el.topMargin = v2WH / 3;
            shelf.addView(em, el);
        }
        LayoutParams sl = new LayoutParams(-1, v2WH, Gravity.TOP);
        sl.topMargin = Math.round(sh() * 0.13f);
        f.addView(shelf, sl);
    }

    private LinearLayout v2Row(View thumb, String title, TextView sub) {
        LinearLayout r = u.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(thumb, u.lpm(dp(22), dp(22), 0, 0, 8, 0));
        LinearLayout t = u.vbox();
        TextView a = u.tv(title, 9, 0xFFFFFFFF, true);
        a.setMaxLines(1);
        t.addView(a);
        sub.setMaxLines(1);
        t.addView(sub);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        return r;
    }

    private ImageView v2Thumb() {
        ImageView iv = new ImageView(getContext());
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setClipToOutline(true);
        final int rr2 = dp(7);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rr2); }
        });
        return iv;
    }

    private ImageView v2T1, v2T2;

    private void buildPanelsV2(FrameLayout f) {
        int pw = Math.round(sw() * 0.21f);
        LinearLayout colp = u.vbox();
        LinearLayout p1 = u.vbox();
        p1.setPadding(dp(10), dp(7), dp(10), dp(7));
        p1.setBackground(u.rr(tintA(0x66, 0x55222630), 14));
        p1.addView(u.tv("Aktivitas game", 10, 0xFFFFFFFF, true), u.lpm(-2, -2, 0, 0, 0, 5));
        v2T1 = v2Thumb();
        v2T2 = v2Thumb();
        v2Act1 = u.tv("", 8, 0xAAFFFFFF, false);
        v2Act2 = u.tv("", 8, 0xAAFFFFFF, false);
        p1.addView(v2Row(v2T1, I18n.t("Terakhir dimainkan"), v2Act1), u.lpm(-1, -2, 0, 0, 0, 5));
        p1.addView(v2Row(v2T2, I18n.t("Total dibuka"), v2Act2));
        colp.addView(p1, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout p2 = u.vbox();
        p2.setPadding(dp(10), dp(7), dp(10), dp(7));
        p2.setBackground(u.rr(tintA(0x66, 0x55222630), 14));
        p2.addView(u.tv("Baru dimainkan", 10, 0xFFFFFFFF, true), u.lpm(-2, -2, 0, 0, 0, 5));
        v2Recent = u.hbox();
        p2.addView(v2Recent);
        colp.addView(p2, u.lpm(-1, -2, 0, 8, 0, 0));
        f.addView(colp, fp(pw, -2, Gravity.BOTTOM | Gravity.END, 0, 0, 0.035f, 0.14f));
    }

    /** posisi tetap tiap kartu: deretan tidak bergeser, hanya kartu terpilih melebar di tempatnya */
    private float v2SlotX(int i) {
        float stp = v2Cs + v2Gap;
        float xs = v2X0 + sel * stp;
        float off = Math.max(0f, xs + v2WW - sw() * 0.93f);
        return v2X0 + i * stp + (i > sel ? v2WW - v2Cs : 0f) - off;
    }

    private void updateV2(GameInfo g, boolean animate) {
        if (v2Wide == null || v2Title == null) return;
        if (g == null) return;
        float wx = v2SlotX(sel);
        if (animate) {
            v2Wide.animate().translationX(wx).setDuration(380).setInterpolator(new android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)).start();
            v2Title.setAlpha(0f);
            v2Title.animate().alpha(1f).setDuration(380).setStartDelay(80).start();
            v2Cover.setAlpha(0f);
            v2Cover.animate().alpha(1f).setDuration(380).setStartDelay(80).start();
        } else v2Wide.setTranslationX(wx);
        v2Title.setText(g.label);
        Drawable cv = host.cover(g);
        v2Cover.setImageDrawable(cv);
        v2T1.setImageDrawable(cv);
        v2T2.setImageDrawable(cv);
        java.io.File bi = bannerImg(getContext(), g.pkg);
        android.graphics.Bitmap bm = bi.exists() ? decode(bi, 900) : null;
        if (bm != null) v2Bg.setImageBitmap(bm); else v2Bg.setImageDrawable(cv);
        long tot = 0;
        for (GameInfo x : listFor(0)) tot += store.launchCount(x.pkg);
        long mine = store.launchCount(g.pkg);
        int pc = tot > 0 ? Math.round(100f * mine / tot) : 0;
        v2Ring.frac = pc / 100f;
        v2Ring.invalidate();
        v2Pct.setText(pc + "%");
        v2Cnt.setText(String.valueOf(mine));
        long lp = store.lastPlayed(g.pkg);
        v2Act1.setText(lp > 0 ? new SimpleDateFormat("d MMM, HH:mm", I18n.locale()).format(new Date(lp)) : I18n.t("Belum pernah dimainkan"));
        v2Act2.setText(mine + "x");
        if (v2Recent != null) {
            v2Recent.removeAllViews();
            List<GameInfo> rec = listFor(2);
            int n = 0;
            for (final GameInfo x : rec) {
                if (n >= 6) break;
                ImageView iv = new ImageView(getContext());
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageDrawable(host.cover(x));
                iv.setClipToOutline(true);
                iv.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
                });
                iv.setOnClickListener(v -> {
                    host.tick();
                    for (int i = 0; i < cur.size(); i++) if (cur.get(i).pkg.equals(x.pkg)) { sel = i; focusSel(true); break; }
                });
                v2Recent.addView(iv, u.lpm(dp(22), dp(22), 0, 0, 5, 0));
                n++;
            }
            if (n == 0) v2Recent.addView(u.tv("Belum ada riwayat main.", 10, 0x88FFFFFF, false));
        }
    }

    private View card(final GameInfo g, final int idx, int sizeDp) {
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(host.cover(g));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF0B0C12, 9));
        final int rad = dp(9);
        iv.setClipToOutline(true);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad); }
        });
        iv.setOnClickListener(v -> {
            host.tick();
            if (stage == ST_LIB) { sel = idx; focusSel(false); launchSel(); }
            else if (sel == idx) launchSel();
            else { sel = idx; focusSel(true); }
        });
        iv.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        return iv;
    }

    private void paintTabs() {
        for (int i = 0; i < tabViews.size(); i++) {
            TextView t = tabViews.get(i);
            boolean on = i == tab;
            t.setTextColor(on ? 0xFFFFFFFF : 0x88FFFFFF);
            t.setTypeface(android.graphics.Typeface.DEFAULT, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            t.setPaintFlags(on ? t.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG : t.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
        }
    }

    private void setTab(int t) {
        int tc = tabCount();
        t = (t + tc) % tc;
        if (t == tab && stage == ST_HOME) return;
        tab = t;
        sel = 0;
        v3NeedCenter = true;
        sideNeedStart = true;
        store.puti("con_curtab", t);
        if (stage == ST_LIB) buildLib(); else buildHome();
    }

    /** memberi sorotan pada kartu terpilih dan memperbarui judul serta latar */
    private void focusSel(boolean animate) {
        long nowT = System.currentTimeMillis();
        if (stage != ST_USER && nowT - achChk > 5000) { achChk = nowT; post(this::checkAch); }
        if (stage == ST_HOME && v3On) v3Reset();
        for (int i = 0; i < cards.size(); i++) {
            View c = cards.get(i);
            boolean on = i == sel;
            float sc = on ? (stage == ST_LIB || v2On ? (v3On && stage == ST_HOME ? 1.22f : 1.0f) : homeScale()) : 1f;
            int dur = store.getb("con_anim", true) ? 170 : 0;
            int csp = c.getLayoutParams() == null ? 0 : c.getLayoutParams().height;
            if (stage == ST_HOME && sideOn) {
                placeSide(c, i, on, animate);
            } else if (stage == ST_HOME && v3On) {
                placeV3(c, i, on, animate, dur);
            } else if (stage == ST_HOME && v2On) {
                c.setPivotX(0f);
                c.setPivotY(0f);
                float tx2 = v2SlotX(i);
                float al2 = i == sel ? 0f : tx2 < -v2Cs * 0.6f || tx2 > sw() ? 0f : tx2 < 0f ? 0.4f : 1f;
                float ty2 = (v2WH - v2Cs) / 2f;
                if (animate) c.animate().translationX(tx2).translationY(ty2).alpha(al2).setDuration(380).setInterpolator(new android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f)).start();
                else { c.setTranslationX(tx2); c.setTranslationY(ty2); c.setAlpha(al2); }
            } else if (stage == ST_HOME) {
                c.setPivotX(0f);
                c.setPivotY(0f);
                int tx = focusPx() + (i - sel) * (shelfCs + shelfGap) + (i > sel ? Math.round(shelfCs * (homeScale() - 1f)) : 0);
                float al = tx < Math.round(sw() * 0.044f) + shelfCs ? 0f : 1f;
                if (animate) c.animate().translationX(tx).scaleX(sc).scaleY(sc).alpha(al).setDuration(dur).start();
                else { c.setTranslationX(tx); c.setScaleX(sc); c.setScaleY(sc); c.setAlpha(al); }
            } else {
                if (csp > 0) { c.setPivotX(csp / 2f); c.setPivotY(csp / 2f); }
                if (animate) c.animate().scaleX(sc).scaleY(sc).setDuration(140).start();
                else { c.setScaleX(sc); c.setScaleY(sc); }
            }
            c.setTranslationZ(on ? dp(6) : 0);
            if (c instanceof ImageView) {
                int fm = store.geti("con_focus", 0);
                if (stage == ST_LIB) {
                    GradientDrawable fg = u.rr(0, 9);
                    if (on && fm != 2) fg.setStroke(dp(2), fm == 1 ? u.accent : 0xEEFFFFFF);
                    c.setForeground(on && fm != 2 ? fg : null);
                    c.setBackground(u.rr(0xFF0B0C12, 9));
                } else {
                    GradientDrawable g = u.rr(0xFF0B0C12, 9);
                    if (on && fm != 2) g.setStroke(dp(1), fm == 1 ? u.accent : 0xEEFFFFFF);
                    c.setBackground(g);
                }
            }
        }
        GameInfo g = sel < cur.size() ? cur.get(sel) : null;
        if (heroTitle != null) {
            android.graphics.Bitmap lg = null;
            if (g != null && stage == ST_HOME && logoFile(getContext(), g.pkg).exists()) lg = decode(logoFile(getContext(), g.pkg), 1000);
            if (heroLogo != null) {
                heroLogo.setImageBitmap(lg);
                heroLogo.setVisibility(lg != null ? VISIBLE : GONE);
            }
            heroTitle.setVisibility(lg != null ? GONE : VISIBLE);
            heroTitle.setText(g == null ? "AQXO Konsol" : g.label);
        }
        if (heroTag != null) {
            long lp2 = g == null ? 0 : store.lastPlayed(g.pkg);
            heroTag.setText(g == null ? "" : lp2 > 0 ? "\u25CF  Sudah dimainkan" : "\u25CF  Belum dimainkan");
        }
        if (heroSub != null) {
            long lp = g == null ? 0 : store.lastPlayed(g.pkg);
            heroSub.setText(g == null ? "" : lp > 0
                    ? "Terakhir dimainkan " + new SimpleDateFormat("d MMM, HH:mm", I18n.locale()).format(new Date(lp))
                    : "Belum pernah dimainkan");
        }
        if (g != null && stage == ST_HOME) applyBackdrop(g);
        if (stage == ST_HOME && v2On && !v3On) updateV2(g, animate);
        if (stage == ST_HOME && v3On) updateV3(g);
        if (stage == ST_HOME && sideOn) updateSide(g, animate);
        if (false) {
        } else if (stage == ST_LIB && libScroll != null && sel < cards.size()) {
            final View c = cards.get(sel);
            libScroll.post(() -> {
                View rowv = (View) c.getParent();
                int sy = libScroll.getScrollY(), vh = libScroll.getHeight();
                if (rowv.getTop() - dp(8) < sy) libScroll.smoothScrollTo(0, Math.max(0, rowv.getTop() - dp(8)));
                else if (rowv.getBottom() + dp(12) > sy + vh) libScroll.smoothScrollTo(0, rowv.getBottom() + dp(12) - vh);
            });
        }
    }

    private float homeScale() {
        int m = store.geti("con_scale", 1);
        return m == 0 ? 1.4f : m == 2 ? 2.1f : 1.75f;
    }

    private void launchSel() {
        if (sel < 0 || sel >= cur.size()) return;
        Achievements.onLaunch(store);
        store.puts("con_lastpkg", cur.get(sel).pkg);
        store.puti("con_curtab", tab);
        store.putb("con_afterGame", true);
        host.launch(cur.get(sel));
        post(this::checkAch);
    }

    // ------------------------------------------------------------ pustaka (grid)
    private void openLib() {
        Achievements.flag(store, "lib");
        postDelayed(this::checkAch, 600);
        stage = ST_LIB;
        buildLib();
    }


    private String libQuery = "";
    private LinearLayout libGridCol;
    private int libGp, libCs;
    private final List<LinearLayout> navRows = new ArrayList<>();

    private static final String[] SORT_N = {"Urut: Terbaru", "Urut: A-Z", "Urut: Z-A", "Urut: Terbanyak dimainkan"};
    private static final String[] FILT_N = {"Filter: Semua", "Filter: Sudah dimainkan", "Filter: Belum dimainkan"};

    private List<GameInfo> libList() {
        List<GameInfo> src = listFor(tab);
        int fl = store.geti("con_libfilter", 0);
        String q = libQuery.trim().toLowerCase(Locale.ROOT);
        List<GameInfo> out = new ArrayList<>();
        for (GameInfo g : src) {
            boolean played = store.lastPlayed(g.pkg) > 0;
            if (fl == 1 && !played) continue;
            if (fl == 2 && played) continue;
            if (!q.isEmpty() && !g.label.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(g);
        }
        return out;
    }

    /** isi ulang grid saja (dipakai saat mengetik pencarian agar fokus keyboard tidak hilang) */
    private void fillLibGrid() {
        cards.clear();
        libGridCol.removeAllViews();
        cur = libList();
        if (sel >= cur.size()) sel = Math.max(0, cur.size() - 1);
        LinearLayout row = null;
        for (int i = 0; i < cur.size(); i++) {
            if (i % libCols == 0) {
                row = u.hbox();
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
                rp.bottomMargin = libGp;
                libGridCol.addView(row, rp);
            }
            View c = card(cur.get(i), i, libCs);
            cards.add(c);
            LinearLayout.LayoutParams cp2 = new LinearLayout.LayoutParams(libCs, libCs);
            cp2.rightMargin = libGp;
            row.addView(c, cp2);
        }
        if (cur.isEmpty()) libGridCol.addView(u.tv("Tidak ada game di sini.", 13, 0xAAFFFFFF, false));
        if (heroTitle != null) heroTitle.setText("");
        focusSel(false);
    }

    private TextView libBtn(String text, boolean accentBorder) {
        TextView b = u.tv(text, 12, 0xFFFFFFFF, false);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(7), dp(14), dp(7));
        GradientDrawable g = u.rr(0x26FFFFFF, 6);
        if (accentBorder) g.setStroke(dp(2), u.accent);
        b.setBackground(g);
        return b;
    }

    private static final class RingView extends View {
        float frac;
        int col;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RingView(Context c, float f, int color) { super(c); frac = f; col = color; }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), st = w * 0.14f;
            android.graphics.RectF r = new android.graphics.RectF(st, st, w - st, getHeight() - st);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(st);
            p.setColor(0x33FFFFFF);
            cv.drawArc(r, 0, 360, false, p);
            p.setColor(col);
            cv.drawArc(r, -90, 360f * frac, false, p);
        }
    }

    private void buildLib() {
        cards.clear();
        tabViews.clear();
        navRows.clear();
        cur = libList();
        if (sel >= cur.size()) sel = Math.max(0, cur.size() - 1);
        heroSub = null;
        heroTag = null;
        heroLogo = null;
        clearVideo();
        bgImg.animate().alpha(0f).setDuration(200).start();
        setBackgroundColor(0xFF06070B);
        bokeh.setVisibility(GONE);

        FrameLayout f = new FrameLayout(getContext());
        int sbw = Math.round(sw() * 0.2f);

        // ---- sidebar kiri
        LinearLayout side = u.vbox();
        side.setBackgroundColor(0xFF0D0F14);
        side.setPadding(0, dp(14), 0, dp(12));
        LinearLayout head = u.hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), 0, dp(10), dp(14));
        String un = userName();
        FrameLayout avw = new FrameLayout(getContext());
        GradientDrawable ring = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFFFFFF, u.accent, 0xFFFFD76A});
        ring.setShape(GradientDrawable.OVAL);
        avw.setBackground(ring);
        avw.setPadding(dp(2), dp(2), dp(2), dp(2));
        File ph = logoFile(getContext(), USER_KEY);
        android.graphics.Bitmap pb = ph.exists() ? decode(ph, 200) : null;
        if (pb != null) {
            ImageView piv = new ImageView(getContext());
            piv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            piv.setImageBitmap(pb);
            piv.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
            });
            piv.setClipToOutline(true);
            avw.addView(piv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            GradientDrawable inner = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A2D3A, 0xFF11131B});
            inner.setShape(GradientDrawable.OVAL);
            TextView av = u.tv(un.substring(0, 1).toUpperCase(Locale.getDefault()), 16, 0xFFFFFFFF, true);
            av.setGravity(Gravity.CENTER);
            av.setBackground(inner);
            avw.addView(av, new FrameLayout.LayoutParams(-1, -1));
        }
        View dot = new View(getContext());
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFF3DDC84);
        dg.setStroke(dp(2), 0xFF0D0F14);
        dot.setBackground(dg);
        avw.addView(dot, new FrameLayout.LayoutParams(dp(12), dp(12), Gravity.BOTTOM | Gravity.END));
        avw.setOnClickListener(v -> { host.tick(); photoMenu(); });
        head.addView(avw, u.lpm(dp(46), dp(46), 0, 0, 10, 0));
        LinearLayout hn = u.vbox();
        TextView nm = u.tv(un, 14, 0xFFFFFFFF, true);
        nm.setMaxLines(1);
        hn.addView(nm);
        hn.addView(u.tv("Online", 11, 0xFF3DDC84, false));
        head.addView(hn);
        side.addView(head);

        ScrollView navSv = new ScrollView(getContext());
        navSv.setVerticalScrollBarEnabled(false);
        LinearLayout nav = u.vbox();
        for (int i = 0; i < tabCount(); i++) {
            final int ti = i;
            boolean on = i == tab;
            LinearLayout r = u.hbox();
            r.setGravity(Gravity.CENTER_VERTICAL);
            View bar = new View(getContext());
            bar.setBackgroundColor(on ? u.accent : 0);
            r.addView(bar, new LinearLayout.LayoutParams(dp(3), dp(22)));
            TextView t = u.tv((i == 0 ? "\u25A6  " : i == 1 ? "\u2605  " : i == 2 ? "\u25F7  " : "\u25A4  ") + I18n.t(tabName(i, true)), 13, on ? 0xFFFFFFFF : 0xAAFFFFFF, on);
            t.setMaxLines(1);
            t.setPadding(dp(12), 0, 0, 0);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView cn = u.tv(String.valueOf(listFor(i).size()), 12, 0x88FFFFFF, false);
            cn.setPadding(0, 0, dp(12), 0);
            r.addView(cn);
            r.setPadding(0, dp(9), 0, dp(9));
            r.setBackground(on ? u.rr(tintA(0x30, 0x1AFFFFFF), 8) : null);
            r.setOnClickListener(v -> { host.tick(); setTab(ti); });
            navRows.add(r);
            nav.addView(r);
        }
        View sep = new View(getContext());
        sep.setBackgroundColor(0x22FFFFFF);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(1));
        sp.setMargins(dp(14), dp(8), dp(14), dp(8));
        nav.addView(sep, sp);
        nav.setPadding(dp(8), 0, dp(8), 0);
        {
            LinearLayout r = u.vbox();
            r.setPadding(dp(15), dp(9), dp(12), dp(9));
            LinearLayout top = u.hbox();
            TextView t = u.tv("\u2605  " + I18n.t("Pencapaian"), 12, 0xAAFFFFFF, false);
            top.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(top);
            int gotN = Achievements.unlockedCount(store), totN = Achievements.ALL.length;
            LinearLayout trk = u.hbox();
            trk.setBackground(u.rr(0x22FFFFFF, 3));
            View pbar = new View(getContext());
            pbar.setBackground(u.rr(0xFFFFD76A, 3));
            trk.addView(pbar, new LinearLayout.LayoutParams(0, dp(4), Math.max(0.0001f, gotN)));
            trk.addView(new View(getContext()), new LinearLayout.LayoutParams(0, dp(4), Math.max(0.0001f, totN - gotN)));
            r.addView(trk, u.lpm(-1, -2, 0, 6, 0, 0));
            r.addView(u.tv(gotN + "/" + totN, 10, 0x88FFFFFF, false), u.lpm(-2, -2, 0, 3, 0, 0));
            r.setOnClickListener(v -> { host.tick(); openAch(); });
            nav.addView(r);
            LinearLayout r2 = u.hbox();
            r2.setPadding(dp(15), dp(9), 0, dp(9));
            r2.addView(u.tv("\u2699  " + I18n.t("Pengaturan"), 12, 0xAAFFFFFF, false));
            r2.setOnClickListener(v -> { host.tick(); toggleSettings(); });
            nav.addView(r2);
        }
        navSv.addView(nav);
        side.addView(navSv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // penyimpanan
        float free = 0, usedFrac = 0;
        try {
            android.os.StatFs sf = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            double tot = (double) sf.getBlockCountLong() * sf.getBlockSizeLong();
            double fr = (double) sf.getAvailableBlocksLong() * sf.getBlockSizeLong();
            free = (float) (fr / 1073741824.0);
            usedFrac = tot > 0 ? (float) (1 - fr / tot) : 0;
        } catch (Throwable ignore) { }
        LinearLayout st = u.hbox();
        st.setGravity(Gravity.CENTER_VERTICAL);
        st.setPadding(dp(14), dp(8), dp(8), 0);
        st.addView(new RingView(getContext(), usedFrac, u.accent), new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout stt = u.vbox();
        stt.setPadding(dp(10), 0, 0, 0);
        stt.addView(u.tv("Penyimpanan", 12, 0xFFFFFFFF, true));
        stt.addView(u.tv(String.format(Locale.US, "%.1f GB ", free) + I18n.t("kosong"), 11, 0x99FFFFFF, false));
        st.addView(stt);
        side.addView(st);
        f.addView(side, new FrameLayout.LayoutParams(sbw, -1, Gravity.START));

        // ---- kanan: judul + toolbar
        float lx = 0.2f + 0.025f;
        TextView title = u.tv(tabName(tab, true), 22, 0xFFFFFFFF, true);
        f.addView(title, fp(-2, -2, Gravity.TOP | Gravity.START, lx, 0.035f, 0, 0));
        TextView subc = u.tv(cur.size() + " game", 12, 0x99FFFFFF, false);
        f.addView(subc, fp(-2, -2, Gravity.TOP | Gravity.START, lx, 0.125f, 0, 0));

        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int so = Math.max(0, Math.min(3, store.geti("con_sort", 0)));
        TextView sort = libBtn(SORT_N[so] + " \u25BE", so != 0);
        sort.setOnClickListener(v -> { host.tick(); store.puti("con_sort", (store.geti("con_sort", 0) + 1) % 4); sel = 0; buildLib(); });
        bar.addView(sort, u.lpm(-2, -2, 0, 0, 8, 0));
        int fl = store.geti("con_libfilter", 0);
        TextView fb = libBtn(FILT_N[Math.max(0, Math.min(2, fl))], fl != 0);
        fb.setOnClickListener(v -> { host.tick(); store.puti("con_libfilter", (store.geti("con_libfilter", 0) + 1) % 3); sel = 0; buildLib(); });
        bar.addView(fb, u.lpm(-2, -2, 0, 0, 8, 0));
        final android.widget.EditText et = new I18nEditText(getContext());
        et.setHint(I18n.t("Cari game\u2026"));
        et.setHintTextColor(0x77FFFFFF);
        et.setTextColor(0xFFFFFFFF);
        et.setTextSize(12);
        et.setSingleLine(true);
        et.setText(libQuery);
        et.setPadding(dp(12), dp(7), dp(12), dp(7));
        et.setBackground(u.rr(0x26FFFFFF, 6));
        et.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
            public void onTextChanged(CharSequence a, int b, int c, int d) { }
            public void afterTextChanged(android.text.Editable e) {
                String q = e.toString();
                if (q.equals(libQuery)) return;
                libQuery = q;
                sel = 0;
                fillLibGrid();
            }
        });
        bar.addView(et, u.lpm(dp(150), -2, 0, 0, 8, 0));
        TextView rnd = libBtn("\u2684 " + I18n.t("Acak"), false);
        rnd.setOnClickListener(v -> {
            host.tick();
            if (cur.isEmpty()) return;
            sel = new java.util.Random().nextInt(cur.size());
            focusSel(true);
        });
        bar.addView(rnd);
        HorizontalScrollView barSv = new HorizontalScrollView(getContext());
        barSv.setHorizontalScrollBarEnabled(false);
        barSv.addView(bar);
        f.addView(barSv, fp(Math.round(sw() * 0.76f), -2, Gravity.TOP | Gravity.START, lx, 0.185f, 0, 0));

        // ---- grid
        libCols = cardMul() < 0.9f ? 6 : cardMul() > 1.1f ? 4 : 5;
        libGp = Math.round(sw() * 0.01f);
        libCs = Math.round((sw() * 0.735f - (libCols - 1) * libGp) / libCols);
        libScroll = new ScrollView(getContext());
        libScroll.setVerticalScrollBarEnabled(false);
        libScroll.setClipChildren(false);
        libGridCol = u.vbox();
        libGridCol.setPadding(dp(4), dp(4), dp(4), dp(70));
        libScroll.addView(libGridCol);
        f.addView(libScroll, fp(-1, -1, Gravity.TOP | Gravity.START, lx - 4f / sw(), 0.32f, 0, 0));

        heroTitle = u.tv("", 13, 0xFFFFFFFF, true);
        heroTitle.setMaxLines(1);
        f.addView(heroTitle, fp(-2, -2, Gravity.BOTTOM | Gravity.START, lx, 0, 0, 0.04f));

        View hb = hintBar(new String[][]{{"B", "Kembali"}, {"X", "Detail"}, {"A", "Main"}},
                this::closeLib, this::detailSel, this::launchSel);
        f.addView(hb, fp(-2, -2, Gravity.BOTTOM | Gravity.END, 0, 0, 0.055f, 0.035f));
        swap(f);
        fillLibGrid();
    }

    private int dp2(int v) { return dp(v); }

    private void closeLib() {
        stage = ST_HOME;
        setBackground(wallGradient());
        buildHome();
    }

    // ------------------------------------------------------------ pengaturan konsol (terpisah dari Desktop)
    private static final class Ctl {
        View v;
        int kind;       // 0 chip, 1 toggle, 2 slider, 3 tombol
        int idx, n, min, max;
        LinearLayout row;
        android.widget.SeekBar sb;
        java.util.function.IntConsumer cb;
    }

    private final List<Ctl> ctls = new ArrayList<>();
    private int ctlIdx;
    private ScrollView settingsSv;

    private View sChips(String[] labels, int sel, final java.util.function.IntConsumer cb) {
        final Ctl c = new Ctl();
        c.kind = 0;
        c.idx = sel;
        c.n = labels.length;
        android.widget.HorizontalScrollView hs = u.chips(labels, sel, i -> { c.idx = i; cb.accept(i); });
        c.v = hs;
        c.row = (LinearLayout) hs.getChildAt(0);
        ctls.add(c);
        return hs;
    }

    private View sToggle(String title, String sub, boolean on, java.util.function.Consumer<Boolean> cb) {
        Ctl c = new Ctl();
        c.kind = 1;
        c.v = u.toggle(title, sub, on, cb);
        ctls.add(c);
        return c.v;
    }

    private View sSlider(String label, int min, int max, int val, String unit, final java.util.function.IntConsumer cb) {
        Ctl c = new Ctl();
        c.kind = 2;
        c.min = min;
        c.max = max;
        c.cb = cb;
        LinearLayout box = u.slider(label, min, max, val, unit, cb);
        c.sb = (android.widget.SeekBar) box.getChildAt(1);
        c.v = box;
        ctls.add(c);
        return box;
    }

    private View sBtn(String label, boolean primary, final Runnable r) {
        TextView t = u.tv(label, 13, primary ? 0xFF05060A : 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(11), 0, dp(11));
        GradientDrawable g = u.rr(primary ? 0xFFFFFFFF : 0x22FFFFFF, 22);
        if (!primary) g.setStroke(dp(1), 0x55FFFFFF);
        t.setBackground(g);
        t.setOnClickListener(v -> r.run());
        Ctl c = new Ctl();
        c.kind = 3;
        c.v = t;
        ctls.add(c);
        return t;
    }

    private void paintCtl() {
        for (int i = 0; i < ctls.size(); i++) {
            View v = ctls.get(i).v;
            if (i == ctlIdx) {
                GradientDrawable fg = new GradientDrawable();
                fg.setCornerRadius(dp(14));
                fg.setStroke(dp(2), 0xFFFFFFFF);
                v.setForeground(fg);
            } else v.setForeground(null);
        }
        if (settingsSv != null && ctlIdx < ctls.size()) {
            final View v = ctls.get(ctlIdx).v;
            settingsSv.post(() -> settingsSv.smoothScrollTo(0, Math.max(0, v.getTop() - dp(90))));
        }
    }

    /** gamepad di panel pengaturan: atas bawah pindah, kiri kanan ubah, A pilih */
    private boolean settingsKey(int k) {
        if (ctls.isEmpty()) return true;
        if (k == KeyEvent.KEYCODE_DPAD_UP) { ctlIdx = Math.max(0, ctlIdx - 1); paintCtl(); return true; }
        if (k == KeyEvent.KEYCODE_DPAD_DOWN) { ctlIdx = Math.min(ctls.size() - 1, ctlIdx + 1); paintCtl(); return true; }
        Ctl c = ctls.get(ctlIdx);
        int d = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        if (d != 0) {
            if (c.kind == 0) {
                int ni = Math.max(0, Math.min(c.n - 1, c.idx + d));
                if (ni != c.idx && ni < c.row.getChildCount()) {
                    View chip = c.row.getChildAt(ni);
                    chip.performClick();
                    final android.widget.HorizontalScrollView hs = (android.widget.HorizontalScrollView) c.v;
                    hs.post(() -> hs.smoothScrollTo(Math.max(0, chip.getLeft() - dp(20)), 0));
                }
            } else if (c.kind == 2 && c.sb != null) {
                int step = Math.max(1, (c.max - c.min) / 10);
                int np = Math.max(0, Math.min(c.max - c.min, c.sb.getProgress() + d * step));
                c.sb.setProgress(np);
                c.cb.accept(np + c.min);
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (c.kind == 1 || c.kind == 3) c.v.performClick();
            return true;
        }
        return false;
    }

    private void toggleSettings() {
        if (settingsSheet != null) { closeSettings(); return; }
        Achievements.flag(store, "set");
        final FrameLayout sheet = new FrameLayout(getContext());
        sheet.setBackgroundColor(0x66000000);
        sheet.setOnClickListener(v -> closeSettings());

        ctls.clear();
        ctlIdx = 0;
        ScrollView sv = new ScrollView(getContext());
        settingsSv = sv;
        sv.setBackground(u.rr(0xF2101218, 0));
        LinearLayout col = u.vbox();
        col.setPadding(dp(20), dp(18), dp(20), dp(24));
        col.addView(u.tv("Pengaturan Konsol", 17, 0xFFFFFFFF, true));
        col.addView(u.tv("Terpisah dari pengaturan Desktop. Saat Konsol aktif, Desktop dimatikan total.", 11, 0x99FFFFFF, false), u.lpm(-2, -2, 0, 2, 0, 6));

        col.addView(u.sec("Tata letak"));
        col.addView(sChips(new String[]{"Klasik", "V2 (kartu lebar)", "V3 (panel samping)", "V4 (karusel)"}, store.geti("con_layout", 0), i -> { store.puti("con_layout", i); rebuildStage(); }));
        col.addView(u.sec("Rak game"));
        col.addView(u.tv("Ukuran kartu", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 2, 0, 2));
        col.addView(sChips(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("con_card", 1), i -> { store.puti("con_card", i); rebuildStage(); }));
        col.addView(u.tv("Pembesaran kartu terpilih", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 8, 0, 2));
        col.addView(sChips(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("con_scale", 1), i -> { store.puti("con_scale", i); rebuildStage(); }));
        col.addView(u.tv("Bingkai kartu terpilih", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 8, 0, 2));
        col.addView(sChips(new String[]{"Putih", "Warna aksen", "Tanpa"}, store.geti("con_focus", 0), i -> { store.puti("con_focus", i); rebuildStage(); }));
        col.addView(u.tv("Urutan game", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 8, 0, 2));
        col.addView(sChips(new String[]{"Terakhir dimainkan", "Nama A-Z"}, store.geti("con_sort", 0), i -> { store.puti("con_sort", i); sel = 0; rebuildStage(); }));
        col.addView(u.tv("Tab saat dibuka", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 8, 0, 2));
        col.addView(sChips(new String[]{"Semua", "Favorit", "Terakhir"}, store.geti("con_tab", 0), i -> store.puti("con_tab", i)));
        col.addView(sToggle("Animasi geser", "Kartu bergeser halus saat berpindah", store.getb("con_anim", true), b -> store.putb("con_anim", b)),
                u.lpm(-1, -2, 0, 8, 0, 0));

        col.addView(u.sec("Warna tema"));
        col.addView(sThemeRow());
        col.addView(sToggle("Latar ikut warna tema", "Latar rak berwarna gelap sesuai warna yang dipilih", store.getb("con_wallfollow", true), b -> { store.putb("con_wallfollow", b); setBackground(wallGradient()); }),
                u.lpm(-1, -2, 0, 4, 0, 0));
        col.addView(u.sec("Latar belakang"));
        col.addView(sChips(new String[]{"Banner kustom", "Suasana warna", "Warna polos"}, store.geti("con_bg", 0), i -> { store.puti("con_bg", i); rebuildStage(); }));
        col.addView(sSlider("Kecerahan latar", 20, 100, store.geti("con_bright", 100), "%", v -> { store.puti("con_bright", v); bgImg.setAlpha(0.95f * v / 100f); vidSlot.setAlpha(v / 100f); }),
                u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(sToggle("Suara banner video", "Hidupkan agar video banner bersuara. Mati bawaannya.", store.getb("con_vidsound", false),
                b -> { store.putb("con_vidsound", b); if (b) { Achievements.flag(store, "vidsnd"); checkAch(); } applyVidVolume(); }), u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(sSlider("Volume banner video", 0, 100, store.geti("con_vidvol", 60), "%", v -> { store.puti("con_vidvol", v); applyVidVolume(); }),
                u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(sToggle("Mode hemat baterai", "Mematikan animasi geser, video banner, dan partikel sekaligus. Matikan lagi untuk mengaktifkan animasi dan video.", !store.getb("con_anim", true) && !store.getb("con_video", true) && !store.getb("con_bokeh", false), b -> {
            store.putb("con_anim", !b);
            store.putb("con_video", !b);
            store.putb("con_bokeh", false);
            bokeh.setVisibility(GONE);
            refresh();
            reopenSettings();
        }), u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(sToggle("Putar video banner", "Video hanya diputar bila game punya banner video. Menambah pemakaian baterai.", store.getb("con_video", true),
                b -> { store.putb("con_video", b); refresh(); }), u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(u.tv("Warna latar polos dan suasana", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 8, 0, 2));
        col.addView(sChips(WALLN, store.geti("con_wall", 3), i -> { store.puti("con_wall", i); setBackground(wallGradient()); }));
        col.addView(sToggle("Partikel cahaya", "Titik cahaya yang melayang pelan", store.getb("con_bokeh", false), b -> {
            store.putb("con_bokeh", b);
            bokeh.setVisibility(b ? VISIBLE : GONE);
        }), u.lpm(-1, -2, 0, 8, 0, 0));

        col.addView(u.sec("Judul dan tombol"));
        col.addView(u.tv("Ukuran judul game", 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 2, 0, 2));
        col.addView(sChips(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("con_titlesz", 1), i -> { store.puti("con_titlesz", i); rebuildStage(); }));
        col.addView(sToggle("Keterangan di bawah judul", "Terakhir dimainkan", store.getb("con_showdesc", true), b -> { store.putb("con_showdesc", b); rebuildStage(); }),
                u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(sToggle("Tombol Main dan menu", "Pil Main dan tombol titik tiga", store.getb("con_showbtns", true), b -> { store.putb("con_showbtns", b); rebuildStage(); }),
                u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(sToggle("Chip status", "Sudah atau belum dimainkan", store.getb("con_showtag", true), b -> { store.putb("con_showtag", b); rebuildStage(); }),
                u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(sToggle("Jam dan baterai", "Di pojok kanan atas", store.getb("con_clock", true), b -> { store.putb("con_clock", b); rebuildStage(); }),
                u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(sToggle("Jam 24 jam", "Matikan untuk format AM/PM", store.getb("con_clock24", true), b -> { store.putb("con_clock24", b); if (clockTv != null) clockTv.setText(clockText()); }),
                u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(u.tv("Banner video dan logo judul PNG diatur per game: tekan Detail (X) atau tombol titik tiga.", 11, 0x99FFFFFF, false),
                u.lpm(-2, -2, 2, 8, 0, 0));

        col.addView(u.sec("Kategori"));
        col.addView(u.tv("Buat kategori sendiri (misalnya Balapan atau RPG), lalu isi lewat Detail > Kategori pada game.", 11, 0x99FFFFFF, false),
                u.lpm(-2, -2, 2, 0, 0, 6));
        List<String> cl = cats();
        for (int ci = 0; ci < cl.size(); ci++) {
            final int cidx = ci;
            col.addView(sBtn("Hapus kategori: " + cl.get(ci), false, () -> deleteCategory(cidx)), u.lpm(-1, -2, 0, 6, 0, 0));
        }
        if (cl.size() < MAX_CATS) {
            col.addView(sBtn("+ Tambah kategori", false, () -> askCategory(() -> {
                if (settingsSheet != null) { closeSettings(); toggleSettings(); }
                rebuildStage();
            })), u.lpm(-1, -2, 0, 6, 0, 0));
        }

        col.addView(u.sec("Panduan manual"));
        col.addView(sBtn("Tur bersama Miru", false, () -> {
            store.puts("miruPending", "tur");
            store.puts("miruPendingAt", String.valueOf(System.currentTimeMillis()));
            closeSettings();
            host.miru();
        }), u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(Manual.accordion(getContext(), u, Manual.CON), u.lpm(-1, -2, 0, 8, 0, 4));

        col.addView(u.sec("Profil"));
        col.addView(ProfilesUi.build(getContext(), u, store, this::reopenSettings), u.lpm(-1, -2, 0, 4, 0, 4));

        col.addView(u.sec("Lainnya"));
        col.addView(u.sec(Persona.name(store)));
        col.addView(sToggle("Miru muncul sebagai bubble", "Sama seperti di Desktop: muncul dari samping atau bawah", store.getb("popOn", true), b -> store.putb("popOn", b)),
                u.lpm(-1, -2, 0, 4, 0, 0));
        col.addView(sToggle("Lewati pilih pengguna", "Langsung ke rak game", store.getb("con_skipuser", false), b -> store.putb("con_skipuser", b)),
                u.lpm(-1, -2, 0, 4, 0, 0));
        col.addView(sToggle("Petunjuk tombol", "Bilah petunjuk di kanan bawah", store.getb("con_hints", true), b -> { store.putb("con_hints", b); rebuildStage(); }),
                u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(sBtn("Smart Panel (crosshair di atas game)", false, () -> { closeSettings(); host.smartPanel(); }), u.lpm(-1, -2, 0, 14, 0, 0));
        col.addView(sBtn("Buka Pencapaian", false, () -> { closeSettings(); openAch(); }), u.lpm(-1, -2, 0, 14, 0, 0));
        col.addView(sBtn("Atur ulang pengaturan Konsol", false, () -> { resetSettings(); closeSettings(); rebuildStage(); setBackground(wallGradient()); }), u.lpm(-1, -2, 0, 14, 0, 0));
        col.addView(sBtn("Pindah ke mode Desktop", true, this::exit), u.lpm(-1, -2, 0, 10, 0, 0));
        sv.addView(col);
        sheet.addView(sv, new LayoutParams(dp(330), -1, Gravity.END));
        sv.setOnClickListener(v -> { });
        addView(sheet, new LayoutParams(-1, -1));
        settingsSheet = sheet;
        sheet.setAlpha(0f);
        sheet.animate().alpha(1f).setDuration(160).start();
        paintCtl();
    }

    /** mengembalikan semua pengaturan Konsol ke bawaan (banner dan logo per game tidak dihapus) */
    private void resetSettings() {
        String[] ik = {"con_card", "con_scale", "con_focus", "con_sort", "con_tab", "con_bg", "con_bright", "con_wall", "con_titlesz", "con_theme", "con_layout"};
        int[] iv = {1, 1, 0, 0, 0, 0, 100, 3, 1, 0};
        for (int i = 0; i < ik.length; i++) store.puti(ik[i], iv[i]);
        String[] bk = {"con_anim", "con_video", "con_bokeh", "con_showdesc", "con_showbtns", "con_showtag", "con_clock", "con_clock24", "con_skipuser", "con_hints", "con_wallfollow"};
        boolean[] bv = {true, true, false, true, true, true, true, true, false, true, true};
        for (int i = 0; i < bk.length; i++) store.putb(bk[i], bv[i]);
        bokeh.setVisibility(GONE);
        refresh();
    }

    private void closeSettings() {
        if (settingsSheet == null) return;
        final View s = settingsSheet;
        settingsSheet = null;
        s.animate().alpha(0f).setDuration(140).withEndAction(() -> removeView(s)).start();
    }

    private void rebuildStage() {
        if (stage == ST_HOME) buildHome();
        else if (stage == ST_LIB) buildLib();
        else if (stage == ST_USER) showUser();
    }

    // ------------------------------------------------------------ keluar, tombol
    /** pindah ke mode Desktop: Konsol dimatikan total dan Desktop dibangun */
    void exit() {
        store.putb("conOpen", false);
        animate().alpha(0f).setDuration(180).withEndAction(() -> host.conMode(0)).start();
    }

    /** tombol daya: bila Konsol adalah mode awal, tawarkan menutup AQXO; bila tidak, langsung ke Desktop */
    private void powerMenu() {
        menuSheet("Keluar dari Konsol", new String[]{"Tutup AQXO (kembali ke layar HP)", "Pindah ke mode Desktop", "Batal"}, new Runnable[]{
                () -> { closePop(); host.conClose(); },
                () -> { closePop(); exit(); },
                this::closePop});
    }

    /** tombol kembali: menutup lapisan paling atas dulu */
    // ------------------------------------------------------------ pencapaian
    private FrameLayout achView;
    private ScrollView achSv;
    private long achChk;
    private boolean achShowing;
    private final List<Achievements.A> achQ = new ArrayList<>();

    /** dipakai MainActivity: jangan munculkan bubble Miru saat layar Konsol sedang sibuk */
    boolean busyForPopup() {
        return entering || stage == ST_USER || settingsSheet != null || popSheet != null || achView != null || achShowing;
    }

    private int[] achMetrics() {
        return Achievements.metrics(getContext(), store, host.games(), host.favs().size(), cats().size());
    }

    private void checkAch() {
        try {
            Achievements.check(store, achMetrics());
            showPendingAch();
        } catch (Exception ignored) { }
    }

    private void showPendingAch() {
        achQ.addAll(Achievements.takePending(store));
        if (achShowing || achQ.isEmpty() || stage == ST_USER || entering || achView != null) return;
        achShowing = true;
        Achievements.A a = achQ.remove(0);
        host.tick();
        LinearLayout pill = u.hbox();
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = u.rr(0xF0161821, 100);
        bg.setStroke(Math.max(1, dp(1)), 0x88FFD76A);
        pill.setBackground(bg);
        pill.setPadding(dp(8), dp(7), dp(18), dp(7));
        TextView star = u.tv("\u2605", 16, 0xFF3A2A00, true);
        star.setGravity(Gravity.CENTER);
        star.setBackground(u.rr(0xFFFFD76A, 100));
        pill.addView(star, u.lpm(dp(32), dp(32), 0, 0, 10, 0));
        LinearLayout tx = u.vbox();
        tx.addView(u.tv("PENCAPAIAN TERBUKA", 9, 0xFFFFD76A, true));
        tx.addView(u.tv(a.title, 14, 0xFFFFFFFF, true));
        tx.addView(u.tv(a.desc, 10, 0xAAFFFFFF, false));
        pill.addView(tx);
        final LayoutParams lp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(12);
        addView(pill, lp);
        pill.setTranslationY(-dp(110));
        pill.setAlpha(0f);
        pill.animate().translationY(0).alpha(1f).setDuration(380).setInterpolator(new android.view.animation.OvershootInterpolator(0.9f)).start();
        postDelayed(() -> pill.animate().translationY(-dp(110)).alpha(0f).setDuration(320).withEndAction(() -> {
            removeView(pill);
            achShowing = false;
            showPendingAch();
        }).start(), 3600);
    }

    private void openAch() {
        if (achView != null) return;
        Achievements.flag(store, "achv");
        int[] m = achMetrics();
        Achievements.check(store, m);
        achQ.addAll(Achievements.takePending(store)); // dilihat langsung di daftar, tidak perlu toast
        achQ.clear();
        final FrameLayout ov = new FrameLayout(getContext());
        ov.setBackgroundColor(0xB3000000);
        ov.setClickable(true);
        ov.setOnClickListener(v -> closeAch());
        LinearLayout root = u.vbox();
        root.setBackground(u.rr(0xFF12141C, 14));
        root.setPadding(dp(16), dp(14), dp(16), dp(12));
        root.setClickable(true);
        int tot = Achievements.ALL.length, got = Achievements.unlockedCount(store);

        LinearLayout head = u.hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ht = u.vbox();
        ht.addView(u.tv("Pencapaian", 20, 0xFFFFFFFF, true));
        ht.addView(u.tv(got + " dari " + tot + " terbuka", 11, 0xAAFFFFFF, false));
        head.addView(ht, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView x = u.tv("\u2715", 16, 0xFFFFFFFF, false);
        x.setPadding(dp(14), dp(6), dp(4), dp(6));
        x.setOnClickListener(v -> { host.tick(); closeAch(); });
        head.addView(x);
        root.addView(head, u.lpm(-1, -2, 0, 0, 0, 8));

        LinearLayout track = u.hbox();
        track.setBackground(u.rr(0x22FFFFFF, 4));
        View bar = new View(getContext());
        bar.setBackground(u.rr(0xFFFFD76A, 4));
        View rest = new View(getContext());
        track.addView(bar, new LinearLayout.LayoutParams(0, dp(5), Math.max(0.0001f, got)));
        track.addView(rest, new LinearLayout.LayoutParams(0, dp(5), Math.max(0.0001f, tot - got)));
        root.addView(track, u.lpm(-1, -2, 0, 0, 0, 12));

        achSv = new ScrollView(getContext());
        achSv.setVerticalScrollBarEnabled(false);
        LinearLayout list = u.vbox();
        // yang terbuka di atas
        List<Achievements.A> order = new ArrayList<>();
        for (Achievements.A a : Achievements.ALL) if (Achievements.unlockedAt(store, a.id) > 0) order.add(a);
        for (Achievements.A a : Achievements.ALL) if (Achievements.unlockedAt(store, a.id) == 0) order.add(a);
        final int cols = 3;
        for (int i = 0; i < order.size(); i += cols) {
            LinearLayout row = u.hbox();
            for (int j = 0; j < cols; j++) {
                View cv = i + j < order.size() ? achCard(order.get(i + j), m) : new View(getContext());
                row.addView(cv, u.lpm(0, -1, j == 0 ? 0 : 6, 0, 0, 0));
                ((LinearLayout.LayoutParams) cv.getLayoutParams()).weight = 1f;
            }
            list.addView(row, u.lpm(-1, -2, 0, 0, 0, 6));
        }
        achSv.addView(list);
        root.addView(achSv, new LinearLayout.LayoutParams(-1, 0, 1f));

        ov.addView(root, new FrameLayout.LayoutParams(Math.round(sw() * 0.74f), Math.round(sh() * 0.8f), Gravity.CENTER));
        addView(ov, new LayoutParams(-1, -1));
        achView = ov;
        ov.setAlpha(0f);
        ov.animate().alpha(1f).setDuration(180).start();
    }

    private static final String[] ACH_GLYPH = {"\u25B6", "\u25C6", "\u25CF", "\u25A6", "\u2665", "\u25AD", "\u270E", "\u25A4", "\u263A", "\u263E",
            "\u2600", "\u2691", "\u26A1", "\u2302", "\u2699", "\u21BB", "\u273F", "\u2709", "\u2690", "\u2726",
            "\u25B7", "\u266B", "\u2605", "\u263B", "\u2606", "\u21C4", "\u2637", "\u263D", "\u2600", "\u2740"};
    private static final int[][] TIER_C = {{0xFFE0A070, 0xFF8A4F22}, {0xFFE8EEF8, 0xFF8E9BB0}, {0xFFFFE27A, 0xFFD9A100}, {0xFF9CF2FF, 0xFF3FA9D6}, {0xFFFFA6F0, 0xFF8E5CFF}};
    private static final String[] TIER_N = {"Perunggu", "Perak", "Emas", "Platinum", "Legenda"};

    private static int tierOf(Achievements.A a) {
        if (a.goal < 0) return 4;
        if (a.goal <= 1) return 0;
        if (a.goal <= 10) return 1;
        if (a.goal <= 50) return 2;
        return 3;
    }

    /** medali buatan sendiri: cincin gradasi sesuai tingkat, cakram gelap, simbol di tengah */
    private static final class MedalView extends View {
        final int tier; final boolean on; final String glyph;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        MedalView(Context c, int tier, boolean on, String glyph) { super(c); this.tier = tier; this.on = on; this.glyph = glyph; }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f - 1f;
            int c1 = on ? TIER_C[tier][0] : 0xFF4A4F5C, c2 = on ? TIER_C[tier][1] : 0xFF2B2F38;
            p.setShader(new android.graphics.LinearGradient(0, 0, w, h, c1, c2, android.graphics.Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            cv.drawCircle(cx, cy, r, p);
            p.setShader(null);
            p.setColor(on ? 0xFF14161D : 0xFF1A1D25);
            cv.drawCircle(cx, cy, r * 0.76f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, r * 0.05f));
            p.setColor(on ? (c1 & 0xFFFFFF) | 0x88000000 : 0x33FFFFFF);
            cv.drawCircle(cx, cy, r * 0.62f, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(r * 0.95f);
            p.setColor(on ? c1 : 0x66FFFFFF);
            cv.drawText(on ? glyph : "\u2022 \u2022", cx, cy + r * 0.32f, p);
        }
    }

    private View achCard(Achievements.A a, int[] m) {
        long at = Achievements.unlockedAt(store, a.id);
        boolean on = at > 0;
        int tier = tierOf(a);
        LinearLayout c = u.hbox();
        c.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = u.rr(on ? 0xFF1C1B14 : 0xFF161922, 12);
        bg.setStroke(dp(on ? 2 : 1), on ? TIER_C[tier][1] | 0xFF000000 : 0x26FFFFFF);
        c.setBackground(bg);
        c.setPadding(dp(8), dp(7), dp(9), dp(7));
        c.setMinimumHeight(dp(56));
        String gl = ACH_GLYPH[Math.max(0, Math.min(ACH_GLYPH.length - 1, a.metric))];
        c.addView(new MedalView(getContext(), tier, on, gl), u.lpm(dp(34), dp(34), 0, 0, 8, 0));
        LinearLayout t = u.vbox();
        t.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tl = u.hbox();
        tl.setGravity(Gravity.CENTER_VERTICAL);
        TextView ti = u.tv(a.title, 11, on ? 0xFFFFFFFF : 0xCCFFFFFF, true);
        ti.setMaxLines(1);
        tl.addView(ti, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView chip = u.tv(TIER_N[tier], 8, on ? 0xFF14161D : 0x99FFFFFF, true);
        chip.setPadding(dp(5), dp(1), dp(5), dp(1));
        chip.setBackground(u.rr(on ? TIER_C[tier][0] | 0xFF000000 : 0x22FFFFFF, 20));
        tl.addView(chip);
        t.addView(tl);
        TextView dsc = u.tv(a.desc, 9, 0x99FFFFFF, false);
        dsc.setMaxLines(2);
        t.addView(dsc, u.lpm(-2, -2, 0, 1, 0, 0));
        final int gl2 = Achievements.goalOf(a);
        int val = Math.min(gl2, m[a.metric]);
        if (on) {
            t.addView(u.tv("\u2713 " + I18n.t("Terbuka") + " " + Achievements.dateText(at), 9, TIER_C[tier][0] | 0xFF000000, false), u.lpm(-2, -2, 0, 3, 0, 0));
        } else {
            LinearLayout pr = u.hbox();
            pr.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout tr = u.hbox();
            tr.setBackground(u.rr(0x22FFFFFF, 3));
            View b = new View(getContext());
            b.setBackground(u.rr(u.accent, 3));
            View r = new View(getContext());
            tr.addView(b, new LinearLayout.LayoutParams(0, dp(4), Math.max(0.0001f, val)));
            tr.addView(r, new LinearLayout.LayoutParams(0, dp(4), Math.max(0.0001f, gl2 - val)));
            pr.addView(tr, new LinearLayout.LayoutParams(0, -2, 1f));
            pr.addView(u.tv(val + "/" + gl2, 9, 0xAAFFFFFF, false), u.lpm(-2, -2, 6, 0, 0, 0));
            t.addView(pr, u.lpm(-1, -2, 0, 4, 0, 0));
        }
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        return c;
    }

    /** perintah dari chat Miru (Bot.Host.conCmd) */
    void botCmd(String c) {
        if (c == null || entering) return;
        if (achView != null) closeAch();
        if (settingsSheet != null && !c.equals("settings")) closeSettings();
        switch (c) {
            case "lib": if (stage == ST_USER) { stage = ST_HOME; } openLib(); break;
            case "ach": openAch(); break;
            case "settings": if (stage == ST_USER) goHome(); if (settingsSheet == null) toggleSettings(); break;
            case "user": Achievements.flag(store, "userscr"); showUser(); checkAch(); break;
            case "desktop": Achievements.flag(store, "switch"); Achievements.check(store, achMetrics()); exit(); break;
            case "close": host.conClose(); break;
            case "random":
                if (stage == ST_USER) goHome();
                if (!cur.isEmpty()) { sel = new java.util.Random().nextInt(cur.size()); focusSel(true); }
                break;
            case "tab": setTab(store.geti("con_curtab", 0)); break;
            case "theme": applyTheme(); break;
            case "rebuild":
                bokeh.setVisibility(store.getb("con_bokeh", false) ? VISIBLE : GONE);
                setBackground(wallGradient());
                applyVidVolume();
                refresh();
                rebuildStage();
                break;
            default: break;
        }
    }

    private void closeAch() {
        if (achView == null) return;
        final View v = achView;
        achView = null;
        achSv = null;
        v.animate().alpha(0f).setDuration(140).withEndAction(() -> removeView(v)).start();
    }

    boolean back() {
        if (entering) return true;
        if (achView != null) { closeAch(); return true; }
        if (popSheet != null) { closePop(); return true; }
        if (settingsSheet != null) { closeSettings(); return true; }
        if (stage == ST_LIB) { closeLib(); return true; }
        if (stage == ST_HOME && !store.getb("con_skipuser", false)) { showUser(); return true; }
        powerMenu();
        return true;
    }

    boolean key(int k) {
        if (entering) return true;
        if (achView != null) {
            if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_BUTTON_SELECT || k == KeyEvent.KEYCODE_BUTTON_START) { closeAch(); return true; }
            if (achSv != null && k == KeyEvent.KEYCODE_DPAD_DOWN) { achSv.smoothScrollBy(0, dp(110)); return true; }
            if (achSv != null && k == KeyEvent.KEYCODE_DPAD_UP) { achSv.smoothScrollBy(0, -dp(110)); return true; }
            return true;
        }
        if (popSheet != null) {
            if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_ESCAPE) { closePop(); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_UP) { popIdx = Math.max(0, popIdx - 1); paintPop(); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) { popIdx = Math.min(popRows.size() - 1, popIdx + 1); paintPop(); return true; }
            if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
                if (popIdx < popActs.size()) popActs.get(popIdx).run();
                return true;
            }
            return true;
        }
        if (settingsSheet != null) {
            if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_ESCAPE) { closeSettings(); return true; }
            if (k == KeyEvent.KEYCODE_BUTTON_START || k == KeyEvent.KEYCODE_MENU) { closeSettings(); return true; }
            return settingsKey(k);
        }
        boolean ok = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER;
        if (stage == ST_USER) {
            if (ok) { enterHome(); return true; }
            if (k == KeyEvent.KEYCODE_BUTTON_B) { powerMenu(); return true; }
            return false;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_START || k == KeyEvent.KEYCODE_MENU) { if (stage == ST_LIB) toggleSettings(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_SELECT) { openAch(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_L1) { setTab(tab - 1); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_R1) { setTab(tab + 1); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_B) { back(); return true; }
        if (ok) { launchSel(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_X) { detailSel(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_Y) { if (stage == ST_HOME) openLib(); else closeLib(); return true; }
        int n = cur.size();
        if (n == 0) return false;
        int step = 0;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT) step = -1;
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) step = 1;
        else if (stage == ST_LIB && k == KeyEvent.KEYCODE_DPAD_UP) step = -libCols;
        else if (stage == ST_LIB && k == KeyEvent.KEYCODE_DPAD_DOWN) step = libCols;
        else if (stage == ST_HOME && sideOn && k == KeyEvent.KEYCODE_DPAD_UP) step = -1;
        else if (stage == ST_HOME && sideOn && k == KeyEvent.KEYCODE_DPAD_DOWN) step = 1;
        else if (stage == ST_HOME && k == KeyEvent.KEYCODE_DPAD_DOWN) { openLib(); return true; }
        else return false;
        int ns = sel + step;
        if (ns < 0 || ns >= n) return true;
        sel = ns;
        focusSel(true);
        return true;
    }

    /** rak kartu: geser horizontal berpindah satu kartu tiap jarak tertentu */
    private static final class Shelf extends FrameLayout {
        private final int stepPx;
        private final java.util.function.IntConsumer cb;
        private final int slop;
        private float downX, anchor;
        private boolean drag;
        boolean invert, vertical;
        private float pos(android.view.MotionEvent e) { return vertical ? e.getY() : e.getX(); }

        Shelf(Context c, int stepPx, java.util.function.IntConsumer cb) {
            super(c);
            this.stepPx = Math.max(24, stepPx);
            this.cb = cb;
            this.slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        }

        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: downX = anchor = pos(e); drag = false; break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (Math.abs(pos(e) - downX) > slop) { drag = true; anchor = pos(e); return true; }
                    break;
                default: break;
            }
            return false;
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_MOVE && drag) {
                float dx = anchor - pos(e);
                while (Math.abs(dx) >= stepPx) {
                    int dir = dx > 0 ? 1 : -1;
                    cb.accept(invert ? -dir : dir);
                    anchor -= dir * stepPx;
                    dx = anchor - pos(e);
                }
            }
            return true;
        }
    }

    // ------------------------------------------------------------ partikel cahaya (gambar sendiri)
    private static final class BokehView extends View {
        private final float[] x = new float[26], y = new float[26], r = new float[26], s = new float[26], a = new float[26];
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long last;

        BokehView(Context c) {
            super(c);
            java.util.Random rnd = new java.util.Random(7);
            for (int i = 0; i < x.length; i++) {
                x[i] = rnd.nextFloat();
                y[i] = rnd.nextFloat();
                r[i] = 1.2f + rnd.nextFloat() * 3.8f;
                s[i] = 0.004f + rnd.nextFloat() * 0.012f;
                a[i] = 0.08f + rnd.nextFloat() * 0.28f;
            }
            setWillNotDraw(false);
        }

        @Override protected void onDraw(Canvas c) {
            long now = android.os.SystemClock.uptimeMillis();
            float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
            last = now;
            int w = getWidth(), h = getHeight();
            float d = getResources().getDisplayMetrics().density;
            for (int i = 0; i < x.length; i++) {
                x[i] += s[i] * dt * 6f;
                y[i] -= s[i] * dt * 2f;
                if (x[i] > 1.05f) x[i] = -0.05f;
                if (y[i] < -0.05f) y[i] = 1.05f;
                p.setColor(0xFFFFE2B0);
                p.setAlpha((int) (a[i] * 255));
                c.drawCircle(x[i] * w, y[i] * h, r[i] * d, p);
            }
            postInvalidateOnAnimation();
        }
    }
}
