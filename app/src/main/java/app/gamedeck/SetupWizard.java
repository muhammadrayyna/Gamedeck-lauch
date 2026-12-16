package app.gamedeck;

import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** panduan awal: tampil sekali saat pertama dibuka. Semua izin bersifat pilihan. */
final class SetupWizard extends FrameLayout {
    interface Done { void finished(); }

    private static final int STEPS = 8;
    private android.widget.EditText nameEt;
    private final Ui u;
    private final Store store;
    private final Done done;
    private final Sfx sfx;
    private int step = 0;
    private final LinearLayout body;
    private final LinearLayout dots;
    private final TextView back, next, skip;

    SetupWizard(Context c, Ui ui, Store store, Sfx sfx, Done done) {
        super(c);
        this.u = ui;
        this.store = store;
        this.sfx = sfx;
        this.done = done;
        setBackgroundColor(ui.bg);
        setClickable(true);
        LinearLayout root = ui.vbox();
        root.setPadding(ui.dp(36), ui.dp(22), ui.dp(36), ui.dp(18));
        addView(root, new LayoutParams(-1, -1));

        dots = ui.hbox();
        dots.setGravity(Gravity.CENTER);
        root.addView(dots, ui.lpm(-1, -2, 0, 0, 0, 10));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        body = ui.vbox();
        sv.addView(body);
        root.addView(sv, ui.lp(-1, 0, 1f));

        LinearLayout bar = ui.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        back = ui.button("Kembali", false);
        skip = ui.tv("Lewati", 13, ui.muted, true);
        skip.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        next = ui.button("Lanjut", true);
        bar.addView(back);
        bar.addView(new View(c), ui.lp(0, 1, 1f));
        bar.addView(skip);
        bar.addView(next);
        root.addView(bar, ui.lpm(-1, -2, 0, 8, 0, 0));

        back.setOnClickListener(v -> go(step - 1));
        next.setOnClickListener(v -> {
            if (step == 1) {
                String n = NameGate.clean(nameEt == null ? "" : nameEt.getText().toString());
                if (n == null) {
                    android.widget.Toast.makeText(getContext(), "Isi username 2 sampai 16 karakter (huruf, angka, spasi).", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                store.puts("userName", n);
            }
            if (step >= STEPS - 1) finish();
            else go(step + 1);
        });
        skip.setOnClickListener(v -> go(step + 1));
        render();
    }

    private void go(int s) {
        if (s < 0 || s >= STEPS) return;
        step = s;
        sfx.play(s == STEPS - 1 ? "ok" : "tick");
        render();
    }

    private void finish() {
        store.setSetupDone(true);
        animate().alpha(0f).setDuration(260).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
            done.finished();
        }).start();
    }

