package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Asisten karakter: ngobrol dan memberi perintah (buka game/halaman, ganti tema, gaya desktop, dll).
 * Bukan AI online: perintah dipahami lewat kata kunci, berjalan di perangkat tanpa internet.
 */
final class AssistantPanel extends FrameLayout {
    interface Host {
        List<GameInfo> games();
        void launch(GameInfo g);
        void open(int page);
        void settings();
        void quick();
        void random();
        boolean dnd();
        void setDnd(boolean on);
        String[] themeNames();
        void setTheme(int i);
        int[] accents();
        void setAccent(int c);
        void rebuild();
        void tick();
    }

    private final Ui u;
    private final Store store;
    private final Host host;
    private final LinearLayout log;
    private final ScrollView logScroll;
    private final Avatar chv;
    private final EditText input;
    private final android.os.Handler hd = new android.os.Handler();

    AssistantPanel(Context c, Ui ui, Store store, Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        setBackgroundColor(0xF2080A10);
        setClickable(true);

        LinearLayout root = ui.hbox();
        addView(root, new LayoutParams(-1, -1));

        // kiri: karakter
        LinearLayout left = ui.vbox();
        left.setGravity(Gravity.CENTER);
        left.setPadding(ui.dp(14), ui.dp(10), ui.dp(6), ui.dp(10));
        TextView back = ui.tv("‹  Kembali", 13, ui.text, true);
        back.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
        back.setOnClickListener(v -> dismiss());
        left.addView(back, ui.lpm(-2, -2, 0, 0, 0, 6));
        chv = AvatarFactory.make(c, store, ui.accent);
        chv.setOnTapListener(() -> host.tick());
        chv.setOnLongListener(null);
        int[] csz = chv.size(ui.dp(chv instanceof EmotionView ? 72 : 110));
        left.addView(chv.view(), new LinearLayout.LayoutParams(csz[0], csz[1]));
        left.addView(ui.tv(store.gets("charName", "Nova"), 14, ui.text, true), ui.lpm(-2, -2, 0, 4, 0, 0));
        left.addView(ui.tv("Asisten lokal (offline)", 10, ui.muted, false));
        root.addView(left, new LinearLayout.LayoutParams(ui.dp(150), -1));

        // kanan: percakapan
        LinearLayout right = ui.vbox();
        right.setPadding(ui.dp(6), ui.dp(10), ui.dp(16), ui.dp(10));
        logScroll = new ScrollView(c);
        logScroll.setVerticalScrollBarEnabled(false);
        log = ui.vbox();
        logScroll.addView(log);
        right.addView(logScroll, ui.lp(-1, 0, 1f));

        HorizontalScrollView chipsH = new HorizontalScrollView(c);
        chipsH.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = ui.hbox();
        String[] cs = {"Bantuan", "Acak game", "Game terakhir", "Buka Pustaka", "Ganti tema", "Baterai", "Mode handheld", "Gaya Ubuntu"};
        for (final String s : cs) {
            TextView t = ui.tv(s, 11, ui.text, false);
            t.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
            t.setBackground(ui.rr(0x22FFFFFF, 14));
            t.setOnClickListener(v -> send(s));
            ui.press(t);
            chips.addView(t, ui.lpm(-2, -2, 0, 0, 6, 0));
        }
        chipsH.addView(chips);
        right.addView(chipsH, ui.lpm(-1, -2, 0, 6, 0, 6));

        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(c);
        input.setHint("Tanya atau beri perintah…");
        input.setHintTextColor(ui.muted);
        input.setTextColor(ui.text);
        input.setTextSize(13);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(ui.dp(14), ui.dp(7), ui.dp(14), ui.dp(7));
        input.setBackground(ui.rr(0x22FFFFFF, 18));
        input.setOnEditorActionListener((v, a, e) -> { send(input.getText().toString()); return true; });
        row.addView(input, ui.lp(0, -2, 1f));
        TextView go = ui.tv("Kirim", 12, 0xFF05060A, true);
        go.setGravity(Gravity.CENTER);
        go.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        go.setBackground(ui.rr(ui.accent, 18));
        go.setOnClickListener(v -> send(input.getText().toString()));
        ui.press(go);
        row.addView(go, ui.lpm(-2, -2, 6, 0, 0, 0));
        right.addView(row);
        root.addView(right, ui.lp(0, -1, 1f));

        bot("Halo! Aku " + store.gets("charName", "Nova") + ", asisten offline. Aku bisa buka game dan halaman, ganti tema atau gaya desktop, dan jawab soal baterai atau game terakhirmu. Ketik \"bantuan\" untuk daftar perintah.");
        setAlpha(0f);
        animate().alpha(1f).setDuration(200).start();
    }

