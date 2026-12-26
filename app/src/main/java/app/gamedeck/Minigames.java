package app.gamedeck;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Pattern;

/**
 * Game mini bersama karakter, dimainkan lewat chat: batu-gunting-kertas, tebak game dari ikonnya, dan kuis AQXO.
 * Jawaban lewat tombol saran di ruang chat atau diketik. Skor terbaik tersimpan di HP; selesai bermain menambah
 * poin kedekatan. Semua teks dua bahasa lewat t(indonesia, english).
 */
final class Minigames {
    interface Src { List<GameInfo> games(); }

    /** penanda gambar ikon di awal teks balasan; ruang chat menggantinya dengan gambar */
    static final String ICON = "\u0001ICON:";

    private static final int NONE = 0, RPS = 1, ICONQ = 2, QUIZ = 3;
    private static final String[] RPS_NAME = {"Batu", "Gunting", "Kertas"};
    private static final String[] RPS_NAME_EN = {"Rock", "Scissors", "Paper"};
    private static final String[] RPS_SYM = {"\u270A", "\u270C", "\u270B"};

    private final Store s;
    private final Src src;
    private final Random rnd = new Random();
    private int mode = NONE, round, score, bot;
    private int answer;
    private List<String> options = new ArrayList<>();
    private List<Integer> order = new ArrayList<>();

    Minigames(Store s, Src src) { this.s = s; this.src = src; }

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private boolean nv() { return Persona.nova(s); }

    private String pick(String[][] a) { String[] x = a[rnd.nextInt(a.length)]; return t(x[0], x[1]); }

    boolean active() { return mode != NONE; }

    /** tombol saran saat game berjalan; null bila tidak ada game */
    String[] chips() {
        if (mode == RPS) return new String[]{"Batu", "Gunting", "Kertas", "Stop"};
        if (mode == QUIZ) return new String[]{"A", "B", "C", "Stop"};
        if (mode == ICONQ) {
            String[] r = new String[options.size() + 1];
            for (int i = 0; i < options.size(); i++) r[i] = options.get(i);
            r[options.size()] = "Stop";
            return r;
        }
        return null;
    }

