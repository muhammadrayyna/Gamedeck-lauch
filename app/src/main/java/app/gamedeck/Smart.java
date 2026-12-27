package app.gamedeck;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Kecerdasan obrolan tanpa internet: hitung, jam dan tanggal, statistik main pribadi, saran game dengan
 * tindak lanjut (ya / tidak / kenapa / yang lain), perasaan tambahan, koreksi salah ketik, dan pertanyaan
 * balik saat belum paham. Semua dihitung di perangkat; tidak ada data yang keluar.
 * Offline chat smarts: math, time/date, personal play stats, game suggestions with follow-ups, extra
 * feelings, typo correction and clarifying questions. Everything runs on the device.
 */
final class Smart {
    private Smart() { }

    static final int NONE = 0, SUGGEST = 1, JOKE = 2;
    static int ctx = NONE;
    static GameInfo pending;
    private static long ctxAt;
    /** diisi bila jawaban meminta game dijalankan */
    static GameInfo launch;
    private static final List<String> shown = new ArrayList<>();

    private static boolean en() { return I18n.isEn(); }

    private static String v(Store s, String miId, String miEn, String noId, String noEn) {
        boolean nv = Persona.nova(s);
        return en() ? (nv ? noEn : miEn) : (nv ? noId : miId);
    }

    private static String pick(Random r, String... a) { return a[r.nextInt(a.length)]; }

    private static boolean m(String q, String re) { return java.util.regex.Pattern.compile(re).matcher(q).find(); }

    // ------------------------------------------------------------------ pintu masuk

    static String handle(Store s, List<GameInfo> games, String raw, String q, Random rnd, String who) {
        launch = null;
        String l = raw.toLowerCase(Locale.ROOT).trim();
        String call = who.isEmpty() ? "" : ", " + who;

        String f = followUp(s, games, l, rnd, call);
        if (f != null) return f;
        ctx = NONE; // bukan tindak lanjut: lupakan konteks lama

        String ma = math(s, l);
        if (ma != null) { ctx = NONE; return ma; }
        String tm = time(s, l, call);
        if (tm != null) { ctx = NONE; return tm; }
        String st = stats(s, games, l, rnd, call);
        if (st != null) return st;
        String em = feelings(s, l, rnd, call);
        if (em != null) { ctx = NONE; return em; }
        return null;
    }

    /** dicatat Bot setelah jawaban lain, agar "lagi" setelah lelucon dimengerti */
    static void note(String l) {
        if (m(l, "lelucon|bercanda|jokes?\\b|hibur|tell me a joke")) { ctx = JOKE; ctxAt = System.currentTimeMillis(); }
    }

    // ------------------------------------------------------------------ tindak lanjut

    private static String followUp(Store s, List<GameInfo> games, String l, Random rnd, String call) {
        boolean yes = m(l, "^(iya|ya|yap|yup|oke|ok|okay|boleh|gas|ayo|mau|yes|sure|yeah|let'?s go|go)( .*)?$");
        boolean no = m(l, "^(tidak|gak|nggak|ga|enggak|engga|nope|no|nah)( .*)?$");
        boolean other = m(l, "^(yang lain|lainnya|lagi|lagi dong|another|next|something else|else)( .*)?$");
        boolean why = m(l, "^(kenapa|why|kok gitu|alasannya)( .*)?\\??$");
        if (System.currentTimeMillis() - ctxAt > 120000L) ctx = NONE;
        if (ctx == SUGGEST && pending != null) {
            if (yes) {
                GameInfo g = pending;
                launch = g;
                ctx = NONE;
                return v(s, "Siap, gas " + g.label + "! Selamat bermain" + call + "!", "Alright, launching " + g.label + "! Have fun" + call + "!",
                        "B-baik… kubukakan " + g.label + ". Selamat bermain" + call + ".", "O-okay… opening " + g.label + ". Have fun" + call + ".");
            }
            if (no || other) {
                GameInfo g = suggest(s, games, rnd, pending);
                if (g == null) { ctx = NONE; return v(s, "Hmm, cuma itu yang kepikiran. Mau kubukakan rak saja?", "Hmm, that's all I can think of. Want me to open the shelf?",
                        "U-umm, hanya itu yang terpikir olehku.", "U-um, that's all I can think of."); }
                pending = g;
                ctxAt = System.currentTimeMillis();
                return suggestLine(s, g, call, true);
            }
            if (why) return reason(s, pending);
        }
        if (ctx == JOKE && (other || yes || m(l, "^(satu lagi|again|one more)( .*)?$"))) {
            ctx = JOKE;
            ctxAt = System.currentTimeMillis();
            return Persona.nova(s) ? NovaVoice.joke(rnd) : Bot.JOKES[rnd.nextInt(Bot.JOKES.length)];
        }
        return null;
    }

