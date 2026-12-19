package app.gamedeck;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Pencapaian mode Konsol. Semua disimpan di perangkat (Store), tanpa internet. */
final class Achievements {
    private Achievements() { }

    static final int M_TOTAL = 0, M_TRIED = 1, M_SINGLE = 2, M_GAMES = 3, M_FAVS = 4, M_BANNERS = 5, M_LOGOS = 6, M_CATS = 7,
            M_PHOTO = 8, M_NIGHT = 9, M_MORNING = 10, M_STREAK = 11, M_DAYMAX = 12, M_LIB = 13, M_SET = 14,
            M_OPENS = 15, M_THEMES = 16, M_CHAT = 17, M_TOUR = 18, M_META = 19, M_VID = 20, M_VIDSND = 21, M_ACHV = 22,
            M_USERSCR = 23, M_WEEKEND = 24, M_SWITCH = 25,
            M_PLAYDAYS = 26, M_NIGHTN = 27, M_MORNN = 28, M_WENDN = 29, M_COUNT = 30;

    static final class A {
        final String id, title, desc;
        final int metric, goal;

        A(String id, String title, String desc, int metric, int goal) {
            this.id = id; this.title = title; this.desc = desc; this.metric = metric; this.goal = goal;
        }
    }

    static final A[] ALL = {
            new A("first", "Langkah Pertama", "Buka game pertamamu dari Konsol", M_TOTAL, 1),
            new A("play10", "Pemain Setia", "Buka game sebanyak 10 kali", M_TOTAL, 10),
            new A("play50", "Veteran", "Buka game sebanyak 50 kali", M_TOTAL, 50),
            new A("play200", "Legenda", "Buka game sebanyak 200 kali", M_TOTAL, 200),
            new A("tried5", "Penjelajah", "Mainkan 5 game yang berbeda", M_TRIED, 5),
            new A("tried15", "Pemburu Game", "Mainkan 15 game yang berbeda", M_TRIED, 15),
            new A("single20", "Satu Hati", "Buka satu game yang sama 20 kali", M_SINGLE, 20),
            new A("coll5", "Kolektor", "Punya 5 game di rak", M_GAMES, 5),
            new A("coll20", "Kurator", "Punya 20 game di rak", M_GAMES, 20),
            new A("fav3", "Pilihan Hati", "Tandai 3 game sebagai favorit", M_FAVS, 3),
            new A("banner1", "Sutradara Banner", "Pasang banner kustom di satu game", M_BANNERS, 1),
            new A("banner5", "Galeri Pribadi", "Pasang banner kustom di 5 game", M_BANNERS, 5),
            new A("logo1", "Desainer Judul", "Pasang logo judul PNG di satu game", M_LOGOS, 1),
            new A("cat1", "Penata Rak", "Buat satu kategori game", M_CATS, 1),
            new A("photo", "Wajah Baru", "Ganti foto profilmu", M_PHOTO, 1),
            new A("night", "Burung Hantu", "Buka game antara jam 00.00 dan 04.00", M_NIGHT, 1),
            new A("morning", "Si Pagi", "Buka game antara jam 05.00 dan 08.00", M_MORNING, 1),
            new A("streak3", "Rajin Mampir", "Buka Konsol 3 hari berturut-turut", M_STREAK, 3),
            new A("streak7", "Tamu Tetap", "Buka Konsol 7 hari berturut-turut", M_STREAK, 7),
            new A("day5", "Hari yang Padat", "Buka 5 kali game dalam satu hari", M_DAYMAX, 5),
            new A("lib", "Penjelajah Pustaka", "Buka Pustaka game", M_LIB, 1),
            new A("set", "Tukang Utak-atik", "Buka pengaturan Konsol", M_SET, 1),
            new A("tried30", "Pecinta Segalanya", "Mainkan 30 game yang berbeda", M_TRIED, 30),
            new A("play500", "Maniak", "Buka game sebanyak 500 kali", M_TOTAL, 500),
            new A("play1000", "Dewa Konsol", "Buka game sebanyak 1000 kali", M_TOTAL, 1000),
            new A("single50", "Tak Terpisahkan", "Buka satu game yang sama 50 kali", M_SINGLE, 50),
            new A("coll50", "Perpustakaan Berjalan", "Punya 50 game di rak", M_GAMES, 50),
            new A("fav1", "Bintang Pertama", "Tandai satu game sebagai favorit", M_FAVS, 1),
            new A("fav10", "Hati Penuh", "Tandai 10 game sebagai favorit", M_FAVS, 10),
            new A("cat3", "Arsitek Rak", "Buat 3 kategori game", M_CATS, 3),
            new A("logo5", "Studio Judul", "Pasang logo judul di 5 game", M_LOGOS, 5),
            new A("banner10", "Kurator Seni", "Pasang banner kustom di 10 game", M_BANNERS, 10),
            new A("vid1", "Sinema Pribadi", "Pasang banner video di satu game", M_VID, 1),
            new A("vidsnd", "Bersuara", "Nyalakan suara banner video", M_VIDSND, 1),
            new A("open10", "Pengunjung Tetap", "Buka Konsol sebanyak 10 kali", M_OPENS, 10),
            new A("open50", "Rumah Kedua", "Buka Konsol sebanyak 50 kali", M_OPENS, 50),
            new A("open100", "Penghuni Konsol", "Buka Konsol sebanyak 100 kali", M_OPENS, 100),
            new A("streak14", "Dua Minggu Penuh", "Buka Konsol 14 hari berturut-turut", M_STREAK, 14),
            new A("streak30", "Sebulan Penuh", "Buka Konsol 30 hari berturut-turut", M_STREAK, 30),
            new A("day10", "Maraton", "Buka 10 kali game dalam satu hari", M_DAYMAX, 10),
            new A("weekend", "Akhir Pekan Santai", "Buka game pada hari Sabtu atau Minggu", M_WEEKEND, 1),
            new A("theme1", "Ganti Suasana", "Ganti warna tema Konsol", M_THEMES, 1),
            new A("theme10", "Pelukis Warna", "Coba 10 warna tema berbeda", M_THEMES, 10),
            new A("theme30", "Pelangi", "Coba 30 warna tema berbeda", M_THEMES, 30),
            new A("chat1", "Halo, Miru!", "Kirim pesan pertama ke Miru", M_CHAT, 1),
            new A("chat10", "Teman Ngobrol", "Kirim 10 pesan ke Miru", M_CHAT, 10),
            new A("chat50", "Sahabat Miru", "Kirim 50 pesan ke Miru", M_CHAT, 50),
            new A("tour", "Murid Rajin", "Selesaikan tur panduan dari Miru", M_TOUR, 1),
            new A("userscr", "Ganti Profil", "Buka layar pengguna dari Konsol", M_USERSCR, 1),
            new A("achview", "Pamer Piala", "Buka daftar Pencapaian", M_ACHV, 1),
            new A("switch", "Dua Dunia", "Pindah dari Konsol ke Desktop lewat Miru", M_SWITCH, 1),
            new A("play2000", "Penguasa Rak", "Buka game sebanyak 2000 kali", M_TOTAL, 2000),
            new A("play5000", "Tak Kenal Lelah", "Buka game sebanyak 5000 kali", M_TOTAL, 5000),
            new A("play10000", "Mitos Hidup", "Buka game sebanyak 10000 kali", M_TOTAL, 10000),
            new A("tried50", "Ensiklopedia Game", "Mainkan 50 game yang berbeda", M_TRIED, 50),
            new A("tried100", "Seratus Dunia", "Mainkan 100 game yang berbeda", M_TRIED, 100),
            new A("single100", "Cinta Sejati", "Buka satu game yang sama 100 kali", M_SINGLE, 100),
            new A("single300", "Setia Sampai Akhir", "Buka satu game yang sama 300 kali", M_SINGLE, 300),
            new A("coll100", "Gudang Game", "Punya 100 game di rak", M_GAMES, 100),
            new A("coll200", "Arsip Raksasa", "Punya 200 game di rak", M_GAMES, 200),
            new A("fav25", "Daftar Impian", "Tandai 25 game sebagai favorit", M_FAVS, 25),
            new A("fav50", "Semua Kesayangan", "Tandai 50 game sebagai favorit", M_FAVS, 50),
            new A("cat6", "Rak Penuh", "Buat 6 kategori game", M_CATS, 6),
            new A("banner25", "Museum Pribadi", "Pasang banner kustom di 25 game", M_BANNERS, 25),
            new A("banner50", "Galeri Tanpa Batas", "Pasang banner kustom di 50 game", M_BANNERS, 50),
            new A("logo15", "Rumah Produksi", "Pasang logo judul di 15 game", M_LOGOS, 15),
            new A("logo30", "Studio Besar", "Pasang logo judul di 30 game", M_LOGOS, 30),
            new A("vid5", "Bioskop Mini", "Pasang banner video di 5 game", M_VID, 5),
            new A("vid15", "Festival Film", "Pasang banner video di 15 game", M_VID, 15),
            new A("open250", "Penjaga Konsol", "Buka Konsol sebanyak 250 kali", M_OPENS, 250),
            new A("open500", "Tak Pernah Pergi", "Buka Konsol sebanyak 500 kali", M_OPENS, 500),
            new A("open1000", "Satu dengan Konsol", "Buka Konsol sebanyak 1000 kali", M_OPENS, 1000),
            new A("streak60", "Dua Bulan Tanpa Putus", "Buka Konsol 60 hari berturut-turut", M_STREAK, 60),
            new A("streak100", "Seratus Hari", "Buka Konsol 100 hari berturut-turut", M_STREAK, 100),
            new A("streak365", "Setahun Penuh", "Buka Konsol 365 hari berturut-turut", M_STREAK, 365),
            new A("day20", "Hari Gila", "Buka 20 kali game dalam satu hari", M_DAYMAX, 20),
            new A("day40", "Lupa Waktu", "Buka 40 kali game dalam satu hari", M_DAYMAX, 40),
            new A("pdays10", "Sepuluh Hari Bermain", "Bermain pada 10 hari yang berbeda", M_PLAYDAYS, 10),
            new A("pdays30", "Sebulan Bermain", "Bermain pada 30 hari yang berbeda", M_PLAYDAYS, 30),
            new A("pdays100", "Seratus Hari Bermain", "Bermain pada 100 hari yang berbeda", M_PLAYDAYS, 100),
            new A("pdays365", "Setahun Bermain", "Bermain pada 365 hari yang berbeda", M_PLAYDAYS, 365),
            new A("nightn10", "Penghuni Malam", "Buka game dini hari (00.00-04.00) 10 kali", M_NIGHTN, 10),
            new A("nightn50", "Vampir Konsol", "Buka game dini hari (00.00-04.00) 50 kali", M_NIGHTN, 50),
            new A("mornn10", "Penyambut Fajar", "Buka game pagi (05.00-08.00) 10 kali", M_MORNN, 10),
            new A("mornn50", "Ayam Jantan", "Buka game pagi (05.00-08.00) 50 kali", M_MORNN, 50),
            new A("wendn10", "Jagoan Akhir Pekan", "Buka game di akhir pekan 10 kali", M_WENDN, 10),
            new A("wendn50", "Raja Akhir Pekan", "Buka game di akhir pekan 50 kali", M_WENDN, 50),
            new A("chat100", "Curhat dengan Miru", "Kirim 100 pesan ke Miru", M_CHAT, 100),
            new A("chat300", "Belahan Jiwa Miru", "Kirim 300 pesan ke Miru", M_CHAT, 300),
            new A("meta40", "Ahli Piala", "Buka 40 pencapaian", M_META, 40),
            new A("meta60", "Legenda Piala", "Buka 60 pencapaian", M_META, 60),
            new A("meta80", "Dewa Piala", "Buka 80 pencapaian", M_META, 80),
            new A("meta10", "Pemburu Piala", "Buka 10 pencapaian", M_META, 10),
            new A("meta25", "Kolektor Piala", "Buka 25 pencapaian", M_META, 25),
            new A("metaall", "Sang Juara", "Buka semua pencapaian lainnya", M_META, -1),
    };


