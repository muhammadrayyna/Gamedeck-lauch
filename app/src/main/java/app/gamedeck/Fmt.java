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
        return h > 0 ? h + (I18n.isEn() ? " h " : " j ") + m + " m" : m + " m";
    }

    /** versi pendek untuk label grafik: 45m, 2j, 1j30 */
    public static String shortDur(long ms) {
        long m = ms / 60000;
        if (m <= 0) return "<1m";
        if (m < 60) return m + "m";
        long h = m / 60;
        long r = m % 60;
        String u = I18n.isEn() ? "h" : "j";
        return r == 0 ? h + u : h + u + r;
    }

    public static String ago(long t) {
        boolean en = I18n.isEn();
        if (t <= 0) return en ? "never" : "belum pernah";
        long m = (System.currentTimeMillis() - t) / 60000;
        if (m < 1) return en ? "just now" : "baru saja";
        if (m < 60) return en ? m + " min ago" : m + " mnt lalu";
        long h = m / 60;
        if (h < 24) return en ? h + " h ago" : h + " jam lalu";
        return en ? (h / 24) + (h / 24 == 1 ? " day ago" : " days ago") : (h / 24) + " hari lalu";
    }
}
