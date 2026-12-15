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
    }

    private static final String[] CATS = {"Umum", "Tampilan", "Tentang"};
    private static final String[] ICONS = {"⚙", "◐", "ⓘ"};
    private final Ui u;
    private final Store store;
    private final Sfx sfx;
    private final Host host;
    private int cat = 0;
    private final LinearLayout side;
    private final LinearLayout pane;

    SettingsPanel(Context c, Ui ui, Store store, Sfx sfx, Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.sfx = sfx;
        this.host = host;
        setBackgroundColor(ui.bg);
        setClickable(true);
        LinearLayout root = ui.hbox();
        addView(root, new LayoutParams(-1, -1));

        LinearLayout left = ui.vbox();
        left.setBackgroundColor((ui.panel & 0xFFFFFF) | 0xCC000000);
        left.setPadding(ui.dp(14), ui.dp(18), ui.dp(14), ui.dp(14));
        TextView close = ui.tv("‹  Kembali", 14, ui.text, true);
        close.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(14));
        close.setOnClickListener(v -> dismiss());
        left.addView(close);
        left.addView(ui.tv("PENGATURAN", 11, ui.muted, true), ui.lpm(-2, -2, 8, 0, 0, 8));
        side = ui.vbox();
        left.addView(side);
        root.addView(left, ui.lp(ui.dp(210), -1, 0f));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        pane = ui.vbox();
        pane.setPadding(ui.dp(26), ui.dp(20), ui.dp(26), ui.dp(24));
        sv.addView(pane);
        root.addView(sv, ui.lp(0, -1, 1f));
        render();
    }

    void dismiss() {
        animate().alpha(0f).setDuration(200).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    private void render() {
        side.removeAllViews();
        for (int i = 0; i < CATS.length; i++) {
            final int k = i;
            TextView t = u.tv(ICONS[i] + "   " + CATS[i], 14, i == cat ? 0xFF05060A : u.text, true);
            t.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
            if (i == cat) t.setBackground(u.rr(u.accent, 12));
            t.setOnClickListener(v -> { cat = k; render(); });
            side.addView(t, u.lpm(-1, -2, 0, 0, 0, 4));
        }
        pane.removeAllViews();
        pane.addView(u.tv(CATS[cat], 22, u.text, true), u.lpm(-2, -2, 0, 0, 0, 14));
        switch (cat) {
            case 0: general(); break;
            case 1: look(); break;
            default: about(); break;
        }
    }

    private void add(View v) { pane.addView(v, u.lpm(-1, -2, 0, 0, 0, 10)); }

    private void sect(String s) { pane.addView(u.tv(s.toUpperCase(), 11, u.muted, true), u.lpm(-2, -2, 2, 8, 0, 8)); }

    private void general() {
        sect("Mode layar");
        String[] mn = {"Jelajah", "Handheld", "Gamepad"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            LinearLayout r = u.choice("▭", mn[i], i == 0 ? "Beranda berkartu" : i == 1 ? "Judul besar dan tombol Mulai" : "Navigasi ala kontroler", store.screenMode() == i);
            r.setOnClickListener(v -> { store.setScreenMode(k); host.changed(); render(); });
            add(r);
        }
        pane.addView(u.tv("Jelajah: korsel dan kartu info. Handheld: judul besar dan tombol Mulai. Gamepad: korsel penuh dengan petunjuk tombol.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 14));
        sect("Suara");
        add(u.toggle("Efek suara menu", "Bunyi saat menekan tombol", store.sound(), b -> {
            store.setSound(b);
            if (b) sfx.play("ok");
            host.changed();
        }));
    }

    private void look() {
        sect("Desain antarmuka");
        String[] dn = {"", "Desain baru (v2)", "Desktop PC"};
        String[] ds = {"", "Menu atas, korsel game besar, Studio", "Tampilan komputer: desktop, bilah tugas, menu Start, jendela"};
        sect("Pengaturan Studio dan tampilan disimpan terpisah untuk tiap tema.");
        for (int i = 2; i >= 1; i--) {
            final int k = i;
            LinearLayout r = u.choice("\u25C8", dn[i], ds[i], store.design() == i);
            r.setOnClickListener(v -> {
                if (store.design() == k) return;
                store.setDesign(k);
                dismiss();
                host.designChanged();
            });
            add(r);
        }
        if (store.design() == 2) {
            sect("Gaya desktop");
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
        TextView st = u.button("Buka Studio kustom  \u203A", true);
        st.setOnClickListener(v -> { dismiss(); host.openStudio(); });
        add(st);
        pane.addView(u.tv("Latar, banner, ikon menu, bentuk kartu, dan karakter diatur di Studio.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 10));
        sect("Efek");
        add(u.toggle("Efek kaca", "Panel semi-transparan", store.glass(), b -> { store.setGlass(b); host.rebuild(); }));
        add(u.toggle("Partikel latar", "Titik cahaya halus di latar", store.particles(), b -> { store.setParticles(b); host.rebuild(); }));
        sect("Miru");
        add(u.toggle("Miru muncul sebagai bubble", "Muncul sendiri saat HP panas, baterai tipis, atau pengingat", store.getb("popOn", true), b -> store.putb("popOn", b)));
        pane.addView(u.tv("Ketik 'muncul sekarang' di chat Miru untuk mencoba.", 11, u.muted, false), u.lpm(-2, -2, 2, 2, 0, 0));
        pane.addView(u.tv("Tema, warna, font, dan latar lengkap ada di tab Kustom.", 11, u.muted, false), u.lpm(-2, -2, 2, 4, 0, 0));
    }

    private void about() {
        add(u.tv("QXO Launcher", 16, u.text, true));
        pane.addView(u.tv("Tanpa root, tanpa Shizuku. Semua data tersimpan lokal.", 12, u.muted, false), u.lpm(-2, -2, 0, 0, 0, 16));
        TextView b = u.button("Ulangi panduan awal", false);
        b.setOnClickListener(v -> { dismiss(); host.restartWizard(); });
        pane.addView(b, u.lpm(-2, -2, 0, 0, 0, 0));
    }
}
