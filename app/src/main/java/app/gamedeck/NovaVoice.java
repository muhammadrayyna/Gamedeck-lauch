package app.gamedeck;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gaya bicara Nova sendiri: tenang, teliti, sedikit gugup, tanpa seruan. Kalimatnya ditulis ulang dari awal,
 * bukan salinan kalimat Miru. Jawaban daftar panjang (bantuan, pembaruan) tidak diubah.
 */
final class NovaVoice {
    private NovaVoice() { }

    static final String[] JOKES = {
            "Kenapa komputer tidak pernah bingung? Karena semua perintahnya sudah ada urutannya.",
            "Ada satu bug yang tidak pernah ketahuan… karena dia bersembunyi di komentar.",
            "Kenapa kamus tidak pernah ikut balapan? Karena isinya kata, bukan kecepatan.",
            "Aku pernah mencoba bercanda soal baterai… tapi dayanya habis di tengah kalimat.",
            "Apa bedanya aku dan layar loading? Layar loading bisa bilang kapan selesai. Aku tidak.",
            "Kenapa folder selalu rapi? Karena dia tahu, yang berantakan itu isinya, bukan dirinya."};

    static final String[] TIPS = {
            "Kalau tidak sengaja menutup chat, tahan saja bubble-ku saat muncul. Chat ini akan terbuka lagi.",
            "Latar bisa berupa foto atau video. Pilih di Studio > Latar.",
            "Ketik \"ganti tema\" dan warna app akan berubah. Kalau tidak cocok, ketik lagi.",
            "Gaya Desktop tinggal Windows dan Mac. Pilihnya ada di Pengaturan > Tampilan.",
            "Browser dan Berkas bisa dibuka lewat Desktop, atau cukup ketik namanya di sini.",
            "Menu \u2261 di pojok atas menyimpan pintasan cepat, termasuk Tambah aplikasi.",
            "Untuk pengingat, ketik misalnya \"ingatkan 10 menit istirahat\". Aku akan muncul tepat waktu.",
            "Mode Fokus membisukan notifikasi saat bermain. Izin Jangan ganggu perlu diberikan lebih dulu."};

    private static final String[] GREET = {
            "H-halo. Aku Nova. Kamu mau main apa hari ini?",
            "A-ah, halo. Aku Nova. Ada yang bisa kubantu?",
            "Halo… aku Nova. Kalau bingung mau main apa, aku bisa bantu memilih."};

    private static final String[] THANKS = {
            "S-sama-sama.", "Tidak apa-apa… aku senang bisa membantu.", "Sama-sama. Kabari saja kalau butuh lagi."};

    private static final Map<String, String> EXACT = new HashMap<>();
    static {
        EXACT.put("Sama-sama!", "");
        EXACT.put("Oke, lihat ya…", "B-baik… lihat sebentar, ya.");
        EXACT.put("Oke, kupilihkan satu…", "Baik… biar kupilihkan satu untukmu.");
        EXACT.put("Kupilihkan satu game secara acak…", "Biar kupilihkan satu game secara acak…");
        EXACT.put("Sampai jumpa!", "S-sampai jumpa… hati-hati.");
        EXACT.put("Membuka Pencapaian.", "Baik, kubuka halaman Pencapaian.");
        EXACT.put("Membuka Pustaka.", "Baik, kubuka Pustaka.");
        EXACT.put("Membuka pengaturan Konsol.", "Baik, kubuka pengaturan Konsol.");
        EXACT.put("Membuka pengaturan.", "Baik, kubuka pengaturannya.");
        EXACT.put("Membuka menu cepat.", "Baik, kubuka menu cepat.");
        EXACT.put("Membuka Berkas.", "Baik, kubuka Berkas.");
        EXACT.put("Membuka browser AQXO (tampilan desktop).", "Baik, kubuka browser AQXO dengan tampilan desktop.");
        EXACT.put("Membuka daftar aplikasi yang bisa ditambahkan.", "Baik, kutampilkan daftar aplikasi yang bisa ditambahkan.");
        EXACT.put("Membuka pustaka.", "Baik, kubuka Pustaka.");
        EXACT.put("Membuka statistik.", "Baik, kubuka Statistik.");
        EXACT.put("Membuka fokus.", "Baik, kubuka Fokus.");
        EXACT.put("Membuka studio.", "Baik, kubuka Studio.");
        EXACT.put("Membuka album.", "Baik, kubuka Album.");
        EXACT.put("Masuk ke mode Desktop PC.", "Baik, kita pindah ke mode Desktop PC.");
        EXACT.put("Pindah ke mode Desktop…", "Baik, kita pindah ke mode Desktop…");
        EXACT.put("Aku akan lebih sering muncul.", "B-baik. Aku akan lebih sering muncul… kalau itu tidak mengganggu.");
        EXACT.put("Aku akan jarang muncul.", "Baik… aku akan lebih jarang muncul.");
        EXACT.put("Frekuensi muncul kukembalikan normal.", "Frekuensi munculku sudah kukembalikan seperti semula.");
        EXACT.put("Aku akan muncul lagi sebagai bubble saat ada yang perlu kusampaikan.",
                "A-aku akan muncul lagi kalau ada hal yang perlu kusampaikan.");
        EXACT.put("Oke, aku tidak akan muncul sendiri lagi. Panggil aku lewat chat kapan saja.",
                "B-baik… aku tidak akan muncul sendiri lagi. Kalau butuh, panggil saja aku lewat chat.");
        EXACT.put("Aku tidak menemukan game itu. Coba tulis sebagian namanya.",
                "M-maaf… aku tidak menemukan game itu. Coba tulis sebagian namanya saja.");
        EXACT.put("Coba ketik: tebak angka, atau minta lelucon.", "Mungkin… coba ketik: tebak angka, atau minta lelucon.");
        EXACT.put("Belum ada riwayat main.", "Sepertinya belum ada riwayat main yang tercatat.");
        EXACT.put("Belum ada pilihan warna.", "Sepertinya belum ada pilihan warna.");
    }

