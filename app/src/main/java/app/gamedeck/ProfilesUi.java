package app.gamedeck;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Halaman pengaturan Profil: dipakai di Pengaturan Desktop dan Konsol. */
final class ProfilesUi {
    private ProfilesUi() { }

    static LinearLayout build(final Context c, final Ui u, final Store s, final Runnable refresh) {
        LinearLayout col = u.vbox();
        String act = Profiles.active(s);
        int ai = Profiles.indexOf(act);

        // status
        LinearLayout st = u.vbox();
        st.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
        st.setBackground(u.rr(0x22FFFFFF, 14));
        st.addView(u.tv(I18n.t("Profil aktif"), 11, u.muted, false));
        String stat = ai < 0 ? I18n.t("Tidak ada") : I18n.t(Profiles.NAMES[ai]) + " \u00B7 " + I18n.t(s.getb("prof_manual", false) ? "manual" : "otomatis");
        st.addView(u.tv(stat, 18, ai < 0 ? u.text : u.accent, true), u.lpm(-2, -2, 0, 4, 0, 0));
        col.addView(st, u.lpm(-1, -2, 0, 4, 0, 8));
        col.addView(u.tv(I18n.t("Saat profil dimatikan, pengaturan kembali seperti sebelum profil menyala."), 11, u.muted, false), u.lpm(-1, -2, 2, 0, 0, 8));

        // daftar profil
        for (int i = 0; i < Profiles.IDS.length; i++) {
            final String id = Profiles.IDS[i];
            final boolean on = id.equals(act);
            LinearLayout card = u.hbox();
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(10));
            GradientDrawable g = u.rr(on ? 0x33FFFFFF : 0x14FFFFFF, 14);
            if (on) g.setStroke(u.dp(2), u.accent);
            card.setBackground(g);
            TextView gl = u.tv(Profiles.GLYPH[i], 20, on ? 0xFF05060A : u.text, true);
            gl.setGravity(Gravity.CENTER);
            GradientDrawable gg = u.rr(on ? u.accent : 0x22FFFFFF, 22);
            gl.setBackground(gg);
            card.addView(gl, u.lpm(u.dp(44), u.dp(44), 0, 0, 12, 0));
            LinearLayout mid = u.vbox();
            mid.addView(u.tv(I18n.t(Profiles.NAMES[i]), 15, u.text, true));
            mid.addView(u.tv(I18n.t(Profiles.DESC[i]), 11, u.muted, false), u.lpm(-2, -2, 0, 2, 0, 0));
            card.addView(mid, u.lp(0, -2, 1f));
            final boolean needSave = id.equals("saya") && !Profiles.hasCustom(s);
            TextView b = u.button(I18n.t(on ? "Matikan" : needSave ? "Belum ada" : "Aktifkan"), !on && !needSave);
            b.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
            b.setTextSize(12);
            b.setOnClickListener(v -> {
                if (on) Profiles.deactivate(s);
                else if (needSave) I18n.makeText(c, I18n.t("Simpan dulu lewat tombol di bawah."), android.widget.Toast.LENGTH_SHORT).show();
                else Profiles.activate(s, id, true);
                refresh.run();
            });
            card.addView(b, u.lpm(-2, -2, 8, 0, 0, 0));
            col.addView(card, u.lpm(-1, -2, 0, 0, 0, 8));
        }
        if (ai >= 0 && s.getb("prof_manual", false) && s.getb("prof_auto", false)) {
            TextView back = u.button(I18n.t("Kembali ke otomatis"), false);
            back.setOnClickListener(v -> {
                Profiles.deactivate(s);
                Profiles.evaluate(c, s);
                refresh.run();
            });
            col.addView(back, u.lpm(-2, -2, 0, 0, 0, 8));
        }

