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
    }

    private static final String[] NAMES = {"Beranda", "Pustaka", "Statistik", "Fokus", "Kustom"};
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
        rail.setBackgroundColor((ui.panel & 0xFFFFFF) | 0xB0000000);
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
            it.addView(u.tv(ICONS[i], 20, on ? u.accent : u.muted, true));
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
        bgImg.animate().alpha(0.5f).setDuration(380).start();
    }

    private View home() {
        final List<GameInfo> list = ordered();
        if (sel >= list.size()) sel = 0;
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(22), u.dp(14), u.dp(22), u.dp(16));

        // bar atas: waktu kiri, status kanan
        LinearLayout top = u.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tl = u.vbox();
        TextClock tc = new TextClock(getContext());
        tc.setFormat24Hour("HH:mm");
        tc.setFormat12Hour("HH:mm");
        tc.setTextSize(26);
        tc.setTextColor(u.text);
        tc.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tl.addView(tc);
        TextClock dc = new TextClock(getContext());
        dc.setFormat24Hour("EEEE, d MMMM");
        dc.setFormat12Hour("EEEE, d MMMM");
        dc.setTextSize(11);
        dc.setTextColor(u.muted);
        tl.addView(dc);
        top.addView(tl, u.lp(0, -2, 1f));
        top.addView(u.tv(batteryText(), 13, u.text, true));
        col.addView(top, u.lpm(-1, -2, 0, 0, 0, 0));

        col.addView(new View(getContext()), u.lp(1, 0, 1f));

        if (list.isEmpty()) {
            col.addView(u.tv("Rak masih kosong", 24, u.text, true));
            col.addView(u.tv("Buka Pustaka untuk memilih game dari aplikasi yang terpasang.", 13, u.muted, false), u.lpm(-2, -2, 0, 4, 0, 14));
            TextView b = u.button("Buka Pustaka", true);
            b.setOnClickListener(v -> show(1));
            col.addView(b, u.lpm(-2, -2, 0, 0, 0, 0));
            col.addView(new View(getContext()), u.lp(1, 0, 1f));
            setBackdrop(null);
            return col;
        }

        // korsel
        final HorizontalScrollView hs = new HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        final LinearLayout strip = u.hbox();
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(u.dp(8), u.dp(18), u.dp(8), u.dp(18));
        hs.addView(strip);
        final TextView title = u.tv("", 28, u.text, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        final TextView sub = u.tv("", 12, u.muted, false);
        final TextView favBtn = u.button("", false);
        final View[] cards = new View[list.size()];
        final Runnable[] apply = new Runnable[1];
        apply[0] = () -> {
            GameInfo g = list.get(sel);
            title.setText(g.label);
            long lt = store.lastPlayed(g.pkg);
            sub.setText((lt > 0 ? "Terakhir " + Fmt.ago(lt) : "Belum pernah dimainkan") + "  ·  dibuka " + store.launchCount(g.pkg) + "x");
            favBtn.setText(host.favs().contains(g.pkg) ? "★ Favorit" : "☆ Favorit");
            for (int i = 0; i < cards.length; i++) {
                boolean on = i == sel;
                cards[i].animate().scaleX(on ? 1.14f : 0.92f).scaleY(on ? 1.14f : 0.92f).alpha(on ? 1f : 0.7f).setDuration(180).start();
                cards[i].setBackground(cardBg(on));
            }
            setBackdrop(g);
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
                sel = k;
                host.tick();
                apply[0].run();
                int target = cd.getLeft() - (hs.getWidth() - cd.getWidth()) / 2;
                hs.smoothScrollTo(Math.max(0, target), 0);
            });
            cards[i] = cd;
            strip.addView(cd, u.lpm(u.dp(104), u.dp(140), 0, 0, 14, 0));
        }
        col.addView(hs, u.lpm(-1, -2, 0, 0, 0, 0));
        col.addView(title, u.lpm(-1, -2, 4, 0, 0, 0));
        col.addView(sub, u.lpm(-2, -2, 4, 2, 0, 12));

        LinearLayout btns = u.hbox();
        TextView play = u.button("▶  Main", true);
        play.setOnClickListener(v -> host.launch(list.get(sel)));
        btns.addView(play, u.lpm(-2, -2, 0, 0, 10, 0));
        favBtn.setOnClickListener(v -> {
            host.toggleFav(list.get(sel).pkg);
            apply[0].run();
        });
        btns.addView(favBtn);
        col.addView(btns);
        col.addView(new View(getContext()), u.lp(1, 0, 0.6f));
        apply[0].run();
        hs.post(() -> {
            if (sel < cards.length) hs.scrollTo(Math.max(0, cards[sel].getLeft() - (hs.getWidth() - cards[sel].getWidth()) / 2), 0);
        });
        return col;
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
