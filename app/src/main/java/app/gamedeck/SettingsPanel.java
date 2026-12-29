package app.gamedeck;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** layar Pengaturan: sidebar kategori di kiri, isi di kanan */
final class SettingsPanel extends FrameLayout {
    interface Host {
        void restartWizard();
        void changed();
        void designChanged();
        void rebuild();
        void openStudio();
        void addApps();
        void tool(int kind);
        void openMiru();
        void testMiru();
        default void conMode(int mode) { }
    }

    private static final String[] CATS = {"Akun dan Miru", "Tampilan", "Aplikasi dan alat", "Suara dan layar", "Panduan", "Tentang"};
    private static final String[] ICONS = {"\u263A", "\u25D0", "\u25A6", "\u266A", "\u2753", "\u24D8"};
    private static final String[] DESC = {
            "Namamu di AQXO dan pengaturan pendamping Miru.",
            "Gaya desktop, widget jam, dan latar.",
            "Tambah aplikasi ke rak, serta browser dan berkas bawaan.",
            "Efek suara, Mode Adem (anti panas), dan pengaturan layar.",
            "Cara memakai setiap bagian AQXO, bab demi bab.",
            "Versi aplikasi, fitur, dan privasi."};
    private final Ui u;
    private final Store store;
    private final Sfx sfx;
    private final Host host;
    private int cat = 0;
    private final LinearLayout side;
    private final LinearLayout pane;
    private final boolean embedded;
    private final ViewGroup gateHost;
    private final Runnable onDismiss;

    SettingsPanel(Context c, Ui ui, Store store, Sfx sfx, Host host) {
        this(c, ui, store, sfx, host, -1, null, null);
    }

