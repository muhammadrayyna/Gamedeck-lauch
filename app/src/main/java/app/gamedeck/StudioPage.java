package app.gamedeck;

import java.util.List;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Studio: semua kustomisasi tampilan (latar, banner, ikon menu, desain, karakter, tema) dalam satu tempat. */
final class StudioPage extends LinearLayout {
    interface Host {
        default void packExport() { }
        default void packImport() { }
        default void desk() { }     // terapkan pengaturan desktop (ikon, bilah)
        void look();                 // segarkan latar, banner, bilah atas (ringan)
        void relayout();             // bangun ulang halaman aktif
        void rebuild();              // bangun ulang seluruh tampilan (tema)
        void pick(int kind);         // 0 latar, 1 banner, 2 karakter
        void removeImage(int kind);
        boolean hasImage(int kind);
        View advanced();
        void say(String s);
        String[] themeNames();
        int[] themeColors();
        int themeIndex();
        void setTheme(int i);
        int[] accents();
        void setAccent(int c);
        void charChanged();
    }

    static int CAT = 0;
    static final String[] CATS = {"Latar", "Desktop", "Karakter", "Tema"};
    static final String[] CGLYPH = {"▨", "▦", "☺", "◐"};
    static final String[] WALL_NAMES = {"Senja", "Samudra", "Hutan", "Malam", "Neon", "Abu"};

    private final Ui u;
    private final Store store;
    private final Host host;
    private final FrameLayout pane;
    private final LinearLayout list;

    private final boolean mac;
    private TextView macTitle;

    StudioPage(Context c, Ui ui, Store store, Host host) { this(c, ui, store, host, false); }