    private static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    /** dipanggil saat Konsol dibuka: menghitung hari berturut-turut */
    static void onOpen(Store s) {
        s.puti("con_ach_opens", s.geti("con_ach_opens", 0) + 1);
        String t = today();
        String last = s.gets("con_ach_day", "");
        if (t.equals(last)) return;
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        String yd = new SimpleDateFormat("yyyyMMdd", Locale.US).format(y.getTime());
        s.puti("con_ach_streak", yd.equals(last) ? s.geti("con_ach_streak", 0) + 1 : 1);
        s.puts("con_ach_day", t);
    }

    static void onLaunch(Store s) {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 4) { s.puti("con_ach_night", 1); s.puti("con_ach_nightn", s.geti("con_ach_nightn", 0) + 1); }
        if (h >= 5 && h < 8) { s.puti("con_ach_morning", 1); s.puti("con_ach_mornn", s.geti("con_ach_mornn", 0) + 1); }
        int dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) { s.puti("con_ach_weekend", 1); s.puti("con_ach_wendn", s.geti("con_ach_wendn", 0) + 1); }
        String t = today();
        if (t.equals(s.gets("con_ach_ld", ""))) s.puti("con_ach_dl", s.geti("con_ach_dl", 0) + 1);
        else { s.puts("con_ach_ld", t); s.puti("con_ach_dl", 1); s.puti("con_ach_pdays", s.geti("con_ach_pdays", 0) + 1); }
        s.puti("con_ach_daymax", Math.max(s.geti("con_ach_daymax", 0), s.geti("con_ach_dl", 1)));
    }

    /** mencatat warna tema yang pernah dicoba (bitmask, indeks 0..30) */
    static void theme(Store s, int idx) {
        if (idx < 0 || idx > 30) return;
        s.puti("con_ach_th", s.geti("con_ach_th", 0) | (1 << idx));
        s.puti("con_ach_themes", Integer.bitCount(s.geti("con_ach_th", 0)));
    }

    static int goalOf(A a) { return a.goal < 0 ? ALL.length - 1 : a.goal; }

    static void chat(Store s) { s.puti("con_ach_chat", s.geti("con_ach_chat", 0) + 1); }

    static void flag(Store s, String key) { s.puti("con_ach_" + key, 1); }

    static int[] metrics(Context c, Store s, List<GameInfo> games, int favs, int cats) {
        int[] m = new int[M_COUNT];
        int total = 0, tried = 0, single = 0, banners = 0, logos = 0, vids = 0;
        for (GameInfo g : games) {
            int n = (int) s.launchCount(g.pkg);
            total += n;
            if (n > 0) tried++;
            single = Math.max(single, n);
            if (ConsoleMode.bannerImg(c, g.pkg).exists() || ConsoleMode.bannerVid(c, g.pkg).exists()) banners++;
            if (ConsoleMode.bannerVid(c, g.pkg).exists()) vids++;
            if (ConsoleMode.logoFile(c, g.pkg).exists()) logos++;
        }
        m[M_TOTAL] = total; m[M_TRIED] = tried; m[M_SINGLE] = single; m[M_GAMES] = games.size();
        m[M_FAVS] = favs; m[M_BANNERS] = banners; m[M_LOGOS] = logos; m[M_CATS] = cats;
        m[M_PHOTO] = ConsoleMode.logoFile(c, "__user__").exists() ? 1 : 0;
        m[M_NIGHT] = s.geti("con_ach_night", 0);
        m[M_MORNING] = s.geti("con_ach_morning", 0);
        m[M_STREAK] = s.geti("con_ach_streak", 0);
        m[M_DAYMAX] = s.geti("con_ach_daymax", 0);
        m[M_LIB] = s.geti("con_ach_lib", 0);
        m[M_SET] = s.geti("con_ach_set", 0);
        m[M_OPENS] = s.geti("con_ach_opens", 0);
        m[M_THEMES] = s.geti("con_ach_themes", 0);
        m[M_CHAT] = s.geti("con_ach_chat", 0);
        m[M_TOUR] = s.geti("con_ach_tour", 0);
        m[M_VID] = vids;
        m[M_VIDSND] = s.geti("con_ach_vidsnd", 0);
        m[M_ACHV] = s.geti("con_ach_achv", 0);
        m[M_USERSCR] = s.geti("con_ach_userscr", 0);
        m[M_WEEKEND] = s.geti("con_ach_weekend", 0);
        m[M_SWITCH] = s.geti("con_ach_switch", 0);
        m[M_PLAYDAYS] = s.geti("con_ach_pdays", 0);
        m[M_NIGHTN] = s.geti("con_ach_nightn", 0);
        m[M_MORNN] = s.geti("con_ach_mornn", 0);
        m[M_WENDN] = s.geti("con_ach_wendn", 0);
        return m;
    }

    static long unlockedAt(Store s, String id) {
        for (String e : s.gets("con_ach_u", "").split(";")) {
            int i = e.indexOf(':');
            if (i > 0 && e.substring(0, i).equals(id)) {
                try { return Long.parseLong(e.substring(i + 1)); } catch (Exception ignored) { }
            }
        }
        return 0;
    }

    static int unlockedCount(Store s) {
        int n = 0;
        for (A a : ALL) if (unlockedAt(s, a.id) > 0) n++;
        return n;
    }

    /** membuka pencapaian yang syaratnya sudah terpenuhi; yang baru ditaruh di antrean tampilan */
    static void check(Store s, int[] m) {
        StringBuilder u = new StringBuilder(s.gets("con_ach_u", ""));
        StringBuilder pend = new StringBuilder(s.gets("con_ach_p", ""));
        boolean ch = false;
        long now = System.currentTimeMillis();
        for (int pass = 0; pass < 2; pass++)
        for (A a : ALL) {
            if (a.metric == M_META) {
                int got = 0;
                for (A b : ALL) if (b.metric != M_META || b.goal != -1) { if (unlockedAt(s, b.id) > 0 || u.indexOf(b.id + ":") == 0 || u.indexOf(";" + b.id + ":") >= 0) got++; }
                m[M_META] = got;
            }
            int goal = goalOf(a);
            if (m[a.metric] >= goal && unlockedAt(s, a.id) == 0 && !(u.indexOf(a.id + ":") == 0 || u.indexOf(";" + a.id + ":") >= 0)) {
                if (u.length() > 0) u.append(';');
                u.append(a.id).append(':').append(now);
                if (pend.length() > 0) pend.append(';');
                pend.append(a.id);
                ch = true;
            }
        }
        if (ch) { s.puts("con_ach_u", u.toString()); s.puts("con_ach_p", pend.toString()); }
    }

    static List<A> takePending(Store s) {
        List<A> out = new ArrayList<>();
        String p = s.gets("con_ach_p", "");
        if (p.isEmpty()) return out;
        s.puts("con_ach_p", "");
        for (String id : p.split(";")) for (A a : ALL) if (a.id.equals(id)) out.add(a);
        return out;
    }

    static String dateText(long t) { return new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(new Date(t)); }
}
