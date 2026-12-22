package app.gamedeck;

import android.content.Context;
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
            "Efek suara dan pengaturan layar.",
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

    private void add(View v) { pane.addView(v, u.lpm(-1, -2, 0, 0, 0, 8)); }

    private void sect(String s) { pane.addView(u.tv(s.toUpperCase(), 11, u.accent, true), u.lpm(-2, -2, 2, 10, 0, 4)); }

    private void hint(String s) { pane.addView(u.tv(s, 11, u.muted, false), u.lpm(-1, -2, 2, 0, 0, 8)); }

    private TextView action(String label, boolean primary, final Runnable r) {
        TextView b = u.button(label, primary);
        b.setOnClickListener(v -> r.run());
        pane.addView(b, u.lpm(-2, -2, 0, 0, 0, 8));
        return b;
    }

    // ---------------------------------------------------------------- Akun dan Miru
    private void account() {
        sect("Language / Bahasa");
        hint("Bahasa tampilan dan Miru. Teks yang belum diterjemahkan tetap berbahasa Indonesia.");
        String lp = I18n.pref();
        pane.addView(u.chips(new String[]{"Auto", "Indonesia", "English"}, lp.equals("id") ? 1 : lp.equals("en") ? 2 : 0, i -> {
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
        sect("Miru");
        add(u.toggle("Miru muncul sebagai bubble", "Muncul dari samping atau bawah saat ada kabar", store.getb("popOn", true), b -> store.putb("popOn", b)));
        hint("Seberapa sering Miru muncul sendiri untuk sapaan dan saran (kabar penting seperti HP panas tetap muncul).");
        pane.addView(u.chips(new String[]{"Jarang", "Normal", "Sering"}, store.geti("popFreq", 1), i -> store.puti("popFreq", i)), u.lpm(-1, -2, 0, 0, 0, 8));
        action("Tes Miru muncul", false, host::testMiru);
        action("Buka chat Miru", true, () -> { dismiss(); host.openMiru(); });
        hint("Di chat, Miru bisa mengatur app, membuka game, mengingatkanmu, bercanda, dan menjelaskan fitur. Ketik \"bantuan\".");
    }

    // ---------------------------------------------------------------- Tampilan
    private void look() {
        if (store.design() == 2) {
            sect("Widget jam");
            hint("Kotak jam, tanggal, sapaan, dan baterai di sudut desktop.");
            add(u.toggle("Tampilkan widget", "Ketuk widget untuk membuka menu cepat", store.getb("deskWidget", true), b -> { store.putb("deskWidget", b); host.rebuild(); }));
            add(u.chips(new String[]{"Kartu", "Digital + tanggal", "Analog", "Besar", "Minimal", "Sapaan"}, store.geti("deskWidgetModel", 0), i -> { store.puti("deskWidgetModel", i); host.rebuild(); }));
            add(u.chips(new String[]{"Kiri", "Kanan"}, store.geti("deskWidgetPos", store.geti("osStyle", 0) == 1 ? 1 : 0) == 1 ? 0 : 1, i -> { store.puti("deskWidgetPos", i == 0 ? 1 : 0); host.rebuild(); }));
            add(u.chips(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("deskWidgetSize", 1), i -> { store.puti("deskWidgetSize", i); host.rebuild(); }));
            sect("Mode AQXO");
            hint("Hanya satu mode yang berjalan. Saat Konsol aktif, Desktop dimatikan total, begitu juga sebaliknya. Pilihan ini diingat saat AQXO dibuka lagi.");
            add(u.chips(new String[]{"Desktop", "Konsol"}, store.geti("startMode", 0), i -> {
                if (i == 1) { dismiss(); host.conMode(1); }
            }));
            sect("Gaya desktop");
            hint("Meniru tata letak sistem operasi populer, tanpa memakai logo atau ikon aslinya.");
            String[] sd = {"Bilah tugas, menu Start, ikon di tengah", "Menu atas, dock yang membesar, Launchpad", "Panel atas, dock kiri, Aktivitas", "Rak bawah, peluncur gelembung", "Bilah abu-abu bertepi timbul, gaya lawas"};
            for (int i = 0; i < DesktopV3.STYLES.length; i++) {
                final int k = i;
                LinearLayout r = u.choice("\u25A2", DesktopV3.STYLES[i], sd[i], store.geti("osStyle", 0) == i);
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
        String[] wn = {"Polos", "Warna", "Aurora", "Foto", "Video"};
        hint("Latar saat ini: " + wn[Math.max(0, Math.min(4, store.geti("v2wall", 0)))] + ". Foto, video, karakter, dan warna diatur di Studio.");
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
        sect("Suara");
        add(u.toggle("Efek suara menu", "Bunyi saat menekan tombol", store.sound(), b -> {
            store.setSound(b);
            if (b) sfx.play("ok");
            host.changed();
        }));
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
        sect("Panduan mode Konsol");
        pane.addView(Manual.accordion(getContext(), u, Manual.CON), u.lpm(-1, -2, 0, 0, 0, 12));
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
        hint("\u2022 Rak game dan beranda berkartu, dengan mode Jelajah, Handheld, Gamepad\n"
                + "\u2022 Desktop PC: Windows, Mac, Ubuntu, Chromebook, dan klasik (tanpa logo aslinya)\n"
                + "\u2022 Studio: tema, warna, latar foto atau video, banner, ikon\n"
                + "\u2022 Browser dan Berkas bawaan, tanpa keluar dari AQXO\n"
                + "\u2022 Miru: pendamping yang muncul sendiri dan bisa mengatur app lewat chat");
        sect("Pengembang");
        hint("AQXO by Ryn0\n\u00A9 2026 Ryn0. Seluruh hak cipta dilindungi. Dilarang menyalin, mengubah, atau membagikan ulang aplikasi, kode, desain, dan aset AQXO tanpa izin tertulis dari pengembang.");
        sect("Privasi");
        hint("Daftar game, username, sampul, dan pengaturan hanya disimpan di perangkat. Tidak ada akun dan tidak ada data yang dikirim. Hanya Browser yang memakai internet, atas perintahmu.");
        action("Ulangi panduan awal", false, () -> { dismiss(); host.restartWizard(); });
    }
}
