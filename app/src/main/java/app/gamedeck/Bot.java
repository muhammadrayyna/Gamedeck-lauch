package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Bot chat Miru: memahami perintah lewat kata kunci dan mengatur pengaturan app secara otomatis.
 * Berjalan sepenuhnya di perangkat, tanpa internet dan tanpa AI online.
 * Pengaturan tampilan ditulis ke tema yang sedang aktif (tiap tema punya pengaturan sendiri).
 */
final class Bot {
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
        void popupTest();
        void tool(int kind);
        void addApps();
        void remind(int minutes, String text);
    }

    /** menutup ruang obrolan sebelum membuka halaman lain */
    interface Closer { void run(Runnable after); }

    private final Context ctx;
    private final Store store;
    private final Host host;
    private final android.os.Handler hd = new android.os.Handler();
    private final Closer closer;
    private final java.util.Random rnd = new java.util.Random();
    private int guess = 0, tries = 0;

    private static final String[] JOKES = {
            "Kenapa laptop nggak pernah kedinginan? Karena banyak Windows-nya.",
            "Game apa yang paling sabar? Loading.",
            "Kenapa HP nggak bisa tidur? Karena banyak notifikasi.",
            "Hewan apa yang paling kuat? Semut, karena bisa angkat gula.",
            "Kenapa programmer suka gelap? Karena cahaya menarik bug.",
            "Apa yang selalu naik tapi nggak pernah turun? Umur."};
    private static final String[] TIPS = {
            "Tahan aku saat sedang muncul untuk membuka chat ini.",
            "Di Studio kamu bisa memasang foto atau video sebagai latar.",
            "Ketik \"ganti tema\" di sini untuk mengubah warna app.",
            "Ganti gaya Desktop (Windows, Mac, Ubuntu, Chromebook, klasik) di Pengaturan > Tampilan.",
            "Browser dan Berkas ada di desktop. Ketik \"browser\" atau \"berkas\" di sini juga bisa.",
            "Menu \u2261 di pojok atas punya pintasan cepat, termasuk Tambah aplikasi.",
            "Ketik \"ingatkan 10 menit istirahat\" dan aku akan muncul mengingatkanmu.",
            "Mode Fokus membisukan notifikasi saat main (butuh izin Jangan ganggu)."};

    private String cu() { String n = NameGate.get(store); return n.isEmpty() ? "" : ", " + n; }

    Bot(Context c, Store s, Host h, Closer closer) {
        this.ctx = c;
        this.store = s;
        this.host = h;
        this.closer = closer;
    }

    private static boolean has(String q, String... ks) {
        for (String k : ks) if (q.contains(k)) return true;
        return false;
    }

    private static boolean isOff(String q) {
        return has(q, "mati", "matikan", "off", "nonaktif", "tutup", "hilang", "sembunyi");
    }

    private void later(Runnable r) { hd.postDelayed(r, 600); }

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

    static final String HELP = "Aku bisa mengatur app untukmu. Coba ketik:\n"
            + "• buka <nama game>, acak game, game terakhir\n"
            + "• buka pustaka / statistik / fokus / studio / album / pengaturan\n"
            + "• ganti tema, tema <nama>, ganti warna\n"
            + "• desktop, gaya windows / mac / ubuntu / chromebook / klasik, desain baru\n"
            + "• mode handheld / gamepad / jelajah\n"
            + "• latar polos / warna / aurora, redupkan latar\n"
            + "• efek suara, partikel, efek kaca, gerak latar (nyala / mati)\n"
            + "• karakter nyala / mati / kiri / kanan / besar / kecil\n"
            + "• kartu poster / kotak / lebar, kartu besar / kecil\n"
            + "• ikon bulat / membulat / kotak\n"
            + "• jangan ganggu nyala / mati, baterai, jam\n"
            + "• muncul sekarang, muncul sering / jarang / mati\n"
            + "• browser, berkas, tambah aplikasi\n"
            + "Pengaturan tampilan berlaku untuk tema yang sedang dipakai.";

    /** null bila perintah tidak dikenal */
    String reply(String raw) {
        final String q = raw.toLowerCase(Locale.ROOT).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        String nm = store.gets("charName", "Miru");

        if (has(q, "bantuan", "help", "bisa apa", "perintah", "fitur")) return HELP;
        if (guess > 0 && q.matches("\\d{1,3}")) {
            int n = Integer.parseInt(q);
            tries++;
            if (n == guess) { int t = tries; guess = 0; return "Benar! Angkanya " + n + ", kamu butuh " + t + " tebakan. Hebat" + cu() + "!"; }
            if (tries >= 6) { int g = guess; guess = 0; return "Kesempatan habis. Angkanya " + g + ". Main lagi? Ketik: tebak angka."; }
            return (n < guess ? "Terlalu kecil." : "Terlalu besar.") + " Coba lagi (sisa " + (6 - tries) + " kesempatan).";
        }
        if (has(q, "tebak angka")) { guess = 1 + rnd.nextInt(20); tries = 0; return "Aku memikirkan angka 1 sampai 20. Tebak dalam 6 kali, ketik angkanya!"; }
        if (has(q, "ingatkan")) {
            java.util.regex.Matcher rm = java.util.regex.Pattern.compile("(?i)ingatkan(?: aku)?\\s+(\\d{1,3})\\s*(menit|jam)?\\s*(?:lagi)?\\s*(?:untuk|buat|tentang)?\\s*(.*)").matcher(raw.trim());
            if (rm.find()) {
                int n = Integer.parseInt(rm.group(1));
                if ("jam".equalsIgnoreCase(rm.group(2))) n *= 60;
                if (n < 1 || n > 720) return "Pengingat bisa diatur 1 menit sampai 12 jam.";
                String t = rm.group(3).trim();
                host.remind(n, t);
                return "Oke" + cu() + ". Aku ingatkan " + n + " menit lagi" + (t.isEmpty() ? "" : ": " + t) + ". (Berlaku selama QXO masih berjalan.)";
            }
            return "Ketik misalnya: ingatkan 10 menit istirahat.";
        }
        if (has(q, "lelucon", "bercanda", "jokes", "hibur", "lucu")) return JOKES[rnd.nextInt(JOKES.length)];
        if (has(q, "tips", "saran", "trik")) return "Tips: " + TIPS[rnd.nextInt(TIPS.length)];
        if (has(q, "tentang", "versi", "info app", "apa itu qxo", "qxo itu")) {
            String ver = "1.0";
            long code = 0;
            try {
                android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                ver = pi.versionName;
                code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            } catch (Exception ignored) { }
            return "QXO Launcher versi " + ver + " (build " + code + "). Peluncur game pribadi dengan rak game, Desktop PC, Studio, Browser dan Berkas bawaan, serta aku, Miru. Semua data tersimpan di perangkat ini; hanya Browser yang memakai internet.";
        }
        if (has(q, "kamu siapa", "siapa kamu", "siapa namamu")) return "Aku " + nm + ", pendamping di QXO. Aku bisa mengatur app, membuka game, mengingatkanmu, dan menemanimu ngobrol.";
        if (has(q, "apa kabar", "kabarmu")) return "Baik" + cu() + "! Terima kasih sudah bertanya. Kamu sendiri bagaimana?";
        if (has(q, "lagi apa")) return "Lagi menunggumu" + cu() + ". Mau main apa?";
        if (has(q, "bosan", "gabut")) {
            List<GameInfo> gl = host.games();
            if (!gl.isEmpty()) return "Coba " + gl.get(rnd.nextInt(gl.size())).label + "? Atau ketik: tebak angka, atau minta lelucon.";
            return "Coba ketik: tebak angka, atau minta lelucon.";
        }
        if (has(q, "capek", "lelah", "ngantuk", "stres", "pusing")) return "Istirahat dulu ya" + cu() + ". Minum air, regangkan badan. Mau kuingatkan? Ketik: ingatkan 15 menit main lagi.";
        if (has(q, "muncul", "popup", "pop up", "bubble")) {
            if (has(q, "tes", "coba", "sekarang", "demo")) {
                later(() -> closer.run(host::popupTest));
                return "Oke, lihat ya…";
            }
            if (has(q, "sering")) { store.puti("popFreq", 2); store.putb("popOn", true); return "Aku akan lebih sering muncul."; }
            if (has(q, "jarang")) { store.puti("popFreq", 0); store.putb("popOn", true); return "Aku akan jarang muncul."; }
            if (has(q, "normal", "biasa")) { store.puti("popFreq", 1); store.putb("popOn", true); return "Frekuensi muncul kukembalikan normal."; }
            boolean on = !isOff(q);
            store.putb("popOn", on);
            return on ? "Aku akan muncul lagi sebagai bubble saat ada yang perlu kusampaikan."
                    : "Oke, aku tidak akan muncul sendiri lagi. Panggil aku lewat chat kapan saja.";
        }
        if (has(q, "namaku siapa", "siapa aku", "siapa namaku", "nama saya siapa", "siapa saya")) {
            String n = NameGate.get(store);
            return n.isEmpty() ? "Aku belum tahu namamu. Ketik: panggil aku <nama>." : "Kamu " + n + ". Aku tidak akan lupa.";
        }
        java.util.regex.Matcher um = java.util.regex.Pattern.compile("(?i)(?:panggil aku|panggil saya|namaku adalah|namaku|nama saya|nama aku|ganti username(?: jadi| menjadi)?|ubah username(?: jadi| menjadi)?)\\s+(.+)$").matcher(raw.trim());
        if (um.find()) {
            String n = NameGate.clean(um.group(1));
            if (n == null) return "Namanya harus 2 sampai 16 karakter: huruf, angka, spasi, titik, atau strip.";
            store.puts("userName", n);
            return "Oke, mulai sekarang kupanggil kamu " + n + ".";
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
            Intent bi = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi == null) return "Aku tidak bisa membaca baterai sekarang.";
            int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            int temp = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10;
            return "Baterai " + (lv * 100 / Math.max(1, sc)) + "%" + (chg ? ", sedang mengisi daya" : "") + ", suhu " + temp + "°C.";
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
        if (has(q, "berapa game", "jumlah game")) return "Ada " + host.games().size() + " game di perpustakaanmu.";
        if (has(q, "acak", "pilihkan", "random", "bingung main")) {
            later(() -> closer.run(host::random));
            return "Oke, kupilihkan satu…";
        }
        if (has(q, "jangan ganggu", "dnd")) {
            final boolean on = !isOff(q);
            later(() -> host.setDnd(on));
            return on ? "Mode jangan ganggu kunyalakan (butuh izin dari sistem)." : "Mode jangan ganggu kumatikan.";
        }

        // ---- tema aplikasi
        String[] stn = {"windows", "mac", "ubuntu", "chromebook", "klasik"};
        for (int i = 0; i < stn.length; i++) {
            if (q.contains(stn[i]) || (i == 3 && q.contains("chrome"))) {
                store.setDesign(2);
                store.puti("osStyle", i);
                later(host::rebuild);
                return "Beralih ke desktop gaya " + DesktopV3.STYLES[i] + ".";
            }
        }
        if (has(q, "desktop", "mode pc", "komputer")) {
            store.setDesign(2);
            later(host::rebuild);
            return "Masuk ke mode Desktop PC.";
        }
        if (has(q, "desain baru", "tampilan v2", "tampilan baru", "beranda baru", "mode v2")) {
            store.setDesign(1);
            later(host::rebuild);
            return "Pakai desain baru (v2).";
        }
        if (has(q, "handheld")) return screen(1, "Handheld");
        if (has(q, "gamepad")) return screen(2, "Gamepad");
        if (has(q, "jelajah")) return screen(0, "Jelajah");

        // ---- warna dan tema
        String[] tn = host.themeNames();
        for (int i = 0; i < tn.length; i++) {
            if (q.contains(tn[i].toLowerCase(Locale.ROOT)) && has(q, "tema", "ganti", "pakai")) {
                final int k = i;
                later(() -> host.setTheme(k));
                return "Tema " + tn[i] + " dipasang.";
            }
        }
        if (has(q, "daftar tema", "tema apa")) return "Tema yang ada: " + TextUtils.join(", ", tn) + ".";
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

        // ---- pengaturan Studio dan tampilan (tema aktif)
        if (has(q, "latar", "wallpaper", "background")) {
            if (has(q, "redup", "gelap")) { store.setDim(55); return applied("Latar kuredupkan."); }
            if (has(q, "terang")) { store.setDim(10); return applied("Latar kuterangkan."); }
            if (has(q, "polos")) { store.puti("v2wall", 0); return applied("Latar jadi polos."); }
            if (has(q, "aurora")) { store.puti("v2wall", 2); return applied("Latar jadi aurora."); }
            if (has(q, "warna", "gradasi")) { store.puti("v2wall", 1); return applied("Latar jadi gradasi warna."); }
            if (has(q, "gerak")) return toggleKey("kenburns", true, !isOff(q), "Gerak latar");
        }
        if (has(q, "efek suara", "suara menu", "bunyi")) { store.setSound(!isOff(q)); return "Efek suara " + onoff(!isOff(q)) + "."; }
        if (has(q, "partikel")) { store.setParticles(!isOff(q)); return applied("Partikel " + onoff(!isOff(q)) + "."); }
        if (has(q, "efek kaca", "kaca", "glass")) { store.setGlass(!isOff(q)); return applied("Efek kaca " + onoff(!isOff(q)) + "."); }
        if (has(q, "gerak latar", "ken burns")) return toggleKey("kenburns", true, !isOff(q), "Gerak latar");
        if (has(q, "karakter", "pendamping")) {
            if (has(q, "kiri")) { store.puti("charSide", 0); store.putb("charOn", true); return applied("Karakter pindah ke kiri."); }
            if (has(q, "kanan")) { store.puti("charSide", 1); store.putb("charOn", true); return applied("Karakter pindah ke kanan."); }
            if (has(q, "besar")) { store.puti("charSize", 130); return applied("Karakter kubesarkan."); }
            if (has(q, "kecil")) { store.puti("charSize", 75); return applied("Karakter kukecilkan."); }
            return toggleKey("popOn", true, !isOff(q), "Miru muncul sebagai bubble:");
        }
        if (has(q, "kartu")) {
            if (has(q, "poster")) { store.puti("cardStyle", 0); return applied("Kartu game bentuk poster."); }
            if (has(q, "kotak")) { store.puti("cardStyle", 1); return applied("Kartu game bentuk kotak."); }
            if (has(q, "lebar")) { store.puti("cardStyle", 2); return applied("Kartu game bentuk lebar."); }
            if (has(q, "besar")) { store.puti("cardSize", 115); return applied("Kartu game kubesarkan."); }
            if (has(q, "kecil")) { store.puti("cardSize", 80); return applied("Kartu game kukecilkan."); }
        }
        if (has(q, "ikon") && has(q, "bulat", "membulat", "kotak")) {
            int s = q.contains("membulat") ? 1 : q.contains("bulat") ? 0 : 2;
            store.setShape(s);
            return applied("Bentuk ikon diganti.");
        }

        if (has(q, "tambah aplikasi", "tambah app", "tambah game", "tambahkan aplikasi", "tambahkan game")) {
            later(() -> closer.run(host::addApps));
            return "Membuka daftar aplikasi yang bisa ditambahkan.";
        }
        if (has(q, "browser", "chrome", "internet", "peramban")) {
            later(() -> closer.run(() -> host.tool(8)));
            return "Membuka browser QXO (tampilan desktop).";
        }
        if (has(q, "berkas", "file manager", "manajer file", "manajer berkas")) {
            later(() -> closer.run(() -> host.tool(9)));
            return "Membuka Berkas.";
        }
        // ---- halaman
        String[] pn = {"pustaka", "statistik", "fokus", "studio", "album"};
        for (int i = 0; i < pn.length; i++) {
            if (q.contains(pn[i])) {
                final int p = i + 1;
                later(() -> closer.run(() -> host.open(p)));
                return "Membuka " + pn[i] + ".";
            }
        }
        if (has(q, "pengaturan", "setelan", "setting")) {
            later(() -> closer.run(host::settings));
            return "Membuka pengaturan.";
        }
        if (has(q, "menu cepat", "quick")) {
            later(() -> closer.run(host::quick));
            return "Membuka menu cepat.";
        }
        if (has(q, "halo", "hai", "hi ", "selamat", "pagi", "siang", "sore", "malam")) return "Halo! Aku " + nm + ". Mau main apa hari ini?";
        if (has(q, "terima kasih", "makasih", "thanks")) return "Sama-sama!";
        if (has(q, "buka", "main", "jalankan", "mulai", "putar")) {
            final GameInfo g = findGame(q);
            if (g != null) {
                later(() -> closer.run(() -> host.launch(g)));
                return "Menjalankan " + g.label + ".";
            }
            return "Aku tidak menemukan game itu. Coba tulis sebagian namanya.";
        }
        GameInfo g = findGame(q);
        if (g != null) return "Maksudmu " + g.label + "? Ketik: buka " + g.label.toLowerCase(Locale.ROOT) + ".";
        return null;
    }

    private static String onoff(boolean on) { return on ? "kunyalakan" : "kumatikan"; }

    private String applied(String msg) {
        later(host::rebuild);
        return msg;
    }

    private String toggleKey(String key, boolean def, boolean on, String name) {
        store.putb(key, on);
        return applied(name + " " + onoff(on) + ".");
    }

    private String screen(int mode, String name) {
        store.setScreenMode(mode);
        later(host::rebuild);
        return "Mode layar " + name + ".";
    }
}
