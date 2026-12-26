package app.gamedeck;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pintu masuk game mini lewat chat. Perintah seperti "game mini", "suit", "tebak game", dan "kuis" membuka layar
 * MiniGameView (tiap game punya gaya dan animasinya sendiri). Di sini hanya pengenal perintah dan bank soal kuis.
 */
final class Minigames {
    private Minigames() { }

    /** penanda awal balasan: "\u0002GAME:<jenis>\u0002<teks bubble>" */
    static final String GAME = "\u0002GAME:";

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private static final Pattern P_RPS = Pattern.compile("\\b(suit|batu gunting kertas|rock paper scissors|rock paper|janken|jankenpon)\\b");
    private static final Pattern P_ICON = Pattern.compile("\\b(tebak (game|ikon|icon)|guess the (game|icon)|icon quiz)\\b");
    private static final Pattern P_QUIZ = Pattern.compile("^(kuis|kuis aqxo|quiz|aqxo quiz|trivia)$");
    private static final Pattern P_MENU = Pattern.compile("\\b(game mini|mini game|mini games|minigame|minigames|permainan)\\b");

    private static String norm(String raw) {
        return raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** null bila bukan perintah game mini; selain itu penanda GAME + teks pendek untuk bubble karakter */
    static String handle(Store s, String raw) {
        if (raw == null) return null;
        String q = norm(raw);
        if (q.isEmpty()) return null;
        boolean nv = Persona.nova(s);
        if (P_ICON.matcher(q).find()) return GAME + "icon\u0002" + (nv ? t("A-ayo tebak game dari ikonnya.", "L-let's guess the game from its icon.") : t("Tebak game dari ikonnya! Siap?", "Guess the game from its icon! Ready?"));
        if (P_RPS.matcher(q).find()) return GAME + "rps\u0002" + (nv ? t("B-baik\u2026 suit.", "O-okay\u2026 rock paper scissors.") : t("Suit! Siapa duluan menang tiga ronde!", "Rock paper scissors! First to win three rounds!"));
        if (P_QUIZ.matcher(q).find()) return GAME + "quiz\u0002" + (nv ? t("A-ayo kuis soal AQXO.", "L-let's do the AQXO quiz.") : t("Kuis AQXO! Siap?", "AQXO quiz! Ready?"));
        if (P_MENU.matcher(q).find()) return GAME + "menu\u0002" + (nv ? t("A-ada tiga game kecil\u2026 pilih saja.", "T-there are three little games\u2026 take your pick.") : t("Ayo main game mini bareng aku!", "Let's play mini games together!"));
        return null;
    }

    // {pertanyaan id, en, benar id, en, salah1 id, en, salah2 id, en}
    static final String[][] QZ = {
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
}
