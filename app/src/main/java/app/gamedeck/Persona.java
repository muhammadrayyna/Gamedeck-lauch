package app.gamedeck;

import java.util.Random;

/**
 * Dua karakter pendamping: Miru (ceria, suka menyapa, sedikit tsundere) dan Nova (pintar, pemalu, paling paham
 * isi pembaruan AQXO). Satu jadi karakter utama (chat, bubble, Desktop); yang lain muncul sesekali bersama.
 */
final class Persona {
    private Persona() { }

    static final String NOVA_DIR = "nova";
    static final int NOVA_COLOR = 0xFF5EA8FF;

    static boolean nova(Store s) { return "nova".equals(s.gets("mainChar", "miru")); }

    static boolean duo(Store s) { return s.getb("duoOn", true); }

    /** nama karakter utama */
    static String name(Store s) { return nova(s) ? "Nova" : s.gets("charName", "Miru"); }

    /** nama Miru, juga saat dia bukan karakter utama */
    static String miruName(Store s) {
        String n = s.gets("charName", "Miru");
        return n.isEmpty() || n.equals("Teman") || n.equals("Nova") ? "Miru" : n;
    }

    /** tiruan dari pengaturan, dibaca I18n tanpa Store */
    static volatile boolean novaMain;

    private static final java.util.regex.Pattern SW_BEFORE = java.util.regex.Pattern.compile(
            "((?:Aku |aku, |I'm |I am |I, |Chat |chat |Ruang |room |Tes |Test |bersama |dengan |with |dari |from |ke |to |lewat |via |sapaan |pendamping |Sahabat |Jiwa |Meet |Halo, |Hello, |Hi, |Tur |Tour |dan |and |Seberapa sering |> ))Miru");
    private static final java.util.regex.Pattern SW_AFTER = java.util.regex.Pattern.compile(
            "Miru(?= (?:muncul|appears|memandu|guides|adalah|is |bisa|can |\\(AI\\)|memakai|uses|menyapa|greets|dan layar|and the desktop|akan|will|sendiri|chat))|Miru(?='s )");

    /** nama diri karakter utama pada teks yang menyebut dirinya atau menunya; Nova ikut bila dialah yang utama */
    static String swap(String s) {
        if (!novaMain || s == null) return s;
        if (s.indexOf("Miru") < 0 && s.indexOf("MIRU") < 0) return s;
        if (s.indexOf("Nova") >= 0 || s.indexOf("NOVA") >= 0) return s;
        String o = s.replace("AKU, MIRU", "AKU, NOVA").replace("I, MIRU", "I, NOVA");
        o = SW_BEFORE.matcher(o).replaceAll("$1Nova");
        o = SW_AFTER.matcher(o).replaceAll("Nova");
        return o;
    }

    static void setMain(Store s, boolean nova) {
        novaMain = nova;
        s.puts("mainChar", nova ? "nova" : "miru");
        MiruRoom.HIST.clear();
    }

    private static String pick(Random r, String... a) { return a[r.nextInt(a.length)]; }

    /** gaya bicara Nova untuk jawaban umum: tenang dan sedikit gugup. Daftar panjang dibiarkan apa adanya. */
    static String voice(Store s, String r, Random rnd) {
        if (!nova(s) || r == null) return r;
        String o = r.replace("aku, Miru", "aku, Nova");
        String own = NovaVoice.convert(o, rnd);
        if (own != null) return own;
        if (o.length() > 170 || o.indexOf('\n') >= 0) return o;
        o = o.replace("!", ".");
        if (rnd.nextInt(100) < 35) o = pick(rnd, "Um… ", "A-anu… ", "E-eh, ") + o;
        return o;
    }

