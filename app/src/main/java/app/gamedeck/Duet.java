package app.gamedeck;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static app.gamedeck.MiruCue.L;

/** obrolan Miru dan Nova yang muncul berdua di bubble. m = Miru, n = Nova. Isinya sesuai fitur AQXO yang sungguh ada. */
final class Duet {
    private Duet() { }

    private static List<MiruCue.Line> of(String[]... l) {
        List<MiruCue.Line> out = new ArrayList<>();
        for (String[] x : l) out.add(L(x[1], x[2], x[0]));
        return out;
    }

    private static String[] m(String t, String e) { return new String[]{"m", t, e}; }

    private static String[] n(String t, String e) { return new String[]{"n", t, e}; }

    /** perkenalan sekali saja, saat Nova pertama kali ada */
    static List<MiruCue.Line> intro() {
        return of(m("Hai hai! Ada kabar baru: aku punya teman sekarang!", "senang"),
                n("A-anu… halo. Aku Nova. Salam kenal…", "malu"),
                m("Dia pintar banget lho, tapi pemalu. Soal pembaruan AQXO, dia yang paling paham.", "senang"),
                n("E-eh… tidak sehebat itu. Aku cuma mengikuti perubahannya.", "malu"),
                m("Kamu bisa memilih siapa yang jadi karakter utama di Studio > Karakter.", "idle"),
                n("Kalau ingin tahu yang baru, ketik \"yang baru\" di chat. Penjelasan lengkapnya kuberikan saat aku jadi karakter utama.", "paham"));
    }

    static List<MiruCue.Line> greet(int slot) {
        switch (slot) {
            case 0: return of(m("Selamat pagi! Semangat hari ini!", "senang"),
                    n("S-selamat pagi… jangan lupa sarapan, ya.", "malu"),
                    m("Cieee, perhatian banget~", "senang"),
                    n("B-bukan begitu! Itu cuma… fakta kesehatan.", "malu"));
            case 1: return of(m("Siang! Waktunya makan, makan!", "senang"),
                    n("Dan minum air putih juga. Mata pun perlu istirahat sebentar.", "berpikir"));
            case 2: return of(n("S-sore… waktu yang pas untuk rehat.", "idle"),
                    m("Sambil main apa nih? Nova, rekomendasi dong!", "senang"),
                    n("H-hmm… aku belum tahu seleramu. Coba game yang sudah lama tidak dibuka.", "berpikir"));
            case 3: return of(m("Selamat malam~ santai dulu yuk.", "senang"),
                    n("Kalau main, jangan terlalu lama ya. Baterai dan matamu juga perlu istirahat.", "berpikir"));
            default: return of(m("Hoaam… kok belum tidur…", "mengantuk"),
                    n("Sudah larut. Kalau terus begadang, besok pasti lelah…", "lelah"),
                    m("Tidur sana. Aku juga ngantuk.", "mengantuk"));
        }
    }

    static List<MiruCue.Line> random(Random r) {
        List<List<MiruCue.Line>> p = new ArrayList<>();
        for (String[][] d : Lines.DUETS) p.add(of(d));
        p.add(of(m("Nova, katanya ada fitur mouse baru ya?", "berpikir"),
                n("I-iya. Di Pengaturan > Tampilan > Mouse dan penunjuk. Kursornya bisa digerakkan dengan jari, seperti touchpad.", "paham"),
                m("Wah… aku cuma tahu ada kursornya. Detailnya kamu saja yang jelaskan.", "malu"),
                n("B-baik. Kalau penasaran, ketik \"mouse\" di chat.", "senang")));
        p.add(of(m("Latar bawaan sekarang gambar AQXO, bagus kan?", "senang"),
                n("Ada dua pilihan: Gelombang dan Pusat. Gantinya di Studio > Latar.", "paham"),
                m("Tuh kan, dia hafal sampai ke menunya.", "kaget"),
                n("A-aku cuma… teliti.", "malu")));
        p.add(of(n("Tahu tidak? Di gaya Windows, bilah tugas bisa turun sendiri saat jendela penuh.", "paham"),
                m("Eh iya? Aku baru tahu!", "kaget"),
                n("Ada pegangan kecil di tengah bawah untuk memunculkannya lagi.", "idle"),
                m("Nova, kamu kamus berjalan.", "senang")));
        p.add(of(m("Nova, kamu kok jarang ngomong sih?", "berpikir"),
                n("A-aku lebih suka mendengarkan…", "malu"),
                m("Ya sudah, aku yang ngomong buat berdua!", "senang"),
                n("…terima kasih, Miru.", "senang")));
        p.add(of(n("Kamu bisa memasang foto profil, lho. Di pengaturan Akun.", "idle"),
                m("Nanti fotonya muncul di mana-mana ya?", "berpikir"),
                n("Di panel Start, Pustaka, Pengaturan, menu Mac, dan rak.", "paham")));
        p.add(of(m("Main game kelamaan? Istirahat dong.", "lelah"),
                n("Saran umum: tiap 20 menit, lihat sesuatu yang jauh selama 20 detik.", "berpikir"),
                m("Dengar tuh. Ayo, coba sekarang.", "senang")));
        p.add(of(n("Album sekarang rata: foto tampil dalam kotak yang sama besar.", "paham"),
                m("Dulu berantakan ya, hehe.", "malu")));
        p.add(of(m("Kamu bisa memilih salah satu dari kami jadi karakter utama, lho!", "senang"),
                n("Di Studio > Karakter > Karakter utama. Yang satunya tetap muncul sesekali.", "idle"),
                m("Pilih aku, ya! …eh, terserah kamu sih.", "malu"),
                n("(m-memangnya aku tidak boleh dipilih juga…)", "malu")));
        p.add(of(m("Nova, kenapa Ubuntu dan Chromebook hilang dari gaya Desktop?", "berpikir"),
                n("Supaya tampilannya lebih rapi dan terawat. Sekarang tinggal Windows dan Mac.", "paham"),
                m("Oh, jadi lebih fokus ya.", "senang")));
        return p.get(r.nextInt(p.size()));
    }
}
