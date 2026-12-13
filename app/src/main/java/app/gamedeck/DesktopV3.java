package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tema Desktop PC: ikon di desktop, bilah tugas, menu Start dengan pencarian, dan jendela yang bisa
 * digeser, diperkecil, dimaksimalkan, dan ditutup. Semua gambar dan nama buatan sendiri.
 */
final class DesktopV3 extends FrameLayout implements Shell {
    private static final String[] TITLES = {"Desktop", "Pustaka", "Statistik", "Fokus", "Studio", "Album"};
    private static final String[] GLYPH = {"⌂", "▦", "▲", "◎", "✦", "▣"};
    /** jendela yang terbuka dipulihkan setelah tema dibangun ulang */
    private static final List<Integer> KEEP = new ArrayList<>();
    private static int KEEP_FOCUS = -1;

    private final Ui u;
    private final Store store;
    private final HomeV2.Host host;
    private final FrameLayout wallBox;
    private final FrameLayout area;
    private final FrameLayout desk;
    private final FrameLayout winLayer;
    private final FrameLayout overlay;
    private final LinearLayout taskbar;
    private final LinearLayout tasks;
    private final List<Win> wins = new ArrayList<>();
    private Win focused;
    private String selPkg = "";
    private long lastTap;
    private String lastTapKey = "";
    private int taskH;
    private boolean startOpen;
    /** jeda sebelum layar boot mulai, mis. menunggu video intro selesai */
    private static boolean BOOTED = false;
    private static boolean READY = false;
    private static DesktopV3 CUR;
    private Runnable pendingBoot;

    private final class Win {
        int page;
        WinFrame frame;
        FrameLayout body;
        TextView task;
        boolean min, max;
        int x, y, w, h;
    }