    // ------------------------------------------------------------------ pengetahuan pembaruan
    // {kata kunci dipisah |, jawaban Nova, jawaban Miru (sedikit tahu)}
    private static final String[][] KB = {
            {"mouse|kursor|touchpad|penunjuk|klik kanan|tanda klik",
                    "Dukungan mouse ada di Pengaturan > Tampilan > Mouse dan penunjuk (mode Desktop). Ada dua saklar, Kursor mouse dan Tanda klik, keduanya mati secara bawaan. Kalau Kursor mouse dinyalakan, layar menjadi touchpad: geser satu jari untuk menggerakkan kursor, ketuk untuk klik, tahan lalu geser untuk menyeret, dua jari untuk menggulir, dan ketuk dua jari untuk klik kanan. Bagian yang ditunjuk kursor diberi bingkai tipis. Tanda klik memunculkan riak kecil di tiap klik.",
                    "Soal mouse… kalau tidak salah ada saklar kursor di Pengaturan > Tampilan. Cara pakainya Nova yang lebih paham, tanya dia ya."},
            {"bilah tugas|taskbar|bilah bawah|menu bawah",
                    "Di gaya Windows, bilah tugas turun otomatis saat ada jendela yang memenuhi layar, supaya ruang kerjanya lebih luas. Ada pegangan kecil di tengah bawah; ketuk untuk memunculkan bilahnya sekitar 6 detik.",
                    "Bilah bawahnya bisa turun sendiri kalau jendela penuh. Ada pegangan kecil buat memunculkannya lagi, kayaknya."},
            {"foto profil|avatar|foto akun|ganti foto",
                    "Foto profil diganti di pengaturan Akun lewat tombol Ganti foto (ada juga Hapus). Fotonya tampil di panel Start, Pustaka, Pengaturan, menu Mac, dan rak. Kalau dihapus, yang tampil huruf awal namamu.",
                    "Foto profil bisa diganti di pengaturan Akun, ada tombol Ganti foto. Muncul di beberapa tempat, tapi aku lupa semuanya."},
            {"latar aqxo|wallpaper aqxo|gelombang|latar bawaan|latar default|latar baru",
                    "Latar bawaan Desktop sekarang AQXO, dengan dua pilihan: Gelombang dan Pusat. Ganti di Studio > Latar > AQXO. Latar lain tetap ada: polos, warna, aurora, foto, dan video.",
                    "Latar bawaannya sekarang bergambar AQXO. Bagus kan? Ada dua pilihan, kalau tidak salah."},
            {"layar loading|pola kotak|loading desktop",
                    "Layar loading Desktop memakai logo AQXO empat kotak, dengan salam yang sudah dirapikan. Latar belakangnya bisa polos atau berpola kotak; pilih di pengaturan Intro dan suara > Latar layar loading.",
                    "Layar loading-nya sekarang pakai logo AQXO. Pengaturannya… ada, tapi aku kurang hafal letaknya."},
            {"album|foto rata",
                    "Album menampilkan foto dalam kotak berukuran sama. Jumlah kolomnya menyesuaikan lebar layar, jadi tidak ada lagi gambar yang tidak rata.",
                    "Albumnya sudah dirapikan, fotonya jadi kotak rata."},
            {"tombol kembali|tombol maju|tombol naik|ikon berkas",
                    "Di Berkas, tombol kembali, maju, dan naik sekarang berikon. Tombol yang belum bisa dipakai tampak redup, dan kembali saat riwayat kosong akan naik satu folder.",
                    "Tombol di Berkas sekarang pakai ikon. Sisanya Nova yang tahu."},
            {"keluar layar penuh|exit full screen|layar penuh browser",
                    "Di Browser, tombol keluar layar penuh sekarang berupa ✕ bulat kecil, tidak lagi tulisan panjang.",
                    "Tombol keluar layar penuh di Browser jadi lebih simpel, tanda ✕."},
            {"rapi pustaka|pustaka baru|tampilan pustaka|perubahan pustaka",
                    "Pustaka di gaya Windows dirapikan: bilah bawahnya dihapus, dan daftar game serta aplikasi tersusun dalam kotak-kotak yang turun ke bawah, jadi tidak perlu menggeser panjang ke samping. Sampul game memakai gambarnya sendiri.",
                    "Pustaka sekarang lebih rapi, daftarnya turun ke bawah. Detailnya tanya Nova."},
    };

