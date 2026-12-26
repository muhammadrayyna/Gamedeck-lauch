package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** isi dan jadwal kemunculan Miru sebagai bubble: kondisi HP, jam, kebiasaan main (aturan lokal, tanpa internet) */
final class MiruCue {
    private MiruCue() { }

    static final class Line {
        final String t, e;
        /** pembicara pada bubble berdua: "m" Miru, "n" Nova; null = karakter utama */
        final String who;
        Line(String t, String e) { this(t, e, null); }
        Line(String t, String e, String who) { this.t = t; this.e = e; this.who = who; }
    }

    static Line L(String t, String e) { return new Line(t, e); }

    static Line L(String t, String e, String who) { return new Line(t, e, who); }

    static List<Line> of(Line... l) { return new ArrayList<>(Arrays.asList(l)); }

    /** semua ekspresi berurutan, untuk uji coba */
    static List<Line> demo(Store st) {
        if (Persona.nova(st)) return of(L("H-halo. Aku muncul seperti ini.", "idle"), L("Senang bertemu denganmu…", "senang"),
                L("Kadang aku murung…", "sedih"), L("K-kadang aku kesal juga.", "marah"),
                L("Kalau HP panas, aku kepanasan.", "kepanasan"), L("Kalau baterai tipis, aku lemas.", "lelah"),
                L("A-astaga, kaget!", "kaget"), L("A-aku malu…", "malu"),
                L("Kalau sudah larut, aku mengantuk.", "mengantuk"), L("Hmm, aku sedang berpikir.", "berpikir"),
                L("Dan kalau menjelaskan sesuatu, aku begini.", "paham"));
        return of(L(I18n.t("Halo! Aku muncul seperti ini."), "idle"), L(I18n.t("Senang bertemu kamu!"), "senang"),
                L(I18n.t("Kadang aku sedih…"), "sedih"), L(I18n.t("Kadang aku marah!"), "marah"),
                L(I18n.t("Kalau HP panas, aku kepanasan."), "kepanasan"), L(I18n.t("Kalau baterai tipis, aku lemas."), "lelah"),
                L(I18n.t("Astaga, kaget!"), "kaget"), L(I18n.t("A-aku malu…"), "malu"),
                L(I18n.t("Kalau sudah larut, aku ngantuk."), "mengantuk"), L(I18n.t("Hmm, aku juga bisa berpikir."), "berpikir"));
    }

    static final class Brain {
        private final Context c;
        private final Store s;
        private final Random rnd = new Random();
        private final List<List<Line>> queue = new ArrayList<>();
        private final long started = System.currentTimeMillis();
        private long lastPop;
        private int lastChg = -1;
        private boolean hotSeen, memChecked;
        private static long gameStart;
        private static String gameLabel;

        Brain(Context c, Store s) {
            this.c = c;
            this.s = s;
            long last = gl("lastSeen");
            long now = System.currentTimeMillis();
            if (last > 0 && now - last > 3L * 24 * 3600 * 1000) {
                long d = (now - last) / (24 * 3600 * 1000);
                if (Persona.nova(s)) queue.add(of(L("A-akhirnya kamu datang… sudah " + d + " hari tidak main.", "sedih"),
                        L("Aku sempat khawatir, tahu…", "malu")));
                else queue.add(of(L(I18n.t("Akhirnya kamu datang… ") + d + I18n.t(" hari tidak main."), "sedih"),
                        L(I18n.t("Aku kangen, tahu."), "malu")));
            }
            pl("lastSeen", now);
            Memory.touch(s);
        }

        private long gl(String k) {
            try { return Long.parseLong(s.gets(k, "0")); } catch (Exception e) { return 0; }
        }

        private void pl(String k, long v) { s.puts(k, Long.toString(v)); }

        private final List<List<Line>> urgent = new ArrayList<>();

        void addUrgent(List<Line> l) { urgent.add(l); }

        void markShown() { lastPop = System.currentTimeMillis(); }

        void noteLaunch(String label) { Bond.addMain(s, 1); gameStart = System.currentTimeMillis(); gameLabel = label; }

