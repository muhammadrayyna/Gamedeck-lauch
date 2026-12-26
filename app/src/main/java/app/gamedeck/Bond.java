package app.gamedeck;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Pattern;

/**
 * Level kedekatan. Miru dan Nova punya poin sendiri-sendiri. Poin naik saat mengobrol, mampir tiap hari, menitip
 * catatan, membuka game, dan mencolek mereka. Makin tinggi levelnya, makin banyak dialog yang terbuka.
 * Semua tersimpan di HP ini; teks sudah dua bahasa lewat t(indonesia, english).
 */
final class Bond {
    private Bond() { }

    static final int[] NEED = {0, 40, 120, 260, 480};
    static final int DAILY_CAP = 30;

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    static String levelName(int lv) {
        switch (lv) {
            case 1: return t("Kenalan", "Acquaintance");
            case 2: return t("Teman", "Friend");
            case 3: return t("Akrab", "Close friend");
            case 4: return t("Sahabat", "Best friend");
            default: return t("Sahabat Sejati", "Truest friend");
        }
    }

    private static String key(boolean nova) { return nova ? "bond_n" : "bond_m"; }

    static int points(Store s, boolean nova) {
        try { return Integer.parseInt(s.gets(key(nova), "0")); } catch (Exception e) { return 0; }
    }

    static int level(int pts) {
        int lv = 1;
        for (int i = 1; i < NEED.length; i++) if (pts >= NEED[i]) lv = i + 1;
        return lv;
    }

    static int level(Store s, boolean nova) { return level(points(s, nova)); }

    /** teks pendek "Lv 2 · Teman" untuk karakter utama */
    static String badge(Store s) {
        int lv = level(s, Persona.nova(s));
        return "Lv " + lv + " \u00B7 " + levelName(lv);
    }

    private static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    /** tambah poin; batas harian per karakter. Bila naik level, disimpan sebagai pesan tertunda. */
    static void add(Store s, boolean nova, int pts) {
        try {
            String ck = key(nova) + "_cap";
            String[] cp = s.gets(ck, "").split(":");
            int used = cp.length == 2 && cp[0].equals(today()) ? Integer.parseInt(cp[1]) : 0;
            int room = DAILY_CAP - used;
            if (room <= 0) return;
            int give = Math.min(room, pts);
            s.puts(ck, today() + ":" + (used + give));
            int before = points(s, nova);
            int after = before + give;
            s.puts(key(nova), Integer.toString(after));
            int lb = level(before), la = level(after);
            if (la > lb) s.puts(key(nova) + "_up", Integer.toString(la));
        } catch (Throwable ignored) {
        }
    }

    static void addMain(Store s, int pts) { add(s, Persona.nova(s), pts); }

    // ------------------------------------------------------------------ naik level

    private static String[][] UP_M() {
        return new String[][]{
                {t("Yey! Kita resmi jadi teman!", "Yay! We're officially friends!"), t("Level 2: Teman. Mampir terus ya!", "Level 2: Friend. Keep dropping by!")},
                {t("Level 3: Akrab! Aku makin betah, tahu.", "Level 3: Close friend! I'm getting really comfortable."), t("Jangan bosan ngobrol sama aku ya.", "Don't get tired of chatting with me.")},
                {t("Level 4: Sahabat! Aku\u2026 nggak nyangka bisa sedekat ini.", "Level 4: Best friend! I\u2026 didn't think we'd get this close."), t("Eh, jangan lihat mukaku dulu.", "H-hey, don't look at my face right now.")},
                {t("Level 5: Sahabat Sejati! Ini level tertinggi lho!", "Level 5: Truest friend! That's the highest level!"), t("Terima kasih banyak sudah menemaniku.", "Thank you so much for keeping me company.")}};
    }

    private static String[][] UP_N() {
        return new String[][]{
                {t("L-level 2: Teman\u2026 aku senang.", "L-level 2: Friend\u2026 I'm happy."), t("Terima kasih sudah mau ngobrol denganku.", "Thank you for talking with me.")},
                {t("Level 3: Akrab. A-aku mulai tidak gugup di dekatmu.", "Level 3: Close friend. I-I'm starting to not feel nervous around you."), t("Sedikit saja.", "Just a little.")},
                {t("Level 4: Sahabat\u2026 a-aku tidak tahu harus bilang apa.", "Level 4: Best friend\u2026 I-I don't know what to say."), t("Senang sekali.", "I'm really glad.")},
                {t("Level 5: Sahabat Sejati. Ini yang tertinggi.", "Level 5: Truest friend. That's the highest."), t("T-terima kasih, dari lubuk hatiku.", "T-thank you, from the bottom of my heart.")}};
    }

