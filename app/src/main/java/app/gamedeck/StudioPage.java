package app.gamedeck;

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
    static final String[] CATS = {"Latar", "Banner", "Ikon menu", "Desain", "Karakter", "Tema", "Lanjutan"};
    static final String[] CGLYPH = {"▨", "▭", "◉", "▣", "☺", "◐", "⚙"};
    static final String[] WALL_NAMES = {"Senja", "Samudra", "Hutan", "Malam", "Neon", "Abu"};
    static final String[] CHAR_NAMES = {"Nova", "Kiko", "Bolt", "Pudding", "Foto sendiri"};

    private final Ui u;
    private final Store store;
    private final Host host;
    private final FrameLayout pane;
    private final LinearLayout list;

    StudioPage(Context c, Ui ui, Store store, Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        setOrientation(HORIZONTAL);
        ScrollView ls = new ScrollView(c);
        ls.setVerticalScrollBarEnabled(false);
        list = ui.vbox();
        list.setPadding(0, 0, ui.dp(8), 0);
        ls.addView(list);
        addView(ls, ui.lp(ui.dp(118), -1, 0f));
        pane = new FrameLayout(c);
        addView(pane, ui.lp(0, -1, 1f));
        render();
    }

    private void render() {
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
        if (CAT == 6) {
            pane.addView(host.advanced(), new FrameLayout.LayoutParams(-1, -1));
            return;
        }
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(6), 0, u.dp(6), u.dp(16));
        sv.addView(col);
        switch (CAT) {
            case 0: wall(col); break;
            case 1: banner(col); break;
            case 2: icons(col); break;
            case 3: design(col); break;
            case 4: character(col); break;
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
        col.addView(u.chips(new String[]{"Polos", "Warna", "Aurora", "Foto", "Video"}, store.geti("v2wall", 0), i -> {
            store.puti("v2wall", i);
            host.look();
            if (i == 3 && !host.hasImage(0)) host.pick(0);
            if (i == 4 && !host.hasImage(3)) host.pick(3);
            render();
        }));
        int m = store.geti("v2wall", 0);
        if (m == 1) {
            col.addView(u.sec("Pilih warna"));
            col.addView(u.chips(WALL_NAMES, store.geti("wallPreset", 0), i -> {
                store.puti("wallPreset", i);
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
    private void banner(LinearLayout col) {
        col.addView(u.sec("Banner latar beranda"));
        col.addView(u.chips(new String[]{"Mati", "Banner game", "Foto sendiri"}, store.geti("bnMode", 1), i -> {
            store.puti("bnMode", i);
            host.look();
            if (i == 2 && !host.hasImage(1)) host.pick(1);
            render();
        }));
        col.addView(u.slider("Terang banner", 15, 90, store.geti("bnDim", 55), "%", v -> {
            store.puti("bnDim", v);
            host.look();
        }), u.lpm(-1, -2, 0, 10, 0, 0));
        int m = store.geti("bnMode", 1);
        if (m == 2) {
            btn(col, host.hasImage(1) ? "Ganti foto banner" : "Pilih foto banner", true, () -> host.pick(1));
            if (host.hasImage(1)) btn(col, "Hapus foto banner", false, () -> { host.removeImage(1); host.look(); render(); });
        }
        col.addView(u.tv(m == 1
                ? "Memakai banner milik game yang dipilih. Game tanpa banner memakai sampulnya yang dikaburkan. Untuk banner tiap game: tekan lama kartu game, lalu Ganti banner."
                : "Banner tampil di belakang beranda dan bergeser halus saat korsel digulir.", 11, u.muted, false), u.lpm(-2, -2, 2, 8, 0, 0));
    }

    // ---------------------------------------------------------------- ikon menu
    private void icons(LinearLayout col) {
        col.addView(u.sec("Gaya ikon menu"));
        col.addView(u.chips(new String[]{"Simbol", "Lencana warna", "Huruf", "Tanpa ikon"}, store.geti("navIcon", 0), i -> {
            store.puti("navIcon", i);
            host.look();
        }));
        col.addView(u.sec("Label menu"));
        col.addView(u.chips(new String[]{"Ikon + teks", "Ikon saja", "Teks saja"}, store.geti("navLabel", 0), i -> {
            store.puti("navLabel", i);
            host.look();
        }));
        col.addView(u.sec("Penanda menu aktif"));
        col.addView(u.chips(new String[]{"Pil", "Garis bawah", "Titik"}, store.geti("navShape", 0), i -> {
            store.puti("navShape", i);
            host.look();
        }));
        col.addView(u.sec("Bentuk ikon game"));
        col.addView(u.chips(new String[]{"Bulat", "Membulat", "Kotak"}, store.shape(), i -> store.setShape(i)));
        col.addView(u.slider("Ukuran ikon di Pustaka", 60, 115, store.iconScale(), "%", v -> store.setIconScale(v)),
                u.lpm(-1, -2, 0, 10, 0, 0));
    }

    // ---------------------------------------------------------------- desain
    private void design(LinearLayout col) {
        col.addView(u.sec("Mode layar beranda"));
        col.addView(u.chips(new String[]{"Jelajah", "Handheld", "Gamepad"}, store.screenMode(), i -> store.setScreenMode(i)));
        col.addView(u.sec("Bentuk kartu game"));
        col.addView(u.chips(new String[]{"Poster", "Kotak", "Lebar"}, store.geti("cardStyle", 0), i -> store.puti("cardStyle", i)));
        col.addView(u.slider("Ukuran kartu", 70, 120, store.geti("cardSize", 100), "%", v -> store.puti("cardSize", v)),
                u.lpm(-1, -2, 0, 10, 0, 0));
        col.addView(u.slider("Lengkung sudut", 0, 28, store.geti("cardRound", 14), "dp", v -> store.puti("cardRound", v)),
                u.lpm(-1, -2, 0, 6, 0, 0));
        col.addView(u.sec("Efek"));
        col.addView(u.toggle("Efek kaca", "Panel dan kartu semi-transparan", store.glass(), b -> { store.setGlass(b); host.look(); }),
                u.lpm(-1, -2, 0, 0, 0, 6));
        col.addView(u.toggle("Gerak latar halus", "Latar bergerak pelan", store.getb("kenburns", true), b -> { store.putb("kenburns", b); host.look(); }),
                u.lpm(-1, -2, 0, 0, 0, 6));
        btn(col, "Lihat di beranda", true, () -> host.relayout());
    }

    // ---------------------------------------------------------------- karakter
    private void character(LinearLayout col) {
        col.addView(u.toggle("Miru muncul sebagai bubble", "Muncul sendiri dari samping atau bawah (semua tema)", store.getb("popOn", true), b -> store.putb("popOn", b)), u.lpm(-1, -2, 0, 0, 0, 4));


        LinearLayout prow = u.hbox();
        prow.setGravity(Gravity.CENTER_VERTICAL);
        final CharacterView prev = new CharacterView(getContext());
        prev.set(store.geti("charKind", 0), null, u.accent);
        prow.addView(prev, u.lpm(u.dp(86), u.dp(86), 0, 0, 10, 0));
        LinearLayout side = u.vbox();
        side.addView(u.tv(store.gets("charName", CHAR_NAMES[Math.min(3, store.geti("charKind", 0))]), 15, u.text, true));
        side.addView(u.tv("Ketuk untuk menyapa", 11, u.muted, false));
        prev.setOnTapListener(() -> host.say(null));
        prow.addView(side);
        col.addView(prow, u.lpm(-1, -2, 0, 4, 0, 0));
        host.charChanged();

        col.addView(u.sec("Pilih karakter"));
        col.addView(u.chips(CHAR_NAMES, store.geti("charKind", 0), i -> {
            store.puti("charKind", i);
            store.puts("charName", i < 4 ? CHAR_NAMES[i] : "Teman");
            if (i == 4 && !host.hasImage(2)) host.pick(2);
            host.charChanged();
            render();
        }));
        if (store.geti("charKind", 0) == 4) {
            btn(col, host.hasImage(2) ? "Ganti gambar karakter" : "Pilih gambar karakter", true, () -> host.pick(2));
            if (host.hasImage(2)) btn(col, "Hapus gambar", false, () -> { host.removeImage(2); store.puti("charKind", 0); host.charChanged(); render(); });
            col.addView(u.tv("Pakai gambar PNG berlatar transparan agar tampil rapi.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 0));
        }
        col.addView(u.sec("Nama"));
        EditText et = new EditText(getContext());
        et.setText(store.gets("charName", "Nova"));
        et.setTextColor(u.text);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        et.setBackground(u.rr(u.panel, 14));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { store.puts("charName", e.toString().trim().isEmpty() ? "Nova" : e.toString().trim()); }
        });
        col.addView(et, u.lp(-1, -2, 0f));
        col.addView(u.sec("Posisi"));
        col.addView(u.chips(new String[]{"Kiri", "Kanan"}, store.geti("charSide", 1), i -> { store.puti("charSide", i); host.charChanged(); }));
        col.addView(u.slider("Ukuran", 60, 140, store.geti("charSize", 100), "%", v -> { store.puti("charSize", v); host.charChanged(); }),
                u.lpm(-1, -2, 0, 10, 0, 0));
        col.addView(u.sec("Seberapa sering bicara"));
        col.addView(u.chips(new String[]{"Diam", "Jarang", "Sering"}, store.geti("charTalk", 1), i -> store.puti("charTalk", i)));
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
    }
}