        void noteResume() {
            pl("lastSeen", System.currentTimeMillis());
            if (gameStart > 0) {
                long mins = (System.currentTimeMillis() - gameStart) / 60000;
                String g = gameLabel == null ? "game" : gameLabel;
                gameStart = 0;
                if (Persona.nova(s) && mins >= 20) {
                    queue.add(0, mins >= 60
                            ? of(L("Kamu main " + g + " sudah " + mins + " menit…", "kaget"), L("Istirahat sebentar ya. Minum air dan lihat yang jauh.", "lelah"))
                            : of(L(g + " seru? Sudah " + mins + " menit.", "senang"), L("L-lanjut, atau istirahat sebentar?", "berpikir")));
                } else if (mins >= 60) {
                    queue.add(0, of(L(I18n.t("Kamu main ") + g + I18n.t(" sudah ") + mins + I18n.t(" menit!"), "kaget"),
                            L(I18n.t("Istirahat dulu, minum air, rilekskan mata."), "lelah")));
                } else if (mins >= 20) {
                    queue.add(0, of(L(I18n.t("Seru main ") + g + "? " + mins + I18n.t(" menit ya."), "senang"),
                            L(I18n.t("Mau lanjut, atau istirahat sebentar?"), "berpikir")));
                }
            }
        }

        private String c() { String n = NameGate.get(s); return n.isEmpty() ? "" : ", " + n; }

        private static String pick(Random r, String... a) { return a[r.nextInt(a.length)]; }