    private static boolean has(String q, String keys) {
        for (String k : keys.split("\\|")) if (q.contains(k)) return true;
        return false;
    }

    private static boolean hasAny(String q, String... ks) {
        for (String k : ks) if (q.contains(k)) return true;
        return false;
    }

    static final String NOVA_NEWS = "Ini yang baru, kurangkum ya:\n"
            + "\u2022 Karakter: aku, Nova, kini hadir bersama Miru. Karakter utama dipilih di Studio > Karakter, dan kami kadang muncul berdua\n"
            + "\u2022 Gaya Desktop tinggal Windows dan Mac\n"
            + "\u2022 Bilah tugas Windows turun otomatis saat jendela penuh\n"
            + "\u2022 Pustaka dirapikan: bilah bawah dihapus, daftar berbentuk kotak yang turun ke bawah\n"
            + "\u2022 Dukungan mouse: kursor, mode touchpad, tanda klik, klik kanan, dan sorotan\n"
            + "\u2022 Foto profil bisa diganti\n"
            + "\u2022 Latar AQXO jadi bawaan\n"
            + "\u2022 Layar loading memakai logo AQXO\n"
            + "\u2022 Album, Browser, dan Berkas dirapikan\n\n"
            + "Mau yang mana secara rinci? Ketik misalnya: mouse, foto profil, latar aqxo, atau bilah tugas.";

    static final String MIRU_NEWS = "Yang baru? Setahuku: sekarang ada Nova, tampilan Desktop dirapikan, dan ada dukungan mouse. "
            + "Detailnya aku kurang paham… Nova jauh lebih tahu. Jadikan dia karakter utama (Studio > Karakter), atau ketik \"jadikan nova karakter utama\", lalu tanya dia ya. "
            + "Kalau mau yang versi 2.0, ketik \"versi 2\".";