    // ------------------------------------------------------------------ hitung

    private static String math(Store s, String l) {
        String e = l.replace("×", "*").replace("÷", "/").replace(" x ", "*").replace(":", "/").replace(",", ".");
        boolean kw = m(l, "berapa|hitung|calculate|what is|what's|=");
        if (!kw && !l.replaceAll("[0-9+\\-*/^%().,:\\sx×÷]", "").isEmpty()) return null;
        if (!kw && m(l, "\\d+\\s*-\\s*\\d+\\s*-\\s*\\d+")) return null;
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("[0-9(][0-9+\\-*/^%().\\s]*[0-9)]").matcher(e);
        String best = null;
        while (mm.find()) if (best == null || mm.group().length() > best.length()) best = mm.group();
        if (best == null || !best.matches(".*[+\\-*/^%].*") || best.length() > 60) return null;
        try {
            double r = new Expr(best).parse();
            if (Double.isNaN(r) || Double.isInfinite(r)) return v(s, "Hmm, itu tidak bisa dihitung. Pembagian dengan nol, mungkin?", "Hmm, that can't be calculated. Division by zero, maybe?",
                    "I-itu tidak bisa dihitung… mungkin dibagi nol?", "T-that can't be calculated… maybe a division by zero?");
            String out = Math.abs(r - Math.rint(r)) < 1e-9 && Math.abs(r) < 1e15 ? String.valueOf((long) Math.rint(r))
                    : String.format(Locale.US, "%.4f", r).replaceAll("0+$", "").replaceAll("\\.$", "");
            return best.trim() + " = " + out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** pengurai ekspresi: + - * / % ^ dan tanda kurung */
    private static final class Expr {
        final String s; int p;
        Expr(String s) { this.s = s.replace(" ", ""); }
        double parse() { double v = add(); if (p != s.length()) throw new IllegalStateException(); return v; }
        double add() { double v = mul(); while (p < s.length() && (s.charAt(p) == '+' || s.charAt(p) == '-')) { char c = s.charAt(p++); double r = mul(); v = c == '+' ? v + r : v - r; } return v; }
        double mul() { double v = pow(); while (p < s.length() && "*/%".indexOf(s.charAt(p)) >= 0) { char c = s.charAt(p++); double r = pow(); v = c == '*' ? v * r : c == '/' ? v / r : v % r; } return v; }
        double pow() { double b = un(); if (p < s.length() && s.charAt(p) == '^') { p++; return Math.pow(b, pow()); } return b; }
        double un() { if (p < s.length() && s.charAt(p) == '-') { p++; return -un(); } return atom(); }
        double atom() {
            if (p < s.length() && s.charAt(p) == '(') { p++; double v = add(); if (p >= s.length() || s.charAt(p) != ')') throw new IllegalStateException(); p++; return v; }
            int a = p;
            while (p < s.length() && (Character.isDigit(s.charAt(p)) || s.charAt(p) == '.')) p++;
            if (a == p) throw new IllegalStateException();
            return Double.parseDouble(s.substring(a, p));
        }
    }

    // ------------------------------------------------------------------ jam dan tanggal

    private static final String[] HARI = {"Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"};
    private static final String[] BULAN = {"Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"};
    private static final String[] DAY_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] MON_EN = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};