        /** null bila tidak ada yang perlu disampaikan saat ini */
        List<Line> tick(List<GameInfo> games) {
            long now = System.currentTimeMillis();
            if (!urgent.isEmpty() && now - started > 3000) return urgent.remove(0);
            if (!s.getb("popOn", true)) return null;
            if (now - started > 3000) {
                boolean mn = Persona.nova(s);
                List<Line> up = Bond.takeUpLines(s, mn);
                if (up == null) up = Bond.takeUpLines(s, !mn);
                if (up != null) return up;
            }
            if (now - started < 8000 || now - lastPop < 45000) return null;
            Intent bi = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int temp = 0, pct = 100;
            boolean chg = false;
            if (bi != null) {
                temp = Math.round(bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f);
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
                pct = lv < 0 ? 100 : lv * 100 / Math.max(1, sc);
            }
            int cc = chg ? 1 : 0;
            boolean plugChanged = lastChg >= 0 && lastChg != cc;
            lastChg = cc;

            if (temp >= 41 && now - gl("cdHeat") > 10 * 60000L) {
                pl("cdHeat", now);
                hotSeen = true;
                if (Persona.nova(s)) {
                    if (temp >= 45) return of(L("S-suhunya " + temp + "°C… ini terlalu panas.", "kaget"), L("Tutup game berat dulu, ya. Tolong.", "kepanasan"));
                    return of(L("HP-mu " + temp + "°C" + c() + ". Agak panas…", "kepanasan"),
                            L(pick(rnd, "Sebaiknya jangan sambil dicas dulu.", "Lepas casing dan hindari sinar matahari, mungkin membantu."), "berpikir"));
                }
                if (temp >= 45) return of(L(I18n.t("Astaga! HP-mu ") + temp + I18n.t("°C!"), "kaget"),
                        L(I18n.t("Panas sekali… tutup game berat dulu."), "kepanasan"));
                return of(L(I18n.t("Hhh… HP-mu panas, ") + temp + I18n.t("°C") + c() + ".", "kepanasan"),
                        L(pick(rnd, I18n.t("Istirahatkan dulu, jangan sambil dicas ya."), I18n.t("Lepas casing dan jauhkan dari matahari, yuk.")), "berpikir"));
            }
            if (hotSeen && temp <= 37) {
                hotSeen = false;
                if (Persona.nova(s)) return of(L("Sudah dingin lagi. Terima kasih" + c() + ".", "senang"));
                return of(L(I18n.t("Fiuh, sudah adem lagi. Terima kasih") + c() + "!", "senang"));
            }
            if (pct <= 15 && !chg && now - gl("cdBat") > 20 * 60000L) {
                pl("cdBat", now);
                if (Persona.nova(s)) {
                    if (pct <= 5) return of(L("B-baterainya " + pct + "%… hampir habis.", "sedih"), L("Tolong colok charger sekarang.", "lelah"));
                    return of(L("Baterai tinggal " + pct + "%.", "lelah"), L("Sebaiknya dicas dulu…", "berpikir"));
                }
                if (pct <= 5) return of(L(I18n.t("Sedikit lagi aku mati… ") + pct + "%.", "sedih"), L(I18n.t("Tolong colok charger."), "lelah"));
                return of(L(I18n.t("Baterainya tinggal ") + pct + I18n.t("%… aku lemas."), "lelah"), L(I18n.t("Colok charger dulu, yuk?"), "berpikir"));
            }
            if (plugChanged && now - gl("cdPlug") > 3 * 60000L) {
                pl("cdPlug", now);
                if (Persona.nova(s)) {
                    if (chg) return of(L("Sedang mengisi daya. Syukurlah.", "senang"));
                    if (pct < 30) return of(L("Eh, chargernya dicabut… baru " + pct + "%.", "kaget"));
                }
                if (chg) return of(L(I18n.t("Yey, lagi diisi daya! Sekarang boleh santai."), "senang"));
                if (pct < 30) return of(L(I18n.t("Eh, chargernya dicabut! Baru ") + pct + "%.", "kaget"));
            }
            if (chg && pct >= 100 && now - gl("cdFull") > 60 * 60000L) {
                pl("cdFull", now);
                if (Persona.nova(s)) return of(L("Baterai sudah 100%. Boleh dicabut.", "senang"));
                return of(L(I18n.t("Baterai penuh 100%! Boleh dicabut."), "senang"));
            }
            if (!memChecked) {
                memChecked = true;
                if (queue.isEmpty() && urgent.isEmpty()) {
                    List<Line> mg = Memory.greet(s, games, rnd);
                    if (mg != null) return mg;
                }
            }
            if (!queue.isEmpty()) return queue.remove(0);

            Calendar cal = Calendar.getInstance();
            int hm = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
            int slot = hm < 300 ? 4 : hm < 600 ? 0 : hm < 900 ? 1 : hm < 1110 ? 2 : hm < 1350 ? 3 : 4;
            String key = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + "-" + slot;
            if (!key.equals(s.gets("popGreet", ""))) {
                s.puts("popGreet", key);
                if (Persona.duo(s) && rnd.nextInt(100) < 35) return Duet.greet(slot);
                if (Persona.nova(s)) {
                    switch (slot) {
                        case 0: return rnd.nextBoolean()
                                ? of(L("S-selamat pagi" + c() + ". Semoga hari ini lancar.", "senang"), L("Sudah sarapan?", "berpikir"))
                                : of(L("S-selamat pagi" + c() + "… m-mau main sebentar sebelum sibuk?", "idle"));
                        case 1: return rnd.nextBoolean()
                                ? of(L("Sudah siang… jangan lupa makan siang.", "idle"), L("Setelah itu, main santai boleh.", "senang"))
                                : of(L("S-selamat siang" + c() + ". Jangan lupa minum air.", "senang"));
                        case 2: return of(L("S-selamat sore" + c() + ". Waktu yang pas untuk rehat.", "idle"), L("M-mau main apa sore ini?", "berpikir"));
                        case 3: return of(L("Selamat malam" + c() + ". Waktunya bersantai.", "senang"));
                        default: return of(L("Sudah larut" + c() + "… kenapa belum tidur?", "mengantuk"), L("Besok bisa lelah kalau begadang…", "lelah"));
                    }
                }
                switch (slot) {
                    case 0: return rnd.nextBoolean()
                            ? of(L(I18n.t("Selamat pagi") + c() + I18n.t("! Semangat hari ini ya."), "senang"), L(I18n.t("Sudah sarapan belum?"), "berpikir"))
                            : of(L(I18n.t("Pagi") + c() + I18n.t("! Main sebentar sebelum sibuk?"), "idle"));
                    case 1: return rnd.nextBoolean()
                            ? of(L(I18n.t("Sudah siang… jangan lupa makan siang."), "idle"), L(I18n.t("Habis makan, main santai boleh."), "senang"))
                            : of(L(I18n.t("Siang") + c() + I18n.t("! Jangan lupa minum air ya."), "senang"));
                    case 2: return of(L(I18n.t("Sore") + c() + I18n.t("! Waktunya rehat sebentar."), "idle"), L(I18n.t("Mau main apa sore ini?"), "berpikir"));
                    case 3: return of(L(I18n.t("Selamat malam") + c() + I18n.t("! Waktunya santai."), "senang"));
                    default: return of(L(I18n.t("Ngantuk… kenapa belum tidur") + c() + "?", "mengantuk"), L(I18n.t("Besok bangun pagi lho. Jangan begadang."), "lelah"));
                }
            }

            long[] gap = {45L * 60000, 20L * 60000, 8L * 60000};
            if (now - lastPop > gap[Math.max(0, Math.min(2, s.geti("popFreq", 1)))]) return ambient(games, slot);
            return null;
        }