    void dismiss() {
        hd.removeCallbacksAndMessages(null);
        animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    // ---------------------------------------------------------------- obrolan

    private void bubble(String s, boolean me) {
        TextView t = u.tv(s, 12, me ? 0xFF05060A : u.text, false);
        t.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        t.setMaxWidth(u.dp(340));
        t.setBackground(u.rr(me ? u.accent : 0x26FFFFFF, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = me ? Gravity.END : Gravity.START;
        lp.bottomMargin = u.dp(6);
        log.addView(t, lp);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void bot(String s) {
        bubble(s, false);
        chv.setTalking(true);
        chv.bounce();
        hd.removeCallbacksAndMessages(null);
        hd.postDelayed(() -> chv.setTalking(false), Math.min(4000, 800 + s.length() * 25L));
    }

    private void send(String q) {
        q = q.trim();
        if (q.isEmpty()) return;
        input.setText("");
        host.tick();
        bubble(q, true);
        String eu = EmotionEngine.fromText(q);
        if (eu != null) chv.emote(eu);
        String r = reply(q);
        if (r != null) {
            String er = EmotionEngine.fromText(r);
            if (er != null && eu == null) chv.emote(er);
            bot(r);
            return;
        }
        bot("Aku belum paham perintah itu. Ketik \"bantuan\" untuk daftar perintah. Untuk ngobrol bebas, ketuk karakter Miru.");
    }

    // ---------------------------------------------------------------- pemahaman perintah

    private static boolean has(String q, String... ks) {
        for (String k : ks) if (q.contains(k)) return true;
        return false;
    }

    private GameInfo findGame(String q) {
        GameInfo best = null;
        int bl = 0;
        for (GameInfo g : host.games()) {
            String l = g.label.toLowerCase(Locale.ROOT);
            if (q.contains(l) && l.length() > bl) { best = g; bl = l.length(); }
        }
        if (best != null) return best;
        for (String w : q.split("\\s+")) {
            if (w.length() < 3) continue;
            for (GameInfo g : host.games()) if (g.label.toLowerCase(Locale.ROOT).contains(w) && !isCmdWord(w)) return g;
        }
        return null;
    }

    private static boolean isCmdWord(String w) {
        return has(" buka jalankan mulai main game ke ", " " + w + " ") || w.equals("game");
    }

    private void later(final Runnable r) { hd.postDelayed(r, 700); }

    private String reply(String raw) {
        final String q = raw.toLowerCase(Locale.ROOT).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        String nm = store.gets("charName", "Nova");

        if (has(q, "bantuan", "help", "bisa apa", "perintah")) {
            return "Coba:\n• buka <nama game>\n• buka pustaka / statistik / fokus / studio / album / pengaturan\n• acak game, game terakhir, berapa game\n• ganti tema, tema <nama>, ganti warna\n• mode handheld / gamepad / jelajah\n• desktop, gaya windows / mac / ubuntu / chromebook / klasik\n• jangan ganggu nyala / mati\n• baterai, jam\n• nama kamu <nama baru>";
        }
        if (has(q, "ganti nama", "namamu", "nama kamu", "panggil kamu")) {
            String n = raw.replaceAll("(?i).*(jadi|namamu|nama kamu|panggil kamu)\\s*", "").trim();
            if (n.length() >= 1 && n.length() <= 14 && !n.equalsIgnoreCase(raw.trim())) {
                store.puts("charName", n);
                return "Oke, mulai sekarang panggil aku " + n + ".";
            }
            return "Aku " + nm + ". Mau ganti? Ketik: nama kamu Bolt.";
        }
        if (has(q, "baterai", "battery", "daya")) {
            Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi == null) return "Aku tidak bisa membaca baterai sekarang.";
            int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            return "Baterai " + (lv * 100 / Math.max(1, sc)) + "%" + (chg ? ", sedang mengisi daya." : ".");
        }
        if (has(q, "jam berapa", "jam ", "waktu", "tanggal", "hari ini")) {
            return new SimpleDateFormat("EEEE, d MMMM yyyy 'pukul' HH.mm", new Locale("id", "ID")).format(new Date()) + ".";
        }
        if (has(q, "terakhir")) {
            List<GameInfo> g = new ArrayList<>(host.games());
            Collections.sort(g, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
            if (g.isEmpty() || store.lastPlayed(g.get(0).pkg) <= 0) return "Belum ada riwayat main.";
            return "Terakhir kamu main " + g.get(0).label + " " + Fmt.ago(store.lastPlayed(g.get(0).pkg)) + ". Mau lanjut? Ketik: buka " + g.get(0).label.toLowerCase(Locale.ROOT) + ".";
        }
        if (has(q, "berapa game", "jumlah game")) {
            return "Ada " + host.games().size() + " game di perpustakaanmu.";
        }
        if (has(q, "acak", "pilihkan", "random", "bingung main")) {
            later(host::random);
            return "Oke, kupilihkan satu…";
        }
        if (has(q, "jangan ganggu", "dnd")) {
            boolean on = !has(q, "mati", "matikan", "off", "nonaktif");
            later(() -> host.setDnd(on));
            return on ? "Mode jangan ganggu kunyalakan (butuh izin dari sistem)." : "Mode jangan ganggu kumatikan.";
        }
        // gaya desktop
        String[] stn = {"windows", "mac", "ubuntu", "chromebook", "klasik"};
        for (int i = 0; i < stn.length; i++) {
            if (q.contains(stn[i]) || (i == 3 && q.contains("chrome"))) {
                final int k = i;
                store.setDesign(2);
                store.puti("osStyle", k);
                later(host::rebuild);
                return "Beralih ke desktop gaya " + DesktopV3.STYLES[k] + ".";
            }
        }
        if (has(q, "desktop", "mode pc", "komputer")) {
            store.setDesign(2);
            later(host::rebuild);
            return "Masuk ke mode Desktop PC.";
        }
        if (has(q, "tema v1", "tampilan lama")) {
            store.setDesign(0);
            later(host::rebuild);
            return "Kembali ke Tema v1.";
        }
        if (has(q, "desain baru", "tampilan v2", "tampilan baru", "beranda baru")) {
            store.setDesign(1);
            later(host::rebuild);
            return "Pakai desain baru (v2).";
        }
        if (has(q, "handheld")) return screen(1, "Handheld");
        if (has(q, "gamepad")) return screen(2, "Gamepad");
        if (has(q, "jelajah")) return screen(0, "Jelajah");
        // tema & warna
        String[] tn = host.themeNames();
        for (int i = 0; i < tn.length; i++) {
            if (q.contains(tn[i].toLowerCase(Locale.ROOT)) && has(q, "tema", "ganti", "pakai")) {
                final int k = i;
                later(() -> host.setTheme(k));
                return "Tema " + tn[i] + " dipasang.";
            }
        }
        if (has(q, "daftar tema", "tema apa")) {
            return "Tema yang ada: " + TextUtils.join(", ", tn) + ".";
        }
        if (has(q, "ganti tema", "tema lain")) {
            final int k = (int) (Math.random() * tn.length);
            later(() -> host.setTheme(k));
            return "Kucoba tema " + tn[k] + ".";
        }
        if (has(q, "ganti warna", "warna aksen", "warna lain")) {
            int[] ac = host.accents();
            if (ac.length == 0) return "Belum ada pilihan warna.";
            final int c = ac[(int) (Math.random() * ac.length)];
            later(() -> host.setAccent(c));
            return "Warna aksen kuganti.";
        }
        // halaman
        String[] pn = {"pustaka", "statistik", "fokus", "studio", "album"};
        int[] pg = {1, 2, 3, 4, 5};
        for (int i = 0; i < pn.length; i++) {
            if (q.contains(pn[i])) {
                final int p = pg[i];
                later(() -> { dismiss(); host.open(p); });
                return "Membuka " + pn[i] + ".";
            }
        }
        if (has(q, "pengaturan", "setelan", "setting")) {
            later(() -> { dismiss(); host.settings(); });
            return "Membuka pengaturan.";
        }
        if (has(q, "menu cepat", "quick")) {
            later(() -> { dismiss(); host.quick(); });
            return "Membuka menu cepat.";
        }
        if (has(q, "halo", "hai", "hi ", "selamat", "pagi", "siang", "sore", "malam")) {
            return "Halo! Aku " + nm + ". Mau main apa hari ini?";
        }
        if (has(q, "terima kasih", "makasih", "thanks")) return "Sama-sama!";
        // buka game
        if (has(q, "buka", "main", "jalankan", "mulai", "putar")) {
            final GameInfo g = findGame(q);
            if (g != null) {
                later(() -> { dismiss(); host.launch(g); });
                return "Menjalankan " + g.label + ".";
            }
            return "Aku tidak menemukan game itu. Coba tulis sebagian namanya.";
        }
        GameInfo g = findGame(q);
        if (g != null) return "Maksudmu " + g.label + "? Ketik: buka " + g.label.toLowerCase(Locale.ROOT) + ".";
        return null;
    }

    private String screen(int mode, String name) {
        store.setScreenMode(mode);
        later(host::rebuild);
        return "Mode layar " + name + ".";
    }
}
