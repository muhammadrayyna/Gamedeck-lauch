package app.gamedeck;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Halaman pengaturan Smart Panel dan crosshair. Settings page for the Smart Panel and crosshair. */
final class SmartPanelUi {
    private SmartPanelUi() { }

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private static final int[] COLORS = {0xFF00FF66, 0xFFFF2D4A, 0xFFFFFFFF, 0xFFFFE04A, 0xFF4FE3E0, 0xFF5EA8FF, 0xFFB07CFF, 0xFFFF9A3D};

    static void show(final Activity a, final Store s) {
        final float d = a.getResources().getDisplayMetrics().density;
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (18 * d), (int) (8 * d), (int) (18 * d), (int) (8 * d));
        ScrollView sv = new ScrollView(a);
        sv.addView(col);

        col.addView(txt(a, t("Panel kecil yang muncul di atas game: crosshair, jam, baterai, suhu, lama sesi, volume, timer, dan tips. Semua dihitung di perangkat.",
                "A small overlay above your game: crosshair, clock, battery, temperature, session time, volume, timer and tips. Everything runs on the device."), 12, 0xFFCCCCCC));

        // izin
        final TextView perm = btn(a, "", 0xFF2A3042);
        refreshPerm(perm);
        perm.setOnClickListener(v -> {
            if (!PanelService.canDraw(a)) {
                try {
                    a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())));
                } catch (Throwable ignored) { }
            }
        });
        col.addView(perm, lp(10));

        CheckBox on = new CheckBox(a);
        on.setText(t("Aktif otomatis saat membuka game dari AQXO", "Turn on automatically when launching a game from AQXO"));
        on.setTextColor(0xFFFFFFFF);
        on.setChecked(s.getb("sp_on", false));
        on.setOnCheckedChangeListener((b, c) -> {
            s.putb("sp_on", c);
            if (c && android.os.Build.VERSION.SDK_INT >= 33) {
                try { a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 77); } catch (Throwable ignored) { }
            }
        });
        col.addView(on, lp(8));

        col.addView(txt(a, t("CROSSHAIR", "CROSSHAIR"), 11, 0xFF9AA3B8), lp(14));
        CheckBox cx = new CheckBox(a);
        cx.setText(t("Tampilkan crosshair", "Show crosshair"));
        cx.setTextColor(0xFFFFFFFF);
        cx.setChecked(s.getb("sp_cross", true));
        cx.setOnCheckedChangeListener((b, c) -> { s.putb("sp_cross", c); PanelService.refresh(); });
        col.addView(cx);

        final String[] names = {t("Titik", "Dot"), t("Silang", "Cross"), t("Lingkaran", "Circle"), t("Lingkaran + titik", "Circle + dot"), t("Plus + titik", "Plus + dot")};
        final TextView sty = btn(a, "", 0xFF2A3042);
        Runnable setSty = () -> sty.setText(t("Gaya: ", "Style: ") + names[s.geti("sp_style", 1) % 5] + "  \u25B8");
        setSty.run();
        sty.setOnClickListener(v -> { s.puti("sp_style", (s.geti("sp_style", 1) + 1) % 5); setSty.run(); PanelService.refresh(); });
        col.addView(sty, lp(6));

        LinearLayout cl = new LinearLayout(a);
        for (final int c : COLORS) {
            View sw = new View(a);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(c);
            g.setStroke((int) (2 * d), 0x88FFFFFF);
            sw.setBackground(g);
            sw.setOnClickListener(v -> { s.puti("sp_color", c); PanelService.refresh(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams((int) (28 * d), (int) (28 * d));
            p.rightMargin = (int) (8 * d);
            cl.addView(sw, p);
        }
        col.addView(cl, lp(10));

        slider(a, col, s, t("Ukuran", "Size"), "sp_size", 44, 12, 120, "");
        slider(a, col, s, t("Kepekatan", "Opacity"), "sp_alpha", 90, 20, 100, "%");
        slider(a, col, s, t("Geser kiri \u2194 kanan", "Shift left \u2194 right"), "sp_ox", 0, -200, 200, "");
        slider(a, col, s, t("Geser atas \u2194 bawah", "Shift up \u2194 down"), "sp_oy", 0, -200, 200, "");
        col.addView(txt(a, t("Posisi dan ukuran terlihat langsung selama halaman ini terbuka. Crosshair adalah alat bantu penglihatan; sebagian game online melarang overlay semacam ini, jadi pakai dengan bijak.",
                "Position and size update live while this page is open. A crosshair is a visual aid; some online games forbid overlays like this, so use it wisely."), 11, 0xFF9AA3B8), lp(8));

        TextView test = btn(a, t("Coba sekarang (tekan Home untuk melihat di atas aplikasi lain)", "Try it now (press Home to see it over other apps)"), 0xFF1E6B4A);
        test.setOnClickListener(v -> {
            if (!PanelService.canDraw(a)) { toast(a, t("Beri izin tampil di atas aplikasi lain dulu.", "Grant the overlay permission first.")); return; }
            PanelService.stop(a);
            PanelService.start(a, t("Uji coba", "Test"), false);
        });
        col.addView(test, lp(12));

        final AlertDialog dlg = new AlertDialog.Builder(a, R.style.GameDialog)
                .setTitle("Smart Panel")
                .setView(sv)
                .setPositiveButton(t("Selesai", "Done"), null)
                .create();
        dlg.setOnDismissListener(x -> { if (PanelService.running()) PanelService.stop(a); });
        dlg.show();
        // pratinjau crosshair hidup selama halaman terbuka
        if (PanelService.canDraw(a)) PanelService.start(a, "", true);
    }

    private static void refreshPerm(TextView perm) {
        boolean ok = PanelService.canDraw(perm.getContext());
        perm.setText(ok ? t("\u2713 Izin tampil di atas aplikasi lain sudah diberikan", "\u2713 Overlay permission granted")
                : t("Beri izin \"tampil di atas aplikasi lain\" (ketuk)", "Grant \"display over other apps\" (tap)"));
    }

    private static void slider(Activity a, LinearLayout col, final Store s, String name, final String key, int def, final int min, int max, final String unit) {
        final TextView lab = txt(a, "", 12, 0xFFFFFFFF);
        final SeekBar sb = new SeekBar(a);
        sb.setMax(max - min);
        sb.setProgress(s.geti(key, def) - min);
        lab.setText(name + ": " + s.geti(key, def) + unit);
        final String nm = name;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                s.puti(key, p + min);
                lab.setText(nm + ": " + (p + min) + unit);
                PanelService.refresh();
            }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        col.addView(lab, lp(8));
        col.addView(sb);
    }

    private static TextView txt(Activity a, String tx, float sp, int color) {
        TextView v = new TextView(a);
        v.setText(tx);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private static TextView btn(Activity a, String tx, int fill) {
        float d = a.getResources().getDisplayMetrics().density;
        TextView b = new TextView(a);
        b.setText(tx);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13);
        b.setGravity(Gravity.CENTER);
        b.setPadding((int) (12 * d), (int) (10 * d), (int) (12 * d), (int) (10 * d));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(12 * d);
        b.setBackground(g);
        return b;
    }

    private static LinearLayout.LayoutParams lp(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = (int) (topDp * android.content.res.Resources.getSystem().getDisplayMetrics().density);
        return p;
    }

    private static void toast(Activity a, String m) { android.widget.Toast.makeText(a, m, android.widget.Toast.LENGTH_SHORT).show(); }
}
