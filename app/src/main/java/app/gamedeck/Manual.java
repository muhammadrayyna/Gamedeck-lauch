package app.gamedeck;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Panduan manual: daftar bab yang bisa dibuka satu per satu. */
final class Manual {
    private Manual() { }

    static final String[][] NEW = {
            {"Mode Konsol dan Desktop", "\u2022 Pilih mode saat pertama membuka AQXO.\n\u2022 Konsol: rak layar penuh, banner video, 30 warna tema, kategori, dan favorit.\n\u2022 Desktop: dua gaya (Windows dan Mac)."},
            {"95 pencapaian", "\u2022 Dari yang mudah sampai yang butuh berbulan-bulan.\n\u2022 Buka lewat \u2605 di Konsol."},
            {"Miru memandu", "\u2022 Ketik tur untuk panduan tiap mode.\n\u2022 Ketik jelaskan <topik> untuk arti sebuah setelan.\n\u2022 Ketik rekap untuk ringkasan mainmu."},
            {"Panduan manual", "\u2022 Ada di Pengaturan, lengkap bab demi bab."},
            {"Hemat baterai", "\u2022 Satu tombol di Pengaturan Konsol mematikan animasi, video banner, dan partikel."},
            {"Browser dengan pintasan YouTube", "\u2022 Beranda Browser baru dengan pintasan YouTube, Google, Wikipedia, dan lainnya.\n\u2022 Kamu bisa menambah pintasan sendiri.\n\u2022 Login akun Google tidak didukung di browser dalam app."}};

    static final String[][] CON = {
            {"Memulai", "\u2022 Pilih pengguna di layar awal, lalu rak game muncul.\n\u2022 Geser kartu untuk memilih game, ketuk dua kali atau tekan Main untuk membuka.\n\u2022 Tambah game lewat Pustaka atau menu pintasan di Desktop."},
            {"Rak dan tab", "\u2022 Tab: Semua, Favorit, Terakhir, dan kategori buatanmu.\n\u2022 Ukuran kartu dan urutan diatur di Pengaturan > Rak game.\n\u2022 Gamepad: L1 dan R1 pindah tab."},
            {"Banner dan logo judul", "\u2022 Tekan \u22EF di bawah judul game.\n\u2022 Ganti banner: gambar atau video.\n\u2022 Ganti logo judul: PNG transparan.\n\u2022 Hapus banner atau logo ada di menu yang sama."},
            {"Kategori dan favorit", "\u2022 \u22EF > Kategori: buat kategori baru atau masukkan game ke kategori.\n\u2022 Maksimal 6 kategori; tab-nya muncul di kiri atas.\n\u2022 Favorit ditandai lewat Menu game lainnya."},
            {"Warna tema", "\u2022 30 warna di Pengaturan > Warna tema.\n\u2022 Mengubah aksen tombol dan dinding rak.\n\u2022 Latar ikut warna tema bisa dimatikan.\n\u2022 Lewat Miru: ketik warna acak atau warna <nama>."},
            {"Latar, video, dan partikel", "\u2022 Kecerahan latar bisa diatur.\n\u2022 Video banner memutar video di latar (menambah baterai).\n\u2022 Suara banner video mati bawaannya; volumenya bisa diatur.\n\u2022 Partikel cahaya hanya hiasan."},
            {"Judul, tombol, jam", "\u2022 Keterangan di bawah judul, tombol Main dan menu, serta chip status bisa disembunyikan.\n\u2022 Jam dan baterai ada di pojok kanan atas.\n\u2022 Format jam: 24 jam atau AM/PM."},
            {"Layar pengguna", "\u2022 Ketuk fotomu di kanan atas.\n\u2022 Tombol Foto dan Latar mengganti foto profil dan wallpaper layar itu.\n\u2022 Lewati layar ini: Pengaturan > Lainnya > Lewati pilih pengguna."},
            {"Pencapaian", "\u2022 Buka lewat \u2605 atau tombol Select.\n\u2022 Ada puluhan pencapaian; yang terkunci menampilkan progres.\n\u2022 Beberapa butuh waktu berminggu-minggu."},
            {"Gamepad", "\u2022 D-pad: gerak\n\u2022 A: pilih, B: kembali\n\u2022 X: detail game, Y: Pustaka\n\u2022 L1 / R1: pindah tab\n\u2022 Start: pengaturan, Select: pencapaian"},
            {"Miru", "\u2022 Ketuk ikon \uD83D\uDCAC untuk membuka ruang Miru.\n\u2022 Ketik tur untuk panduan langkah demi langkah.\n\u2022 Ketik jelaskan <topik> untuk arti sebuah setelan.\n\u2022 Bubble Miru bisa dimatikan di Pengaturan > Miru."},
            {"Pindah mode dan atur ulang", "\u2022 Pengaturan > Lainnya > Pindah ke mode Desktop.\n\u2022 Atur ulang pengaturan Konsol mengembalikan tampilan ke bawaan; game dan pencapaian tidak dihapus."}};