    private static String norm(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    private static final Pattern P_RPS = Pattern.compile("\\b(suit|batu gunting kertas|rock paper scissors|rock paper|janken|jankenpon)\\b");
    private static final Pattern P_ICON = Pattern.compile("\\b(tebak (game|ikon|icon)|guess the (game|icon)|icon quiz)\\b");
    private static final Pattern P_QUIZ = Pattern.compile("^(kuis|kuis aqxo|quiz|aqxo quiz|trivia)$");
    private static final Pattern P_MENU = Pattern.compile("\\b(game mini|mini game|mini games|minigame|minigames|permainan)\\b");
    private static final Pattern P_STOP = Pattern.compile("^(stop|berhenti|selesai|keluar|udahan|quit|exit|end|cancel|batal)$");

    /** null bila bukan urusan game mini */
    String handle(String raw) {
        if (raw == null) return null;
        String q = norm(raw);
        if (q.isEmpty()) return null;
        if (mode != NONE) {
            if (P_STOP.matcher(q).find()) { mode = NONE; return nv() ? t("B-baik, kita berhenti. Terima kasih sudah main.", "O-okay, we stop here. Thanks for playing.") : t("Oke, kita sudahi. Seru tadi!", "Okay, let's stop here. That was fun!"); }
            switch (mode) {
                case RPS: return rps(q);
                case ICONQ: return iconAnswer(q);
                default: return quizAnswer(q);
            }
        }
        if (P_ICON.matcher(q).find()) return startIcon();
        if (P_RPS.matcher(q).find()) return startRps();
        if (P_QUIZ.matcher(q).find()) return startQuiz();
        if (P_MENU.matcher(q).find()) return menu();
        return null;
    }

    private String menu() {
        StringBuilder b = new StringBuilder();
        b.append(nv() ? t("A-ada beberapa game kecil yang bisa kita mainkan\u2026", "T-there are a few small games we can play\u2026")
                : t("Ayo main game mini bareng aku!", "Let's play mini games together!"));
        b.append("\n\u2022 ").append(t("suit (batu-gunting-kertas)", "rock paper scissors (type: suit)"));
        b.append("\n\u2022 ").append(t("tebak game (dari ikonnya)", "guess the game (from its icon)"));
        b.append("\n\u2022 ").append(t("kuis aqxo", "AQXO quiz (type: quiz)"));
        b.append("\n\u2022 ").append(t("tebak angka", "guess the number"));
        int bi = s.geti("mg_icon_best", 0), bq = s.geti("mg_quiz_best", 0), rw = s.geti("mg_rps_win", 0);
        if (bi > 0 || bq > 0 || rw > 0)
            b.append("\n\n").append(t("Rekormu: tebak game ", "Your records: guess the game ")).append(bi).append("/5, ")
                    .append(t("kuis ", "quiz ")).append(bq).append("/6, ")
                    .append(t("menang suit ", "rock paper scissors wins ")).append(rw).append("x");
        return b.toString();
    }

    private void finishBond(int pts) { Bond.addMain(s, pts); }

    // ------------------------------------------------------------------ batu gunting kertas

    private String startRps() {
        mode = RPS; score = 0; bot = 0; round = 0;
        return (nv() ? t("B-baik\u2026 suit! Siapa yang lebih dulu menang 3 ronde. Pilih dengan tombol di bawah.", "O-okay\u2026 rock paper scissors! First to win 3 rounds. Choose with the buttons below.")
                : t("Suit! Siapa duluan menang 3 ronde. Pilih dengan tombol di bawah ya!", "Rock paper scissors! First to win 3 rounds. Choose with the buttons below!"));
    }

    private String rps(String q) {
        int me = -1;
        if (q.contains("batu") || q.contains("rock")) me = 0;
        else if (q.contains("gunting") || q.contains("scissor")) me = 1;
        else if (q.contains("kertas") || q.contains("paper")) me = 2;
        if (me < 0) return t("Pilih Batu, Gunting, atau Kertas dengan tombol di bawah, atau ketik stop untuk berhenti.", "Choose Rock, Scissors or Paper with the buttons below, or type stop to quit.");
        int b = rnd.nextInt(3);
        round++;
        String names = t("Kamu: ", "You: ") + RPS_SYM[me] + " " + t(RPS_NAME[me], RPS_NAME_EN[me]) + "   " + t("Aku: ", "Me: ") + RPS_SYM[b] + " " + t(RPS_NAME[b], RPS_NAME_EN[b]);
        String res;
        if (me == b) {
            res = nv() ? t("S-seri.", "I-it's a draw.") : t("Seri! Kita kompak banget.", "Draw! We're in sync.");
        } else if ((me + 1) % 3 == b) {
            score++;
            res = nv() ? pick(new String[][]{{"Ah\u2026 kamu menang ronde ini.", "Ah\u2026 you won this round."}, {"K-kamu hebat.", "Y-you're good."}})
                    : pick(new String[][]{{"Yah, kamu menang ronde ini!", "Aw, you won this round!"}, {"Hmph, beruntung kamu!", "Hmph, lucky you!"}});
        } else {
            bot++;
            res = nv() ? pick(new String[][]{{"A-aku menang ronde ini\u2026 maaf.", "I-I won this round\u2026 sorry."}, {"M-maaf, aku menang.", "S-sorry, I won."}})
                    : pick(new String[][]{{"Yey, aku menang ronde ini!", "Yay, I won this round!"}, {"Hehe, kena kamu!", "Hehe, got you!"}});
        }
        String sc = t("Skor kamu ", "Score: you ") + score + " \u00B7 " + t("aku ", "me ") + bot;
        if (score >= 3 || bot >= 3) {
            boolean won = score >= 3;
            mode = NONE;
            if (won) s.puti("mg_rps_win", s.geti("mg_rps_win", 0) + 1);
            finishBond(won ? 3 : 2);
            String end = won
                    ? (nv() ? t("K-kamu menang. Hebat sekali. Mau main lagi? Ketik suit.", "Y-you win. That was great. Play again? Type suit.")
                    : t("Kamu menang! Aku kalah\u2026 tapi seru banget. Rematch? Ketik suit.", "You win! I lost\u2026 but that was so fun. Rematch? Type suit."))
                    : (nv() ? t("A-aku menang\u2026 maaf ya. Mau coba lagi? Ketik suit.", "I-I won\u2026 sorry. Want to try again? Type suit.")
                    : t("Aku menang! Hehe. Mau rematch? Ketik suit.", "I win! Hehe. Want a rematch? Type suit."));
            return names + "\n" + res + "\n" + sc + "\n\n" + end;
        }
        return names + "\n" + res + "\n" + sc;
    }

    // ------------------------------------------------------------------ tebak game dari ikon

    private String startIcon() {
        List<GameInfo> gs = new ArrayList<>();
        for (GameInfo g : src.games()) if (g.icon != null) gs.add(g);
        if (gs.size() < 3) return nv() ? t("A-aku butuh minimal 3 game di rakmu untuk ini\u2026", "I-I need at least 3 games on your shelf for this\u2026")
                : t("Aku butuh minimal 3 game di rakmu untuk main ini. Tambah game dulu ya!", "I need at least 3 games on your shelf for this. Add some games first!");
        mode = ICONQ; round = 0; score = 0;
        return (nv() ? t("A-ayo tebak game dari ikonnya. Lima ronde.", "L-let's guess the game from its icon. Five rounds.")
                : t("Tebak game dari ikonnya! Ada 5 ronde.", "Guess the game from its icon! 5 rounds.")) + "\n\n" + nextIcon();
    }

    private String nextIcon() {
        List<GameInfo> gs = new ArrayList<>();
        for (GameInfo g : src.games()) if (g.icon != null) gs.add(g);
        Collections.shuffle(gs, rnd);
        int n = Math.min(4, gs.size());
        List<GameInfo> pickd = new ArrayList<>(gs.subList(0, n));
        GameInfo ok = pickd.get(rnd.nextInt(n));
        options = new ArrayList<>();
        for (GameInfo g : pickd) options.add(g.label);
        answer = pickd.indexOf(ok);
        round++;
        return ICON + ok.pkg + "\u0001" + t("Ronde ", "Round ") + round + "/5: " + t("ini game apa?", "which game is this?");
    }

    private String iconAnswer(String q) {
        int pickIdx = -1;
        for (int i = 0; i < options.size(); i++) {
            String o = norm(options.get(i)), tr = norm(String.valueOf(I18n.tr(options.get(i))));
            if (q.equals(o) || q.equals(tr)) { pickIdx = i; break; }
        }
        if (pickIdx < 0) {
            for (int i = 0; i < options.size(); i++) {
                String o = norm(options.get(i));
                if (q.length() >= 3 && (o.contains(q) || q.contains(o))) { pickIdx = i; break; }
            }
        }
        if (pickIdx < 0 && q.matches("[1-4]") && Integer.parseInt(q) <= options.size()) pickIdx = Integer.parseInt(q) - 1;
        if (pickIdx < 0) return t("Pilih salah satu nama game di tombol bawah, atau ketik stop untuk berhenti.", "Pick one of the game names on the buttons below, or type stop to quit.");
        String right = options.get(answer);
        String res;
        if (pickIdx == answer) {
            score++;
            res = nv() ? t("Benar\u2026 hebat.", "Correct\u2026 nice.") : t("Benar! \uD83C\uDF89", "Correct! \uD83C\uDF89");
        } else {
            res = (nv() ? t("S-salah. Itu ", "W-wrong. That was ") : t("Bukan! Itu ", "Nope! That was ")) + right + ".";
        }
        if (round >= 5) {
            mode = NONE;
            int best = s.geti("mg_icon_best", 0);
            boolean rec = score > best;
            if (rec) s.puti("mg_icon_best", score);
            finishBond(2 + score / 2);
            return res + "\n\n" + t("Selesai! Skormu ", "Done! Your score is ") + score + "/5." + (rec ? t(" Rekor baru!", " New record!") : "") + "\n"
                    + (score >= 4 ? (nv() ? t("K-kamu hafal sekali rakmu.", "Y-you know your shelf very well.") : t("Wah, kamu hafal banget isi rakmu!", "Wow, you really know your shelf!"))
                    : (nv() ? t("Kita coba lagi lain kali. Ketik tebak game.", "Let's try again another time. Type guess the game.") : t("Main lagi yuk! Ketik tebak game.", "Let's play again! Type guess the game.")));
        }
        return res + "\n\n" + nextIcon();
    }

    // ------------------------------------------------------------------ kuis AQXO
    // {pertanyaan id, en, benar id, en, salah1 id, en, salah2 id, en}

    private static final String[][] QZ = {
            {"Berapa jumlah pencapaian di AQXO?", "How many achievements are in AQXO?", "95", "95", "50", "50", "120", "120"},
            {"Karakter mana yang pemalu dan paling paham pembaruan AQXO?", "Which character is shy and knows AQXO updates best?", "Nova", "Nova", "Miru", "Miru", "Keduanya sama", "Both equally"},
            {"Gaya Desktop apa saja yang tersedia sekarang?", "Which Desktop styles are available now?", "Windows dan Mac", "Windows and Mac", "Ubuntu dan Chromebook", "Ubuntu and Chromebook", "Klasik dan Ubuntu", "Classic and Ubuntu"},
            {"Apa yang dilakukan bilah tugas Windows saat jendela memenuhi layar?", "What does the Windows taskbar do when a window fills the screen?", "Turun otomatis", "It lowers automatically", "Berkedip", "It blinks", "Pindah ke atas", "It moves to the top"},
            {"Kata apa yang diketik di chat untuk melihat ringkasan mainmu?", "Which word do you type in chat to see your play summary?", "rekap", "recap", "ringkas", "digest", "laporan", "report"},
            {"Profil mana yang menyala otomatis saat baterai tipis?", "Which profile switches on automatically when the battery is low?", "Hemat", "Saver", "Malam", "Night", "Fokus", "Focus"},
            {"Apa nama level kedekatan tertinggi?", "What is the highest closeness level called?", "Sahabat Sejati", "Truest friend", "Belahan Jiwa", "Soulmate", "Raja Game", "Game King"},
            {"Berapa poin kedekatan maksimal per hari untuk tiap karakter?", "What is the daily closeness point limit per character?", "30", "30", "10", "10", "100", "100"},
            {"Kata apa yang dipakai untuk menitipkan catatan ke karakter?", "Which word do you use to leave a note with a character?", "ingat", "remember", "simpan", "save", "tulis", "write"},
            {"Beranda Browser punya pintasan ke situs apa?", "Which site does the Browser home have a shortcut to?", "YouTube", "YouTube", "Netflix", "Netflix", "Spotify", "Spotify"},
            {"Logo AQXO terdiri dari berapa kotak?", "How many tiles is the AQXO logo made of?", "4", "4", "2", "2", "6", "6"},
            {"Rekap Mingguan menampilkan data berapa hari?", "How many days does the Weekly Recap show?", "7", "7", "3", "3", "30", "30"},
            {"Widget layar utama menampilkan berapa game teratas?", "How many top games does the home screen widget show?", "4", "4", "2", "2", "8", "8"},
            {"Berapa kali kesempatan di game tebak angka?", "How many tries do you get in guess the number?", "6", "6", "3", "3", "10", "10"}};

    private int[] qpick = new int[6];

    private String startQuiz() {
        mode = QUIZ; round = 0; score = 0;
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < QZ.length; i++) idx.add(i);
        Collections.shuffle(idx, rnd);
        for (int i = 0; i < 6; i++) qpick[i] = idx.get(i);
        return (nv() ? t("A-ayo kuis soal AQXO. Enam pertanyaan.", "L-let's do an AQXO quiz. Six questions.")
                : t("Kuis AQXO! Ada 6 pertanyaan. Siap?", "AQXO quiz! 6 questions. Ready?")) + "\n\n" + nextQuiz();
    }