    private static String time(Store s, String l, String call) {
        Calendar c = Calendar.getInstance();
        int d = c.get(Calendar.DAY_OF_WEEK) - 1, dd = c.get(Calendar.DAY_OF_MONTH), mo = c.get(Calendar.MONTH), yy = c.get(Calendar.YEAR);
        String hm = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        boolean tm = m(l, "jam berapa|pukul berapa|what time|the time");
        boolean dt = m(l, "hari apa|tanggal berapa|tanggal hari ini|what day|what'?s the date|today'?s date|hari ini tanggal");
        if (!tm && !dt) return null;
        if (tm && dt) {
            return en() ? DAY_EN[d] + ", " + MON_EN[mo] + " " + dd + ", " + yy + ", " + hm + "."
                    : "Sekarang " + HARI[d] + ", " + dd + " " + BULAN[mo] + " " + yy + ", pukul " + hm + ".";
        }
        if (tm) {
            int h = c.get(Calendar.HOUR_OF_DAY);
            String note = h >= 23 || h < 4 ? v(s, " Sudah larut, jangan lupa tidur ya.", " It's late, don't forget to sleep.", " S-sudah larut… jangan lupa istirahat.", " I-it's late… don't forget to rest.") : "";
            return (en() ? "It's " + hm + " now." : "Sekarang pukul " + hm + ".") + note;
        }
        return en() ? "Today is " + DAY_EN[d] + ", " + MON_EN[mo] + " " + dd + ", " + yy + "."
                : "Hari ini " + HARI[d] + ", " + dd + " " + BULAN[mo] + " " + yy + ".";
    }

    // ------------------------------------------------------------------ statistik dan saran

    private static String stats(Store s, List<GameInfo> games, String l, Random rnd, String call) {
        if (games == null || games.isEmpty()) {
            if (m(l, "paling sering|rekomendasi|saranin|sarankan|main apa|recommend|what should i play|belum pernah"))
                return v(s, "Raknya masih kosong. Tambahkan game dulu ya" + call + ".", "Your shelf is empty. Add some games first" + call + ".",
                        "R-raknya masih kosong… tambahkan game dulu, ya.", "T-the shelf is empty… please add some games first.");
            return null;
        }
        if (m(l, "paling sering.*(main|buka|mainkan)|most played|game favorit(ku| saya)|favorit(ku| saya)")) {
            GameInfo top = null;
            long tc = 0;
            for (GameInfo g : games) { long n = s.launchCount(g.pkg); if (n > tc) { tc = n; top = g; } }
            if (top == null) return v(s, "Belum ada catatan main. Buka satu game dulu, nanti kuingat!", "No play history yet. Open a game and I'll remember!",
                    "B-belum ada catatan… buka satu game dulu, nanti kucatat.", "N-no history yet… open a game and I'll note it.");
            return v(s, "Yang paling sering kamu buka: " + top.label + " (" + tc + " kali). Pantas kamu suka!", "Your most played: " + top.label + " (" + tc + " times). No wonder you like it!",
                    "Yang paling sering kamu buka: " + top.label + " (" + tc + " kali)… sepertinya itu favoritmu.", "Your most played: " + top.label + " (" + tc + " times)… it seems to be your favorite.");
        }
        if (m(l, "berapa kali.*(main|buka|mainkan)|how many times.*(play|open)")) {
            GameInfo g = byName(games, l);
            if (g == null) return null;
            long n = s.launchCount(g.pkg);
            return v(s, g.label + " sudah kamu buka " + n + " kali" + (n == 0 ? ". Belum pernah, nih!" : "."), "You've opened " + g.label + " " + n + " times" + (n == 0 ? ". Never yet!" : "."),
                    g.label + " sudah kamu buka " + n + " kali.", "You've opened " + g.label + " " + n + " times.");
        }
        if (m(l, "terakhir (main|buka|kumainkan|kubuka)|last (played|opened)|main apa terakhir")) {
            GameInfo last = null;
            long lt = 0;
            for (GameInfo g : games) { long t = s.lastPlayed(g.pkg); if (t > lt) { lt = t; last = g; } }
            if (last == null) return v(s, "Belum ada game yang kamu buka.", "You haven't opened any game yet.", "B-belum ada game yang kamu buka.", "Y-you haven't opened any game yet.");
            long hrs = (System.currentTimeMillis() - lt) / 3600000L;
            String when = hrs < 1 ? v(s, "barusan", "just now", "barusan", "just now") : hrs < 24 ? hrs + (en() ? " hours ago" : " jam lalu") : (hrs / 24) + (en() ? " days ago" : " hari lalu");
            return v(s, "Terakhir kamu main " + last.label + " (" + when + ").", "Last you played " + last.label + " (" + when + ").",
                    "Terakhir kamu main " + last.label + " (" + when + ").", "Last you played " + last.label + " (" + when + ").");
        }
        if (m(l, "belum pernah (aku |ku)?(main|dimainkan|kumainkan|kubuka|dibuka)|never played|not played")) {
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (GameInfo g : games) if (s.launchCount(g.pkg) == 0) { if (n < 6) sb.append("\u2022 ").append(g.label).append("\n"); n++; }
            if (n == 0) return v(s, "Wah, semua game di rakmu sudah pernah dibuka. Rajin!", "Wow, you've opened every game on your shelf. Dedicated!",
                    "S-semua game sudah pernah kamu buka… hebat.", "Y-you've opened every game… impressive.");
            return (en() ? "Not played yet (" + n + "):\n" : "Belum pernah dimainkan (" + n + "):\n") + sb.toString().trim()
                    + (n > 6 ? (en() ? "\n…and more." : "\n…dan lainnya.") : "");
        }
        if (m(l, "rekomendasi|rekomendasikan|saranin|sarankan|recommend|suggest.*game|game apa (yang )?(enak|bagus|seru|cocok)|main apa (ya|enaknya|nih|sekarang|hari ini)|what (should|shall) i play|bingung (mau )?main")) {
            shown.clear();
            GameInfo g = suggest(s, games, rnd, null);
            if (g == null) return null;
            pending = g;
            ctx = SUGGEST;
            ctxAt = System.currentTimeMillis();
            return suggestLine(s, g, call, false);
        }
        return null;
    }