    private boolean usageOk() {
        Context c = getContext();
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    private boolean dndOk() {
        NotificationManager nm = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        return nm.isNotificationPolicyAccessGranted();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        render(); // segarkan status izin setelah kembali dari Pengaturan sistem
    }

    private void head(String glyph, String title, String sub) {
        TextView g = u.tv(glyph, 40, u.accent, true);
        body.addView(g, u.lpm(-2, -2, 0, 4, 0, 4));
        body.addView(u.tv(title, 24, u.text, true), u.lpm(-2, -2, 0, 0, 0, 6));
        body.addView(u.tv(sub, 13, u.muted, false), u.lpm(-1, -2, 0, 0, 0, 14));
    }

    private void permRow(String title, String sub, boolean ok, final Runnable open) {
        LinearLayout r = u.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
        r.setBackground(u.rr(u.panel, 14));
        LinearLayout tx = u.vbox();
        tx.addView(u.tv(title, 14, u.text, true));
        tx.addView(u.tv(sub, 11, u.muted, false));
        r.addView(tx, u.lp(0, -2, 1f));
        TextView b = u.button(ok ? "Aktif ✓" : "Buka", !ok);
        b.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8));
        if (!ok) b.setOnClickListener(v -> {
            try { open.run(); } catch (Exception e) { /* perangkat tanpa layar ini */ }
        });
        r.addView(b);
        body.addView(r, u.lpm(-1, -2, 0, 0, 0, 10));
    }

    private void render() {
        body.removeAllViews();
        dots.removeAllViews();
        for (int i = 0; i < STEPS; i++) {
            View d = new View(getContext());
            d.setBackground(u.rr(i == step ? u.accent : 0x33FFFFFF, 4));
            dots.addView(d, u.lpm(u.dp(i == step ? 26 : 8), u.dp(8), 0, 0, 6, 0));
        }
        back.setVisibility(step == 0 ? View.INVISIBLE : View.VISIBLE);
        skip.setVisibility(step == 2 ? View.VISIBLE : View.GONE);
        next.setText(step == STEPS - 1 ? "Mulai" : "Lanjut");

        switch (step) {
            case 0:
                head("◈", "Selamat datang di AQXO", "Peluncur game pribadimu. Atur tampilan, rak game, dan menu sesuai gayamu. Panduan singkat ini hanya sekali.");
                body.addView(u.tv("• Tanpa root dan tanpa aplikasi tambahan\n• Semua pengaturan tersimpan di perangkat ini\n• Bisa diubah kapan saja di Pengaturan", 13, u.text, false));
                break;
            case 1: {
                head("\u263A", "Buat username", "Ini identitasmu di AQXO. Miru dan layar desktop akan memanggilmu dengan nama ini. Bisa diganti lagi di Pengaturan.");
                if (nameEt == null) nameEt = NameGate.field(getContext(), u, NameGate.get(store));
                if (nameEt.getParent() instanceof ViewGroup) ((ViewGroup) nameEt.getParent()).removeView(nameEt);
                body.addView(nameEt, new LinearLayout.LayoutParams(u.dp(300), -2));
                body.addView(u.tv("2 sampai 16 karakter: huruf, angka, spasi, titik, atau strip.", 11, u.muted, false), u.lpm(-2, -2, 4, 8, 0, 0));
                break;
            }
            case 2:
                head("◉", "Izin (pilihan)", "Dipakai untuk statistik dan mode jangan ganggu. Boleh dilewati.");
                permRow("Akses penggunaan", "Untuk menampilkan waktu main di Statistik", usageOk(),
                        () -> getContext().startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
                permRow("Jangan ganggu", "Untuk membisukan notifikasi saat Fokus", dndOk(),
                        () -> getContext().startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
                break;
            case 3:
                head("◐", "Efek kaca", "Panel dan bar semi-transparan seperti kaca buram.");
                body.addView(choiceRow("◐", "Kaca hidup", "Tampilan lebih modern", store.glass(), true));
                body.addView(choiceRow("▣", "Kaca mati", "Panel solid, paling ringan", !store.glass(), false));
                break;
            case 4:
                head("▤", "Datamu tetap di sini", "Daftar game, nama, sampul, dan pengaturan hanya disimpan di perangkat. Tidak ada akun dan tidak ada yang dikirim keluar.");
                body.addView(u.tv("Kamu bisa menghapus semuanya dengan membersihkan data aplikasi dari Pengaturan sistem.", 12, u.muted, false));
                break;
            case 5:
                head("\u2665", "Kenalan dengan Miru", "Miru adalah pendampingmu. Dia muncul sendiri dari samping atau bawah layar saat HP panas, baterai tipis, atau ada pengingat. Ketik apa saja di chat Miru untuk mengatur app.");
                body.addView(u.toggle("Miru muncul sebagai bubble", "Bisa dimatikan kapan saja", store.getb("popOn", true), b -> store.putb("popOn", b)), u.lpm(-1, -2, 0, 4, 0, 0));
                break;
            case 6:
                head("▭", "Mode layar", "Pilih tata letak utama. Bisa diganti lagi lewat menu.");
                String[] mn = {"Jelajah", "Handheld", "Gamepad"};
                String[] ms = {"Beranda berkartu: game terakhir, statistik, pintasan", "Judul besar dan tombol Mulai, seperti konsol genggam", "Navigasi bergaya kontroler, fokus ke tombol"};
                for (int i = 0; i < 3; i++) body.addView(modeRow(i, mn[i], ms[i]));
                break;
            default:
                head("✓", "Siap, " + NameGate.get(store) + "!", "Pengaturanmu tersimpan. Semua tampilan bisa diubah di menu Studio.");
                break;
        }
    }

    private View choiceRow(String g, String t, String s, boolean on, final boolean val) {
        LinearLayout r = u.choice(g, t, s, on);
        r.setOnClickListener(v -> { store.setGlass(val); render(); });
        LinearLayout.LayoutParams p = u.lpm(-1, -2, 0, 0, 0, 10);
        r.setLayoutParams(p);
        return r;
    }

    private View charRow(final int i, String t) {
        LinearLayout r = u.choice("\u263A", t, null, store.geti("charKind", 0) == i);
        r.setOnClickListener(v -> { store.puti("charKind", i); store.puts("charName", new String[]{"Nova", "Kiko", "Bolt", "Pudding"}[i]); render(); });
        r.setLayoutParams(u.lpm(-1, -2, 0, 0, 0, 10));
        return r;
    }

    private View modeRow(final int i, String t, String s) {
        LinearLayout r = u.choice("▭", t, s, store.screenMode() == i);
        r.setOnClickListener(v -> { store.setScreenMode(i); render(); });
        r.setLayoutParams(u.lpm(-1, -2, 0, 0, 0, 10));
        return r;
    }
}
