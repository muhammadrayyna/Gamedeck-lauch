package app.gamedeck;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kenangan karakter. Miru dan Nova mengingat hal kecil: catatan yang kamu titipkan lewat chat ("ingat ..."),
 * game yang terakhir dimainkan, berapa hari berturut-turut kamu mampir, dan sudah berapa lama kalian kenal.
 * Semua disimpan di HP ini saja (SharedPreferences), tidak ada yang dikirim keluar.
 * Teks sudah dua bahasa: tiap kalimat memakai t(indonesia, english).
 */
final class Memory {
    private Memory() { }

    static final int MAX = 12, MAXLEN = 90;
    private static final String NOTES = "mem_notes", FIRST = "mem_first", DAY = "mem_day", STREAK = "mem_streak",
            NEWDAY = "mem_new", LG = "mem_lg", LGAT = "mem_lgAt", MS = "mem_ms", CD = "mem_cd";

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private static long gl(Store s, String k) {
        try { return Long.parseLong(s.gets(k, "0")); } catch (Exception e) { return 0; }
    }

    // ------------------------------------------------------------------ catatan

    static List<String> notes(Store s) {
        List<String> r = new ArrayList<>();
        for (String x : s.gets(NOTES, "").split("\n")) if (!x.trim().isEmpty()) r.add(x.trim());
        return r;
    }

