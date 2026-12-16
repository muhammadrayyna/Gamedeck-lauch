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
        Line(String t, String e) { this.t = t; this.e = e; }
    }

    static Line L(String t, String e) { return new Line(t, e); }

    static List<Line> of(Line... l) { return new ArrayList<>(Arrays.asList(l)); }

    /** semua ekspresi berurutan, untuk uji coba */
    static List<Line> demo() {
        return of(L("Halo! Aku muncul seperti ini.", "idle"), L("Senang bertemu kamu!", "senang"),
                L("Kadang aku sedih…", "sedih"), L("Kadang aku marah!", "marah"),
                L("Kalau HP panas, aku kepanasan.", "kepanasan"), L("Kalau baterai tipis, aku lemas.", "lelah"),
                L("Astaga, kaget!", "kaget"), L("A-aku malu…", "malu"),
                L("Kalau sudah larut, aku ngantuk.", "mengantuk"), L("Hmm, aku juga bisa berpikir.", "berpikir"));
    }

    static final class Brain {
        private final Context c;
        private final Store s;
        private final Random rnd = new Random();
        private final List<List<Line>> queue = new ArrayList<>();
        private final long started = System.currentTimeMillis();
        private long lastPop;
        private int lastChg = -1;
        private boolean hotSeen;
        private static long gameStart;
        private static String gameLabel;

        Brain(Context c, Store s) {
            this.c = c;
            this.s = s;
            long last = gl("lastSeen");
            long now = System.currentTimeMillis();
            if (last > 0 && now - last > 3L * 24 * 3600 * 1000) {
                long d = (now - last) / (24 * 3600 * 1000);
                queue.add(of(L("Akhirnya kamu datang… " + d + " hari tidak main.", "sedih"),
                        L("Aku kangen, tahu.", "malu")));
            }
            pl("lastSeen", now);
        }

        private long gl(String k) {
            try { return Long.parseLong(s.gets(k, "0")); } catch (Exception e) { return 0; }
        }

        private void pl(String k, long v) { s.puts(k, Long.toString(v)); }

        private final List<List<Line>> urgent = new ArrayList<>();

        void addUrgent(List<Line> l) { urgent.add(l); }

        void markShown() { lastPop = System.currentTimeMillis(); }

        void noteLaunch(String label) { gameStart = System.currentTimeMillis(); gameLabel = label; }

        void noteResume() {
            pl("lastSeen", System.currentTimeMillis());
            if (gameStart > 0) {
                long mins = (System.currentTimeMillis() - gameStart) / 60000;
                String g = gameLabel == null ? "game" : gameLabel;
                gameStart = 0;
                if (mins >= 60) {
                    queue.add(0, of(L("Kamu main " + g + " sudah " + mins + " menit!", "kaget"),
                            L("Istirahat dulu, minum air, rilekskan mata.", "lelah")));
                } else if (mins >= 20) {
                    queue.add(0, of(L("Seru main " + g + "? " + mins + " menit ya.", "senang"),
                            L("Mau lanjut, atau istirahat sebentar?", "berpikir")));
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
                if (temp >= 45) return of(L("Astaga! HP-mu " + temp + "°C!", "kaget"),
                        L("Panas sekali… tutup game berat dulu.", "kepanasan"));
                return of(L("Hhh… HP-mu panas, " + temp + "°C" + c() + ".", "kepanasan"),
                        L(pick(rnd, "Istirahatkan dulu, jangan sambil dicas ya.", "Lepas casing dan jauhkan dari matahari, yuk."), "berpikir"));
            }
            if (hotSeen && temp <= 37) {
                hotSeen = false;
                return of(L("Fiuh, sudah adem lagi. Terima kasih" + c() + "!", "senang"));
            }
            if (pct <= 15 && !chg && now - gl("cdBat") > 20 * 60000L) {
                pl("cdBat", now);
                if (pct <= 5) return of(L("Sedikit lagi aku mati… " + pct + "%.", "sedih"), L("Tolong colok charger.", "lelah"));
                return of(L("Baterainya tinggal " + pct + "%… aku lemas.", "lelah"), L("Colok charger dulu, yuk?", "berpikir"));
            }
            if (plugChanged && now - gl("cdPlug") > 3 * 60000L) {
                pl("cdPlug", now);
                if (chg) return of(L("Yey, lagi diisi daya! Sekarang boleh santai.", "senang"));
                if (pct < 30) return of(L("Eh, chargernya dicabut! Baru " + pct + "%.", "kaget"));
            }
            if (chg && pct >= 100 && now - gl("cdFull") > 60 * 60000L) {
                pl("cdFull", now);
                return of(L("Baterai penuh 100%! Boleh dicabut.", "senang"));
            }
            if (!queue.isEmpty()) return queue.remove(0);

            Calendar cal = Calendar.getInstance();
            int hm = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
            int slot = hm < 300 ? 4 : hm < 600 ? 0 : hm < 900 ? 1 : hm < 1110 ? 2 : hm < 1350 ? 3 : 4;
            String key = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + "-" + slot;
            if (!key.equals(s.gets("popGreet", ""))) {
                s.puts("popGreet", key);
                switch (slot) {
                    case 0: return rnd.nextBoolean()
                            ? of(L("Selamat pagi" + c() + "! Semangat hari ini ya.", "senang"), L("Sudah sarapan belum?", "berpikir"))
                            : of(L("Pagi" + c() + "! Main sebentar sebelum sibuk?", "idle"));
                    case 1: return rnd.nextBoolean()
                            ? of(L("Sudah siang… jangan lupa makan siang.", "idle"), L("Habis makan, main santai boleh.", "senang"))
                            : of(L("Siang" + c() + "! Jangan lupa minum air ya.", "senang"));
                    case 2: return of(L("Sore" + c() + "! Waktunya rehat sebentar.", "idle"), L("Mau main apa sore ini?", "berpikir"));
                    case 3: return of(L("Selamat malam" + c() + "! Waktunya santai.", "senang"));
                    default: return of(L("Ngantuk… kenapa belum tidur" + c() + "?", "mengantuk"), L("Besok bangun pagi lho. Jangan begadang.", "lelah"));
                }
            }

            long[] gap = {45L * 60000, 20L * 60000, 8L * 60000};
            if (now - lastPop > gap[Math.max(0, Math.min(2, s.geti("popFreq", 1)))]) return ambient(games, slot);
            return null;
        }

        private List<Line> ambient(List<GameInfo> games, int slot) {
            GameInfo rg = games.isEmpty() ? null : games.get(rnd.nextInt(games.size()));
            GameInfo fav = null, never = null;
            long best = 0;
            for (GameInfo g : games) {
                long n = s.launchCount(g.pkg);
                if (n > best) { best = n; fav = g; }
                if (n == 0 && s.lastPlayed(g.pkg) <= 0 && (never == null || rnd.nextInt(3) == 0)) never = g;
            }
            List<List<Line>> pool = new ArrayList<>();
            if (rg != null) pool.add(of(L("Hmm… bingung mau main apa? Bagaimana kalau " + rg.label + "?", "berpikir")));
            if (fav != null) pool.add(of(L("Game favoritmu " + fav.label + ", sudah " + best + "x dibuka!", "kaget"), L("Main lagi yuk!", "senang")));
            if (never != null) pool.add(of(L("Hmph! " + never.label + " belum pernah kamu buka sama sekali!", "marah"), L("…kasihan dia, sendirian di rak.", "sedih")));
            pool.add(of(L("E-eh… kamu sering mampir ke sini ya. Senang sih.", "malu")));
            pool.add(of(L("Tahu nggak? Ketik 'bantuan' di chat-ku, aku bisa mengatur app untukmu.", "idle")));
            pool.add(of(L("Mau ganti suasana? Ketik 'ganti tema' di chat-ku.", "idle"), L("Aku bisa memilihkan warna juga.", "senang")));
            if (slot == 4) pool.add(of(L("Sudah larut… jangan lupa istirahat.", "mengantuk")));
            if (games.size() >= 10) pool.add(of(L("Wah, ada " + games.size() + " game di rakmu! Banyak banget.", "kaget")));
            return pool.get(rnd.nextInt(pool.size()));
        }
    }
}