    /** isi satu kategori saja, untuk ditanam di jendela Pengaturan desktop (tanpa sidebar dan tanpa layar penuh) */
    SettingsPanel(Context c, Ui ui, Store store, Sfx sfx, Host host, int embedCat, ViewGroup gateHost, Runnable onDismiss) {
        super(c);
        this.u = ui;
        this.store = store;
        this.sfx = sfx;
        this.host = host;
        this.embedded = embedCat >= 0;
        this.gateHost = gateHost;
        this.onDismiss = onDismiss;
        if (embedded) {
            cat = embedCat;
            side = null;
            pane = ui.vbox();
            addView(pane, new LayoutParams(-1, -2));
            render();
            return;
        }
        setBackgroundColor(ui.bg);
        setClickable(true);
        LinearLayout root = ui.hbox();
        addView(root, new LayoutParams(-1, -1));

        LinearLayout left = ui.vbox();
        left.setBackgroundColor((ui.panel & 0xFFFFFF) | 0xCC000000);
        left.setPadding(ui.dp(12), ui.dp(14), ui.dp(12), ui.dp(10));
        TextView close = ui.tv("\u2039  Kembali", 14, ui.text, true);
        close.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(10));
        close.setOnClickListener(v -> dismiss());
        left.addView(close);
        side = ui.vbox();
        ScrollView ss = new ScrollView(c);
        ss.setVerticalScrollBarEnabled(false);
        ss.addView(side);
        left.addView(ss, ui.lp(-1, 0, 1f));
        root.addView(left, ui.lp(ui.dp(200), -1, 0f));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        pane = ui.vbox();
        pane.setPadding(ui.dp(26), ui.dp(18), ui.dp(26), ui.dp(24));
        sv.addView(pane);
        root.addView(sv, ui.lp(0, -1, 1f));
        render();
    }

    void dismiss() {
        if (embedded) {
            if (onDismiss != null) onDismiss.run();
            return;
        }
        animate().alpha(0f).setDuration(200).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    private void render() {
        if (!embedded) side.removeAllViews();
        for (int i = 0; !embedded && i < CATS.length; i++) {
            final int k = i;
            TextView t = u.tv(ICONS[i] + "   " + CATS[i], 13, i == cat ? 0xFF05060A : u.text, true);
            t.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(10));
            if (i == cat) t.setBackground(u.rr(u.accent, 12));
            t.setOnClickListener(v -> { cat = k; render(); });
            side.addView(t, u.lpm(-1, -2, 0, 0, 0, 3));
        }
        pane.removeAllViews();
        if (!embedded) {
            pane.addView(u.tv(CATS[cat], 22, u.text, true));
            pane.addView(u.tv(DESC[cat], 12, u.muted, false), u.lpm(-2, -2, 0, 2, 0, 12));
        }
        switch (cat) {
            case 0: account(); break;
            case 1: look(); break;
            case 2: apps(); break;
            case 3: soundScreen(); break;
            case 4: guide(); break;
            default: about(); break;
        }
    }

    // ---- gaya Windows untuk isi yang ditanam di jendela Pengaturan desktop
    private View chipsV(String[] names, int sel, final java.util.function.IntConsumer cb) {
        if (!embedded) return u.chips(names, sel, cb);
        final LinearLayout h = u.hbox();
        final int[] cur = {sel};
        final Runnable paint = () -> {
            for (int i = 0; i < h.getChildCount(); i++) {
                TextView t = (TextView) h.getChildAt(i);
                boolean on = i == cur[0];
                t.setTextColor(on ? 0xFF05060A : u.text);
                t.setBackground(u.rr(on ? u.accent : 0x22FFFFFF, 8));
            }
        };
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            TextView t = u.tv(names[i], 11, u.text, true);
            t.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
            t.setOnClickListener(v -> { cur[0] = k; paint.run(); cb.accept(k); });
            u.press(t);
            h.addView(t, u.lpm(-2, -2, 0, 0, 6, 0));
        }
        paint.run();
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(h);
        return hs;
    }

    private LinearLayout card(String title, String sub) {
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(u.dp(14), u.dp(11), u.dp(14), u.dp(11));
        row.setBackground(u.rr(0x16FFFFFF, 8));
        LinearLayout tx = u.vbox();
        tx.addView(u.tv(title, 13, u.text, false));
        if (sub != null) tx.addView(u.tv(sub, 11, u.muted, false));
        row.addView(tx, u.lp(0, -2, 1f));
        return row;
    }

    private LinearLayout toggleV(String title, String sub, boolean on, final java.util.function.Consumer<Boolean> cb) {
        if (!embedded) return u.toggle(title, sub, on, cb);
        final boolean[] st = {on};
        LinearLayout row = card(title, sub);
        final FrameLayout track = new FrameLayout(getContext());
        final View knob = new View(getContext());
        knob.setBackground(u.rr(0xFFFFFFFF, 8));
        track.addView(knob, new FrameLayout.LayoutParams(u.dp(14), u.dp(14), Gravity.CENTER_VERTICAL));
        final Runnable paint = () -> {
            track.setBackground(u.rr(st[0] ? u.accent : 0x44FFFFFF, 11));
            FrameLayout.LayoutParams kp = (FrameLayout.LayoutParams) knob.getLayoutParams();
            kp.leftMargin = st[0] ? u.dp(23) : u.dp(4);
            knob.setLayoutParams(kp);
        };
        paint.run();
        row.addView(track, new LinearLayout.LayoutParams(u.dp(42), u.dp(22)));
        row.setOnClickListener(v -> { st[0] = !st[0]; paint.run(); cb.accept(st[0]); });
        u.press(row);
        return row;
    }

    private LinearLayout choiceV(String glyph, String title, String sub, boolean on) {
        if (!embedded) return u.choice(glyph, title, sub, on);
        LinearLayout row = card(title, sub);
        GradientDrawable g = u.rr(on ? (u.accent & 0xFFFFFF) | 0x26000000 : 0x16FFFFFF, 8);
        if (on) g.setStroke(u.dp(1), u.accent);
        row.setBackground(g);
        row.addView(u.tv(on ? "\u25CF" : "\u25CB", 14, on ? u.accent : u.muted, true));
        return u.press(row);
    }

    private void add(View v) { pane.addView(v, u.lpm(-1, -2, 0, 0, 0, 8)); }

    private void sect(String s) {
        if (embedded) pane.addView(u.tv(s, 14, u.text, true), u.lpm(-2, -2, 4, 12, 0, 6));
        else pane.addView(u.tv(s.toUpperCase(), 11, u.accent, true), u.lpm(-2, -2, 2, 10, 0, 4));
    }

    private void hint(String s) { pane.addView(u.tv(s, 11, u.muted, false), u.lpm(-1, -2, 2, 0, 0, 8)); }

    private TextView action(String label, boolean primary, final Runnable r) {
        TextView b = u.button(label, primary);
        if (embedded) {
            b.setTextSize(11);
            b.setPadding(u.dp(14), u.dp(7), u.dp(14), u.dp(7));
            b.setBackground(u.rr(primary ? u.accent : 0x22FFFFFF, 8));
            b.setTextColor(primary ? 0xFF05060A : u.text);
        }
        b.setOnClickListener(v -> r.run());
        pane.addView(b, u.lpm(-2, -2, 0, 0, 0, 8));
        return b;
    }

    // ---------------------------------------------------------------- Akun dan Miru
    private void account() {
        sect("Language / Bahasa");
        hint("Bahasa tampilan dan Miru. Teks yang belum diterjemahkan tetap berbahasa Indonesia.");
        String lp = I18n.pref();
        pane.addView(chipsV(new String[]{"Auto", "Indonesia", "English"}, lp.equals("id") ? 1 : lp.equals("en") ? 2 : 0, i -> {
            store.puts("lang", i == 1 ? "id" : i == 2 ? "en" : "");
            I18n.setPref(store.gets("lang", ""));
            render();
            host.rebuild();
        }), u.lpm(-1, -2, 0, 0, 0, 8));
        sect("Username");
        String n = NameGate.get(store);
        add(u.tv(n.isEmpty() ? "(belum diisi)" : n, 18, u.text, true));
        hint("Dipakai di layar loading desktop dan saat Miru menyapamu.");
        action("Ubah username", false, () -> {
            ViewGroup gp = embedded ? gateHost : getParent() instanceof ViewGroup ? (ViewGroup) getParent() : null;
            if (gp != null) gp.addView(new NameGate(getContext(), u, store, true, x -> render()), new LayoutParams(-1, -1));
        });
        sect(Persona.name(store));
        add(toggleV("Miru muncul sebagai bubble", "Muncul dari samping atau bawah saat ada kabar", store.getb("popOn", true), b -> store.putb("popOn", b)));
        hint("Seberapa sering Miru muncul sendiri untuk sapaan dan saran (kabar penting seperti HP panas tetap muncul).");
        pane.addView(chipsV(new String[]{"Jarang", "Normal", "Sering"}, store.geti("popFreq", 1), i -> store.puti("popFreq", i)), u.lpm(-1, -2, 0, 0, 0, 8));
        pane.addView(chipsV(new String[]{"Karakter utama: Miru", "Karakter utama: Nova"}, Persona.nova(store) ? 1 : 0, i -> { Persona.setMain(store, i == 1); }), u.lpm(-1, -2, 0, 0, 0, 8));
        hint("Karakter utama muncul di bubble dan chat; yang satunya sesekali muncul bersamanya. Berlaku setelah chat dibuka lagi.");
        add(toggleV("Muncul berdua", "Miru dan Nova kadang muncul bersama dan mengobrol", Persona.duo(store), b -> store.putb("duoOn", b)));
        action("Tes Miru muncul", false, host::testMiru);
        action("Buka chat Miru", true, () -> { dismiss(); host.openMiru(); });
        hint("Di chat, Miru bisa mengatur app, membuka game, mengingatkanmu, bercanda, dan menjelaskan fitur. Ketik \"bantuan\".");
    }

    // ---------------------------------------------------------------- Tampilan
    private void look() {
        if (store.design() == 2) {
            if (!embedded) {
            sect("Widget jam");
            hint("Kotak jam, tanggal, sapaan, dan baterai di sudut desktop.");
            add(toggleV("Tampilkan widget", "Ketuk widget untuk membuka menu cepat", store.getb("deskWidget", true), b -> { store.putb("deskWidget", b); host.rebuild(); }));
            add(chipsV(new String[]{"Kartu", "Digital + tanggal", "Analog", "Besar", "Minimal", "Sapaan"}, store.geti("deskWidgetModel", 0), i -> { store.puti("deskWidgetModel", i); host.rebuild(); }));
            add(chipsV(new String[]{"Kiri", "Kanan"}, store.geti("deskWidgetPos", store.geti("osStyle", 0) == 1 ? 1 : 0) == 1 ? 0 : 1, i -> { store.puti("deskWidgetPos", i == 0 ? 1 : 0); host.rebuild(); }));
            add(chipsV(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("deskWidgetSize", 1), i -> { store.puti("deskWidgetSize", i); host.rebuild(); }));
            }
            sect("Mouse dan penunjuk");
            hint("Untuk Desktop yang dipakai dengan mouse atau ditampilkan ke monitor.");
            add(toggleV("Kursor mouse", "Panah muncul; layar sentuh jadi touchpad: geser = gerakkan, ketuk = klik, tahan lalu geser = seret", store.getb("ptrCursor", false), b -> store.putb("ptrCursor", b)));
            add(toggleV("Tanda klik", "Lingkaran muncul di titik yang diketuk atau diklik", store.getb("ptrClick", false), b -> store.putb("ptrClick", b)));
            sect("Mode AQXO");
            hint("Hanya satu mode yang berjalan. Saat Konsol aktif, Desktop dimatikan total, begitu juga sebaliknya. Pilihan ini diingat saat AQXO dibuka lagi.");
            add(chipsV(new String[]{"Desktop", "Konsol"}, store.geti("startMode", 0), i -> {
                if (i == 1) { dismiss(); host.conMode(1); }
            }));
            sect("Gaya desktop");
            hint("Meniru tata letak sistem operasi populer, tanpa memakai logo atau ikon aslinya.");
            String[] sd = {"Bilah tugas, menu Start, ikon di tengah", "Menu atas, dock yang membesar, Launchpad", "Panel atas, dock kiri, Aktivitas", "Rak bawah, peluncur gelembung", "Bilah abu-abu bertepi timbul, gaya lawas"};
            for (int i = 0; i < DesktopV3.STYLES.length; i++) {
                if (!DesktopV3.styleAllowed(i)) continue;
                final int k = i;
                LinearLayout r = choiceV("\u25A2", DesktopV3.STYLES[i], sd[i], store.geti("osStyle", 0) == i);
                r.setOnClickListener(v -> {
                    if (store.geti("osStyle", 0) == k) return;
                    store.puti("osStyle", k);
                    dismiss();
                    host.rebuild();
                });
                add(r);
            }
        }
        if (embedded) return;
        sect("Latar dan Studio");
        String[] wn = {"Polos", "Warna", "Aurora", "Foto", "Video", "AQXO"};
        hint("Latar saat ini: " + wn[Math.max(0, Math.min(5, store.geti("v2wall", 5)))] + ". Foto, video, karakter, dan warna diatur di Studio.");
        action("Buka Studio  \u203A", true, () -> { dismiss(); host.openStudio(); });
    }

    // ---------------------------------------------------------------- Aplikasi dan alat
    private void apps() {
        sect("Rak aplikasi");
        hint("Pilih aplikasi terpasang yang ingin tampil di beranda dan desktop.");
        action("Tambah aplikasi ke rak", true, () -> { dismiss(); host.addApps(); });
        sect("Alat bawaan");
        hint("Browser memakai tampilan desktop dan butuh internet. Berkas memakai folder yang kamu izinkan sendiri.");
        action("Buka Browser", false, () -> { dismiss(); host.tool(8); });
        action("Buka Berkas", false, () -> { dismiss(); host.tool(9); });
    }

    // ---------------------------------------------------------------- Suara dan layar
    private void soundScreen() {
        if (!embedded) sect("Suara");
        add(toggleV("Efek suara menu", "Bunyi saat menekan tombol", store.sound(), b -> {
            store.setSound(b);
            if (b) sfx.play("ok");
            host.changed();
        }));
        sect("Suhu dan performa");
        hint("Kalau HP terasa panas saat AQXO dibuka, pilih Mode Adem. Hemat: animasi latar 15 fps dan layar 60 Hz. Maksimal: semua animasi latar berhenti dan layar 30 Hz bila didukung HP. Otomatis: Hemat mulai 40\u00B0C, Maksimal mulai 43\u00B0C (suhu baterai).");
        final TextView info = u.tv(Cool.info(), 11, u.accent, true);
        add(chipsV(new String[]{"Mati", "Hemat", "Maksimal", "Otomatis"}, Cool.pref(), i -> {
            Cool.set(getContext(), store, i);
            info.setText(Cool.info());
        }));
        pane.addView(info, u.lpm(-1, -2, 2, 0, 0, 8));
    }

    // ---------------------------------------------------------------- Panduan
    private void guide() {
        sect("Tur bersama Miru");
        hint("Miru memandumu langkah demi langkah dan menjawab \"jelaskan <topik>\".");
        action("Mulai tur Desktop", true, () -> {
            store.puts("miruPending", "tur");
            store.puts("miruPendingAt", String.valueOf(System.currentTimeMillis()));
            dismiss();
            host.openMiru();
        });
        sect("Panduan mode Desktop");
        pane.addView(Manual.accordion(getContext(), u, Manual.DESK), u.lpm(-1, -2, 0, 0, 0, 12));
        if (!embedded) {
            sect("Panduan mode Konsol");
            pane.addView(Manual.accordion(getContext(), u, Manual.CON), u.lpm(-1, -2, 0, 0, 0, 12));
        }
    }

    // ---------------------------------------------------------------- Tentang
    private void about() {
        String ver = "2.0";
        long code = 0;
        try {
            android.content.pm.PackageInfo pi = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            ver = pi.versionName;
            code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception ignored) { }
        add(u.tv("AQXO Launcher", 18, u.text, true));
        pane.addView(u.tv("Versi " + ver + "  \u00B7  build " + code, 12, u.muted, false), u.lpm(-2, -2, 0, 0, 0, 10));
        sect("Yang baru di 2.0");
        pane.addView(Manual.accordion(getContext(), u, Manual.NEW), u.lpm(-1, -2, 0, 0, 0, 10));
        sect("Fitur");
        hint((embedded ? "" : "\u2022 Rak game dan beranda berkartu, dengan mode Jelajah, Handheld, Gamepad\n")
                + "\u2022 Desktop PC: Windows dan Mac (tanpa logo aslinya)\n"
                + "\u2022 Studio: tema, warna, latar foto atau video, banner, ikon\n"
                + "\u2022 Browser dan Berkas bawaan, tanpa keluar dari AQXO\n"
                + "\u2022 Miru: pendamping yang muncul sendiri dan bisa mengatur app lewat chat");
        sect("Pengembang");
        hint("AQXO by RYN23\n\u00A9 2026 RYN23. Seluruh hak cipta dilindungi. Dilarang menyalin, mengubah, atau membagikan ulang aplikasi, kode, desain, dan aset AQXO tanpa izin tertulis dari pengembang.");
        sect("Privasi");
        hint("Daftar game, username, sampul, dan pengaturan hanya disimpan di perangkat. Tidak ada akun dan tidak ada data yang dikirim. Hanya Browser yang memakai internet, atas perintahmu.");
        action("Ulangi panduan awal", false, () -> { dismiss(); host.restartWizard(); });
    }
}