    private static void saveNotes(Store s, List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String x : l) { if (sb.length() > 0) sb.append('\n'); sb.append(x); }
        s.puts(NOTES, sb.toString());
    }

    private static String clean(String x) {
        String n = x.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
        n = n.replaceAll("^[\"'\u201C\u201D]+|[\"'\u201C\u201D]+$", "").trim();
        if (n.length() > MAXLEN) n = n.substring(0, MAXLEN).trim() + "\u2026";
        return n;
    }

    // ------------------------------------------------------------------ perintah chat

    private static final Pattern SAVE = Pattern.compile(
            "^\\s*(?:tolong\\s+|please\\s+)?(?:(?:ingat|catat)(?:lah)?(?:\\s+(?:bahwa|ya|ini))?|remember(?:\\s+that)?)\\s*[:,\\-]?\\s+(.{2,})$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LIST = Pattern.compile(
            "(apa\\s+(?:yang\\s+)?kamu\\s+ingat|kamu\\s+ingat\\s+apa|daftar\\s+kenangan|^\\s*kenangan(?:mu)?\\s*$|what\\s+do\\s+you\\s+remember|your\\s+memories|^\\s*memories\\s*$|what\\s+(?:is|'s)\\s+in\\s+your\\s+memory)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FORGET_ALL = Pattern.compile(
            "^\\s*(?:lupakan|hapus|forget|delete|clear)\\s+(?:semua|seluruh|everything|all)(?:\\s+(?:kenangan|catatan|memories|notes))?\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FORGET_N = Pattern.compile(
            "^\\s*(?:lupakan|hapus|forget|delete)\\s+(?:nomor\\s+|no\\.?\\s*|catatan\\s+|number\\s+|note\\s+|#)?(\\d{1,2})\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FORGET_LAST = Pattern.compile(
            "^\\s*(?:lupakan|hapus|forget|delete)\\s+(?:yang\\s+)?(?:terakhir|last(?:\\s+one)?)\\s*$", Pattern.CASE_INSENSITIVE);

    /** null bila bukan perintah kenangan. {@code raw} = teks asli pengguna (huruf besar dan tanda baca dipertahankan) */
    static String command(Store s, String raw) {
        if (raw == null) return null;
        boolean nv = Persona.nova(s);
        Matcher m;

        if (FORGET_ALL.matcher(raw).find()) {
            s.puts(NOTES, "");
            s.puts(LG, "");
            s.puts(LGAT, "0");
            s.puts(STREAK, "0");
            s.puts(MS, "0");
            s.puts(FIRST, Long.toString(System.currentTimeMillis()));
            return nv ? t("B-baik… semua kenangan kuhapus. Kita mulai dari awal lagi.", "O-okay\u2026 I erased every memory. We start fresh.")
                    : t("Oke, semua kenangan sudah kulupakan. Kita mulai dari awal lagi ya!", "Okay, I forgot every memory. Let's start fresh!");
        }
        if (FORGET_LAST.matcher(raw).find()) {
            List<String> l = notes(s);
            if (l.isEmpty()) return nv ? t("Belum ada catatan yang bisa kulupakan.", "There's no note to forget yet.")
                    : t("Belum ada catatan yang bisa kulupakan.", "There's no note to forget yet.");
            String gone = l.remove(l.size() - 1);
            saveNotes(s, l);
            return nv ? t("B-baik. Aku sudah lupa: \u201C", "O-okay. I forgot: \u201C") + gone + "\u201D"
                    : t("Oke, sudah kulupakan: \u201C", "Okay, forgotten: \u201C") + gone + "\u201D";
        }
        m = FORGET_N.matcher(raw);
        if (m.find()) {
            List<String> l = notes(s);
            int n = Integer.parseInt(m.group(1));
            if (n < 1 || n > l.size()) return t("Tidak ada catatan nomor ", "There is no note number ") + n + t(". Ketik \"kenangan\" untuk melihat daftarnya.", ". Type \"memories\" to see the list.");
            String gone = l.remove(n - 1);
            saveNotes(s, l);
            return nv ? t("B-baik. Aku sudah lupa: \u201C", "O-okay. I forgot: \u201C") + gone + "\u201D"
                    : t("Oke, sudah kulupakan: \u201C", "Okay, forgotten: \u201C") + gone + "\u201D";
        }
        if (LIST.matcher(raw).find()) return listAll(s, nv);
        m = SAVE.matcher(raw);
        if (m.find()) {
            String note = clean(m.group(1));
            if (note.length() < 2) return null;
            List<String> l = notes(s);
            for (String x : l) if (x.equalsIgnoreCase(note)) {
                return nv ? t("Itu sudah kuingat kok.", "I already remember that.") : t("Itu sudah kuingat kok!", "I already remember that!");
            }
            l.add(note);
            while (l.size() > MAX) l.remove(0);
            saveNotes(s, l);
            Bond.addMain(s, 3);
            if (nv) return t("B-baik, akan kuingat: \u201C", "O-okay, I'll remember: \u201C") + note + t("\u201D. Tersimpan di HP ini saja.", "\u201D. It's saved on this phone only.");
            return t("Oke, aku ingat! \u201C", "Okay, I'll remember! \u201C") + note + t("\u201D. Tersimpan di HP ini saja, tenang.", "\u201D. It's saved on this phone only, don't worry.");
        }
        return null;
    }

    private static String listAll(Store s, boolean nv) {
        StringBuilder b = new StringBuilder();
        b.append(nv ? t("Ini yang kuingat tentangmu\u2026", "Here is what I remember about you\u2026")
                : t("Ini yang kuingat tentangmu!", "Here is what I remember about you!"));
        String nm = NameGate.get(s);
        if (!nm.isEmpty()) b.append("\n\u2022 ").append(t("Namamu ", "Your name is ")).append(nm);
        long first = gl(s, FIRST);
        if (first > 0) {
            long d = (System.currentTimeMillis() - first) / 86400000L;
            b.append("\n\u2022 ").append(d <= 0 ? t("Kita baru berkenalan hari ini", "We just met today")
                    : t("Kita sudah kenal ", "We have known each other for ") + d + t(" hari", d == 1 ? " day" : " days"));
        }
        long st = gl(s, STREAK);
        if (st >= 2) b.append("\n\u2022 ").append(t("Kamu mampir ", "You dropped by ")).append(st).append(t(" hari berturut-turut", " days in a row"));
        String lg = s.gets(LG, "");
        long lgAt = gl(s, LGAT);
        if (!lg.isEmpty() && lgAt > 0) b.append("\n\u2022 ").append(t("Game terakhirmu ", "Your last game was ")).append(lg).append(" (").append(Fmt.ago(lgAt)).append(")");
        List<String> l = notes(s);
        if (l.isEmpty()) {
            b.append("\n\n").append(t("Belum ada catatan. Titip sesuatu dengan mengetik, misalnya: ingat aku suka kopi.",
                    "No notes yet. Leave me one by typing, for example: remember I like coffee."));
        } else {
            b.append("\n\n").append(t("Catatanmu:", "Your notes:"));
            for (int i = 0; i < l.size(); i++) b.append("\n").append(i + 1).append(". ").append(l.get(i));
            b.append("\n\n").append(t("Hapus dengan: lupakan 2, lupakan terakhir, atau lupakan semua.",
                    "Remove with: forget 2, forget last, or forget all."));
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ pencatat otomatis

    private static String day(Calendar c) { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(c.getTime()); }

    /** dipanggil sekali tiap aplikasi dibuka: menghitung hari berturut-turut dan tanggal berkenalan */
    static void touch(Store s) {
        try {
            long now = System.currentTimeMillis();
            if (gl(s, FIRST) <= 0) s.puts(FIRST, Long.toString(now));
            Calendar c = Calendar.getInstance();
            String today = day(c);
            String last = s.gets(DAY, "");
            if (today.equals(last)) return;
            c.add(Calendar.DAY_OF_MONTH, -1);
            long st = last.equals(day(c)) ? gl(s, STREAK) + 1 : 1;
            s.puts(STREAK, Long.toString(st));
            s.puts(DAY, today);
            s.puts(NEWDAY, "1");
            Bond.addMain(s, 5);
            Bond.add(s, !Persona.nova(s), 2);
        } catch (Throwable ignored) {
        }
    }

    /** mengingat game yang paling baru dimainkan */
    static void observe(Store s, List<GameInfo> games) {
        try {
            GameInfo best = null;
            long at = 0;
            for (GameInfo g : games) {
                long p = s.lastPlayed(g.pkg);
                if (p > at) { at = p; best = g; }
            }
            if (best != null && at > gl(s, LGAT)) {
                s.puts(LG, best.label);
                s.puts(LGAT, Long.toString(at));
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ ucapan

    private static MiruCue.Line L(String tx, String e) { return MiruCue.L(tx, e); }

    private static List<MiruCue.Line> noteLine(Store s, String note, boolean nv) {
        if (nv) return MiruCue.of(L(t("A-aku masih ingat catatanmu\u2026", "I still remember your note\u2026"), "malu"), L("\u201C" + note + "\u201D", "senang"));
        return MiruCue.of(L(t("Oh iya! Kamu pernah titip ini padaku:", "Oh right! You once left this with me:"), "berpikir"), L("\u201C" + note + "\u201D", "senang"));
    }

    private static List<MiruCue.Line> lastGameLine(Store s, boolean nv) {
        String lg = s.gets(LG, "");
        long at = gl(s, LGAT);
        if (lg.isEmpty() || at <= 0) return null;
        long h = (System.currentTimeMillis() - at) / 3600000L;
        if (h < 18 || h > 24 * 5) return null;
        long d = Math.max(1, h / 24);
        if (nv) return MiruCue.of(L(t("Terakhir kamu main ", "Last time you played ") + lg + t(", ", ", ") + d + t(d == 1 ? " hari lalu." : " hari lalu.", d == 1 ? " day ago." : " days ago."), "idle"),
                L(t("M-mau lanjut hari ini?", "W-want to continue today?"), "malu"));
        return MiruCue.of(L(t("Terakhir kamu main ", "Last time you played ") + lg + ", " + d + t(" hari lalu.", d == 1 ? " day ago." : " days ago."), "idle"),
                L(t("Lanjut lagi yuk?", "Shall we go again?"), "senang"));
    }

    /** sapaan kenangan saat aplikasi dibuka; null bila tidak ada atau masih jeda */
    static List<MiruCue.Line> greet(Store s, List<GameInfo> games, Random rnd) {
        try {
            observe(s, games);
            boolean nv = Persona.nova(s);
            long now = System.currentTimeMillis();
            boolean isNew = "1".equals(s.gets(NEWDAY, ""));
            s.puts(NEWDAY, "0");

            long first = gl(s, FIRST);
            long days = first > 0 ? (now - first) / 86400000L : 0;
            long ms = gl(s, MS);
            long[] marks = {7, 30, 100, 365};
            for (long mk : marks) {
                if (days >= mk && mk > ms) {
                    s.puts(MS, Long.toString(mk));
                    s.puts(CD, Long.toString(now));
                    if (nv) return MiruCue.of(L(t("Hari ini sudah ", "Today it has been ") + mk + t(" hari kita saling kenal\u2026", " days since we met\u2026"), "malu"),
                            L(t("T-terima kasih sudah sering datang.", "T-thank you for visiting so often."), "senang"));
                    return MiruCue.of(L(t("Tahu nggak? Hari ini sudah ", "Guess what? It has been ") + mk + t(" hari kita kenal!", " days since we met!"), "kaget"),
                            L(t("Terima kasih sudah menemaniku, ya.", "Thanks for keeping me company."), "senang"));
                }
            }
            if (now - gl(s, CD) < 6L * 3600000L) return null;

            long st = gl(s, STREAK);
            if (isNew && st >= 3 && rnd.nextInt(100) < 75) {
                s.puts(CD, Long.toString(now));
                if (nv) return MiruCue.of(L(t("Sudah ", "It's been ") + st + t(" hari berturut-turut kamu mampir\u2026", " days in a row that you came by\u2026"), "malu"),
                        L(t("A-aku senang.", "I-I'm happy."), "senang"));
                return MiruCue.of(L(t("Wah, ", "Wow, ") + st + t(" hari berturut-turut kamu mampir!", " days in a row you've dropped by!"), "kaget"),
                        L(t("Aku senang banget. Pertahankan ya!", "That makes me so happy. Keep it up!"), "senang"));
            }
            List<List<MiruCue.Line>> pool = new ArrayList<>();
            List<MiruCue.Line> lg = lastGameLine(s, nv);
            if (lg != null) pool.add(lg);
            List<String> ns = notes(s);
            if (!ns.isEmpty()) pool.add(noteLine(s, ns.get(rnd.nextInt(ns.size())), nv));
            if (pool.isEmpty()) return null;
            s.puts(CD, Long.toString(now));
            return pool.get(rnd.nextInt(pool.size()));
        } catch (Throwable e) {
            return null;
        }
    }

    /** bahan tambahan untuk ucapan acak sehari-hari */
    static List<List<MiruCue.Line>> ambient(Store s, Random rnd) {
        List<List<MiruCue.Line>> r = new ArrayList<>();
        try {
            boolean nv = Persona.nova(s);
            List<String> ns = notes(s);
            if (!ns.isEmpty()) r.add(noteLine(s, ns.get(rnd.nextInt(ns.size())), nv));
            List<MiruCue.Line> lg = lastGameLine(s, nv);
            if (lg != null) r.add(lg);
        } catch (Throwable ignored) {
        }
        return r;
    }
}