    /** mac=true: kerangka bergaya Pengaturan Sistem (bilah samping berikon warna); isi tiap kategori sama */
    StudioPage(Context c, Ui ui, Store store, Host host, boolean mac) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        this.mac = mac;
        setOrientation(HORIZONTAL);
        ScrollView ls = new ScrollView(c);
        ls.setVerticalScrollBarEnabled(false);
        list = ui.vbox();
        if (mac) {
            list.setPadding(ui.dp(10), ui.dp(14), ui.dp(10), ui.dp(10));
            ls.setBackgroundColor(0x22000000);
        } else {
            list.setPadding(0, 0, ui.dp(8), 0);
        }
        ls.addView(list);
        addView(ls, ui.lp(ui.dp(mac ? 158 : 118), -1, 0f));
        pane = new FrameLayout(c);
        addView(pane, ui.lp(0, -1, 1f));
        render();
    }

    private static final int[] MAC_TILE = {0xFF0A84FF, 0xFF8E5CF0, 0xFFFF9F0A, 0xFF30B15A};
    private static final int[] MAC_ICO = {5, 3, 7, 2};

    private void renderMac() {
        if (CAT >= CATS.length) CAT = 0;
        list.removeAllViews();
        TextView hd = u.tv(I18n.t("Studio").toUpperCase(java.util.Locale.ROOT), 10, u.muted, true);
        hd.setLetterSpacing(0.08f);
        list.addView(hd, u.lpm(-2, -2, 6, 0, 0, 8));
        for (int i = 0; i < CATS.length; i++) {
            final int k = i;
            boolean on = i == CAT;
            LinearLayout r = u.hbox();
            r.setGravity(android.view.Gravity.CENTER_VERTICAL);
            r.setPadding(u.dp(6), u.dp(6), u.dp(8), u.dp(6));
            if (on) r.setBackground(u.rr(0xFF2F6BFF, 9));
            FrameLayout tile = new FrameLayout(getContext());
            tile.setBackground(u.rr(MAC_TILE[i], 7));
            tile.addView(new DesktopV3.GIcon(getContext(), MAC_ICO[i], 0xFFFFFFFF), new FrameLayout.LayoutParams(u.dp(15), u.dp(15), android.view.Gravity.CENTER));
            r.addView(tile, new LinearLayout.LayoutParams(u.dp(26), u.dp(26)));
            TextView t = u.tv(I18n.t(CATS[i]), 13, on ? 0xFFFFFFFF : u.text, on);
            r.addView(t, u.lpm(-2, -2, 9, 0, 0, 0));
            r.setOnClickListener(v -> { CAT = k; render(); });
            u.press(r);
            list.addView(r, u.lpm(-1, -2, 0, 0, 0, 2));
        }
        pane.removeAllViews();
        LinearLayout wrap = u.vbox();
        macTitle = u.tv(I18n.t(CATS[CAT]), 22, u.text, true);
        wrap.addView(macTitle, u.lpm(-2, -2, 18, 14, 0, 4));
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(14), 0, u.dp(14), u.dp(22));
        sv.addView(col);
        switch (CAT) {
            case 0: wall(col); break;
            case 1: desktopPage(col); break;
            case 2: character(col); break;
            default: theme(col); break;
        }
        wrap.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        pane.addView(wrap, new FrameLayout.LayoutParams(-1, -1));
    }

    private void render() {
        if (mac) { renderMac(); return; }
        if (CAT >= CATS.length) CAT = 0;
        list.removeAllViews();
        for (int i = 0; i < CATS.length; i++) {
            final int k = i;
            boolean on = i == CAT;
            TextView t = u.tv(CGLYPH[i] + "  " + CATS[i], 12, on ? 0xFF05060A : u.text, true);
            t.setPadding(u.dp(10), u.dp(9), u.dp(10), u.dp(9));
            t.setSingleLine(true);
            if (on) t.setBackground(u.rr(u.accent, 12));
            t.setOnClickListener(v -> { CAT = k; render(); });
            u.press(t);
            list.addView(t, u.lpm(-1, -2, 0, 0, 0, 3));
        }
        pane.removeAllViews();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(6), 0, u.dp(6), u.dp(16));
        sv.addView(col);
        switch (CAT) {
            case 0: wall(col); break;
            case 1: desktopPage(col); break;
            case 2: character(col); break;
            default: theme(col); break;
        }
        pane.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        sv.setAlpha(0f);
        sv.setTranslationX(u.dp(14));
        sv.animate().alpha(1f).translationX(0f).setDuration(220).start();
    }

    private void btn(LinearLayout col, String label, boolean primary, Runnable r) {
        TextView b = u.button(label, primary);
        b.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8));
        b.setOnClickListener(v -> r.run());
        col.addView(b, u.lpm(-2, -2, 0, 4, 0, 4));
    }

    // ---------------------------------------------------------------- latar
    private void wall(LinearLayout col) {
        col.addView(u.sec("Jenis latar"));
        col.addView(u.chips(new String[]{"Polos", "Warna", "Aurora", "Foto", "Video", "AQXO"}, store.geti("v2wall", 5), i -> {
            store.puti("v2wall", i);
            host.look();
            if (i == 3 && !host.hasImage(0)) host.pick(0);
            if (i == 4 && !host.hasImage(3)) host.pick(3);
            render();
        }));
        int m = store.geti("v2wall", 5);
        if (m == 1) {
            col.addView(u.sec("Pilih warna"));
            col.addView(u.chips(WALL_NAMES, store.geti("wallPreset", 0), i -> {
                store.puti("wallPreset", i);
                host.look();
            }));
        } else if (m == 5) {
            col.addView(u.sec("Pilih latar AQXO"));
            col.addView(u.chips(new String[]{"Gelombang", "Pusat"}, store.geti("aqxoWall", 0), i -> {
                store.puti("aqxoWall", i);
                host.look();
            }));
        } else if (m == 2) {
            col.addView(u.tv("Cahaya bergerak pelan, mengikuti warna aksen tema.", 11, u.muted, false), u.lpm(-2, -2, 2, 8, 0, 0));
        } else if (m == 4) {
            col.addView(u.sec("Video latar"));
            col.addView(u.tv("Diputar berulang tanpa suara dan berhenti otomatis saat layar mati. Video memakai lebih banyak baterai dan memori, jadi pilih yang pendek (di bawah 30 detik).", 11, u.muted, false), u.lpm(-1, -2, 2, 0, 0, 6));
            btn(col, host.hasImage(3) ? "Ganti video" : "Pilih video", true, () -> host.pick(3));
            if (host.hasImage(3)) btn(col, "Hapus video", false, () -> { host.removeImage(3); host.look(); render(); });
            col.addView(u.sec("Keredupan video"));
            int d1 = store.dim();
            col.addView(u.chips(new String[]{"Terang", "Sedang", "Gelap"}, d1 < 20 ? 0 : d1 < 45 ? 1 : 2, i -> {
                store.setDim(new int[]{10, 30, 55}[i]);
                host.look();
            }));
        } else if (m == 3) {
            col.addView(u.sec("Foto latar"));
            btn(col, host.hasImage(0) ? "Ganti foto" : "Pilih foto", true, () -> host.pick(0));
            col.addView(u.sec("Keredupan foto"));
            int d0 = store.dim();
            col.addView(u.chips(new String[]{"Terang", "Sedang", "Gelap"}, d0 < 20 ? 0 : d0 < 45 ? 1 : 2, i -> {
                store.setDim(new int[]{10, 30, 55}[i]);
                host.look();
            }));
        }
    }

    // ---------------------------------------------------------------- banner
    // ---------------------------------------------------------------- karakter
    private void desktopPage(LinearLayout col) {
        col.addView(u.sec("Ukuran ikon desktop"));
        col.addView(u.chips(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("deskIconSize", 1), i -> { store.puti("deskIconSize", i); host.desk(); }));
        col.addView(u.toggle("Nama di bawah ikon", "Tampilkan atau sembunyikan label ikon", store.getb("deskLabels", true), b -> { store.putb("deskLabels", b); host.desk(); }),
                u.lpm(-1, -2, 0, 8, 0, 0));
        col.addView(u.sec("Letak ikon"));
        col.addView(u.chips(new String[]{"Kiri", "Kanan"}, store.geti("deskIconSide", store.geti("osStyle", 0) == 1 ? 1 : 0), i -> { store.puti("deskIconSide", i); host.desk(); }));

        col.addView(u.sec("Sudut jendela"));
        col.addView(u.chips(new String[]{"Otomatis", "Tajam", "Sedang", "Bulat"}, store.geti("winRound", -1) + 1, i -> { store.puti("winRound", i - 1); }));
        col.addView(u.slider("Transparansi jendela", 60, 100, store.geti("winAlpha", 96), "%", v -> store.puti("winAlpha", v)),
                u.lpm(-1, -2, 0, 10, 0, 0));
        col.addView(u.tv("Sudut dan transparansi berlaku untuk jendela yang dibuka berikutnya.", 11, u.muted, false), u.lpm(-2, -2, 2, 2, 0, 0));

        col.addView(u.sec("Bilah"));
        col.addView(u.slider("Transparansi bilah", 30, 100, store.geti("barAlpha", 100), "%", v -> { store.puti("barAlpha", v); host.desk(); }),
                u.lpm(-1, -2, 0, 0, 0, 0));
        col.addView(u.sec("Game di bilah atau dock"));
        int pv = store.geti("deskPins", -1);
        int sel = pv < 0 ? 0 : pv == 0 ? 1 : pv == 2 ? 2 : pv == 4 ? 3 : 4;
        col.addView(u.chips(new String[]{"Otomatis", "Tanpa game", "2", "4", "6"}, sel, i -> {
            store.puti("deskPins", i == 0 ? -1 : i == 1 ? 0 : i == 2 ? 2 : i == 3 ? 4 : 6);
            host.desk();
        }));
        col.addView(u.tv("Widget jam diatur di Pengaturan > Tampilan.", 11, u.muted, false), u.lpm(-2, -2, 2, 12, 0, 0));
    }

    /** satu deretan skin Miru yang digeser ke samping; ketuk kartu untuk memilih */
    private void skinCarousel(LinearLayout col) {
        final List<Skins.Skin> skins = Skins.list(getContext());
        final boolean daily = store.getb("skinDaily", false);
        final String cur = daily ? Skins.dailyId(getContext(), store) : store.gets("charSkin", "");
        col.addView(u.tv(daily ? "Hari ini skin dipilih otomatis. Ketuk kartu untuk memilih sendiri." : "Geser ke samping untuk melihat skin lain, ketuk untuk memilih.", 11, u.muted, false), u.lpm(-2, -2, 2, 6, 0, 6));
        final android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = u.hbox();
        row.setPadding(u.dp(2), u.dp(4), u.dp(2), u.dp(4));
        final int cw = u.dp(96), gap = u.dp(10);
        int selIdx = 0;
        for (int k = 0; k < skins.size(); k++) {
            final Skins.Skin sk = skins.get(k);
            final boolean on = sk.id.equals(cur);
            if (on) selIdx = k;
            LinearLayout card = u.vbox();
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(8));
            android.graphics.drawable.GradientDrawable bg = u.rr(on ? (u.accent & 0xFFFFFF) | 0x26000000 : u.panel, 14);
            bg.setStroke(u.dp(on ? 2 : 1), on ? u.accent : 0x26FFFFFF);
            card.setBackground(bg);
            android.widget.ImageView iv = new android.widget.ImageView(getContext());
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            try (java.io.InputStream in = getContext().getAssets().open(sk.dir + "/idle.png")) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = 4;
                iv.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in, null, o));
            } catch (Exception ignored) { }
            iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline ou) { ou.setRoundRect(0, 0, v.getWidth(), v.getHeight(), u.dp(10)); }
            });
            iv.setClipToOutline(true);
            card.addView(iv, new LinearLayout.LayoutParams(cw - u.dp(12), u.dp(112)));
            card.addView(u.tv((on ? "\u2713 " : "") + sk.label, 11, on ? u.accent : u.text, on), u.lpm(-2, -2, 0, 6, 0, 0));
            card.setOnClickListener(v -> {
                store.puti("charKind", 0);
                store.putb("skinDaily", false);
                store.puts("charSkin", sk.id);
                host.charChanged();
                render();
            });
            u.press(card);
            row.addView(card, u.lpm(cw, -2, 0, 0, gap / 4, 0));
        }
        hs.addView(row);
        hs.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == android.view.MotionEvent.ACTION_UP || ev.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                hs.postDelayed(() -> {
                    int step = cw + gap / 4 * 2;
                    hs.smoothScrollTo(Math.round(hs.getScrollX() / (float) step) * step, 0);
                }, 160);
            }
            return false;
        });
        final int fi = selIdx;
        hs.post(() -> hs.scrollTo(Math.max(0, fi * (cw + gap / 4 * 2) - u.dp(40)), 0));
        col.addView(hs);
    }

    private void character(LinearLayout col) {
        col.addView(u.toggle("Miru muncul sebagai bubble", "Muncul sendiri dari samping atau bawah (semua tema)", store.getb("popOn", true), b -> store.putb("popOn", b)), u.lpm(-1, -2, 0, 0, 0, 4));


        LinearLayout prow = u.hbox();
        prow.setGravity(Gravity.CENTER_VERTICAL);
        final Avatar prev = AvatarFactory.make(getContext(), store, u.accent);
        int[] ps = prev.size(u.dp(64));
        prow.addView(prev.view(), u.lpm(ps[0], ps[1], 0, 0, 12, 0));
        LinearLayout side = u.vbox();
        side.addView(u.tv(Persona.name(store), 15, u.text, true));
        side.addView(u.tv("Ketuk untuk menyapa", 11, u.muted, false));
        prev.setOnTapListener(() -> host.say(null));
        prow.addView(side);
        col.addView(prow, u.lpm(-1, -2, 0, 4, 0, 0));

        col.addView(u.sec("Karakter utama"));
        col.addView(u.chips(new String[]{"Miru", "Nova"}, Persona.nova(store) ? 1 : 0, i -> {
            Persona.setMain(store, i == 1);
            host.charChanged();
            render();
        }));
        col.addView(u.tv(Persona.nova(store) ? "Nova: pintar dan pemalu, paling paham pembaruan AQXO. Miru muncul sesekali bersamanya." : "Miru: ceria dan suka menyapa. Nova (pintar, pemalu, paham pembaruan AQXO) muncul sesekali bersamanya.", 11, u.muted, false), u.lpm(-2, -2, 2, 4, 0, 0));
        col.addView(u.toggle("Muncul berdua", "Miru dan Nova kadang muncul bersama dan saling mengobrol", Persona.duo(store), b -> store.putb("duoOn", b)), u.lpm(-1, -2, 0, 8, 0, 4));
        if (Persona.nova(store)) {
            col.addView(u.tv("Skin dan foto sendiri berlaku untuk Miru. Jadikan Miru karakter utama untuk mengubahnya.", 11, u.muted, false), u.lpm(-2, -2, 2, 6, 0, 6));
            btn(col, "Coba bicara", true, () -> host.say(null));
            return;
        }
        col.addView(u.sec("Karakter"));
        final boolean own = store.geti("charKind", 0) == 4;
        col.addView(u.chips(new String[]{"Miru", "Foto sendiri"}, own ? 1 : 0, i -> {
            if (i == 0) {
                store.puti("charKind", 0);
                if (store.gets("charName", "Miru").equals("Teman")) store.puts("charName", "Miru");
            } else {
                store.puti("charKind", 4);
                store.puts("charName", "Teman");
                if (!host.hasImage(2)) host.pick(2);
            }
            host.charChanged();
            render();
        }));
        final boolean multi = Skins.list(getContext()).size() > 1;
        if (!own && multi) skinCarousel(col);
        final boolean dly = store.getb("skinDaily", false);
        if (multi) col.addView(u.toggle("Skin acak setiap hari", dly ? "Hari ini: " + Skins.labelOf(getContext(), Skins.dailyId(getContext(), store)) + ". Berganti otomatis tiap hari" : "Miru memakai skin berbeda setiap harinya", dly, b -> {
            store.putb("skinDaily", b);
            host.charChanged();
            render();
        }), u.lpm(-1, -2, 0, 8, 0, 0));
        if (store.geti("charKind", 0) == 4) {
            btn(col, host.hasImage(2) ? "Ganti gambar karakter" : "Pilih gambar karakter", true, () -> host.pick(2));
            if (host.hasImage(2)) btn(col, "Hapus gambar", false, () -> { host.removeImage(2); store.puti("charKind", 0); host.charChanged(); render(); });
            col.addView(u.tv("Pakai gambar PNG berlatar transparan agar tampil rapi.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 0));
        }
        col.addView(u.sec("Nama"));
        EditText et = new I18nEditText(getContext());
        et.setText(store.gets("charName", "Miru"));
        et.setTextColor(u.text);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        et.setBackground(u.rr(u.panel, 14));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { store.puts("charName", e.toString().trim().isEmpty() ? "Miru" : e.toString().trim()); }
        });
        col.addView(et, u.lp(-1, -2, 0f));
        btn(col, "Coba bicara", true, () -> host.say(null));
        col.addView(u.tv("Dialog karakter dibuat dari data di perangkat (jam, baterai, game terakhir). Tidak terhubung ke AI online dan tidak mengirim data apa pun.", 11, u.muted, false),
                u.lpm(-2, -2, 2, 4, 0, 0));
    }

    // ---------------------------------------------------------------- tema
    private void theme(LinearLayout col) {
        col.addView(u.sec("Tema warna"));
        final String[] names = host.themeNames();
        final int[] cols = host.themeColors();
        LinearLayout row = u.hbox();
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            boolean on = i == host.themeIndex();
            LinearLayout tile = u.vbox();
            tile.setPadding(u.dp(8), u.dp(8), u.dp(8), u.dp(8));
            android.graphics.drawable.GradientDrawable g = u.rr(u.panel, 12);
            g.setStroke(u.dp(on ? 2 : 1), on ? cols[i] : 0x26FFFFFF);
            tile.setBackground(g);
            View bar = new View(getContext());
            bar.setBackground(u.rr(cols[i], 5));
            tile.addView(bar, u.lp(-1, u.dp(22), 0f));
            tile.addView(u.tv(names[i], 11, u.text, true), u.lpm(-2, -2, 0, 5, 0, 0));
            tile.setOnClickListener(v -> host.setTheme(k));
            u.press(tile);
            row.addView(tile, u.lpm(u.dp(88), -2, 0, 0, 8, 0));
        }
        col.addView(hs);
        col.addView(u.sec("Warna aksen"));
        col.addView(u.swatches(host.accents(), u.accent, c -> host.setAccent(c)));

        col.addView(u.sec("Tema bersama"));
        col.addView(u.tv("Kirim tampilanmu ke teman sebagai satu kode kecil (hanya warna dan pengaturan), atau sebagai paket ZIP lengkap dengan wallpaper, banner, karakter, dan foto profil.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 6));
        LinearLayout br = u.hbox();
        TextView share = u.button("Bagikan tema", true);
        share.setOnClickListener(v -> {
            int n = ThemeShare.copyAndShare(getContext(), store);
            host.say(n < 0 ? "Gagal membuat kode tema." : I18n.isEn() ? "Theme code copied (" + n + " characters). Pick an app to send it." : "Kode tema disalin (" + n + " karakter). Pilih aplikasi untuk mengirim.");
        });
        br.addView(share, u.lpm(-2, -2, 0, 0, 8, 0));
        TextView imp = u.button("Impor dari papan klip", false);
        imp.setOnClickListener(v -> {
            int[] cnt = new int[1];
            String err = ThemeShare.apply(store, ThemeShare.clipboard(getContext()), cnt);
            if (err != null) { host.say(err); return; }
            host.say(I18n.isEn() ? "Theme applied (" + cnt[0] + " settings)." : "Tema dipasang (" + cnt[0] + " pengaturan).");
            host.rebuild();
        });
        br.addView(imp, u.lpm(-2, -2, 0, 0, 8, 0));
        TextView pz = u.button("Ekspor paket ZIP", true);
        pz.setOnClickListener(v -> host.packExport());
        br.addView(pz, u.lpm(-2, -2, 0, 0, 8, 0));
        TextView pi = u.button("Impor paket ZIP", false);
        pi.setOnClickListener(v -> host.packImport());
        br.addView(pi, u.lpm(-2, -2, 0, 0, 8, 0));
        if (ThemeShare.canUndo(store)) {
            TextView un = u.button("Urungkan", false);
            un.setOnClickListener(v -> {
                if (ThemeShare.undo(store)) { host.say("Tampilan sebelumnya kembali."); host.rebuild(); }
            });
            br.addView(un);
        }
        android.widget.HorizontalScrollView bs = new android.widget.HorizontalScrollView(getContext());
        bs.setHorizontalScrollBarEnabled(false);
        bs.addView(br);
        col.addView(bs);
    }
}