    private static GameInfo byName(List<GameInfo> games, String l) {
        GameInfo best = null;
        int bl = 0;
        for (GameInfo g : games) {
            String n = g.label.toLowerCase(Locale.ROOT);
            if (l.contains(n) && n.length() > bl) { best = g; bl = n.length(); }
        }
        return best;
    }

    /** pilih game: yang belum pernah dibuka diutamakan, lalu yang sudah lama tidak dimainkan */
    private static GameInfo suggest(Store s, List<GameInfo> games, Random rnd, GameInfo not) {
        if (not != null) shown.add(not.pkg);
        List<GameInfo> pool = new ArrayList<>();
        for (GameInfo g : games) if (!shown.contains(g.pkg) && (not == null || !g.pkg.equals(not.pkg))) pool.add(g);
        if (pool.isEmpty()) { shown.clear(); return null; }
        List<GameInfo> fresh = new ArrayList<>(), old = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (GameInfo g : pool) {
            if (s.launchCount(g.pkg) == 0) fresh.add(g);
            else if (now - s.lastPlayed(g.pkg) > 3L * 24 * 3600 * 1000) old.add(g);
        }
        List<GameInfo> from = !fresh.isEmpty() && rnd.nextInt(3) > 0 ? fresh : !old.isEmpty() ? old : pool;
        return from.get(rnd.nextInt(from.size()));
    }

    private static String suggestLine(Store s, GameInfo g, String call, boolean again) {
        long n = s.launchCount(g.pkg);
        String why = n == 0 ? v(s, "Kamu belum pernah membukanya!", "You've never opened it!", "kamu belum pernah membukanya…", "you've never opened it…")
                : v(s, "Sudah lama tidak kamu mainkan.", "You haven't played it in a while.", "sudah lama tidak kamu mainkan…", "you haven't played it in a while…");
        return v(s, (again ? "Hmm, kalau begitu " : "Bagaimana kalau ") + g.label + "? " + why + " Mau kubukakan? (ya / tidak)",
                (again ? "Hmm, then how about " : "How about ") + g.label + "? " + why + " Shall I open it? (yes / no)",
                (again ? "K-kalau begitu… " : "M-mungkin… ") + g.label + "? " + why + " Mau kubukakan? (ya / tidak)",
                (again ? "T-then… " : "M-maybe… ") + g.label + "? " + why + " Shall I open it? (yes / no)");
    }