    /**
     * jawaban khusus karakter: pembaruan, siapa Nova dan Miru, memilih karakter utama, muncul berdua.
     * Mengembalikan null bila bukan topik karakter. {@code onSwitch} dipanggil bila karakter utama berganti.
     */
    static String special(Store s, String q, Random rnd, Runnable onSwitch) {
        boolean nv = nova(s);

        // memilih karakter utama
        boolean wantNova = q.contains("nova"), wantMiru = q.contains("miru");
        if ((wantNova || wantMiru) && hasAny(q, "utama", "jadikan", "pilih", "pakai", "ganti ke", "ganti jadi")) {
            if (wantNova && wantMiru) return nv ? "Sekarang aku yang jadi karakter utama. Untuk bertukar, ketik: jadikan miru karakter utama."
                    : "Sekarang aku yang jadi karakter utama. Untuk bertukar, ketik: jadikan nova karakter utama.";
            boolean toNova = wantNova;
            if (toNova == nv) return nv ? "A-aku memang sudah jadi karakter utama sekarang." : "Aku sudah jadi karakter utama kok.";
            setMain(s, toNova);
            if (onSwitch != null) onSwitch.run();
            return toNova ? "B-baik… mulai sekarang aku Nova yang jadi karakter utama. Tutup lalu buka chat ini lagi supaya aku muncul di sini. Miru tetap sesekali muncul bersamaku."
                    : "Oke! Miru kembali jadi karakter utama. Buka chat ini lagi ya. Nova tetap sesekali muncul bareng aku.";
        }
        if (hasAny(q, "karakter utama", "pendamping utama")) {
            return (nv ? "Karakter utama sekarang Nova." : "Karakter utama sekarang Miru.")
                    + " Ganti di Studio > Karakter > Karakter utama, atau ketik: jadikan " + (nv ? "miru" : "nova") + " karakter utama.";
        }
        if (hasAny(q, "muncul berdua", "muncul bareng", "muncul bersama", "berdua", "duet")) {
            boolean on = !hasAny(q, "mati", "matikan", "off", "nonaktif", "jangan", "tidak");
            s.putb("duoOn", on);
            return on ? (nv ? "B-baik, aku dan Miru akan sesekali muncul berdua." : "Siap! Aku dan Nova bakal sesekali muncul berdua.")
                    : (nv ? "Oke… hanya aku yang muncul sendiri." : "Oke, aku muncul sendirian saja.");
        }

        // siapa dia
        if (hasAny(q, "siapa nova", "nova itu", "tentang nova", "kenalkan nova", "kenalan nova")) {
            return nv ? "A-aku Nova… pendamping AQXO juga. Aku suka hal-hal yang rapi dan teknis, dan aku mengikuti perubahan terbaru app ini, jadi tanyakan saja soal pembaruan. Maaf kalau aku agak pemalu."
                    : "Nova itu temanku di AQXO. Pintar banget, tapi pemalu! Dia paling paham fitur dan pembaruan terbaru AQXO, jadi kalau soal itu tanya dia. Kadang dia muncul bareng aku.";
        }
        if (hasAny(q, "siapa miru", "miru itu", "tentang miru")) {
            return nv ? "Miru itu temanku. Ceria, suka menyapa, dan jago menemanimu ngobrol. Soal pembaruan dia belum terlalu hafal, tapi dia berusaha. Kadang kami muncul bersama."
                    : "Aku Miru! Pendamping ceria yang suka menyapa dan menemanimu ngobrol. Soal detail fitur baru… ya, Nova lebih jago.";
        }
        if (nv && hasAny(q, "kamu siapa", "siapa kamu", "siapa namamu", "perkenalkan")) {
            return "A-aku Nova, pendamping di AQXO. Aku paling paham fitur dan pembaruan terbaru app ini. Aku agak pemalu, tapi tanyakan saja, ya.";
        }
        if (nv && hasAny(q, "ganti nama", "nama kamu", "namamu", "panggil kamu")) {
            return "M-maaf, namaku tetap Nova. Kalau mau mengganti nama Miru, jadikan Miru karakter utama dulu.";
        }

        // pengetahuan pembaruan
        if (hasAny(q, "yang baru", "fitur baru", "update", "pembaruan", "changelog", "apa yang berubah", "ada apa baru")) {
            return nv ? NOVA_NEWS : MIRU_NEWS;
        }
        if (hasAny(q, "gaya desktop", "ubuntu", "chromebook", "klasik") && hasAny(q, "kenapa", "apa", "mana", "hilang", "dihapus", "kok", "bedanya")) {
            return nv ? "Gaya Desktop sekarang tinggal dua: Windows dan Mac. Ubuntu, Chromebook, dan Klasik dihapus supaya tampilannya lebih rapi dan terawat. Pilih gayanya di Pengaturan > Tampilan > Gaya desktop."
                    : "Sekarang cuma Windows dan Mac. Yang lain sudah dihapus.";
        }
        if (hasAny(q, "buka ", "jalankan", "mulai ", "putar ")) return null;
        for (String[] e : KB) {
            if (has(q, e[0])) return nv ? e[1] : e[2];
        }
        return null;
    }

    /** kalimat ketika karakter disentuh berkali-kali di bubble; n = urutan sentuhan */
    static MiruCue.Line poke(boolean novaSpeaks, int n) {
        String who = novaSpeaks ? "n" : "m";
        if (novaSpeaks) {
            if (n >= 4) return MiruCue.L("M-maaf, tapi tolong berhenti… aku jadi bingung.", "kaget", who);
            return n == 1 ? MiruCue.L("A-ah… jangan disentuh, aku malu…", "malu", who)
                    : MiruCue.L("H-hehe… itu geli, tahu.", "malu", who);
        }
        if (n >= 4) return MiruCue.L("Sudah! Jangan dipencet terus!", "marah", who);
        return n == 1 ? MiruCue.L("Eh… jangan disentuh, aku malu.", "malu", who)
                : MiruCue.L("Hihi, geli tahu.", "senang", who);
    }
}