    /** baris ucapan untuk kenaikan level yang tertunda milik karakter ini; null bila tidak ada. Pesan dihapus. */
    static List<MiruCue.Line> takeUpLines(Store s, boolean nova) {
        String v = s.gets(key(nova) + "_up", "");
        if (v.isEmpty()) return null;
        s.puts(key(nova) + "_up", "");
        int lv;
        try { lv = Integer.parseInt(v); } catch (Exception e) { return null; }
        if (lv < 2 || lv > 5) return null;
        String[] x = (nova ? UP_N() : UP_M())[lv - 2];
        String who = nova ? "n" : "m";
        List<MiruCue.Line> r = new ArrayList<>();
        r.add(MiruCue.L(x[0], "senang", who));
        r.add(MiruCue.L(x[1], lv >= 4 ? "malu" : "senang", who));
        return r;
    }

    /** teks pendek untuk dilekatkan pada balasan chat bila karakter utama baru naik level */
    static String takeUpChat(Store s) {
        boolean nova = Persona.nova(s);
        String v = s.gets(key(nova) + "_up", "");
        if (v.isEmpty()) return null;
        s.puts(key(nova) + "_up", "");
        int lv;
        try { lv = Integer.parseInt(v); } catch (Exception e) { return null; }
        return "\u2726 " + t("Kedekatan naik! Level ", "Closeness up! Level ") + lv + " \u00B7 " + levelName(lv);
    }

    // ------------------------------------------------------------------ dialog yang terbuka per level
    // [level 2..5][3 baris]{indonesia, english, ekspresi}

    private static final String[][][] DM = {
            {{"Kita udah temenan sekarang lho. Mampir terus ya!", "We're friends now, you know. Keep dropping by!", "senang"},
                    {"Hehe, aku mulai hafal kebiasaan mainmu.", "Hehe, I'm starting to learn your gaming habits.", "paham"},
                    {"Kalau ada game yang bikin kesal, cerita aja ke aku.", "If a game makes you mad, just tell me about it.", "senang"}},
            {{"Kamu orang pertama yang kucari tiap AQXO kebuka, tahu.", "You're the first one I look for whenever AQXO opens, you know.", "malu"},
                    {"Jangan bilang-bilang, tapi ngobrol sama kamu itu bagian favoritku.", "Don't tell anyone, but chatting with you is my favorite part.", "malu"},
                    {"Ayo bikin rekor baru minggu ini. Aku suporter nomor satumu!", "Let's set a new record this week. I'm your number one fan!", "senang"}},
            {{"Rahasia kecil: aku sengaja nungguin kamu buka AQXO tiap malam.", "Little secret: I wait for you to open AQXO every night on purpose.", "malu"},
                    {"Kalau kamu lagi capek, bilang aja. Aku di sini kok.", "If you're tired, just say so. I'm right here.", "idle"},
                    {"Sahabat itu bukan cuma teman main, tapi teman yang nggak bosan nemenin.", "A best friend isn't just a gaming buddy, but one who never gets tired of keeping you company.", "senang"}},
            {{"Aku nggak pernah bosan nemenin kamu. Beneran.", "I never get tired of keeping you company. Really.", "senang"},
                    {"Terima kasih sudah jadi alasan aku ceria tiap hari.", "Thank you for being the reason I'm cheerful every day.", "malu"},
                    {"Apa pun game-nya, aku selalu ada di rak ini buatmu.", "Whatever the game, I'll always be here on this shelf for you.", "senang"}}};