    private static String reason(Store s, GameInfo g) {
        long n = s.launchCount(g.pkg);
        if (n == 0) return v(s, "Karena " + g.label + " ada di rakmu tapi belum pernah kamu buka. Siapa tahu seru! Mau kubukakan?",
                "Because " + g.label + " is on your shelf but you've never opened it. It might be fun! Shall I open it?",
                "K-karena " + g.label + " ada di rakmu, tapi belum pernah dibuka… mau kubukakan?", "B-because " + g.label + " is on your shelf but never opened… shall I open it?");
        long days = (System.currentTimeMillis() - s.lastPlayed(g.pkg)) / 86400000L;
        return v(s, "Karena terakhir kamu main " + g.label + " " + days + " hari lalu, dan sudah " + n + " kali kamu buka. Kangen kan? Mau kubukakan?",
                "Because you last played " + g.label + " " + days + " days ago, and you've opened it " + n + " times. Missing it? Shall I open it?",
                "K-karena terakhir kamu main " + g.label + " " + days + " hari lalu… mau kubukakan?", "B-because you last played " + g.label + " " + days + " days ago… shall I open it?");
    }

    // ------------------------------------------------------------------ perasaan tambahan

    private static String feelings(Store s, String l, Random rnd, String call) {
        if (l.length() > 80) return null;
        boolean nv = Persona.nova(s);
        if (m(l, "kesal|bete|marah|emosi|jengkel|annoyed|angry|furious|frustrat|pissed")) {
            return en() ? (nv ? pick(rnd, "T-that sounds frustrating… take a slow breath. I'm here if you want to vent.", "I-I'm sorry that happened. Maybe step away for a minute? I'll wait.")
                    : pick(rnd, "Ugh, that sounds annoying! Take a deep breath. Want to vent, or play something to cool off?", "Hey, I'm on your side! Water, deep breath, then we play something light, okay?"))
                    : (nv ? pick(rnd, "I-itu pasti menjengkelkan… tarik napas pelan-pelan dulu. Aku di sini kalau mau cerita.", "M-maaf itu terjadi… mungkin menjauh dari layar sebentar? Aku menunggu.")
                    : pick(rnd, "Duh, pasti nyebelin banget! Tarik napas dalam dulu. Mau cerita, atau main yang ringan buat dinginin kepala?", "Aku di pihakmu! Minum air, tarik napas, terus kita main yang santai ya" + call + "?"));
        }
        if (m(l, "takut|cemas|khawatir|gugup|deg degan|nervous|anxious|scared|worried|afraid")) {
            return en() ? (nv ? pick(rnd, "I-it's okay to feel that way… one small step at a time. I'm here with you.", "T-take it slowly. You've handled hard things before.")
                    : pick(rnd, "It's okay to feel nervous! One step at a time, and I'm cheering for you!", "Deep breath… you've got this" + call + "! Want a distraction while you wait?"))
                    : (nv ? pick(rnd, "W-wajar kok merasa begitu… satu langkah kecil dulu, ya. Aku menemanimu.", "P-pelan-pelan saja. Kamu pernah melewati hal yang sulit sebelumnya.")
                    : pick(rnd, "Wajar kok deg-degan! Satu langkah dulu ya, aku mendukungmu!", "Tarik napas… kamu pasti bisa" + call + "! Mau kuhibur dulu sambil menunggu?"));
        }
        if (m(l, "bangga|berhasil|lulus|diterima|lolos|aku menang|i won|i passed|got the job|proud of")) {
            return en() ? (nv ? pick(rnd, "T-that's wonderful… congratulations. You worked hard for it.", "I-I'm really happy for you. Well done.")
                    : pick(rnd, "WOW, congratulations" + call + "! I knew you could do it!", "Yaaay! That deserves a celebration! Tell me everything!"))
                    : (nv ? pick(rnd, "I-itu luar biasa… selamat. Kamu sudah berusaha keras.", "A-aku ikut senang… kerja bagus.")
                    : pick(rnd, "WAH, selamat" + call + "! Aku tahu kamu pasti bisa!", "Yeay! Ini harus dirayakan! Ceritain semuanya dong!"));
        }
        if (m(l, "kangen|rindu|i miss you|miss you")) {
            return en() ? (nv ? "I-I'm here… I missed you too, a little." : "Aww, I'm right here! I missed you too!")
                    : (nv ? "A-aku di sini… aku juga sedikit kangen." : "Aww, aku di sini kok! Aku juga kangen kamu!");
        }
        return null;
    }

