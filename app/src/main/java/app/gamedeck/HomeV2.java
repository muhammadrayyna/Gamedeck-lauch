package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Desain baru (v2): rel ikon di kiri, beranda dengan korsel game besar, pustaka, dan halaman lain. */
final class HomeV2 extends FrameLayout {
    interface Host {
        List<GameInfo> games();
        List<GameInfo> others();
        Drawable cover(GameInfo g);
        void launch(GameInfo g);
        View page(int oldTab);   // 1 statistik, 2 fokus, 3 kustom
        void settings();
        void quick();
        Set<String> favs();
        void toggleFav(String pkg);
        void tick();
        void random();
        boolean dnd();
        void setDnd(boolean on);
        boolean hasUsageDnd();
        void changed();
    }

    private static final String[] NAMES = {"Beranda", "Pustaka", "Statistik", "Fokus", "Kustom"};
    private static final String[] MODES = {"Jelajah", "Handheld", "Gamepad"};
    private static final String[] ICONS = {"⌂", "▦", "▲", "◎", "✦"};

    private final Ui u;
    private final Store store;
    private final Host host;
    private final FrameLayout stage;
    private final LinearLayout rail;
    private final ImageView bgImg;
    private int page = 0;
    private int sel = 0;
    private int libFilter = 0; // 0 game, 1 favorit, 2 semua
    private String query = "";