    private static final Pattern WHO_ASK = Pattern.compile("^Baik(, .+)?! Terima kasih sudah bertanya\\. Kamu sendiri bagaimana\\?$");
    private static final Pattern BORED = Pattern.compile("^Coba (.+)\\? Atau ketik: tebak angka, atau minta lelucon\\.$");
    private static final Pattern MEAN = Pattern.compile("^Maksudmu (.+)\\? Ketik: buka (.+)\\.$");
    private static final Pattern RUN = Pattern.compile("^Menjalankan (.+)\\.$");
    private static final Pattern CALL = Pattern.compile("^Oke, mulai sekarang kupanggil kamu (.+)\\.$");
    private static final Pattern WAIT = Pattern.compile("^Lagi menunggumu(, .+)?\\. Mau main apa\\?$");
    private static final Pattern REST = Pattern.compile("^Istirahat dulu ya(, .+)?\\. Minum air, regangkan badan\\. Mau kuingatkan\\? Ketik: (.+)$");

    static String joke(Random r) { return JOKES[r.nextInt(JOKES.length)]; }

    static String tip(Random r) { return "Satu catatan kecil: " + TIPS[r.nextInt(TIPS.length)]; }

    static String pick(Random r, String[] a) { return a[r.nextInt(a.length)]; }

    /** tulis ulang jawaban bergaya Miru ke gaya Nova; null bila tak ada aturan */
    static String convert(String r, Random rnd) {
        if (r == null) return null;
        String e = EXACT.get(r);
        if (e != null) return e.isEmpty() ? pick(rnd, THANKS) : e;
        if (r.startsWith("Halo! Aku ")) return pick(rnd, GREET);
        Matcher m;
        if ((m = WHO_ASK.matcher(r)).matches()) return "Aku baik" + (m.group(1) == null ? "" : m.group(1)) + "… terima kasih sudah bertanya. Kamu sendiri, bagaimana kabarmu?";
        if ((m = WAIT.matcher(r)).matches()) return "A-aku sedang membaca ulang catatan pembaruan" + (m.group(1) == null ? "" : m.group(1)) + "… sekalian menunggumu. Kamu mau main apa?";
        if ((m = REST.matcher(r)).matches()) return "Kamu terlihat lelah" + (m.group(1) == null ? "" : m.group(1)) + "… sebaiknya istirahat sebentar. Minum air putih, lalu regangkan badan. Kalau mau, ketik: " + m.group(2);
        if ((m = BORED.matcher(r)).matches()) return "Hm… bagaimana kalau " + m.group(1) + "? Atau coba: tebak angka, atau minta lelucon.";
        if ((m = MEAN.matcher(r)).matches()) return "Apa maksudmu " + m.group(1) + "? Kalau iya, ketik: buka " + m.group(2) + ".";
        if ((m = RUN.matcher(r)).matches()) return "Baik. Kujalankan " + m.group(1) + "…";
        if ((m = CALL.matcher(r)).matches()) return "Baik… mulai sekarang kupanggil kamu " + m.group(1) + ". Nama yang enak didengar.";
        if (r.startsWith("Oke, ")) return "Baik, " + r.substring(5);
        if (r.startsWith("Oke! ")) return "Baik. " + r.substring(5);
        return null;
    }

    // ---- tebak angka
    static String guessStart() { return "Aku sedang memikirkan satu angka dari 1 sampai 20. Kamu punya 6 kesempatan… ketik tebakanmu."; }

    static String guessWin(int n, int t, String cu) { return "Tepat… angkanya " + n + ". Kamu butuh " + t + " tebakan. Bagus sekali" + cu + "."; }

    static String guessLose(int g) { return "Kesempatannya habis. Angkanya " + g + ". Kalau mau mencoba lagi, ketik: tebak angka."; }

    static String guessHint(boolean small, int left) { return (small ? "Hm, itu terlalu kecil." : "Hm, itu terlalu besar.") + " Coba lagi, sisa " + left + " kesempatan."; }

    static final String UNKNOWN = "M-maaf… aku belum mengerti maksudnya. Coba ketik \"bantuan\" untuk melihat yang bisa kulakukan.";
}