    private String nextQuiz() {
        String[] q = QZ[qpick[round]];
        round++;
        order = new ArrayList<>();
        order.add(0); order.add(1); order.add(2);
        Collections.shuffle(order, rnd);
        answer = order.indexOf(0);
        StringBuilder b = new StringBuilder();
        b.append(t("Soal ", "Question ")).append(round).append("/6\n").append(t(q[0], q[1]));
        String[] L = {"A", "B", "C"};
        for (int i = 0; i < 3; i++) {
            int o = order.get(i);
            b.append("\n").append(L[i]).append(". ").append(t(q[2 + o * 2], q[3 + o * 2]));
        }
        return b.toString();
    }

    private String quizAnswer(String q) {
        int pickIdx = -1;
        if (q.equals("a") || q.equals("1")) pickIdx = 0;
        else if (q.equals("b") || q.equals("2")) pickIdx = 1;
        else if (q.equals("c") || q.equals("3")) pickIdx = 2;
        String[] cur = QZ[qpick[round - 1]];
        if (pickIdx < 0) {
            for (int i = 0; i < 3; i++) {
                int o = order.get(i);
                if (q.equals(norm(cur[2 + o * 2])) || q.equals(norm(cur[3 + o * 2]))) { pickIdx = i; break; }
            }
        }
        if (pickIdx < 0) return t("Jawab dengan tombol A, B, atau C di bawah, atau ketik stop untuk berhenti.", "Answer with the A, B or C buttons below, or type stop to quit.");
        String right = t(cur[2], cur[3]);
        String res;
        if (pickIdx == answer) {
            score++;
            res = nv() ? t("Benar\u2026 hebat.", "Correct\u2026 nice.") : t("Benar! \uD83C\uDF89", "Correct! \uD83C\uDF89");
        } else {
            res = (nv() ? t("S-salah. Jawabannya ", "W-wrong. The answer is ") : t("Belum tepat! Jawabannya ", "Not quite! The answer is ")) + right + ".";
        }
        if (round >= 6) {
            mode = NONE;
            int best = s.geti("mg_quiz_best", 0);
            boolean rec = score > best;
            if (rec) s.puti("mg_quiz_best", score);
            finishBond(2 + score / 2);
            return res + "\n\n" + t("Selesai! Skormu ", "Done! Your score is ") + score + "/6." + (rec ? t(" Rekor baru!", " New record!") : "") + "\n"
                    + (score >= 5 ? (nv() ? t("K-kamu paham sekali AQXO.", "Y-you know AQXO so well.") : t("Kamu jagoan AQXO!", "You're an AQXO pro!"))
                    : (nv() ? t("Kalau mau belajar, ketik bantuan atau yang baru.", "To learn more, type help or what's new.") : t("Belajar lagi lewat ketik bantuan atau yang baru, lalu coba lagi!", "Learn more by typing help or what's new, then try again!")));
        }
        return res + "\n\n" + nextQuiz();
    }
}