    static final String[][] DESK = {
            {"Memulai", "\u2022 Desktop adalah beranda bergaya komputer.\n\u2022 Ikon membuka game dan halaman aplikasi.\n\u2022 Menu \u2261 di pojok atas berisi pintasan cepat, termasuk Tambah aplikasi."},
            {"Halaman bawaan", "\u2022 Pustaka: semua game\n\u2022 Statistik: kebiasaan main\n\u2022 Fokus: mode tanpa gangguan (butuh izin Jangan ganggu)\n\u2022 Studio: tampilan\n\u2022 Album: foto\n\u2022 Browser dan Berkas"},
            {"Gaya desktop", "\u2022 Windows atau Mac.\n\u2022 Mengubah tata letak: bilah tugas, dock, panel, atau rak.\n\u2022 Ganti di Pengaturan > Tampilan > Gaya desktop."},
            {"Studio", "\u2022 Latar: polos, warna, aurora, foto, video.\n\u2022 Desktop: gaya dan ikon.\n\u2022 Karakter: Miru atau foto sendiri.\n\u2022 Tema: tiap tema punya pengaturannya sendiri."},
            {"Widget jam", "\u2022 Kotak jam, tanggal, sapaan, dan baterai di sudut desktop.\n\u2022 Model, posisi, dan ukuran diatur di Pengaturan > Tampilan."},
            {"Rak aplikasi", "\u2022 Pilih aplikasi terpasang yang tampil di beranda dan desktop.\n\u2022 Pengaturan > Aplikasi dan alat > Tambah aplikasi ke rak."},
            {"Miru", "\u2022 Miru muncul sebagai bubble untuk menyapa dan memberi saran.\n\u2022 Atur seberapa sering: Jarang, Normal, Sering, atau matikan.\n\u2022 Ketik tur atau jelaskan <topik> di chat Miru."},
            {"Username dan suara", "\u2022 Username dipakai di layar loading dan sapaan Miru.\n\u2022 Efek suara menu: Pengaturan > Suara dan layar."},
            {"Pindah ke mode Konsol", "\u2022 Pengaturan > Tampilan > Mode AQXO > Konsol.\n\u2022 Hanya satu mode berjalan; pilihanmu diingat."}};

    /** daftar bab; ketuk judul untuk membuka atau menutup isinya */
    static LinearLayout accordion(Context c, Ui u, String[][] items) {
        LinearLayout box = u.vbox();
        for (final String[] it : items) {
            LinearLayout card = u.vbox();
            card.setBackground(u.rr(0x22FFFFFF, 12));
            card.setPadding(u.dp(14), u.dp(10), u.dp(14), u.dp(10));
            final TextView head = u.tv("\u25B8  " + it[0], 13, u.text, true);
            final TextView body = u.tv(it[1], 12, u.muted, false);
            body.setLineSpacing(0f, 1.2f);
            body.setVisibility(View.GONE);
            card.addView(head);
            card.addView(body, u.lpm(-1, -2, 0, 6, 0, 0));
            card.setOnClickListener(v -> {
                boolean open = body.getVisibility() == View.VISIBLE;
                body.setVisibility(open ? View.GONE : View.VISIBLE);
                head.setText((open ? "\u25B8  " : "\u25BE  ") + it[0]);
            });
            u.press(card);
            box.addView(card, u.lpm(-1, -2, 0, 0, 0, 6));
        }
        return box;
    }
}