        private List<Line> novaAmbient(List<GameInfo> games, int slot) {
            GameInfo rg = games.isEmpty() ? null : games.get(rnd.nextInt(games.size()));
            GameInfo fav = null, never = null;
            long best = 0;
            for (GameInfo g : games) {
                long n = s.launchCount(g.pkg);
                if (n > best) { best = n; fav = g; }
                if (n == 0 && s.lastPlayed(g.pkg) <= 0 && (never == null || rnd.nextInt(3) == 0)) never = g;
            }
            List<List<Line>> pool = new ArrayList<>();
            if (rg != null) pool.add(of(L("M-mungkin " + rg.label + " cocok untuk sekarang?", "berpikir")));
            if (fav != null) pool.add(of(L(fav.label + " paling sering kamu buka: " + best + "x.", "paham"), L("Sepertinya itu favoritmu.", "senang")));
            if (never != null) pool.add(of(L(never.label + " belum pernah dibuka sama sekali…", "sedih"), L("Mungkin coba sekali saja?", "malu")));
            pool.add(of(L("E-eh… kamu sering mampir ya. A-aku senang.", "malu")));
            pool.add(of(L("Ketik \"yang baru\" di chat, nanti kujelaskan perubahan terbaru AQXO.", "paham")));
            pool.add(of(L("Mau ganti suasana? Ketik \"ganti tema\" di chat.", "idle")));
            if (slot == 4) pool.add(of(L("Sudah larut… istirahat ya.", "mengantuk")));
            pool.addAll(Memory.ambient(s, rnd));
            pool.addAll(Bond.ambient(s, rnd));
            if (games.size() >= 10) pool.add(of(L("Wah, ada " + games.size() + " game di rakmu. Banyak sekali.", "kaget")));
            for (String[] x : Lines.NOVA_IDLE) if (rnd.nextInt(3) == 0) pool.add(of(L(x[0], x[1])));
            return pool.get(rnd.nextInt(pool.size()));
        }

        private List<Line> ambient(List<GameInfo> games, int slot) {
            if (Persona.duo(s) && rnd.nextInt(100) < 35) return Duet.random(rnd);
            if (Persona.nova(s)) return novaAmbient(games, slot);
            GameInfo rg = games.isEmpty() ? null : games.get(rnd.nextInt(games.size()));
            GameInfo fav = null, never = null;
            long best = 0;
            for (GameInfo g : games) {
                long n = s.launchCount(g.pkg);
                if (n > best) { best = n; fav = g; }
                if (n == 0 && s.lastPlayed(g.pkg) <= 0 && (never == null || rnd.nextInt(3) == 0)) never = g;
            }
            List<List<Line>> pool = new ArrayList<>();
            if (rg != null) pool.add(of(L(I18n.t("Hmm… bingung mau main apa? Bagaimana kalau ") + rg.label + "?", "berpikir")));
            if (fav != null) pool.add(of(L(I18n.t("Game favoritmu ") + fav.label + I18n.t(", sudah ") + best + I18n.t("x dibuka!"), "kaget"), L(I18n.t("Main lagi yuk!"), "senang")));
            if (never != null) pool.add(of(L(I18n.t("Hmph! ") + never.label + I18n.t(" belum pernah kamu buka sama sekali!"), "marah"), L(I18n.t("…kasihan dia, sendirian di rak."), "sedih")));
            pool.add(of(L(I18n.t("E-eh… kamu sering mampir ke sini ya. Senang sih."), "malu")));
            pool.add(of(L(I18n.t("Tahu nggak? Ketik 'bantuan' di chat-ku, aku bisa mengatur app untukmu."), "idle")));
            pool.add(of(L(I18n.t("Mau ganti suasana? Ketik 'ganti tema' di chat-ku."), "idle"), L(I18n.t("Aku bisa memilihkan warna juga."), "senang")));
            if (slot == 4) pool.add(of(L(I18n.t("Sudah larut… jangan lupa istirahat."), "mengantuk")));
            pool.addAll(Memory.ambient(s, rnd));
            pool.addAll(Bond.ambient(s, rnd));
            if (games.size() >= 10) pool.add(of(L(I18n.t("Wah, ada ") + games.size() + I18n.t(" game di rakmu! Banyak banget."), "kaget")));
            for (String[] x : Lines.MIRU_IDLE) if (rnd.nextInt(3) == 0) pool.add(of(L(x[0], x[1])));
            pool.add(of(L(Lines.MIRU_IDLE[rnd.nextInt(Lines.MIRU_IDLE.length)][0], "idle")));
            return pool.get(rnd.nextInt(pool.size()));
        }
    }
}