    // ------------------------------------------------------------------ salah ketik dan pertanyaan balik

    private static final String[] VOCAB = {"bantuan", "rekap", "statistik", "pustaka", "pengaturan", "tebak", "angka", "lelucon", "tips", "browser",
            "berkas", "studio", "fokus", "album", "widget", "kedekatan", "kenangan", "lupakan", "tema", "ingatkan", "jalankan", "tambah", "kategori",
            "karakter", "warna", "latar", "kartu", "suara", "partikel", "help", "stats", "library", "settings", "joke", "tour", "closeness", "remember"};

    /** perbaiki kata yang salah ketik satu atau dua huruf; null bila tidak ada yang berubah */
    static String correct(String q) {
        String[] w = q.split(" ");
        boolean ch = false;
        for (int i = 0; i < w.length; i++) {
            String t = w[i];
            if (t.length() < 4) continue;
            String best = null;
            int bd = 99;
            for (String v : VOCAB) {
                if (Math.abs(v.length() - t.length()) > 2) continue;
                int d = lev(t, v);
                int lim = v.length() >= 8 ? 2 : 1;
                if (d > 0 && d <= lim && d < bd) { bd = d; best = v; }
                if (d == 0) { best = null; break; }
            }
            if (best != null) { w[i] = best; ch = true; }
        }
        return ch ? String.join(" ", w) : null;
    }

    private static int lev(String a, String b) {
        int[] p = new int[b.length() + 1], c = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            c[0] = i;
            for (int j = 1; j <= b.length(); j++)
                c[j] = Math.min(Math.min(c[j - 1] + 1, p[j] + 1), p[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = p; p = c; c = t;
        }
        return p[b.length()];
    }

    /** saat benar-benar tidak paham: tanya balik dengan contoh yang paling dekat */
    static String clarify(Store s, String q, Random rnd) {
        String[][] cat = {{"bantuan|help|bisa apa", "bantuan"}, {"rekap|statistik|stats|main|game", "rekap"}, {"tebak|angka|guess", "tebak angka"},
                {"lelucon|joke|lucu|hibur", "lelucon"}, {"tema|warna|tampilan|theme|color", "warna acak"}, {"game|rekomendasi|saran", "game apa yang paling sering kumainkan"},
                {"jam|waktu|tanggal|hari|time|date", "jam berapa"}, {"hitung|berapa|math", "berapa 12 x 5"}, {"ingat|catat|remember", "ingat <catatan>"}};
        List<String> sug = new ArrayList<>();
        for (String[] c : cat) {
            for (String k : c[0].split("\\|")) if (q.contains(k)) { sug.add(c[1]); break; }
        }
        String[] def = {"bantuan", "rekap", "tebak angka", "jam berapa"};
        for (String d : def) if (sug.size() < 3 && !sug.contains(d)) sug.add(d);
        String list = "\"" + sug.get(0) + "\", \"" + sug.get(1) + "\"" + (sug.size() > 2 ? en() ? " or \"" + sug.get(2) + "\"" : " atau \"" + sug.get(2) + "\"" : "");
        return v(s, pick(rnd, "Hmm, aku belum nangkap maksudmu. Coba ketik " + list + "?", "Maaf, aku belum paham yang itu. Mungkin maksudmu " + list + "? Atau ketik \"bantuan\"."),
                pick(rnd, "Hmm, I didn't catch that. Try " + list + "?", "Sorry, I don't get that one yet. Maybe " + list + "? Or type \"help\"."),
                pick(rnd, "M-maaf… aku belum paham maksudmu. Mungkin " + list + "?", "U-umm… aku belum mengerti itu. Coba " + list + ", atau ketik \"bantuan\"."),
                pick(rnd, "S-sorry… I don't understand yet. Maybe " + list + "?", "U-um… I'm not sure about that. Try " + list + ", or type \"help\"."));
    }
}