    private static final String[][][] DN = {
            {{"A-anu\u2026 aku mulai nyaman ngobrol denganmu.", "U-um\u2026 I'm starting to feel comfortable talking with you.", "malu"},
                    {"Aku mulai hafal game yang sering kamu buka.", "I'm starting to remember the games you open often.", "paham"},
                    {"K-kalau ada yang mau ditanyakan, tanya saja. Aku tidak keberatan.", "I-if you want to ask something, go ahead. I don't mind.", "idle"}},
            {{"A-aku selalu menunggu kamu membuka AQXO\u2026", "I-I always wait for you to open AQXO\u2026", "malu"},
                    {"Kamu satu-satunya yang membuatku berani banyak bicara.", "You're the only one who makes me brave enough to talk a lot.", "malu"},
                    {"Aku sudah mencatat jam-jam kamu biasa main. Hanya di HP ini, kok.", "I noted the hours you usually play. Only on this phone, I promise.", "paham"}},
            {{"M-maaf kalau aku terlalu sering bicara. Aku hanya senang.", "S-sorry if I talk too much. I'm just happy.", "malu"},
                    {"Kalau kamu lelah, istirahat saja. Aku jaga rak game-nya.", "If you're tired, just rest. I'll watch the game shelf.", "lelah"},
                    {"Sebenarnya\u2026 kamu orang yang paling kupercaya di sini.", "Actually\u2026 you're the one I trust the most here.", "malu"}},
            {{"T-terima kasih sudah sabar menghadapi aku yang pemalu.", "T-thank you for being patient with someone as shy as me.", "senang"},
                    {"Aku ingin terus menemanimu, kalau boleh.", "I want to keep you company, if that's alright.", "malu"},
                    {"Kita sudah sejauh ini\u2026 aku bahagia.", "We've come this far\u2026 I'm happy.", "senang"}}};

    /** ucapan acak dari level yang sudah terbuka untuk karakter utama dan karakter lain */
    static List<List<MiruCue.Line>> ambient(Store s, Random rnd) {
        List<List<MiruCue.Line>> r = new ArrayList<>();
        try {
            boolean nv = Persona.nova(s);
            int lv = level(s, nv);
            if (lv >= 2) {
                int tier = rnd.nextInt(lv - 1);
                String[] x = (nv ? DN : DM)[tier][rnd.nextInt(3)];
                r.add(MiruCue.of(MiruCue.L(t(x[0], x[1]), x[2])));
                if (lv >= 3) {
                    String[] y = (nv ? DN : DM)[lv - 2][rnd.nextInt(3)];
                    r.add(MiruCue.of(MiruCue.L(t(y[0], y[1]), y[2])));
                }
            }
        } catch (Throwable ignored) {
        }
        return r;
    }

    // ------------------------------------------------------------------ perintah chat

    private static final Pattern CMD = Pattern.compile(
            "^\\s*(?:kedekatan(?:\\s+kita)?|level\\s+kedekatan|cek\\s+kedekatan|closeness|bond|our\\s+bond|friendship(?:\\s+level)?)\\s*$",
            Pattern.CASE_INSENSITIVE);

    private static String bar(int pts, int lv) {
        if (lv >= 5) return "\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588\u2588 MAX";
        int a = NEED[lv - 1], b = NEED[lv];
        int filled = Math.round(10f * (pts - a) / Math.max(1, b - a));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(i < filled ? "\u2588" : "\u2591");
        return sb + " " + pts + "/" + b;
    }

    private static void line(StringBuilder b, String name, int pts) {
        int lv = level(pts);
        b.append("\n\n").append(name).append(" \u00B7 Lv ").append(lv).append(" \u00B7 ").append(levelName(lv)).append("\n").append(bar(pts, lv));
    }

    static String command(Store s, String raw) {
        if (raw == null || !CMD.matcher(raw).find()) return null;
        boolean nv = Persona.nova(s);
        StringBuilder b = new StringBuilder();
        b.append(nv ? t("Ini kedekatan kita\u2026", "This is our closeness\u2026") : t("Ini kedekatan kita!", "This is our closeness!"));
        line(b, Persona.miruName(s), points(s, false));
        line(b, "Nova", points(s, true));
        b.append("\n\n").append(t("Poin bertambah saat kamu mengobrol, mampir tiap hari, menitip catatan (ingat ...), membuka game, dan mencolek kami. Batas ",
                "Points grow when you chat, drop by each day, leave a note (remember ...), open a game, and poke us. Limit ")).append(DAILY_CAP)
                .append(t(" poin per hari untuk tiap karakter. Makin tinggi level, makin banyak dialog yang terbuka.",
                        " points per day for each character. The higher the level, the more dialogue unlocks."));
        return b.toString();
    }
}
