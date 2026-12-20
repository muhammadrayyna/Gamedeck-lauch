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

    private static final int STEPS = 7;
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
                    I18n.makeText(getContext(), "Isi username 2 sampai 16 karakter (huruf, angka, spasi).", android.widget.Toast.LENGTH_SHORT).show();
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

    /** ikon gambar sendiri: layar monitor (kind 0) atau controller (kind 1) */
    private static final class ModeIcon extends View {
        private final int kind, color;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        ModeIcon(Context c, int kind, int color) { super(c); this.kind = kind; this.color = color; }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight();
            p.setColor(color);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.055f);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            if (kind == 0) {
                cv.drawRoundRect(new android.graphics.RectF(w * .10f, h * .14f, w * .90f, h * .66f), w * .07f, w * .07f, p);
                cv.drawLine(w * .50f, h * .66f, w * .50f, h * .82f, p);
                cv.drawLine(w * .30f, h * .84f, w * .70f, h * .84f, p);
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setAlpha(60);
                cv.drawRoundRect(new android.graphics.RectF(w * .16f, h * .20f, w * .84f, h * .60f), w * .04f, w * .04f, p);
            } else {
                android.graphics.Path b = new android.graphics.Path();
                b.moveTo(w * .22f, h * .26f);
                b.lineTo(w * .78f, h * .26f);
                b.cubicTo(w * .93f, h * .26f, w * .97f, h * .62f, w * .90f, h * .76f);
                b.cubicTo(w * .85f, h * .86f, w * .74f, h * .82f, w * .68f, h * .70f);
                b.lineTo(w * .32f, h * .70f);
                b.cubicTo(w * .26f, h * .82f, w * .15f, h * .86f, w * .10f, h * .76f);
                b.cubicTo(w * .03f, h * .62f, w * .07f, h * .26f, w * .22f, h * .26f);
                b.close();
                cv.drawPath(b, p);
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setAlpha(255);
                // d-pad kiri
                cv.drawRect(w * .24f, h * .42f, w * .38f, h * .48f, p);
                cv.drawRect(w * .28f, h * .37f, w * .34f, h * .53f, p);
                // tombol kanan
                cv.drawCircle(w * .68f, h * .39f, w * .028f, p);
                cv.drawCircle(w * .68f, h * .53f, w * .028f, p);
                cv.drawCircle(w * .61f, h * .46f, w * .028f, p);
                cv.drawCircle(w * .75f, h * .46f, w * .028f, p);
            }
        }
    }

    private View modeCard(final int mode, String title, String desc, boolean sel) {
        LinearLayout c = u.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(u.dp(14), u.dp(14), u.dp(14), u.dp(14));
        android.graphics.drawable.GradientDrawable g = u.rr(sel ? ((u.accent & 0xFFFFFF) | 0x2A000000) : u.panel, 18);
        g.setStroke(u.dp(sel ? 2 : 1), sel ? u.accent : 0x22FFFFFF);
        c.setBackground(g);
        c.addView(new ModeIcon(getContext(), mode, sel ? u.accent : u.text), new LinearLayout.LayoutParams(u.dp(72), u.dp(72)));
        c.addView(u.tv(title + (sel ? "  \u2713" : ""), 17, u.text, true), u.lpm(-2, -2, 0, 6, 0, 4));
        TextView d = u.tv(desc, 12, u.muted, false);
        d.setGravity(Gravity.CENTER);
        d.setLineSpacing(0f, 1.15f);
        c.addView(d, u.lpm(-1, -2, 0, 0, 0, 0));
        c.setOnClickListener(v -> { store.puti("startMode", mode); sfx.play("tick"); render(); });
        u.press(c);
        return c;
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
        skip.setVisibility(step == 3 ? View.VISIBLE : View.GONE);
        next.setText(step == STEPS - 1 ? "Mulai" : "Lanjut");

        switch (step) {
            case 0:
                body.addView(u.chips(new String[]{"Indonesia", "English"}, I18n.isEn() ? 1 : 0, i -> {
                    store.puts("lang", i == 1 ? "en" : "id");
                    I18n.setPref(store.gets("lang", ""));
                    render();
                }), u.lpm(-1, -2, 0, 0, 0, 10));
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
            case 2: {
                head("\u25A3", "Pilih mode", "Pilih tampilan utama AQXO. Hanya satu mode yang berjalan, dan bisa diganti kapan saja di Pengaturan.");
                final int cur = store.geti("startMode", 0);
                LinearLayout row = u.hbox();
                row.addView(modeCard(0, "Desktop", "Tampilan seperti komputer: ikon di layar, bilah menu, dan halaman aplikasi. Pilih gaya Windows, Mac, Ubuntu, Chromebook, atau Klasik.", cur == 0), u.lp(0, -2, 1f));
                LinearLayout.LayoutParams l2 = u.lp(0, -2, 1f);
                l2.leftMargin = u.dp(12);
                row.addView(modeCard(1, "Konsol", "Tampilan layar penuh ala konsol game: rak game, banner besar, warna tema, dan pencapaian. Nyaman dengan sentuhan maupun gamepad.", cur == 1), l2);
                body.addView(row, u.lpm(-1, -2, 0, 0, 0, 0));
                break;
            }
            case 3:
                head("◉", "Izin (pilihan)", "Dipakai untuk statistik dan mode jangan ganggu. Boleh dilewati.");
                permRow("Akses penggunaan", "Untuk menampilkan waktu main di Statistik", usageOk(),
                        () -> getContext().startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
                permRow("Jangan ganggu", "Untuk membisukan notifikasi saat Fokus", dndOk(),
                        () -> getContext().startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
                break;
            case 4:
                head("▤", "Datamu tetap di sini", "Daftar game, nama, sampul, dan pengaturan hanya disimpan di perangkat. Tidak ada akun dan tidak ada yang dikirim keluar.");
                body.addView(u.tv("Kamu bisa menghapus semuanya dengan membersihkan data aplikasi dari Pengaturan sistem.", 12, u.muted, false));
                break;
            case 5:
                head("\u2665", "Kenalan dengan Miru", "Miru adalah pendampingmu. Dia muncul sendiri dari samping atau bawah layar saat HP panas, baterai tipis, atau ada pengingat. Ketik apa saja di chat Miru untuk mengatur app.");
                body.addView(u.toggle("Miru muncul sebagai bubble", "Bisa dimatikan kapan saja", store.getb("popOn", true), b -> store.putb("popOn", b)), u.lpm(-1, -2, 0, 4, 0, 0));
                break;
            default:
                head("✓", "Siap, " + NameGate.get(store) + "!", "Pengaturanmu tersimpan. Semua tampilan bisa diubah di menu Studio.");
                break;
        }
    }
}
