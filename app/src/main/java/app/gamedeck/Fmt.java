package app.gamedeck;

public final class Fmt {
    private Fmt() {
    }

    /** 2 j 15 m */
    public static String dur(long ms) {
        long m = ms / 60000;
        if (m <= 0) return ms > 0 ? "<1 m" : "0 m";
        long h = m / 60;
        m = m % 60;
        return h > 0 ? h + " j " + m + " m" : m + " m";
    }

    /** versi pendek untuk label grafik: 45m, 2j, 1j30 */
    public static String shortDur(long ms) {
        long m = ms / 60000;
        if (m <= 0) return "<1m";
        if (m < 60) return m + "m";
        long h = m / 60;
        long r = m % 60;
        return r == 0 ? h + "j" : h + "j" + r;
    }

    public static String ago(long t) {
        if (t <= 0) return "belum pernah";
        long m = (System.currentTimeMillis() - t) / 60000;
        if (m < 1) return "baru saja";
        if (m < 60) return m + " mnt lalu";
        long h = m / 60;
        if (h < 24) return h + " jam lalu";
        return (h / 24) + " hari lalu";
    }
}