        // izin Jangan Ganggu
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && !nm.isNotificationPolicyAccessGranted()) {
            col.addView(u.tv(I18n.t("Profil Fokus butuh izin Jangan Ganggu. Tanpa izin, profil tetap jalan tetapi Jangan Ganggu tidak menyala."), 11, u.muted, false), u.lpm(-1, -2, 2, 4, 0, 6));
            TextView perm = u.button(I18n.t("Beri izin Jangan Ganggu"), false);
            perm.setOnClickListener(v -> {
                try {
                    Intent i = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                } catch (Exception ignored) { }
            });
            col.addView(perm, u.lpm(-2, -2, 0, 0, 0, 8));
        }

        // otomatis
        col.addView(u.sec(I18n.t("Otomatis")));
        col.addView(u.toggle(I18n.t("Profil otomatis"), I18n.t("Berpindah sendiri sesuai jam, baterai, dan charger saat AQXO dipakai"), s.getb("prof_auto", false), b -> {
            s.putb("prof_auto", b);
            if (b) Profiles.evaluate(c, s);
            refresh.run();
        }), u.lpm(-1, -2, 0, 0, 0, 0));
        if (s.getb("prof_auto", false)) {
            col.addView(u.toggle(I18n.t("Malam sesuai jam"), I18n.t("Profil Malam menyala pada jam yang dipilih"), s.getb("prof_malam_on", true), b -> {
                s.putb("prof_malam_on", b);
                Profiles.evaluate(c, s);
            }), u.lpm(-1, -2, 0, 6, 0, 0));
            col.addView(u.tv(I18n.t("Mulai"), 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 6, 0, 2));
            final int[] from = {19, 20, 21, 22, 23};
            col.addView(u.chips(new String[]{"19.00", "20.00", "21.00", "22.00", "23.00"}, idx(from, s.geti("prof_malam_from", 21)), i -> {
                s.puti("prof_malam_from", from[i]);
                Profiles.evaluate(c, s);
            }));
            col.addView(u.tv(I18n.t("Selesai"), 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 6, 0, 2));
            final int[] to = {4, 5, 6, 7};
            col.addView(u.chips(new String[]{"04.00", "05.00", "06.00", "07.00"}, idx(to, s.geti("prof_malam_to", 5)), i -> {
                s.puti("prof_malam_to", to[i]);
                Profiles.evaluate(c, s);
            }));
            col.addView(u.toggle(I18n.t("Hemat saat baterai rendah"), I18n.t("Profil Hemat menyala bila baterai di bawah batas dan charger tidak dicolok"), s.getb("prof_hemat_on", true), b -> {
                s.putb("prof_hemat_on", b);
                Profiles.evaluate(c, s);
            }), u.lpm(-1, -2, 0, 10, 0, 0));
            col.addView(u.tv(I18n.t("Batas baterai"), 12, 0xCCFFFFFF, false), u.lpm(-2, -2, 2, 6, 0, 2));
            final int[] thr = {15, 20, 30};
            col.addView(u.chips(new String[]{"15%", "20%", "30%"}, idx(thr, s.geti("prof_hemat_thr", 20)), i -> {
                s.puti("prof_hemat_thr", thr[i]);
                Profiles.evaluate(c, s);
            }));
            col.addView(u.toggle(I18n.t("Santai saat dicas"), I18n.t("Profil Santai menyala selama charger dicolok"), s.getb("prof_santai_on", true), b -> {
                s.putb("prof_santai_on", b);
                Profiles.evaluate(c, s);
            }), u.lpm(-1, -2, 0, 10, 0, 0));
            col.addView(u.tv(I18n.t("Urutan prioritas: Hemat, Malam, lalu Santai. Profil yang kamu nyalakan sendiri tidak diganggu otomatis."), 11, u.muted, false), u.lpm(-1, -2, 2, 8, 0, 0));
        }

        // profil Saya
        col.addView(u.sec(I18n.t("Profil Saya")));
        col.addView(u.tv(I18n.t("Atur dulu tampilanmu (kecerahan, efek, partikel, animasi), lalu simpan di sini. Hanya bisa disimpan saat tidak ada profil yang menyala."), 11, u.muted, false), u.lpm(-1, -2, 2, 0, 0, 6));
        TextView save = u.button(I18n.t("Simpan pengaturan sekarang"), false);
        save.setOnClickListener(v -> {
            boolean ok = Profiles.saveCustom(s);
            I18n.makeText(c, I18n.t(ok ? "Tersimpan sebagai profil Saya." : "Matikan profil yang menyala dulu."), android.widget.Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        col.addView(save, u.lpm(-2, -2, 0, 0, 0, 8));
        col.addView(u.tv(I18n.t("Pemicu otomatis bekerja saat AQXO dibuka atau sedang dipakai. Perpindahan tepat waktu saat AQXO tertutup tidak dijamin, karena Android membatasi aplikasi di latar belakang."), 11, u.muted, false), u.lpm(-1, -2, 2, 4, 0, 8));
        return col;
    }

    private static int idx(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }
}