    /** bingkai jendela: menaikkan jendela ke depan saat disentuh di mana saja */
    private final class WinFrame extends FrameLayout {
        Win win;
        WinFrame(Context c) { super(c); }
        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && win != null) focus(win);
            return false;
        }
    }

    DesktopV3(Context c, Ui ui, Store store, HomeV2.Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        setBackgroundColor(ui.bg);
        taskH = ui.dp(42);

        wallBox = new FrameLayout(c);
        addView(wallBox, new LayoutParams(-1, -1));
        View shade = new View(c);
        shade.setBackgroundColor(0x33000000);
        addView(shade, new LayoutParams(-1, -1));

        area = new FrameLayout(c);
        addView(area, new LayoutParams(-1, -1));
        desk = new FrameLayout(c);
        area.addView(desk, new LayoutParams(-1, -1));
        winLayer = new FrameLayout(c);
        winLayer.setClipChildren(false);
        area.addView(winLayer, new LayoutParams(-1, -1));

        taskbar = ui.hbox();
        taskbar.setGravity(Gravity.CENTER_VERTICAL);
        taskbar.setPadding(ui.dp(6), 0, ui.dp(10), 0);
        GradientDrawable tb = ui.rr(0xE6101218, 14);
        tb.setStroke(ui.dp(1), 0x33FFFFFF);
        taskbar.setBackground(tb);
        taskbar.setElevation(ui.dp(8));
        tasks = ui.hbox();
        tasks.setGravity(Gravity.CENTER_VERTICAL);
        overlay = new FrameLayout(c);
        overlay.setVisibility(GONE);

        applyWall();
        buildTaskbar();
        setInsets(0, 0, 0, 0);
        area.addView(taskbar, taskParams());
        area.addView(overlay, new LayoutParams(-1, -1));

        if (!BOOTED) {
            BOOTED = true;
            boot(0);
        } else {
            desk.post(this::buildDesktop);
        }
        // pulihkan jendela yang terbuka sebelum tema dibangun ulang
        post(() -> {
            List<Integer> keep = new ArrayList<>(KEEP);
            int kf = KEEP_FOCUS;
            KEEP.clear();
            for (int pg : keep) open(pg);
            if (kf > 0) open(kf);
        });
    }

    private LayoutParams taskParams() {
        LayoutParams lp = new LayoutParams(-1, taskH);
        lp.gravity = Gravity.BOTTOM;
        lp.bottomMargin = u.dp(2);
        return lp;
    }

    @Override
    public void setInsets(int l, int t, int r, int b) {
        int m = u.dp(10);
        area.setPadding(l + m, t + u.dp(6), r + m, b + u.dp(6));
        int bottom = taskH + u.dp(8);
        ((LayoutParams) desk.getLayoutParams()).bottomMargin = bottom;
        ((LayoutParams) winLayer.getLayoutParams()).bottomMargin = bottom;
        desk.requestLayout();
        winLayer.requestLayout();
    }

    // ---------------------------------------------------------------- latar

    private void applyWall() {
        wallBox.removeAllViews();
        int m = store.geti("v2wall", 0);
        File wf = new File(getContext().getFilesDir(), "wall.jpg");
        if (m == 0 || m == 1) {
            int idx = m == 0 ? 1 : Math.max(0, Math.min(HomeV2.WALLS.length - 1, store.geti("wallPreset", 0)));
            View v = new View(getContext());
            v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, HomeV2.WALLS[idx]));
            wallBox.addView(v, new LayoutParams(-1, -1));
        } else if (m == 2) {
            wallBox.addView(new AuroraView(getContext(), u.bg, u.accent, 0xFF3A7BFF), new LayoutParams(-1, -1));
        } else if (m == 3 && wf.exists()) {
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(BitmapFactory.decodeFile(wf.getAbsolutePath()));
            wallBox.addView(iv, new LayoutParams(-1, -1));
            View dim = new View(getContext());
            dim.setBackgroundColor(((store.dim() * 255 / 100) << 24));
            wallBox.addView(dim, new LayoutParams(-1, -1));
        }
    }

    @Override public void look() { applyWall(); }

    @Override
    public void reload() {
        buildDesktop();
        for (Win w : new ArrayList<>(wins)) if (w.page == 1 || w.page == 2 || w.page == 3 || w.page == 5) fill(w);
    }

    @Override
    public void show(int p) {
        if (p == 0) { minimizeAll(); return; }
        open(p);
    }

    @Override
    public boolean key(int code) { return false; }

    @Override
    public void focusRandom(GameInfo g) {
        selPkg = g.pkg;
        buildDesktop();
        android.widget.Toast.makeText(getContext(), g.label, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean back() {
        if (overlay.getVisibility() == VISIBLE) { closeOverlay(); return true; }
        for (int i = wins.size() - 1; i >= 0; i--) {
            Win w = wins.get(i);
            if (!w.min) { close(w); return true; }
        }
        return false;
    }

    @Override
    protected void onDetachedFromWindow() {
        KEEP.clear();
        for (Win w : wins) KEEP.add(w.page);
        KEEP_FOCUS = focused != null ? focused.page : -1;
        super.onDetachedFromWindow();
    }

    // ---------------------------------------------------------------- desktop

    private List<GameInfo> deskGames() {
        List<GameInfo> l = new ArrayList<>(host.games());
        Collections.sort(l, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return l;
    }

    private void buildDesktop() {
        desk.removeAllViews();
        int h = desk.getHeight();
        if (h <= 0) { desk.post(this::buildDesktop); return; }
        int cellH = u.dp(74);
        int rows = Math.max(1, h / cellH);
        LinearLayout cols = u.hbox();
        LinearLayout colL = null;
        int n = 0;
        // ikon sistem dulu
        int[] sys = {1, 2, 3, 5, 4, 6};
        List<GameInfo> games = deskGames();
        int total = sys.length + Math.min(60, games.size());
        for (int i = 0; i < total; i++) {
            if (n % rows == 0) {
                colL = u.vbox();
                cols.addView(colL, new LinearLayout.LayoutParams(u.dp(74), -1));
            }
            View cell = i < sys.length ? sysIcon(sys[i]) : gameIcon(games.get(i - sys.length));
            colL.addView(cell, new LinearLayout.LayoutParams(-1, cellH));
            cell.setAlpha(0f);
            cell.setScaleX(0.85f);
            cell.setScaleY(0.85f);
            if (animateDesk) {
                cell.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(Math.min(500, 14L * n) + deskDelay).setDuration(260)
                        .setInterpolator(new OvershootInterpolator(1.8f)).start();
            } else {
                cell.setAlpha(1f);
                cell.setScaleX(1f);
                cell.setScaleY(1f);
            }
            n++;
        }
        desk.addView(cols, new LayoutParams(-2, -1));
        animateDesk = false;
        // klik kanan (tekan lama) di ruang kosong
        desk.setOnLongClickListener(v -> {
            ctxMenu(u.dp(40), u.dp(40), new String[]{"Segarkan", "Ganti latar (Studio)", "Tampilan QXO (v2)", "Tema v1 (lama)"},
                    new Runnable[]{this::reload, () -> open(4), () -> switchDesign(1), () -> switchDesign(0)});
            return true;
        });
    }

    private boolean animateDesk = true;
    private long deskDelay = 0;

    private void refreshSel() { buildDesktop(); }

    private LinearLayout cell(Drawable ic, String label, boolean sel) {
        LinearLayout c = u.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(u.dp(3), u.dp(5), u.dp(3), u.dp(3));
        if (sel) {
            GradientDrawable g = u.rr((u.accent & 0xFFFFFF) | 0x44000000, 8);
            g.setStroke(u.dp(1), (u.accent & 0xFFFFFF) | 0x99000000);
            c.setBackground(g);
        }
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(ic);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF0B0C12, 10));
        final float rad = u.dp(10);
        iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View vw, android.graphics.Outline o) {
                o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
            }
        });
        iv.setClipToOutline(true);
        c.addView(iv, new LinearLayout.LayoutParams(u.dp(40), u.dp(40)));
        TextView t = u.tv(label, 10, 0xFFFFFFFF, false);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(u.dp(2), 0, u.dp(1), 0xCC000000);
        c.addView(t, u.lpm(-1, -2, 0, 3, 0, 0));
        return c;
    }

    private View sysIcon(final int page) {
        TextView g = u.tv(page == 6 ? "⚙" : GLYPH[page], 20, 0xFF05060A, true);
        g.setGravity(Gravity.CENTER);
        g.setBackground(u.rr(page == 6 ? 0xFFB0B6C8 : HomeV2.BADGE[page - 1], 10));
        final String name = page == 6 ? "Pengaturan" : TITLES[page];
        // pakai drawable kosong; glyph digambar lewat overlay
        LinearLayout c = u.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(u.dp(3), u.dp(5), u.dp(3), u.dp(3));
        boolean sel = selPkg.equals("sys" + page);
        if (sel) {
            GradientDrawable bg = u.rr((u.accent & 0xFFFFFF) | 0x44000000, 8);
            bg.setStroke(u.dp(1), (u.accent & 0xFFFFFF) | 0x99000000);
            c.setBackground(bg);
        }
        c.addView(g, new LinearLayout.LayoutParams(u.dp(40), u.dp(40)));
        TextView t = u.tv(name, 10, 0xFFFFFFFF, false);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(u.dp(2), 0, u.dp(1), 0xCC000000);
        c.addView(t, u.lpm(-1, -2, 0, 3, 0, 0));
        c.setOnClickListener(v -> tap("sys" + page, () -> { if (page == 6) host.settings(); else open(page); }));
        u.press(c);
        return c;
    }

    private View gameIcon(final GameInfo g) {
        LinearLayout c = cell(host.cover(g), g.label, selPkg.equals(g.pkg));
        c.setOnClickListener(v -> tap(g.pkg, () -> host.launch(g)));
        c.setOnLongClickListener(v -> { selPkg = g.pkg; host.gameMenu(g); return true; });
        u.press(c);
        return c;
    }

    /** satu ketukan langsung membuka (layar sentuh); tekan lama untuk menu */
    private void tap(String key, Runnable open) {
        host.tick();
        open.run();
    }

    private void switchDesign(int d) {
        store.setDesign(d);
        host.rebuild();
    }


    // ---------------------------------------------------------------- layar boot

    private FrameLayout bootLayer;

    /** dipanggil Activity saat video intro selesai (atau tidak ada), agar boot mulai sesudahnya */
    static void bootReady() {
        READY = true;
        if (CUR != null && CUR.pendingBoot != null) {
            Runnable r = CUR.pendingBoot;
            CUR.pendingBoot = null;
            r.run();
        }
    }

    /** layar boot ala komputer: logo, titik berputar, pesan, lalu sambutan dan desktop muncul */
    private void boot(long delay) {
        closeAll();
        closeOverlay();
        if (bootLayer != null && bootLayer.getParent() != null) removeView(bootLayer);
        bootLayer = new FrameLayout(getContext());
        bootLayer.setBackgroundColor(0xFF000000);
        bootLayer.setClickable(true);
        final FrameLayout bl = bootLayer;
        LinearLayout col = u.vbox();
        col.setGravity(Gravity.CENTER);
        TextView logo = u.tv("\u25C6", 34, 0xFF05060A, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(u.rr(u.accent, 20));
        col.addView(logo, new LinearLayout.LayoutParams(u.dp(70), u.dp(70)));
        TextView name = u.tv("QXO", 20, 0xFFFFFFFF, true);
        name.setLetterSpacing(0.35f);
        col.addView(name, u.lpm(-2, -2, 0, 10, 0, 14));
        col.addView(new BootView(getContext(), 0xFFFFFFFF), new LinearLayout.LayoutParams(u.dp(40), u.dp(40)));
        final TextView msg = u.tv("Memuat pengaturan\u2026", 11, 0xFF8A90A4, false);
        col.addView(msg, u.lpm(-2, -2, 0, 14, 0, 0));
        bl.addView(col, new LayoutParams(-2, -2, Gravity.CENTER));
        addView(bl, new LayoutParams(-1, -1));
        col.setAlpha(0f);
        CUR = this;
        Runnable go = () -> {
        col.animate().alpha(1f).setDuration(500).start();
        final android.os.Handler h = new android.os.Handler();
        final String[] steps = {"Memuat pengaturan\u2026", "Memindai game\u2026", "Menyiapkan desktop\u2026"};
        for (int i = 1; i < steps.length; i++) {
            final int k = i;
            h.postDelayed(() -> msg.setText(steps[k]), delay + 700L * i);
        }
        final Runnable welcome = () -> {
            msg.setText("");
            if (!(col.getChildAt(2) instanceof BootView)) return;
            col.removeViewAt(2);
            name.setText("Selamat datang");
            name.setLetterSpacing(0.05f);
            name.setTextSize(18);
            msg.setText("Pemain");
            msg.setTextColor(0xFFFFFFFF);
            msg.setTextSize(13);
        };
        h.postDelayed(welcome, delay + 2100);
        final Runnable reveal = () -> {
            animateDesk = true;
            deskDelay = 250;
            buildDesktop();
            bl.animate().alpha(0f).setDuration(450).withEndAction(() -> removeView(bl)).start();
        };
        h.postDelayed(reveal, delay + 3000);
        };
        if (READY) go.run();
        else pendingBoot = go;
    }

    // ---------------------------------------------------------------- menu klik kanan

    private void ctxMenu(int x, int y, String[] labels, final Runnable[] acts) {
        overlay.removeAllViews();
        overlay.setVisibility(VISIBLE);
        View scrim = new View(getContext());
        scrim.setOnClickListener(v -> closeOverlay());
        overlay.addView(scrim, new LayoutParams(-1, -1));
        LinearLayout m = u.vbox();
        m.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
        GradientDrawable g = u.rr(0xF2101218, 12);
        g.setStroke(u.dp(1), 0x33FFFFFF);
        m.setBackground(g);
        m.setElevation(u.dp(10));
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            TextView t = u.tv(labels[i], 13, u.text, false);
            t.setPadding(u.dp(14), u.dp(9), u.dp(24), u.dp(9));
            t.setOnClickListener(v -> { closeOverlay(); host.tick(); acts[k].run(); });
            u.press(t);
            m.addView(t);
        }
        LayoutParams lp = new LayoutParams(-2, -2);
        lp.leftMargin = x;
        lp.topMargin = y;
        overlay.addView(m, lp);
        m.setAlpha(0f);
        m.setScaleX(0.9f);
        m.setScaleY(0.9f);
        m.setPivotX(0);
        m.setPivotY(0);
        m.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
    }

    private void closeOverlay() {
        overlay.removeAllViews();
        overlay.setVisibility(GONE);
        startOpen = false;
    }

    // ---------------------------------------------------------------- bilah tugas

    private void buildTaskbar() {
        taskbar.removeAllViews();
        TextView start = u.tv("◆", 18, 0xFF05060A, true);
        start.setGravity(Gravity.CENTER);
        start.setBackground(u.rr(u.accent, 12));
        start.setOnClickListener(v -> { host.tick(); toggleStart(); });
        u.press(start);
        taskbar.addView(start, u.lpm(u.dp(34), u.dp(30), 0, 0, 8, 0));

        TextView search = u.tv("⌕  Cari", 12, u.muted, false);
        search.setPadding(u.dp(12), u.dp(6), u.dp(18), u.dp(6));
        search.setBackground(u.rr(0x22FFFFFF, 14));
        search.setOnClickListener(v -> { host.tick(); toggleStart(); });
        u.press(search);
        taskbar.addView(search, u.lpm(-2, -2, 0, 0, 8, 0));

        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tasks);
        taskbar.addView(hs, u.lp(0, -2, 1f));

        taskbar.addView(u.tv(batteryText(), 12, u.text, true), u.lpm(-2, -2, 6, 0, 8, 0));
        LinearLayout clk = u.vbox();
        clk.setGravity(Gravity.END);
        TextClock tc = new TextClock(getContext());
        tc.setFormat24Hour("HH:mm");
        tc.setFormat12Hour("HH:mm");
        tc.setTextSize(13);
        tc.setTextColor(u.text);
        tc.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tc.setGravity(Gravity.END);
        TextClock dc = new TextClock(getContext());
        dc.setFormat24Hour("d/M/yyyy");
        dc.setFormat12Hour("d/M/yyyy");
        dc.setTextSize(9);
        dc.setTextColor(u.muted);
        dc.setGravity(Gravity.END);
        clk.addView(tc);
        clk.addView(dc);
        clk.setOnClickListener(v -> { host.tick(); host.quick(); });
        u.press(clk);
        taskbar.addView(clk, u.lpm(-2, -2, 0, 0, 6, 0));
        TextView sd = u.tv("▭", 14, u.muted, true);
        sd.setPadding(u.dp(8), u.dp(4), u.dp(4), u.dp(4));
        sd.setOnClickListener(v -> { host.tick(); minimizeAll(); });
        u.press(sd);
        taskbar.addView(sd);
    }

    private void refreshTasks() {
        tasks.removeAllViews();
        for (final Win w : wins) {
            boolean on = w == focused && !w.min;
            LinearLayout b = u.vbox();
            b.setGravity(Gravity.CENTER_HORIZONTAL);
            b.setPadding(u.dp(10), u.dp(3), u.dp(10), u.dp(2));
            if (on) b.setBackground(u.rr(0x33FFFFFF, 10));
            else if (!w.min) b.setBackground(u.rr(0x14FFFFFF, 10));
            b.addView(u.tv(GLYPH[w.page] + "  " + TITLES[w.page], 12, on ? u.text : u.muted, true));
            View bar = new View(getContext());
            bar.setBackground(u.rr(on ? u.accent : 0x66FFFFFF, 2));
            b.addView(bar, u.lpm(u.dp(on ? 22 : 8), u.dp(3), 0, 2, 0, 0));
            b.setOnClickListener(v -> {
                host.tick();
                if (w.min) restore(w);
                else if (w == focused) minimize(w);
                else focus(w);
            });
            u.press(b);
            tasks.addView(b, u.lpm(-2, -2, 0, 0, 4, 0));
        }
    }

    // ---------------------------------------------------------------- menu Start

    private void toggleStart() {
        if (startOpen) { closeOverlay(); return; }
        overlay.removeAllViews();
        overlay.setVisibility(VISIBLE);
        startOpen = true;
        View scrim = new View(getContext());
        scrim.setOnClickListener(v -> closeOverlay());
        overlay.addView(scrim, new LayoutParams(-1, -1));

        int availH = area.getHeight() - taskH - u.dp(20);
        final LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(8));
        GradientDrawable g = u.rr(0xF2101218, 18);
        g.setStroke(u.dp(1), 0x33FFFFFF);
        panel.setBackground(g);
        panel.setElevation(u.dp(14));
        final EditText et = new EditText(getContext());
        et.setHint("Cari aplikasi dan game");
        et.setHintTextColor(u.muted);
        et.setTextColor(u.text);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setPadding(u.dp(14), u.dp(6), u.dp(14), u.dp(6));
        et.setBackground(u.rr(0x22FFFFFF, 16));
        panel.addView(et, u.lpm(-1, -2, 0, 0, 0, 8));

        LinearLayout row = u.hbox();
        LinearLayout nav = u.vbox();
        Object[][] items = {
                {"▦  Pustaka", 1}, {"▲  Statistik", 2}, {"◎  Fokus", 3}, {"▣  Album", 5}, {"✦  Studio", 4}};
        for (final Object[] it : items) {
            TextView t = u.tv((String) it[0], 12, u.text, true);
            t.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
            t.setOnClickListener(v -> { closeOverlay(); host.tick(); open((Integer) it[1]); });
            u.press(t);
            nav.addView(t, u.lpm(-1, -2, 0, 0, 0, 2));
        }
        TextView rnd = u.tv("⚄  Acak game", 12, u.text, true);
        rnd.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
        rnd.setOnClickListener(v -> { closeOverlay(); host.random(); });
        u.press(rnd);
        nav.addView(rnd, u.lpm(-1, -2, 0, 0, 0, 2));
        TextView set = u.tv("⚙  Pengaturan", 12, u.text, true);
        set.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
        set.setOnClickListener(v -> { closeOverlay(); host.settings(); });
        u.press(set);
        nav.addView(set);
        ScrollView ns = new ScrollView(getContext());
        ns.setVerticalScrollBarEnabled(false);
        ns.addView(nav);
        row.addView(ns, u.lpm(u.dp(116), -1, 0, 0, 8, 0));

        final LinearLayout res = u.vbox();
        ScrollView rs = new ScrollView(getContext());
        rs.setVerticalScrollBarEnabled(false);
        rs.addView(res);
        row.addView(rs, u.lp(0, -1, 1f));
        panel.addView(row, u.lp(-1, 0, 1f));

        LinearLayout foot = u.hbox();
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView av = u.tv("Q", 12, 0xFF05060A, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(u.rr(u.accent, 14));
        foot.addView(av, new LinearLayout.LayoutParams(u.dp(26), u.dp(26)));
        foot.addView(u.tv("Pemain", 12, u.text, true), u.lpm(-2, -2, 8, 0, 0, 0));
        foot.addView(new View(getContext()), u.lp(0, 1, 1f));
        TextView pw = u.tv("⏻", 18, u.muted, true);
        pw.setPadding(u.dp(10), u.dp(2), u.dp(4), u.dp(2));
        pw.setOnClickListener(v -> {
            host.tick();
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int[] base = new int[2];
            overlay.getLocationInWindow(base);
            ctxMenu(Math.max(0, loc[0] - base[0] - u.dp(60)), Math.max(0, loc[1] - base[1] - u.dp(140)),
                    new String[]{"Tampilan QXO (v2)", "Tema v1 (lama)", "Mulai ulang"},
                    new Runnable[]{() -> switchDesign(1), () -> switchDesign(0), () -> boot(0)});
        });
        u.press(pw);
        foot.addView(pw);
        panel.addView(foot, u.lpm(-1, -2, 0, 6, 0, 0));

        fillResults(res, "");
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { fillResults(res, e.toString()); }
        });
        LayoutParams lp = new LayoutParams(u.dp(360), Math.min(availH, u.dp(280)));
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.bottomMargin = taskH + u.dp(10);
        overlay.addView(panel, lp);
        panel.setPivotX(0);
        panel.setPivotY(Math.min(availH, u.dp(280)));
        panel.setAlpha(0f);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.setTranslationY(u.dp(16));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void fillResults(LinearLayout res, String q) {
        res.removeAllViews();
        String s = q.trim().toLowerCase();
        List<GameInfo> src = new ArrayList<>(deskGames());
        if (!s.isEmpty()) src.addAll(host.others());
        res.addView(u.tv(s.isEmpty() ? "GAME" : "HASIL", 10, u.muted, true), u.lpm(-2, -2, 2, 0, 0, 4));
        LinearLayout row = null;
        int n = 0;
        for (final GameInfo g : src) {
            if (!s.isEmpty() && !g.label.toLowerCase().contains(s)) continue;
            if (n % 3 == 0) {
                row = u.hbox();
                res.addView(row, u.lpm(-1, -2, 0, 0, 0, 2));
            }
            LinearLayout c = u.vbox();
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(u.dp(2), u.dp(4), u.dp(2), u.dp(4));
            ImageView iv = new ImageView(getContext());
            iv.setImageDrawable(host.cover(g));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(u.rr(0xFF0B0C12, 9));
            final float rad = u.dp(9);
            iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View vw, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
                }
            });
            iv.setClipToOutline(true);
            c.addView(iv, new LinearLayout.LayoutParams(u.dp(36), u.dp(36)));
            TextView t = u.tv(g.label, 10, u.text, false);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER);
            c.addView(t, u.lpm(u.dp(72), -2, 0, 2, 0, 0));
            c.setOnClickListener(v -> { closeOverlay(); host.launch(g); });
            c.setOnLongClickListener(v -> { closeOverlay(); host.gameMenu(g); return true; });
            u.press(c);
            row.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            n++;
        }
        if (n == 0) res.addView(u.tv("Tidak ditemukan.", 12, u.muted, false), u.lpm(-2, -2, 2, 6, 0, 0));
        else while (n % 3 != 0 && row != null) {
            row.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1f));
            n++;
        }
    }

    // ---------------------------------------------------------------- jendela

    private Win find(int page) {
        for (Win w : wins) if (w.page == page) return w;
        return null;
    }

    private void open(int page) {
        if (page < 1 || page > 5) return;
        Win ex = find(page);
        if (ex != null) {
            if (ex.min) restore(ex);
            else focus(ex);
            if (page == 4) fill(ex);
            return;
        }
        final Win w = new Win();
        w.page = page;
        int aw = winLayer.getWidth();
        int ah = winLayer.getHeight();
        if (aw <= 0 || ah <= 0) { winLayer.post(() -> open(page)); return; }
        boolean compact = ah < u.dp(330);
        w.w = compact ? aw : Math.min(aw, u.dp(560));
        w.h = compact ? ah : Math.min(ah, u.dp(300));
        int off = u.dp(14) * wins.size();
        w.x = compact ? 0 : Math.max(0, Math.min(aw - w.w, (aw - w.w) / 2 + off - u.dp(14)));
        w.y = compact ? 0 : Math.max(0, Math.min(ah - w.h, (ah - w.h) / 2 + off - u.dp(14)));
        w.max = compact;

        final WinFrame f = new WinFrame(getContext());
        f.win = w;
        GradientDrawable bg = u.rr(0xF40E1016, 14);
        bg.setStroke(u.dp(1), 0x44FFFFFF);
        f.setBackground(bg);
        f.setElevation(u.dp(12));
        final float rad = u.dp(14);
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View vw, android.graphics.Outline o) {
                o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
            }
        });
        f.setClipToOutline(true);

        // bilah judul
        LinearLayout title = u.hbox();
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setBackgroundColor(0x22FFFFFF);
        title.setPadding(u.dp(10), 0, 0, 0);
        title.addView(u.tv(GLYPH[page], 14, u.accent, true), u.lpm(-2, -2, 0, 0, 8, 0));
        title.addView(u.tv(TITLES[page], 12, u.text, true), u.lp(0, -2, 1f));
        title.addView(winBtn("—", () -> minimize(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
        title.addView(winBtn("▢", () -> toggleMax(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
        TextView x = winBtn("✕", () -> close(w));
        title.addView(x, new LinearLayout.LayoutParams(u.dp(40), -1));
        f.addView(title, new LayoutParams(-1, u.dp(30)));
        dragTitle(title, w);

        w.body = new FrameLayout(getContext());
        w.body.setPadding(u.dp(8), u.dp(4), u.dp(8), u.dp(6));
        LayoutParams bl = new LayoutParams(-1, -1);
        bl.topMargin = u.dp(30);
        f.addView(w.body, bl);
        w.frame = f;
        wins.add(w);
        winLayer.addView(f, frameParams(w));
        fill(w);
        focus(w);
        f.setPivotX(w.w / 2f);
        f.setPivotY(w.h);
        f.setAlpha(0f);
        f.setScaleX(0.88f);
        f.setScaleY(0.88f);
        f.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new OvershootInterpolator(1.4f)).start();
    }

    private TextView winBtn(String g, final Runnable r) {
        TextView t = u.tv(g, 13, u.text, true);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        u.press(t);
        return t;
    }

    private LayoutParams frameParams(Win w) {
        LayoutParams lp;
        if (w.max) {
            lp = new LayoutParams(-1, -1);
        } else {
            lp = new LayoutParams(w.w, w.h);
            lp.leftMargin = w.x;
            lp.topMargin = w.y;
        }
        lp.gravity = Gravity.TOP | Gravity.START;
        return lp;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void dragTitle(View title, final Win w) {
        final float[] st = new float[4];
        final long[] last = {0};
        title.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX(); st[1] = e.getRawY(); st[2] = w.x; st[3] = w.y;
                    focus(w);
                    long now = System.currentTimeMillis();
                    if (now - last[0] < 350) { toggleMax(w); last[0] = 0; return true; }
                    last[0] = now;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (w.max) return true;
                    int aw = winLayer.getWidth(), ah = winLayer.getHeight();
                    w.x = (int) Math.max(0, Math.min(aw - w.w, st[2] + e.getRawX() - st[0]));
                    w.y = (int) Math.max(0, Math.min(ah - u.dp(30), st[3] + e.getRawY() - st[1]));
                    LayoutParams lp = (LayoutParams) w.frame.getLayoutParams();
                    lp.leftMargin = w.x;
                    lp.topMargin = w.y;
                    w.frame.setLayoutParams(lp);
                    return true;
                default:
                    return true;
            }
        });
    }

    private void fill(Win w) {
        w.body.removeAllViews();
        View v;
        switch (w.page) {
            case 1: v = explorer(w); break;
            case 2: v = host.page(1); break;
            case 3: v = host.page(2); break;
            case 4: v = new StudioPage(getContext(), u, store, studioHost()); break;
            default:
                v = new AlbumPage(getContext(), u, new AlbumPage.Host() {
                    public boolean granted() { return host.mediaGranted(); }
                    public void ask() { host.askMedia(); }
                });
                break;
        }
        w.body.addView(v, new LayoutParams(-1, -1));
    }

    private void focus(Win w) {
        if (w.min) { restore(w); return; }
        focused = w;
        w.frame.bringToFront();
        for (Win o : wins) o.frame.setAlpha(o == w || o.min ? o.frame.getAlpha() : o.frame.getAlpha());
        taskbar.bringToFront();
        refreshTasks();
    }

    private void minimize(final Win w) {
        w.min = true;
        w.frame.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).translationY(u.dp(60)).setDuration(200)
                .withEndAction(() -> w.frame.setVisibility(GONE)).start();
        if (focused == w) {
            focused = null;
            for (int i = wins.size() - 1; i >= 0; i--) if (!wins.get(i).min) { focused = wins.get(i); break; }
        }
        refreshTasks();
    }

    private void restore(Win w) {
        w.min = false;
        w.frame.setVisibility(VISIBLE);
        w.frame.setAlpha(0f);
        w.frame.setScaleX(0.8f);
        w.frame.setScaleY(0.8f);
        w.frame.setTranslationY(u.dp(40));
        w.frame.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(240)
                .setInterpolator(new OvershootInterpolator(1.2f)).start();
        focused = w;
        w.frame.bringToFront();
        taskbar.bringToFront();
        refreshTasks();
    }

    private void minimizeAll() {
        for (Win w : wins) if (!w.min) minimize(w);
    }

    private void toggleMax(Win w) {
        w.max = !w.max;
        w.frame.setLayoutParams(frameParams(w));
        fill(w);
    }

    private void close(final Win w) {
        wins.remove(w);
        if (focused == w) {
            focused = null;
            for (int i = wins.size() - 1; i >= 0; i--) if (!wins.get(i).min) { focused = wins.get(i); break; }
        }
        w.frame.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(180)
                .withEndAction(() -> winLayer.removeView(w.frame)).start();
        refreshTasks();
    }

    private void closeAll() {
        for (Win w : new ArrayList<>(wins)) close(w);
    }

    // ---------------------------------------------------------------- isi jendela

    private int expFilter = 0;
    private String expQuery = "";

    /** Pustaka sebagai penjelajah berkas: sidebar kategori, daftar ikon, kolom cari */
    private View explorer(final Win w) {
        LinearLayout root = u.hbox();
        LinearLayout side = u.vbox();
        side.setPadding(0, 0, u.dp(8), 0);
        final String[] fl = {"▦  Game", "★  Favorit", "□  Semua aplikasi"};
        final LinearLayout grid = u.vbox();
        final Runnable[] fill = new Runnable[1];
        final LinearLayout sideList = u.vbox();
        final Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            sideList.removeAllViews();
            for (int i = 0; i < fl.length; i++) {
                final int k = i;
                TextView t = u.tv(fl[i], 12, i == expFilter ? 0xFF05060A : u.text, true);
                t.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(8));
                if (i == expFilter) t.setBackground(u.rr(u.accent, 10));
                t.setOnClickListener(v -> { expFilter = k; host.tick(); paint[0].run(); fill[0].run(); });
                u.press(t);
                sideList.addView(t, u.lpm(-1, -2, 0, 0, 0, 3));
            }
        };
        paint[0].run();
        side.addView(sideList);
        root.addView(side, new LinearLayout.LayoutParams(u.dp(130), -1));

        LinearLayout main = u.vbox();
        final EditText et = new EditText(getContext());
        et.setHint("Cari di Pustaka");
        et.setHintTextColor(u.muted);
        et.setTextColor(u.text);
        et.setTextSize(12);
        et.setSingleLine(true);
        et.setText(expQuery);
        et.setPadding(u.dp(12), u.dp(5), u.dp(12), u.dp(5));
        et.setBackground(u.rr(0x22FFFFFF, 14));
        main.addView(et, u.lpm(-1, -2, 0, 0, 0, 6));
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(grid);
        main.addView(sv, u.lp(-1, 0, 1f));
        root.addView(main, u.lp(0, -1, 1f));

        final int avail = (w.max ? winLayer.getWidth() : w.w) - u.dp(180);
        final int cols = Math.max(3, avail / u.dp(84));
        fill[0] = () -> {
            grid.removeAllViews();
            List<GameInfo> src = new ArrayList<>();
            if (expFilter == 2) { src.addAll(deskGames()); src.addAll(host.others()); }
            else if (expFilter == 1) { for (GameInfo g : deskGames()) if (host.favs().contains(g.pkg)) src.add(g); }
            else src.addAll(deskGames());
            String q = expQuery.trim().toLowerCase();
            LinearLayout row = null;
            int n = 0;
            for (final GameInfo g : src) {
                if (!q.isEmpty() && !g.label.toLowerCase().contains(q)) continue;
                if (n % cols == 0) {
                    row = u.hbox();
                    grid.addView(row, u.lpm(-1, -2, 0, 0, 0, 2));
                }
                LinearLayout c = cell(host.cover(g), g.label, false);
                c.setOnClickListener(v -> host.launch(g));
                c.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
                u.press(c);
                row.addView(c, new LinearLayout.LayoutParams(u.dp(80), -2));
                n++;
            }
            if (n == 0) grid.addView(u.tv("Kosong.", 12, u.muted, false), u.lpm(-2, -2, 4, 6, 0, 0));
        };
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { expQuery = e.toString(); fill[0].run(); }
        });
        fill[0].run();
        return root;
    }

    private StudioPage.Host studioHost() {
        return new StudioPage.Host() {
            public void look() { applyWall(); }
            public void relayout() { }
            public void rebuild() { host.rebuild(); }
            public void pick(int k) { host.pick(k); }
            public void removeImage(int k) { host.removeImage(k); }
            public boolean hasImage(int k) {
                File d = getContext().getFilesDir();
                return new File(d, k == 0 ? "wall.jpg" : k == 1 ? "banner_g.jpg" : "char.png").exists();
            }
            public View advanced() { return host.advanced(); }
            public void say(String s) { android.widget.Toast.makeText(getContext(), s != null ? s : "Halo!", android.widget.Toast.LENGTH_SHORT).show(); }
            public String[] themeNames() { return host.themeNames(); }
            public int[] themeColors() { return host.themeColors(); }
            public int themeIndex() { return host.themeIndex(); }
            public void setTheme(int i) { host.setTheme(i); }
            public int[] accents() { return host.accents(); }
            public void setAccent(int c) { host.setAccent(c); }
            public void charChanged() { }
        };
    }

    private String batteryText() {
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi == null) return "";
        int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
        return lv < 0 ? "" : (lv * 100 / Math.max(1, sc)) + "%" + (chg ? " ⚡" : "");
    }
}
