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
            M_PHOTO = 8, M_NIGHT = 9, M_MORNING = 10, M_STREAK = 11, M_DAYMAX = 12, M_LIB = 13, M_SET = 14, M_COUNT = 15;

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
    };

    private static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    /** dipanggil saat Konsol dibuka: menghitung hari berturut-turut */
    static void onOpen(Store s) {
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
        if (h < 4) s.puti("con_ach_night", 1);
        if (h >= 5 && h < 8) s.puti("con_ach_morning", 1);
        String t = today();
        if (t.equals(s.gets("con_ach_ld", ""))) s.puti("con_ach_dl", s.geti("con_ach_dl", 0) + 1);
        else { s.puts("con_ach_ld", t); s.puti("con_ach_dl", 1); }
        s.puti("con_ach_daymax", Math.max(s.geti("con_ach_daymax", 0), s.geti("con_ach_dl", 1)));
    }

    static void flag(Store s, String key) { s.puti("con_ach_" + key, 1); }

    static int[] metrics(Context c, Store s, List<GameInfo> games, int favs, int cats) {
        int[] m = new int[M_COUNT];
        int total = 0, tried = 0, single = 0, banners = 0, logos = 0;
        for (GameInfo g : games) {
            int n = (int) s.launchCount(g.pkg);
            total += n;
            if (n > 0) tried++;
            single = Math.max(single, n);
            if (ConsoleMode.bannerImg(c, g.pkg).exists() || ConsoleMode.bannerVid(c, g.pkg).exists()) banners++;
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
        for (A a : ALL) {
            if (m[a.metric] >= a.goal && unlockedAt(s, a.id) == 0) {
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