    HomeV2(Context c, Ui ui, Store store, Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        setBackgroundColor(ui.bg);

        bgImg = new ImageView(c);
        bgImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgImg.setAlpha(0.0f);
        if (Build.VERSION.SDK_INT >= 31) {
            bgImg.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(48f, 48f, android.graphics.Shader.TileMode.CLAMP));
        }
        bgImg.setScaleX(1.12f);
        bgImg.setScaleY(1.12f);
        android.animation.ObjectAnimator kb = android.animation.ObjectAnimator.ofPropertyValuesHolder(bgImg,
                android.animation.PropertyValuesHolder.ofFloat("scaleX", 1.12f, 1.24f),
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 1.12f, 1.24f));
        kb.setDuration(14000);
        kb.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        kb.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        kb.start();
        addView(bgImg, new LayoutParams(-1, -1));
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{(ui.bg & 0xFFFFFF) | 0xF2000000, (ui.bg & 0xFFFFFF) | 0x99000000, (ui.bg & 0xFFFFFF) | 0xDD000000}));
        addView(shade, new LayoutParams(-1, -1));

        LinearLayout row = ui.hbox();
        addView(row, new LayoutParams(-1, -1));
        rail = ui.vbox();
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
        rail.setBackgroundColor((ui.panel & 0xFFFFFF) | (store.glass() ? 0x99000000 : 0xFF000000));
        row.addView(rail, ui.lp(ui.dp(76), -1, 0f));
        stage = new FrameLayout(c);
        row.addView(stage, ui.lp(0, -1, 1f));
        show(0);
    }

    int currentPage() { return page; }

    void show(int p) {
        page = p;
        buildRail();
        stage.removeAllViews();
        View v;
        switch (p) {
            case 0: v = home(); break;
            case 1: v = library(); break;
            default: v = host.page(p - 1); break;
        }
        stage.addView(v, new LayoutParams(-1, -1));
        v.setAlpha(0f);
        v.setTranslationY(u.dp(12));
        v.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
    }

    void reload() { show(page); }

    private void buildRail() {
        rail.removeAllViews();
        TextView logo = u.tv("Y4X", 14, u.accent, true);
        logo.setLetterSpacing(0.2f);
        rail.addView(logo, u.lpm(-2, -2, 0, 4, 0, 12));
        for (int i = 0; i < NAMES.length; i++) {
            final int k = i;
            boolean on = i == page;
            LinearLayout it = u.vbox();
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, u.dp(8), 0, u.dp(8));
            if (on) it.setBackground(u.rr((u.accent & 0xFFFFFF) | 0x33000000, 14));
            TextView ic = u.tv(ICONS[i], 20, on ? u.accent : u.muted, true);
            it.addView(ic);
            if (on) {
                ic.setScaleX(0.5f);
                ic.setScaleY(0.5f);
                ic.animate().scaleX(1.15f).scaleY(1.15f).setDuration(380).setInterpolator(new OvershootInterpolator(3f)).start();
            }
            TextView n = u.tv(NAMES[i], 9, on ? u.text : u.muted, true);
            n.setSingleLine(true);
            it.addView(n);
            it.setOnClickListener(v -> {
                if (k != page) { host.tick(); show(k); }
            });
            rail.addView(it, u.lpm(-1, -2, 0, 0, 0, 4));
        }
        rail.addView(new View(getContext()), u.lp(1, 0, 1f));
        rail.addView(railBtn("☰", "Menu", host::quick), u.lpm(-1, -2, 0, 0, 0, 4));
        rail.addView(railBtn("⚙", "Atur", host::settings), u.lpm(-1, -2, 0, 0, 0, 0));
    }

    private View railBtn(String g, String n, final Runnable r) {
        LinearLayout it = u.vbox();
        it.setGravity(Gravity.CENTER);
        it.setPadding(0, u.dp(8), 0, u.dp(8));
        it.addView(u.tv(g, 18, u.muted, true));
        it.addView(u.tv(n, 9, u.muted, true));
        it.setOnClickListener(v -> { host.tick(); r.run(); });
        return it;
    }

    // ---------------------------------------------------------------- beranda

    private List<GameInfo> ordered() {
        List<GameInfo> l = new ArrayList<>(host.games());
        Collections.sort(l, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        return l;
    }

    private void setBackdrop(GameInfo g) {
        Drawable d = g == null ? null : host.cover(g);
        if (d == null) {
            bgImg.animate().alpha(0f).setDuration(250).start();
            return;
        }
        bgImg.setImageDrawable(d);
        bgImg.setAlpha(0f);
        bgImg.animate().alpha(store.glass() ? 0.5f : 0.3f).setDuration(380).start();
    }

    private View home() {
        final List<GameInfo> list = ordered();
        if (sel >= list.size()) sel = 0;
        final int mode = store.screenMode();
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(14), u.dp(6), u.dp(14), u.dp(4));

        // bar atas tipis: waktu + tanggal kiri, baterai kanan
        LinearLayout top = u.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextClock tc = new TextClock(getContext());
        tc.setFormat24Hour("HH:mm");
        tc.setFormat12Hour("HH:mm");
        tc.setTextSize(20);
        tc.setTextColor(u.text);
        tc.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        top.addView(tc, u.lpm(-2, -2, 0, 0, 10, 0));
        TextClock dc = new TextClock(getContext());
        dc.setFormat24Hour("EEEE, d MMM");
        dc.setFormat12Hour("EEEE, d MMM");
        dc.setTextSize(11);
        dc.setTextColor(u.muted);
        top.addView(dc, u.lp(0, -2, 1f));
        top.addView(u.tv(MODES[mode] + "   " + batteryText(), 12, u.muted, true));
        col.addView(top, u.lpm(-1, -2, 0, 0, 0, 0));

        if (list.isEmpty()) {
            col.addView(new View(getContext()), u.lp(1, 0, 1f));
            col.addView(u.tv("Rak masih kosong", 24, u.text, true));
            col.addView(u.tv("Buka Pustaka untuk memilih game dari aplikasi yang terpasang.", 13, u.muted, false), u.lpm(-2, -2, 0, 4, 0, 14));
            TextView b = u.button("Buka Pustaka", true);
            b.setOnClickListener(v -> show(1));
            col.addView(b);
            col.addView(new View(getContext()), u.lp(1, 0, 1f));
            setBackdrop(null);
            return col;
        }
        if (mode == 1) return handheld(col, list);

        // ---- korsel (Jelajah dan Gamepad)
        LinearLayout body = u.hbox();
        LinearLayout left = u.vbox();
        final HorizontalScrollView hs = new HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        final LinearLayout strip = u.hbox();
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(u.dp(6), 0, u.dp(6), 0);
        hs.addView(strip, new FrameLayout.LayoutParams(-2, -1));
        hs.setFillViewport(true);
        final TextView title = u.tv("", 22, u.text, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        final TextView sub = u.tv("", 11, u.muted, false);
        final TextView favBtn = u.button("", false);
        favBtn.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        final View[] cards = new View[list.size()];
        cardsRef = cards;
        final Runnable[] apply = new Runnable[1];
        apply[0] = () -> {
            GameInfo g = list.get(sel);
            title.setText(g.label);
            title.setAlpha(0f);
            title.setTranslationY(u.dp(8));
            title.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
            long lt = store.lastPlayed(g.pkg);
            sub.setText((lt > 0 ? "Terakhir " + Fmt.ago(lt) : "Belum pernah dimainkan") + "  \u00B7  dibuka " + store.launchCount(g.pkg) + "x");
            favBtn.setText(host.favs().contains(g.pkg) ? "\u2605" : "\u2606");
            for (int i = 0; i < cards.length; i++) {
                boolean on = i == sel;
                cards[i].animate().scaleX(on ? 1.12f : 0.9f).scaleY(on ? 1.12f : 0.9f).alpha(on ? 1f : 0.65f)
                        .translationY(on ? -u.dp(4) : 0f).setDuration(320).setInterpolator(new OvershootInterpolator(1.6f)).start();
                cards[i].setBackground(cardBg(on));
            }
            setBackdrop(g);
        };
        selectHook = apply[0];
        selectScroll = k -> {
            if (k < 0 || k >= cards.length) return;
            sel = k;
            host.tick();
            apply[0].run();
            hs.smoothScrollTo(Math.max(0, cards[k].getLeft() - (hs.getWidth() - cards[k].getWidth()) / 2), 0);
        };
        for (int i = 0; i < list.size(); i++) {
            final int k = i;
            final GameInfo g = list.get(i);
            FrameLayout cd = new FrameLayout(getContext());
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(host.cover(g));
            iv.setPadding(u.dp(3), u.dp(3), u.dp(3), u.dp(3));
            cd.addView(iv, new LayoutParams(-1, -1));
            cd.setOnClickListener(v -> {
                if (sel == k) { host.launch(g); return; }
                selectScroll.accept(k);
            });
            cd.setAlpha(0f);
            cd.setTranslationX(u.dp(40));
            cards[i] = cd;
            strip.addView(cd, u.lpm(u.dp(80), u.dp(108), 0, 0, 12, 0));
        }
        // kartu menyesuaikan tinggi layar yang tersedia
        hs.post(() -> {
            int h = hs.getHeight();
            if (h <= 0) return;
            int ch = (int) (h / 1.22f);
            int cw = (int) (ch * 0.74f);
            for (int i = 0; i < cards.length; i++) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cards[i].getLayoutParams();
                lp.width = cw;
                lp.height = ch;
                cards[i].setLayoutParams(lp);
                cards[i].setPivotX(cw / 2f);
                cards[i].setPivotY(ch / 2f);
                cards[i].animate().alpha(i == sel ? 1f : 0.65f).translationX(0f).setStartDelay(40L * i)
                        .setDuration(380).setInterpolator(new DecelerateInterpolator()).start();
            }
            hs.scrollTo(Math.max(0, sel * (cw + u.dp(12)) - (hs.getWidth() - cw) / 2), 0);
        });
        hs.getViewTreeObserver().addOnScrollChangedListener(() -> bgImg.setTranslationX(-hs.getScrollX() * 0.08f));
        left.addView(hs, u.lp(-1, 0, 1f));

        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = u.vbox();
        tx.addView(title);
        tx.addView(sub);
        row.addView(tx, u.lp(0, -2, 1f));
        favBtn.setOnClickListener(v -> { host.toggleFav(list.get(sel).pkg); apply[0].run(); });
        TextView rnd = u.button("\u2684", false);
        rnd.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        rnd.setOnClickListener(v -> host.random());
        TextView play = u.button("\u25B6  Main", true);
        play.setPadding(u.dp(20), u.dp(8), u.dp(20), u.dp(8));
        play.setOnClickListener(v -> host.launch(list.get(sel)));
        row.addView(rnd, u.lpm(-2, -2, 0, 0, 8, 0));
        row.addView(favBtn, u.lpm(-2, -2, 0, 0, 8, 0));
        row.addView(play);
        left.addView(row, u.lpm(-1, -2, 4, 2, 0, 2));
        if (mode == 2) {
            left.addView(u.tv("\u25C0 \u25B6 pilih     A  main     X  menu     Y  acak", 10, u.muted, false), u.lpm(-2, -2, 6, 2, 0, 0));
        }
        body.addView(left, u.lp(0, -1, 1f));

        if (mode == 0) {
            LinearLayout side = u.vbox();
            side.setPadding(u.dp(8), u.dp(2), 0, 0);
            side.addView(infoCard(), u.lpm(-1, -2, 0, 0, 0, 8));
            side.addView(dndCard(), u.lpm(-1, -2, 0, 0, 0, 0));
            body.addView(side, u.lp(u.dp(168), -1, 0f));
        }
        col.addView(body, u.lp(-1, 0, 1f));
        apply[0].run();
        return col;
    }

    private LinearLayout glassCard() {
        LinearLayout c = u.vbox();
        c.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(10));
        GradientDrawable g = u.rr(store.glass() ? ((u.panel & 0xFFFFFF) | 0x99000000) : u.panel, 14);
        g.setStroke(u.dp(1), 0x26FFFFFF);
        c.setBackground(g);
        return c;
    }

    private View infoCard() {
        LinearLayout c = glassCard();
        c.addView(u.tv("PERANGKAT", 10, u.muted, true));
        c.addView(u.tv("Baterai  " + batteryText(), 13, u.text, true), u.lpm(-2, -2, 0, 4, 0, 0));
        try {
            android.os.StatFs sf = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            long free = sf.getAvailableBytes();
            long tot = sf.getTotalBytes();
            c.addView(u.tv("Kosong  " + String.format(java.util.Locale.US, "%.1f", free / 1073741824.0) + " GB", 12, u.text, false), u.lpm(-2, -2, 0, 2, 0, 6));
            android.widget.ProgressBar pb = new android.widget.ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(1000);
            pb.setProgress((int) (1000L * (tot - free) / Math.max(1, tot)));
            pb.getProgressDrawable().setColorFilter(u.accent, android.graphics.PorterDuff.Mode.SRC_IN);
            c.addView(pb, u.lp(-1, u.dp(6), 0f));
        } catch (Exception ignored) {
        }
        return c;
    }

    private View dndCard() {
        final LinearLayout c = glassCard();
        c.addView(u.tv("PINTASAN", 10, u.muted, true));
        c.addView(u.toggle("Jangan ganggu", host.hasUsageDnd() ? null : "Izin belum aktif", host.dnd(), b -> host.setDnd(b)),
                u.lpm(-1, -2, 0, 6, 0, 6));
        TextView rb = u.button("\u2684  Acak game", false);
        rb.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(8));
        rb.setOnClickListener(v -> host.random());
        c.addView(rb, u.lp(-1, -2, 0f));
        return c;
    }

    // ---- Handheld: judul besar, tombol Mulai, sampul melayang di kanan
    private View handheld(LinearLayout col, final List<GameInfo> list) {
        final GameInfo g = list.get(sel);
        setBackdrop(g);
        bgImg.animate().alpha(0.75f).setStartDelay(400).setDuration(500).start();
        LinearLayout body = u.hbox();
        body.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = u.vbox();
        tx.setGravity(Gravity.CENTER_VERTICAL);
        tx.addView(u.tv("SEDANG DIPILIH", 10, u.accent, true));
        TextView t = u.tv(g.label, 32, u.text, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(t, u.lpm(-2, -2, 0, 2, 0, 2));
        long lt = store.lastPlayed(g.pkg);
        tx.addView(u.tv((lt > 0 ? "Terakhir " + Fmt.ago(lt) : "Belum pernah dimainkan") + "  \u00B7  dibuka " + store.launchCount(g.pkg) + "x", 12, u.muted, false), u.lpm(-2, -2, 0, 0, 0, 14));
        LinearLayout br = u.hbox();
        TextView go = u.button("\u25B6   MULAI", true);
        go.setTextSize(16);
        go.setPadding(u.dp(34), u.dp(12), u.dp(34), u.dp(12));
        go.setOnClickListener(v -> host.launch(g));
        br.addView(go, u.lpm(-2, -2, 0, 0, 10, 0));
        TextView nx = u.button("Game lain \u203A", false);
        nx.setOnClickListener(v -> { sel = (sel + 1) % list.size(); host.tick(); show(0); });
        br.addView(nx);
        tx.addView(br);
        body.addView(tx, u.lp(0, -2, 1f));

        final ImageView big = new ImageView(getContext());
        big.setScaleType(ImageView.ScaleType.CENTER_CROP);
        big.setImageDrawable(host.cover(g));
        final float rad = u.dp(22);
        big.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View vw, android.graphics.Outline o) {
                o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
            }
        });
        big.setClipToOutline(true);
        big.setElevation(u.dp(10));
        body.addView(big, u.lpm(u.dp(150), u.dp(150), 10, 0, 16, 0));
        android.animation.ObjectAnimator bob = android.animation.ObjectAnimator.ofFloat(big, "translationY", -u.dp(6), u.dp(6));
        bob.setDuration(2400);
        bob.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        bob.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        bob.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        bob.start();
        big.setOnClickListener(v -> host.launch(g));
        col.addView(body, u.lp(-1, 0, 1f));

        // deretan mini
        LinearLayout mini = u.hbox();
        mini.setGravity(Gravity.CENTER_VERTICAL);
        int n = Math.min(10, list.size());
        for (int i = 0; i < n; i++) {
            final int k = i;
            ImageView iv = new ImageView(getContext());
            iv.setImageDrawable(host.cover(list.get(i)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(cardBg(i == sel));
            iv.setPadding(u.dp(2), u.dp(2), u.dp(2), u.dp(2));
            iv.setAlpha(i == sel ? 1f : 0.6f);
            iv.setOnClickListener(v -> { sel = k; host.tick(); show(0); });
            mini.addView(iv, u.lpm(u.dp(40), u.dp(40), 0, 0, 8, 0));
        }
        HorizontalScrollView mh = new HorizontalScrollView(getContext());
        mh.setHorizontalScrollBarEnabled(false);
        mh.addView(mini);
        col.addView(mh, u.lpm(-1, -2, 0, 0, 0, 2));
        return col;
    }

    private Runnable selectHook;
    private java.util.function.IntConsumer selectScroll;
    private View[] cardsRef;

    /** tombol arah dan gamepad dari Activity; true bila dipakai */
    boolean key(int code) {
        if (page != 0) return false;
        List<GameInfo> list = ordered();
        if (list.isEmpty()) return false;
        int mode = store.screenMode();
        if (code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (mode == 1) { sel = (sel + 1) % list.size(); host.tick(); show(0); }
            else if (selectScroll != null) selectScroll.accept(Math.min(list.size() - 1, sel + 1));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
            if (mode == 1) { sel = (sel - 1 + list.size()) % list.size(); host.tick(); show(0); }
            else if (selectScroll != null) selectScroll.accept(Math.max(0, sel - 1));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_A || code == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                || code == android.view.KeyEvent.KEYCODE_ENTER) {
            host.launch(list.get(Math.min(sel, list.size() - 1)));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_Y) { host.random(); return true; }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_X) { host.quick(); return true; }
        return false;
    }

    /** pilih game acak lalu tampilkan di beranda */
    void focusRandom(GameInfo g) {
        List<GameInfo> l = ordered();
        int k = l.indexOf(g);
        if (k < 0) return;
        sel = k;
        if (page != 0) { show(0); return; }
        if (store.screenMode() == 1) show(0);
        else if (selectScroll != null) selectScroll.accept(k);
    }

    private Drawable cardBg(boolean on) {
        GradientDrawable g = u.rr(u.panel, 14);
        g.setStroke(u.dp(on ? 3 : 1), on ? u.accent : 0x33FFFFFF);
        return g;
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

    // ---------------------------------------------------------------- pustaka

    private View library() {
        setBackdrop(null);
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(22), u.dp(14), u.dp(22), u.dp(10));
        col.addView(u.tv("Pustaka", 24, u.text, true), u.lpm(-2, -2, 0, 0, 0, 8));

        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final String[] fl = {"Game", "Favorit", "Semua aplikasi"};
        final LinearLayout chips = u.hbox();
        final GridLayout grid = new GridLayout(getContext());
        grid.setColumnCount(7);
        final Runnable[] fill = new Runnable[1];
        final Runnable chipsUp = () -> {
            chips.removeAllViews();
            for (int i = 0; i < fl.length; i++) {
                final int k = i;
                TextView t = u.tv(fl[i], 12, i == libFilter ? 0xFF05060A : u.text, true);
                t.setPadding(u.dp(14), u.dp(7), u.dp(14), u.dp(7));
                GradientDrawable g = u.rr(i == libFilter ? u.accent : u.panel, 16);
                if (i != libFilter) g.setStroke(u.dp(1), 0x26FFFFFF);
                t.setBackground(g);
                t.setOnClickListener(v -> { libFilter = k; host.tick(); fillChips(chips, fl, fill); });
                chips.addView(t, u.lpm(-2, -2, 0, 0, 8, 0));
            }
        };
        fill[0] = () -> {
            grid.removeAllViews();
            Set<String> fv = host.favs();
            List<GameInfo> src = new ArrayList<>();
            if (libFilter == 2) { src.addAll(host.games()); src.addAll(host.others()); }
            else if (libFilter == 1) { for (GameInfo g : host.games()) if (fv.contains(g.pkg)) src.add(g); }
            else src.addAll(host.games());
            String q = query.trim().toLowerCase();
            for (final GameInfo g : src) {
                if (!q.isEmpty() && !g.label.toLowerCase().contains(q)) continue;
                LinearLayout cell = u.vbox();
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(u.dp(4), u.dp(6), u.dp(4), u.dp(6));
                ImageView iv = new ImageView(getContext());
                iv.setImageDrawable(host.cover(g));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                final float rad = u.dp(12);
                iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View vw, android.graphics.Outline o) {
                        o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
                    }
                });
                iv.setClipToOutline(true);
                cell.addView(iv, new LinearLayout.LayoutParams(u.dp(56), u.dp(56)));
                TextView n = u.tv(g.label, 10, u.text, false);
                n.setSingleLine(true);
                n.setEllipsize(TextUtils.TruncateAt.END);
                n.setGravity(Gravity.CENTER);
                cell.addView(n, u.lpm(u.dp(78), -2, 0, 4, 0, 0));
                cell.setOnClickListener(v -> host.launch(g));
                cell.setOnLongClickListener(v -> { host.toggleFav(g.pkg); host.tick(); fill[0].run(); return true; });
                grid.addView(cell);
            }
        };
        chipsUp.run();
        fillChipsRef = chipsUp;
        bar.addView(chips, u.lp(0, -2, 1f));
        EditText et = new EditText(getContext());
        et.setHint("Cari");
        et.setHintTextColor(u.muted);
        et.setTextColor(u.text);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setText(query);
        et.setPadding(u.dp(14), u.dp(6), u.dp(14), u.dp(6));
        et.setBackground(u.rr(u.panel, 16));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { query = e.toString(); fill[0].run(); }
        });
        bar.addView(et, new LinearLayout.LayoutParams(u.dp(170), -2));
        col.addView(bar, u.lpm(-1, -2, 0, 0, 0, 8));
        col.addView(u.tv("Ketuk untuk membuka. Tekan lama untuk favorit.", 10, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 6));

        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(grid);
        col.addView(sv, u.lp(-1, 0, 1f));
        fill[0].run();
        return col;
    }

    private Runnable fillChipsRef;

    private void fillChips(LinearLayout chips, String[] fl, Runnable[] fill) {
        if (fillChipsRef != null) fillChipsRef.run();
        fill[0].run();
    }
}
