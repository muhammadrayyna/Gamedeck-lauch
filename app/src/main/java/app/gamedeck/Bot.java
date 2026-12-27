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
        /** perintah untuk layar Konsol: lib, ach, settings, user, random, rebuild, tab0..tab2, desktop, close */
        default void conCmd(String cmd) { }
        default void smartPanel() { }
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

    static final String[] JOKES = {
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
            "Ganti gaya Desktop (Windows atau Mac) di Pengaturan > Personalisasi.",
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
            + "• tur (panduan pemakaian), jelaskan <topik>\n"
            + "• buka <nama game>, acak game, game terakhir\n"
            + "• buka pustaka / statistik / fokus / studio / album / pengaturan\n"
            + "• ganti tema, tema <nama>, ganti warna\n"
            + "• desktop, gaya windows / mac\n"
            + "• latar polos / warna / aurora, redupkan latar\n"
            + "• efek suara, partikel, efek kaca, gerak latar (nyala / mati)\n"
            + "• karakter nyala / mati / kiri / kanan / besar / kecil\n"
            + "• kartu poster / kotak / lebar, kartu besar / kecil\n"
            + "• ikon bulat / membulat / kotak\n"
            + "• jangan ganggu nyala / mati, baterai, jam\n"
            + "• muncul sekarang, muncul sering / jarang / mati\n"
            + "• yang baru, mouse, siapa nova, jadikan nova / miru karakter utama, muncul berdua (nyala / mati)\n"
            + "• profil malam / fokus / hemat / santai / saya, profil mati, profil otomatis (nyala / mati)\n"
            + "• ingat <hal kecil>, kenangan, lupakan 2 / terakhir / semua, kedekatan\n"
            + "• game mini: suit, tebak game, kuis aqxo, tebak angka\n"
            + "• bagikan tema, impor tema, urungkan tema\n"
            + "• browser, berkas, tambah aplikasi\n"
            + "Pengaturan tampilan berlaku untuk tema yang sedang dipakai.";

    static final String CON_HELP = "Mode Konsol. Aku bisa membantu dengan:\n"
            + "\u2022 tur (panduan pemakaian), jelaskan <topik>\n"
            + "\u2022 buka <nama game>, acak game\n"
            + "\u2022 buka pustaka, pencapaian, pengaturan, pilih pengguna\n"
            + "\u2022 tab semua / favorit / terakhir\n"
            + "\u2022 suara banner, video banner, partikel, animasi geser (nyala / mati)\n"
            + "\u2022 petunjuk tombol, jam dan baterai, jam 24 (nyala / mati)\n"
            + "\u2022 kartu kecil / sedang / besar, urut nama / terakhir\n"
            + "\u2022 latar banner / suasana / polos\n"
            + "\u2022 cara ganti banner, logo judul, atau kategori\n"
            + "\u2022 profil malam / fokus / hemat / santai / saya, profil mati, profil otomatis (nyala / mati)\n"
            + "\u2022 ingat <hal kecil>, kenangan, lupakan 2 / terakhir / semua, kedekatan\n"
            + "\u2022 game mini: suit, tebak game, kuis aqxo, tebak angka\n"
            + "\u2022 bagikan tema, impor tema, urungkan tema\n"
            + "\u2022 pindah ke desktop, tutup aqxo\n"
            + "\u2022 tebak angka, lelucon, ingatkan 10 menit istirahat, muncul sering / jarang / mati";

    private static final String[] CON_TIPS = {
            "Tekan Y atau ketuk \u2315 untuk membuka Pustaka berisi semua game.",
            "Tombol \u22EF di bawah judul game membuka banner, logo judul, dan kategori game itu.",
            "Banner game bisa berupa video. Suaranya bisa dinyalakan di pengaturan Konsol.",
            "Ketuk bintang \u2605 di kanan atas untuk melihat pencapaianmu.",
            "L1 dan R1 di gamepad berpindah tab. Start membuka pengaturan, Select membuka pencapaian.",
            "Buat kategori sendiri lewat menu \u22EF > Kategori, lalu tab-nya muncul di kiri atas.",
            "Ketuk foto profilmu di kanan atas untuk kembali ke layar pilih pengguna.",
            "Ganti foto profil dan latar layar pengguna lewat tombol Foto dan Latar di sana."};



    private String rekap() {
        List<GameInfo> gs = host.games();
        if (gs == null || gs.isEmpty()) return "Rak masih kosong, jadi belum ada yang direkap. Tambahkan game dulu ya.";
        long total = 0; int tried = 0;
        GameInfo[] top = new GameInfo[3];
        for (GameInfo g : gs) {
            long n = store.launchCount(g.pkg);
            total += n;
            if (n > 0) tried++;
            for (int i = 0; i < 3; i++) {
                if (top[i] == null || n > store.launchCount(top[i].pkg)) {
                    for (int j = 2; j > i; j--) top[j] = top[j - 1];
                    top[i] = g;
                    break;
                }
            }
        }
        StringBuilder sb = new StringBuilder("REKAP MAINMU\n\n");
        sb.append("\u2022 Game di rak: ").append(gs.size()).append("\n");
        sb.append("\u2022 Pernah dimainkan: ").append(tried).append("\n");
        sb.append("\u2022 Total dibuka: ").append(total).append(" kali\n");
        if (top[0] != null && store.launchCount(top[0].pkg) > 0) {
            sb.append("\nPALING SERING:\n");
            for (int i = 0; i < 3; i++) if (top[i] != null && store.launchCount(top[i].pkg) > 0)
                sb.append(i + 1).append(". ").append(top[i].label).append(" (").append(store.launchCount(top[i].pkg)).append("x)\n");
        }
        if (store.geti("startMode", 0) == 1) {
            sb.append("\nPencapaian terbuka: ").append(Achievements.unlockedCount(store)).append(" dari ").append(Achievements.ALL.length);
        }
        return sb.toString().trim();
    }

    private static final String NEWS = "YANG BARU DI 2.0\n\n\u2022 Pilih mode Desktop atau Konsol saat pertama membuka\n\u2022 95 pencapaian\n\u2022 Tur dan panduan manual dari Miru\n\u2022 Mode hemat baterai di Konsol\n\u2022 Ketik rekap untuk ringkasan mainmu\n\u2022 Browser punya pintasan YouTube dan beranda baru\n\u2022 Karakter mengingat hal kecil: ketik ingat <sesuatu>, atau kenangan\n\u2022 Level kedekatan dengan Miru dan Nova: ketik kedekatan\n\u2022 Widget layar utama: jam, karakter, dan rak game mini\n\u2022 Game mini bareng karakter: ketik game mini";


    // ===== perintah berbahasa Inggris dipetakan ke kata kunci Indonesia =====
    private static final String[][] EN_ALIAS = {
            {"remind me (?:in )?(\\d+) ?(minutes|minute|mins|min|hours|hour|hrs|hr)(?: to| about| that)? ?(.*)", "#REMIND"},
            {"who is nova", "siapa nova"}, {"who is miru", "siapa miru"}, {"main character", "karakter utama"}, {"make", "jadikan"},
            {"switch to", "ganti ke"}, {"choose", "pilih"}, {"appear together", "muncul berdua"}, {"show together", "muncul berdua"},
            {"profile photo", "foto profil"}, {"profile picture", "foto profil"}, {"aqxo wallpaper", "latar aqxo"}, {"loading screen", "layar loading"},
            {"right click", "klik kanan"}, {"click marker", "tanda klik"}, {"cursor", "kursor"}, {"what changed", "apa yang berubah"}, {"what is new", "yang baru"}, {"what's new", "yang baru"}, {"updates", "update"},
            {"what'?s new", "yang baru"}, {"whats new", "yang baru"}, {"new features", "fitur baru"}, {"recap", "rekap"},
            {"my stats", "rekap"}, {"explain", "jelaskan"}, {"what is", "apa itu"}, {"what does", "apa itu"},
            {"restart tour", "ulang tur"}, {"end tour", "selesai tur"}, {"console tour", "tur konsol"}, {"desktop tour", "tur desktop"},
            {"tour", "tur"}, {"guide", "panduan"}, {"how to use", "cara pakai"}, {"beginner", "pemula"}, {"new user", "pengguna baru"},
            {"next", "lanjut"}, {"continue", "lanjut"}, {"previous", "kembali"}, {"back", "kembali"}, {"finish", "selesai"}, {"stop", "stop"},
            {"yes", "ya"}, {"okay", "oke"}, {"ok", "oke"},
            {"guess the number", "tebak angka"}, {"joke", "lelucon"}, {"funny", "lucu"}, {"tips", "tips"}, {"tip", "tips"},
            {"help", "bantuan"}, {"what can you do", "bisa apa"}, {"commands", "perintah"},
            {"random game", "acak game"}, {"pick a game", "acak game"}, {"surprise me", "acak game"}, {"random color", "warna acak"}, {"random", "acak"},
            {"last game", "game terakhir"}, {"recent", "terakhir"}, {"favorites", "favorit"}, {"favourites", "favorit"}, {"favorite", "favorit"},
            {"achievements", "pencapaian"}, {"achievement", "pencapaian"}, {"trophies", "pencapaian"},
            {"library", "pustaka"}, {"all games", "semua game"}, {"all", "semua"},
            {"choose user", "pilih pengguna"}, {"user screen", "layar pengguna"}, {"profile", "profil"},
            {"skip user", "lewati pengguna"},
            {"close aqxo", "tutup aqxo"}, {"exit aqxo", "keluar aqxo"},
            {"switch to desktop", "pindah ke desktop"}, {"switch to console", "pindah ke konsol"}, {"switch to", "pindah ke"},
            {"console", "konsol"}, {"shelf", "rak"},
            {"banner sound", "suara banner"}, {"banner video", "video banner"}, {"swipe animation", "animasi geser"},
            {"button hints", "petunjuk tombol"}, {"24 hour clock", "jam 24"}, {"24-hour clock", "jam 24"}, {"clock and battery", "jam dan baterai"},
            {"sound effects", "efek suara"}, {"particles", "partikel"}, {"glass effect", "efek kaca"}, {"wallpaper motion", "gerak latar"},
            {"battery", "baterai"}, {"clock", "jam"}, {"what time", "jam berapa"}, {"date", "tanggal"}, {"today", "hari ini"},
            {"how many games", "berapa game"}, {"do not disturb", "jangan ganggu"},
            {"change theme", "ganti tema"}, {"theme list", "daftar tema"}, {"theme", "tema"},
            {"change color", "ganti warna"}, {"accent color", "warna aksen"}, {"color", "warna"}, {"colour", "warna"},
            {"wallpaper", "latar"}, {"background", "latar"}, {"dim", "redup"}, {"plain", "polos"}, {"gradient", "gradasi"}, {"motion", "gerak"},
            {"character", "karakter"}, {"companion", "pendamping"}, {"left", "kiri"}, {"right", "kanan"},
            {"card", "kartu"}, {"poster", "poster"}, {"square", "kotak"}, {"wide", "lebar"}, {"small", "kecil"}, {"medium", "sedang"}, {"large", "besar"}, {"big", "besar"},
            {"sort", "urut"}, {"name", "nama"}, {"icon", "ikon"}, {"round", "bulat"}, {"rounded", "membulat"},
            {"add apps", "tambah aplikasi"}, {"add app", "tambah aplikasi"}, {"add games", "tambah game"},
            {"browser", "browser"}, {"files", "berkas"}, {"file manager", "berkas"}, {"quick menu", "menu cepat"},
            {"settings", "pengaturan"}, {"setting", "pengaturan"}, {"category", "kategori"}, {"logo", "logo"}, {"title", "judul"},
            {"style", "gaya"}, {"classic", "klasik"}, {"statistics", "statistik"}, {"stats", "statistik"}, {"focus", "fokus"}, {"night", "malam"}, {"saver", "hemat"}, {"chill", "santai"}, {"relax", "santai"}, {"automatic", "otomatis"}, {"auto", "otomatis"},
            {"appear now", "muncul sekarang"}, {"appear often", "muncul sering"}, {"appear rarely", "muncul jarang"}, {"often", "sering"}, {"rarely", "jarang"},
            {"turn on", "nyalakan"}, {"turn off", "matikan"}, {"switch on", "nyalakan"}, {"switch off", "matikan"}, {"on", "nyala"},
            {"daily skin", "skin acak harian"}, {"skin", "skin"},
            {"call me", "panggil aku"}, {"my name is", "namaku"}, {"your name is", "nama kamu"}, {"who am i", "siapa aku"}, {"who are you", "kamu siapa"},
            {"how are you", "apa kabar"}, {"bored", "bosan"}, {"tired", "capek"}, {"sleepy", "ngantuk"},
            {"about", "tentang"}, {"version", "versi"},
            {"good morning", "selamat pagi"}, {"good afternoon", "selamat siang"}, {"good evening", "selamat sore"}, {"good night", "selamat malam"},
            {"hello", "halo"}, {"hey", "halo"}, {"hi", "halo"}, {"thank you", "terima kasih"}, {"thanks", "terima kasih"},
            {"open", "buka"}, {"launch", "buka"}, {"play", "main"}, {"start", "mulai"},
            {"change", "ganti"}, {"test", "tes"}, {"now", "sekarang"}, {"usage", "statistik"},
            {"add", "tambah"}, {"gamepad", "gamepad"}, {"widget", "widget"}, {"studio", "studio"}, {"album", "album"}, {"search", "cari"}};

    private static String normEn(String q) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(EN_ALIAS[0][0]).matcher(q);
        if (m.find()) {
            String unit = m.group(2).startsWith("h") ? "jam" : "menit";
            return "ingatkan aku " + m.group(1) + " " + unit + " untuk " + m.group(3).trim();
        }
        String out = q;
        for (int i = 1; i < EN_ALIAS.length; i++) {
            out = out.replaceAll("\\b" + java.util.regex.Pattern.quote(EN_ALIAS[i][0]) + "\\b", EN_ALIAS[i][1]);
        }
        return out;
    }

    // ===== tur panduan untuk pengguna baru =====
    private static final String[] TOUR_CON = {
            "Selamat datang di mode Konsol! \uD83C\uDFAE\n\nTur ini ${n} langkah singkat. Ketuk Lanjut kapan saja.\n\nPertama, RAK GAME di tengah:\n\u2022 Geser untuk memilih game\n\u2022 Ketuk dua kali atau tekan Main untuk membuka",
            "TAB di kiri atas:\n\u2022 Semua\n\u2022 Favorit\n\u2022 Terakhir\n\u2022 Kategori buatanmu (maksimal 6)\n\nDi gamepad, L1 dan R1 untuk pindah tab.",
            "TOMBOL \u22EF di bawah judul game:\n\u2022 Ganti banner (gambar atau video)\n\u2022 Ganti logo judul (PNG transparan)\n\u2022 Kategori\n\u2022 Menu game lainnya: ubah nama, favorit, hapus dari rak",
            "IKON kanan atas, dari kiri:\n\u2022 \uD83D\uDCAC Ruang Miru (di sini)\n\u2022 \u2605 Pencapaian\n\u2022 \u2315 Pustaka (semua game)\n\u2022 \u2699 Pengaturan\n\u2022 Fotomu: kembali ke layar pengguna",
            "PENGATURAN Konsol punya bagian:\n\u2022 Rak game\n\u2022 Warna tema (30 warna)\n\u2022 Latar belakang\n\u2022 Judul dan tombol\n\u2022 Kategori\n\u2022 Miru\n\u2022 Lainnya\n\nDi bagian paling bawah ada Panduan manual lengkap.",
            "WARNA TEMA mengubah aksen tombol dan dinding rak.\n\nCoba ketik di sini:\n\u2022 warna acak\n\u2022 warna zamrud",
            "VIDEO BANNER:\n\u2022 Game dengan banner video memutarnya di latar\n\u2022 Suara mati bawaannya; nyalakan di Pengaturan > Latar belakang\n\u2022 Video menambah pemakaian baterai",
            "LAYAR PENGGUNA:\n\u2022 Tombol Foto dan Latar mengganti foto profil dan wallpaper\n\u2022 Ada menu daya\n\u2022 Mau dilewati? Nyalakan Lewati pilih pengguna",
            "GAMEPAD:\n\u2022 D-pad: gerak\n\u2022 A: pilih, B: kembali\n\u2022 X: detail game\n\u2022 Y: Pustaka\n\u2022 L1 / R1: pindah tab\n\u2022 Start: pengaturan\n\u2022 Select: pencapaian",
            "Tur selesai! \uD83C\uDF89\n\nTanya aku kapan saja:\n\u2022 jelaskan kategori\n\u2022 jelaskan video banner\n\u2022 jelaskan warna tema\n\nKetik \"bantuan\" untuk semua perintah."};

    private static final String[] TOUR_DESK = {
            "Selamat datang di mode Desktop! \uD83D\uDDA5\n\nTur ini ${n} langkah singkat. Ketuk Lanjut kapan saja.\n\nDesktop adalah beranda bergaya komputer. Ikon di sana membuka game dan halaman aplikasi.",
            "HALAMAN bawaan:\n\u2022 Pustaka: semua game\n\u2022 Statistik: kebiasaan main\n\u2022 Fokus: tanpa gangguan\n\u2022 Studio: tampilan\n\u2022 Album: foto\n\u2022 Pengaturan\n\u2022 Browser dan Berkas\n\nMenu \u2261 di pojok atas punya pintasan cepat.",
            "GAYA DESKTOP (Pengaturan > Personalisasi):\n\u2022 Windows\n\u2022 Mac\n\nCoba ketik di sini: gaya mac",
            "STUDIO mengatur penampilan:\n\u2022 Latar: polos, warna, aurora, foto, video\n\u2022 Desktop: gaya dan ikon\n\u2022 Karakter: Miru atau foto sendiri\n\u2022 Tema",
            "PENGATURAN berisi:\n\u2022 Username\n\u2022 Miru\n\u2022 Widget jam\n\u2022 Rak aplikasi\n\u2022 Alat bawaan\n\u2022 Suara\n\nAda juga Panduan manual lengkap di sana.",
            "AKU, MIRU, muncul sebagai bubble untuk menyapa dan memberi saran.\n\u2022 Atur seberapa sering: Pengaturan > Akun dan Miru\n\u2022 Tahan aku saat muncul untuk membuka chat ini",
            "MODE AQXO:\n\u2022 Hanya satu mode berjalan\n\u2022 Pindah ke Konsol di Pengaturan > Tampilan > Mode AQXO\n\u2022 Pilihanmu diingat saat AQXO dibuka lagi",
            "Tur selesai! \uD83C\uDF89\n\nTanya aku kapan saja:\n\u2022 jelaskan studio\n\u2022 jelaskan widget\n\u2022 jelaskan fokus\n\nKetik \"bantuan\" untuk semua perintah."};

    private static final String[][] TOPIC_CON = {
            {"rak|kartu|geser", "Rak adalah deretan kartu game. Ukuran kartu dan urutan (nama atau terakhir dimainkan) diatur di Pengaturan > Rak game. Animasi geser bisa dimatikan di sana juga."},
            {"tab", "Tab di kiri atas: Semua, Favorit, Terakhir, ditambah kategori buatanmu (maksimal 6). L1 dan R1 di gamepad berpindah tab."},
            {"banner", "Banner adalah gambar atau video besar di latar saat sebuah game dipilih. Pilih game, tekan \u22EF, lalu Ganti banner. Hapus banner kustom ada di menu yang sama."},
            {"logo|judul", "Logo judul adalah gambar PNG transparan yang menggantikan teks judul game. Tekan \u22EF pada game, lalu Ganti logo judul (PNG)."},
            {"kategori", "Kategori mengelompokkan game. Tekan \u22EF pada game, pilih Kategori, buat kategori baru atau masukkan game ke sana. Tab-nya muncul di kiri atas. Menghapus kategori ada di Pengaturan > Kategori."},
            {"favorit", "Favorit: buka Menu game lainnya lewat \u22EF, lalu tandai game. Game favorit muncul di tab Favorit dan dihitung untuk pencapaian."},
            {"warna|tema", "Warna tema (30 pilihan) mengubah aksen tombol dan latar rak. Ada di Pengaturan > Warna tema, atau ketik \"warna acak\" / \"warna <nama>\" di sini. \"Latar ikut warna tema\" membuat dinding rak mengikuti warnanya."},
            {"video", "Putar video banner menampilkan video bila game punya banner video. Menambah pemakaian baterai, jadi bisa dimatikan di Pengaturan > Latar belakang."},
            {"suara", "Suara banner video mati bawaannya. Nyalakan di Pengaturan > Latar belakang, lalu atur volumenya di bawahnya."},
            {"partikel|bokeh", "Partikel cahaya adalah titik-titik cahaya halus di latar. Hiasan saja; matikan kalau mau lebih hemat baterai."},
            {"petunjuk|tombol", "Petunjuk tombol adalah bilah kecil di bawah yang menunjukkan fungsi tombol gamepad. Matikan di Pengaturan > Lainnya bila tak perlu."},
            {"jam|baterai", "Jam dan baterai muncul di kapsul kanan atas. Pengaturan > Judul dan tombol: nyalakan atau matikan, dan pilih format 24 jam."},
            {"pengguna|profil|foto", "Layar pengguna muncul saat membuka Konsol. Ketuk fotomu di kanan atas untuk kembali ke sana. Ada tombol Foto dan Latar untuk menggantinya. Lewati layar itu lewat Pengaturan > Lainnya > Lewati pilih pengguna."},
            {"pustaka", "Pustaka menampilkan semua game dalam satu daftar. Buka lewat ikon \u2315, tombol Y, atau ketik \"buka pustaka\"."},
            {"pencapaian|achievement|trofi", "Pencapaian adalah penghargaan untuk kebiasaanmu memakai Konsol, seperti jumlah game dimainkan, hari berturut-turut, atau menghias game. Buka lewat \u2605 atau Select; yang terkunci menampilkan progresnya."},
            {"gamepad|stik|controller", "Gamepad: D-pad bergerak, A pilih, B kembali, X detail game, Y Pustaka, L1/R1 pindah tab, Start pengaturan, Select pencapaian."},
            {"desktop|mode", "Hanya satu mode berjalan. Pindah ke Desktop lewat Pengaturan > Lainnya > Pindah ke mode Desktop, atau ketik \"pindah ke desktop\"."},
            {"atur ulang|reset", "Atur ulang pengaturan Konsol ada di Pengaturan > Lainnya. Itu mengembalikan tampilan Konsol ke bawaan; game dan pencapaianmu tidak dihapus."}};

    private static final String[][] TOPIC_DESK = {
            {"studio", "Studio mengatur penampilan: Latar (polos, warna, aurora, foto, video), Desktop (gaya dan ikon), Karakter (Miru atau foto sendiri), dan Tema. Buka lewat ikon Studio atau ketik \"buka studio\"."},
            {"gaya|windows|mac|ubuntu|chromebook|klasik", "Gaya desktop meniru tata letak sistem populer tanpa logo aslinya: Windows (bilah tugas) dan Mac (menu atas dan dock). Ganti di Pengaturan > Gaya desktop."},
            {"widget", "Widget jam adalah kotak jam, tanggal, sapaan, dan baterai di sudut desktop. Model, posisi, dan ukurannya diatur di Pengaturan > Widget jam."},
            {"fokus", "Fokus membisukan gangguan saat main. Butuh izin Jangan ganggu; app akan memintanya saat pertama dinyalakan."},
            {"statistik", "Statistik menampilkan kebiasaan mainmu, seperti game yang sering dibuka dan waktu terakhir main."},
            {"pustaka", "Pustaka berisi semua game di rak. Buka lewat ikonnya, menu \u2261, atau ketik \"buka pustaka\"."},
            {"album", "Album menyimpan foto dan gambarmu di dalam app, bisa dipakai sebagai latar."},
            {"miru|bubble|muncul", "Miru muncul sebagai bubble untuk menyapa dan memberi saran. Atur seberapa sering (Jarang, Normal, Sering) atau matikan di Pengaturan > Miru. Tes lewat tombol Tes Miru muncul."},
            {"karakter|skin|foto sendiri", "Karakter diatur di Studio > Karakter: pilih Miru atau Foto sendiri (satu gambarmu menggantikan tampilan Miru)."},
            {"latar|wallpaper", "Latar desktop: polos, warna, aurora, foto, atau video. Pilih dan atur di Studio > Latar."},
            {"username|nama", "Username dipakai di layar loading dan saat Miru menyapamu. Ubah di Pengaturan > Username."},
            {"browser|berkas", "Browser (butuh internet) dan Berkas (memakai folder yang kamu izinkan) ada di desktop. Ketik \"browser\" atau \"berkas\" di sini untuk membukanya."},
            {"mode|konsol", "Hanya satu mode berjalan. Pindah ke Konsol di Pengaturan > Mode AQXO. Saat Konsol aktif, Desktop dimatikan."},
            {"suara", "Efek suara menu adalah bunyi saat menekan tombol. Nyalakan atau matikan di Pengaturan > Suara."}};

    private int tourMode = 0, tourStep = 0;

    /** tombol saran dinamis untuk ruang obrolan */
    String[] chips() {
        if (tourMode > 0) return new String[]{"Lanjut", "Ulang tur", "Selesai tur"};
        boolean con = store.geti("startMode", 0) == 1;
        return con
                ? new String[]{"Tur Konsol", "Bantuan", "Jelaskan kategori", "Pencapaian", "Pustaka", "Acak game", "Tips", "Lelucon", "Game mini", "Tebak angka", "Pindah ke desktop"}
                : new String[]{"Tur Desktop", "Yang baru", "Bantuan", "Siapa Nova", "Jelaskan studio", "Tentang app", "Tips", "Lelucon", "Game mini", "Tebak angka", "Acak game", "Ganti tema"};
    }

    private String tourText() {
        String[] t = store.geti("startMode", 0) == 1 ? TOUR_CON : TOUR_DESK;
        String body = t[tourStep].replace("${n}", String.valueOf(t.length));
        if (tourStep >= t.length - 1) { tourMode = 0; Achievements.flag(store, "tour"); return body; }
        return "Langkah " + (tourStep + 1) + " dari " + t.length + "\n\n" + body;
    }

    private String startTour() {
        tourMode = store.geti("startMode", 0) == 1 ? 2 : 1;
        tourStep = 0;
        return tourText();
    }

    private String tourReply(String q) {
        boolean con = store.geti("startMode", 0) == 1;
        if (q.matches(".*\\btur\\b.*") || has(q, "panduan", "tutorial", "cara pakai", "cara memakai", "pemula", "pengguna baru", "mulai dari mana"))
            return startTour();
        if (tourMode > 0) {
            if (has(q, "selesai", "stop", "berhenti", "batal", "cukup")) { tourMode = 0; return "Oke, tur dihentikan. Mulai lagi kapan saja dengan mengetik \"tur\"."; }
            if (has(q, "ulang", "awal")) { tourStep = 0; return tourText(); }
            if (has(q, "kembali", "mundur", "sebelum")) { tourStep = Math.max(0, tourStep - 1); return tourText(); }
            if (q.equals("lanjut") || q.equals("next") || q.equals("terus") || q.equals("ya") || q.equals("oke") || q.equals("ok") || q.equals("lagi") || q.equals("y") || has(q, "lanjut", "berikut")) {
                String[] t = con ? TOUR_CON : TOUR_DESK;
                tourStep = Math.min(t.length - 1, tourStep + 1);
                return tourText();
            }
        }
        if (has(q, "jelaskan", "apa itu", "apa fungsi", "fungsi", "maksud", "untuk apa", "gunanya", "cara kerja", "gimana", "bagaimana")) {
            String[][] tb = con ? TOPIC_CON : TOPIC_DESK;
            String best = null; int bl = 0;
            for (String[] e : tb) for (String k : e[0].split("\\|")) if (q.contains(k) && k.length() > bl) { best = e[1]; bl = k.length(); }
            if (best != null) return best;
            if (has(q, "jelaskan", "apa itu", "fungsi", "maksud")) {
                StringBuilder sb = new StringBuilder("Aku bisa menjelaskan: ");
                for (int i = 0; i < tb.length; i++) { if (i > 0) sb.append(", "); sb.append(tb[i][0].split("\\|")[0]); }
                return sb.append(". Ketik misalnya: jelaskan ").append(tb[0][0].split("\\|")[0]).append(".").toString();
            }
        }
        return null;
    }

    private boolean onOff(String q) { return !isOff(q); }

    private String toggle(String key, boolean on, String label) {
        store.putb(key, on);
        host.conCmd("rebuild");
        return label + (on ? " dinyalakan." : " dimatikan.");
    }

    private String consoleReply(String q) {
        if (has(q, "bantuan", "help", "bisa apa", "perintah", "fitur")) return CON_HELP;
        if (has(q, "tips", "saran", "trik")) return "Tips: " + CON_TIPS[rnd.nextInt(CON_TIPS.length)];
        if (has(q, "acak", "random")) { later(() -> closer.run(() -> host.conCmd("random"))); return "Kupilihkan satu game secara acak\u2026"; }
        if (has(q, "pencapaian", "achievement", "trofi", "piala")) { later(() -> closer.run(() -> host.conCmd("ach"))); return "Membuka Pencapaian."; }
        if (has(q, "pustaka", "library", "semua game")) { later(() -> closer.run(() -> host.conCmd("lib"))); return "Membuka Pustaka."; }
        if (has(q, "pilih pengguna", "profil", "ganti foto", "layar pengguna")) { later(() -> closer.run(() -> host.conCmd("user"))); return "Kembali ke layar pengguna. Di sana ada tombol Foto dan Latar."; }
        if (has(q, "desktop") && has(q, "pindah", "mode", "ke ", "ganti")) { later(() -> closer.run(() -> host.conCmd("desktop"))); return "Pindah ke mode Desktop\u2026"; }
        if (has(q, "tutup aqxo", "keluar aqxo", "keluar dari aqxo")) { later(() -> closer.run(() -> host.conCmd("close"))); return "Sampai jumpa!"; }
        if (has(q, "tab")) {
            int t = has(q, "favorit") ? 1 : has(q, "terakhir") ? 2 : has(q, "semua") ? 0 : -1;
            if (t >= 0) { later(() -> closer.run(() -> host.conCmd("tab")) ); store.puti("con_curtab", t); return "Pindah ke tab " + new String[]{"Semua", "Favorit", "Terakhir"}[t] + "."; }
        }
        if (has(q, "suara banner", "suara video")) { if (onOff(q)) Achievements.flag(store, "vidsnd"); return toggle("con_vidsound", onOff(q), "Suara banner video"); }
        if (has(q, "video banner", "putar video")) return toggle("con_video", onOff(q), "Video banner");
        if (has(q, "partikel", "bokeh")) return toggle("con_bokeh", onOff(q), "Partikel cahaya");
        if (has(q, "animasi geser")) return toggle("con_anim", onOff(q), "Animasi geser");
        if (has(q, "petunjuk tombol")) return toggle("con_hints", onOff(q), "Petunjuk tombol");
        if (has(q, "jam 24", "24 jam")) return toggle("con_clock24", onOff(q), "Format jam 24 jam");
        if (has(q, "baterai", "jam dan")) return toggle("con_clock", onOff(q), "Jam dan baterai");
        if (has(q, "lewati pengguna", "lewati pilih")) return toggle("con_skipuser", onOff(q), "Lewati layar pengguna");
        if (has(q, "warna", "tema")) {
            if (has(q, "bawaan", "default", "asli")) { store.puti("con_theme", 0); Achievements.theme(store, 0); host.conCmd("theme"); return "Warna tema kembali ke bawaan."; }
            String[] nm = ConsoleMode.THEME_N;
            int best = -1, bl = 0;
            for (int i = 0; i < nm.length; i++) {
                String n = nm[i].toLowerCase(Locale.ROOT);
                if (q.contains(n) && n.length() > bl) { best = i; bl = n.length(); }
            }
            if (has(q, "acak", "random")) best = rnd.nextInt(nm.length);
            if (best >= 0) { store.puti("con_theme", best + 1); Achievements.theme(store, best + 1); host.conCmd("theme"); return "Warna tema Konsol: " + nm[best] + "."; }
            return "Ada 30 warna: " + String.join(", ", nm) + ". Ketik misalnya: warna zamrud, atau: warna acak.";
        }
        if (has(q, "kartu") && has(q, "kecil", "sedang", "besar")) {
            store.puti("con_card", has(q, "kecil") ? 0 : has(q, "besar") ? 2 : 1);
            host.conCmd("rebuild");
            return "Ukuran kartu game diganti.";
        }
        if (has(q, "urut", "sort")) {
            store.puti("con_sort", has(q, "nama", "abjad", "a-z") ? 1 : 0);
            host.conCmd("rebuild");
            return "Urutan game diganti.";
        }
        if (has(q, "latar") && has(q, "banner", "suasana", "polos", "warna")) {
            store.puti("con_bg", has(q, "banner") ? 0 : has(q, "suasana") ? 1 : 2);
            host.conCmd("rebuild");
            return "Latar rak diganti.";
        }
        if (has(q, "banner", "logo", "judul")) return "Pilih game di rak, tekan tombol \u22EF (atau X di gamepad), lalu pilih Ganti banner (gambar atau video) atau Ganti logo judul (PNG transparan).";
        if (has(q, "kategori")) return "Tekan tombol \u22EF pada game, pilih Kategori, lalu buat kategori baru atau masukkan game ke kategori. Tab-nya muncul di kiri atas, maksimal 6.";
        if (has(q, "pengaturan", "setelan", "setting")) { later(() -> closer.run(() -> host.conCmd("settings"))); return "Membuka pengaturan Konsol."; }
        return null;
    }

    /** perintah tema bersama: bagikan, impor, urungkan. null bila bukan perintah tema */
    private String themeCmd(String raw) {
        String l = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        boolean en = I18n.isEn();
        if (l.matches("(bagikan|ekspor|share|export) (tema|theme)( ku| saya| ini| my)?")) {
            int n = ThemeShare.copyAndShare(ctx, store);
            if (n < 0) return en ? "I couldn't make the theme code. Please try again." : "Aku gagal membuat kode tema. Coba lagi ya.";
            return en ? "Your theme code is copied (" + n + " characters) and the share menu is open. Your friend copies the message, then types \"import theme\" in AQXO chat. Photos, videos and characters are not included."
                    : "Kode temamu sudah disalin (" + n + " karakter) dan menu bagikan terbuka. Temanmu cukup menyalin pesannya lalu mengetik \"impor tema\" di chat AQXO. Foto, video, dan karakter tidak ikut.";
        }
        if (l.matches("(urungkan|batalkan|undo) (tema|theme|impor tema|import theme)")) {
            if (!ThemeShare.undo(store)) return en ? "There is no theme import to undo." : "Belum ada impor tema yang bisa diurungkan.";
            host.rebuild();
            return en ? "Done, your previous look is back." : "Beres, tampilan sebelumnya sudah kembali.";
        }
        boolean cmd = l.matches("(impor|import|tempel|paste) (tema|theme)( .*)?");
        String code = ThemeShare.find(raw);
        if (!cmd && code == null) return null;
        String src = code != null ? raw : ThemeShare.clipboard(ctx);
        int[] cnt = new int[1];
        String err = ThemeShare.apply(store, src, cnt);
        if (err != null) return err + (code == null ? (en ? " Copy the whole message first, then type \"import theme\"." : " Salin pesan lengkapnya dulu, lalu ketik \"impor tema\".") : "");
        host.rebuild();
        return en ? "Theme applied (" + cnt[0] + " settings). If you don't like it, type \"undo theme\"."
                : "Tema dipasang (" + cnt[0] + " pengaturan). Kalau kurang suka, ketik \"urungkan tema\".";
    }

    /** null bila perintah tidak dikenal */
    String reply(String raw) {
        Bond.addMain(store, 2);
        String r = reply0(raw);
        String up = Bond.takeUpChat(store);
        if (up != null) r = r == null ? up : r + "\n\n" + up;
        return r;
    }

    private String reply0(String raw) {
        String mgr = Minigames.handle(store, raw);
        if (mgr != null) return mgr;
        String bd = Bond.command(store, raw);
        if (bd != null) return bd;
        String wl = raw.toLowerCase(Locale.ROOT);
        if (wl.matches(".*(widget.*(layar utama|home)|(layar utama|home screen).*widget|widget aqxo).*"))
            return I18n.t("Widget layar utama: tekan lama di layar utama HP, pilih Widget, cari AQXO, lalu tarik ke layar. Isinya karakter utama, jam, satu kalimat dari karakter, dan empat game yang paling sering kamu buka. Ketuk ikon game untuk langsung main. Ukurannya bisa diubah, dan isinya diperbarui tiap kali kamu keluar dari AQXO.");
        String q0 = raw.toLowerCase(Locale.ROOT).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        if (I18n.isEn()) q0 = normEn(q0).replaceAll("\\s+", " ").trim();
        String mem = Memory.command(store, raw);
        if (mem != null) return mem;
        String smart = Smart.handle(store, host.games(), raw, q0, rnd, NameGate.get(store));
        if (smart != null) {
            final GameInfo lg = Smart.launch;
            if (lg != null) later(() -> closer.run(() -> host.launch(lg)));
            return smart;
        }
        String sp = Persona.special(store, q0, rnd, () -> later(() -> closer.run(host::rebuild)));
        if (sp != null) return sp;
        Smart.note(raw.toLowerCase(Locale.ROOT));
        String core = replyCore(raw);
        if (core == null) {
            for (int i = 0; i < Lines.TALK_PAT.length; i++) {
                if (java.util.regex.Pattern.compile(Lines.TALK_PAT[i]).matcher(q0).find()) {
                    String[] v = (Persona.nova(store) ? Lines.TALK_NOVA : Lines.TALK_MIRU)[i];
                    return v[rnd.nextInt(v.length)];
                }
            }
        }
        if (core == null) {
            String fx = Smart.correct(q0);
            if (fx != null) core = replyCore(fx);
        }
        if (core == null) return Smart.clarify(store, q0, rnd);
        return Persona.voice(store, core, rnd);
    }

    private String replyCore(String raw) {
        String q0 = raw.toLowerCase(Locale.ROOT).replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        if (I18n.isEn()) q0 = normEn(q0).replaceAll("\\s+", " ").trim();
        final String q = q0;
        String nm = Persona.name(store);

        Achievements.chat(store);
        if (!q.equals("profil")) {
            String pf = Profiles.command(store, q);
            if (pf != null) return pf;
        }
        String th = themeCmd(raw);
        if (th != null) return th;
        if (has(q, "rekap", "statistik saya", "ringkasan main")) return rekap();
        if (has(q, "yang baru", "versi 2", "changelog", "fitur baru")) return NEWS;
        String tr = tourReply(q);
        if (tr != null) return tr;
        if (store.geti("startMode", 0) == 1) {
            String cr = consoleReply(q);
            if (cr != null) return cr;
        }
        if (has(q, "bantuan", "help", "bisa apa", "perintah", "fitur")) return HELP;
        if (guess > 0 && q.matches("\\d{1,3}")) {
            int n = Integer.parseInt(q);
            tries++;
            if (Persona.nova(store)) {
                if (n == guess) { int t = tries; guess = 0; return NovaVoice.guessWin(n, t, cu()); }
                if (tries >= 6) { int g0 = guess; guess = 0; return NovaVoice.guessLose(g0); }
                return NovaVoice.guessHint(n < guess, 6 - tries);
            }
            if (n == guess) { int t = tries; guess = 0; return "Benar! Angkanya " + n + ", kamu butuh " + t + " tebakan. Hebat" + cu() + "!"; }
            if (tries >= 6) { int g = guess; guess = 0; return "Kesempatan habis. Angkanya " + g + ". Main lagi? Ketik: tebak angka."; }
            return (n < guess ? "Terlalu kecil." : "Terlalu besar.") + " Coba lagi (sisa " + (6 - tries) + " kesempatan).";
        }
        if (has(q, "tebak angka")) { guess = 1 + rnd.nextInt(20); tries = 0; if (Persona.nova(store)) return NovaVoice.guessStart(); return "Aku memikirkan angka 1 sampai 20. Tebak dalam 6 kali, ketik angkanya!"; }
        if (has(q, "ingatkan")) {
            java.util.regex.Matcher rm = java.util.regex.Pattern.compile("(?i)ingatkan(?: aku)?\\s+(\\d{1,3})\\s*(menit|jam)?\\s*(?:lagi)?\\s*(?:untuk|buat|tentang)?\\s*(.*)").matcher(raw.trim());
            if (rm.find()) {
                int n = Integer.parseInt(rm.group(1));
                if ("jam".equalsIgnoreCase(rm.group(2))) n *= 60;
                if (n < 1 || n > 720) return "Pengingat bisa diatur 1 menit sampai 12 jam.";
                String t = rm.group(3).trim();
                host.remind(n, t);
                return I18n.t("Oke") + cu() + ". Aku ingatkan " + n + " menit lagi" + (t.isEmpty() ? "" : ": " + t) + ". (Berlaku selama AQXO masih berjalan.)";
            }
            return "Ketik misalnya: ingatkan 10 menit istirahat.";
        }
        if (has(q, "skin") && has(q, "acak", "harian", "tiap hari", "setiap hari")) {
            boolean on = !isOff(q);
            store.putb("skinDaily", on);
            host.rebuild();
            return on ? "Oke! Mulai sekarang skinku diacak setiap hari. Hari ini aku memakai skin " + Skins.labelOf(ctx, Skins.dailyId(ctx, store)) + "."
                    : "Skin acak harian dimatikan. Aku kembali memakai skin pilihanmu.";
        }
        if (has(q, "lelucon", "bercanda", "jokes", "hibur", "lucu")) return Persona.nova(store) ? NovaVoice.joke(rnd) : JOKES[rnd.nextInt(JOKES.length)];
        if (has(q, "tips", "saran", "trik")) return Persona.nova(store) ? NovaVoice.tip(rnd) : "Tips: " + TIPS[rnd.nextInt(TIPS.length)];
        if (has(q, "tentang", "versi", "info app", "apa itu qxo", "qxo itu")) {
            String ver = "1.0";
            long code = 0;
            try {
                android.content.pm.PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                ver = pi.versionName;
                code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            } catch (Exception ignored) { }
            return "AQXO Launcher versi " + ver + " (build " + code + "). Peluncur game pribadi dengan rak game, Desktop PC, Studio, Browser dan Berkas bawaan, serta aku, Miru. Semua data tersimpan di perangkat ini; hanya Browser yang memakai internet. AQXO by RYN23, \u00A9 2026, seluruh hak cipta dilindungi.";
        }
        if (has(q, "kamu siapa", "siapa kamu", "siapa namamu")) return "Aku " + nm + ", pendamping di AQXO. Aku bisa mengatur app, membuka game, mengingatkanmu, dan menemanimu ngobrol.";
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
        if (!Persona.nova(store) && has(q, "ganti nama", "namamu", "nama kamu", "panggil kamu")) {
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
            return new SimpleDateFormat(I18n.isEn() ? "EEEE, d MMMM yyyy 'at' HH:mm" : "EEEE, d MMMM yyyy 'pukul' HH.mm", I18n.locale()).format(new Date()) + ".";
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
            if (!DesktopV3.styleAllowed(i)) continue;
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
        if (has(q, "warna")) {
            String[] cn = ConsoleMode.THEME_N;
            for (int i = cn.length - 1; i >= 0; i--) {
                if (q.contains(cn[i].toLowerCase(Locale.ROOT))) {
                    final int col = ConsoleMode.THEME_C[i];
                    later(() -> host.setAccent(col));
                    return "Warna aksen Desktop: " + cn[i] + ".";
                }
            }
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

        if (has(q, "smart panel", "panel pintar", "crosshair", "croshair", "panel game", "panel di atas game")) {
            later(() -> closer.run(host::smartPanel));
            return I18n.isEn() ? "Opening Smart Panel settings." : "Membuka pengaturan Smart Panel.";
        }
        if (has(q, "tambah aplikasi", "tambah app", "tambah game", "tambahkan aplikasi", "tambahkan game")) {
            later(() -> closer.run(host::addApps));
            return "Membuka daftar aplikasi yang bisa ditambahkan.";
        }
        if (has(q, "browser", "chrome", "internet", "peramban")) {
            later(() -> closer.run(() -> host.tool(8)));
            return "Membuka browser AQXO (tampilan desktop).";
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
}
