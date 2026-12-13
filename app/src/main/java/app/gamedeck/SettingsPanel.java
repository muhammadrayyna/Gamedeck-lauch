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
    }

    private static final String[] CATS = {"Umum", "Tampilan", "Panel game", "Tentang"};
    private static final String[] ICONS = {"⚙", "◐", "▥", "ⓘ"};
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
            case 2: panel(); break;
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
        pane.addView(u.tv("Jelajah: korsel + kartu info. Handheld: judul besar dan tombol Mulai. Gamepad: korsel penuh dengan petunjuk tombol. Berlaku di desain baru (v2).", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 14));
        sect("Suara");
        add(u.toggle("Efek suara menu", "Bunyi saat menekan tombol", store.sound(), b -> {
            store.setSound(b);
            if (b) sfx.play("ok");
            host.changed();
        }));
    }

    private void look() {
        sect("Desain antarmuka");
        String[] dn = {"Tema v1 (lama)", "Desain baru (v2)"};
        String[] ds = {"Tampilan Y4X sebelumnya, rak dan tab bawah", "Rel ikon, korsel game besar, pustaka"};
        for (int i = 1; i >= 0; i--) {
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
        sect("Efek");
        add(u.toggle("Efek kaca", "Panel semi-transparan", store.glass(), b -> { store.setGlass(b); host.rebuild(); }));
        add(u.toggle("Partikel latar", "Titik cahaya halus di latar", store.particles(), b -> { store.setParticles(b); host.rebuild(); }));
        pane.addView(u.tv("Tema, warna, font, dan latar lengkap ada di tab Kustom.", 11, u.muted, false), u.lpm(-2, -2, 2, 4, 0, 0));
    }

    private void panel() {
        sect("Panel saat bermain");
        add(u.toggle("Aktifkan panel", "Menu cepat di dalam game", store.panelOn(), b -> store.setPanelOn(b)));
        boolean ov = android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(getContext());
        TextView perm = u.button(ov ? "Izin tampil di atas aplikasi: aktif \u2713" : "Beri izin tampil di atas aplikasi", !ov);
        if (!ov) perm.setOnClickListener(v -> {
            try {
                getContext().startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getContext().getPackageName())));
            } catch (Exception ignored) { }
        });
        add(perm);
        sect("Gaya");
        String[] pn = {"Samping", "Mengambang", "Bawah"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            LinearLayout r = u.choice("▥", pn[i], null, store.panelStyle() == i);
            r.setOnClickListener(v -> { store.setPanelStyle(k); render(); });
            add(r);
        }
        pane.addView(u.tv("Panel muncul saat game dibuka dari Y4X: waktu main, baterai, tombol kembali, dan jangan ganggu. Hilang saat kamu kembali ke Y4X. Perlu izin tampil di atas aplikasi; tanpa root.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 0));
    }

    private void about() {
        add(u.tv("Y4X Launcher", 16, u.text, true));
        pane.addView(u.tv("Tanpa root, tanpa Shizuku. Semua data tersimpan lokal.", 12, u.muted, false), u.lpm(-2, -2, 0, 0, 0, 16));
        TextView b = u.button("Ulangi panduan awal", false);
        b.setOnClickListener(v -> { dismiss(); host.restartWizard(); });
        pane.addView(b, u.lpm(-2, -2, 0, 0, 0, 0));
    }
}
