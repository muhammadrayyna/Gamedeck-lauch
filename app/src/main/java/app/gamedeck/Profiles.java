package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

/**
 * Profil mode: kumpulan pengaturan yang berpindah sendiri (Malam, Fokus, Hemat, Santai) atau kapan saja lewat tombol dan chat.
 * Saat profil menyala, nilai lama disimpan lalu dikembalikan begitu profil dimatikan.
 */
final class Profiles {
    private Profiles() { }

    interface Host {
        /** level Jangan Ganggu: 0 mati, 1 prioritas */
        void dnd(int level);

        /** profil menyala atau mati: muat ulang tampilan dan beri tahu pengguna */
        void changed(String id, boolean on, boolean manual);
    }

    static Host host;

    static final String[] IDS = {"malam", "fokus", "hemat", "santai", "saya"};
    static final String[] NAMES = {"Malam", "Fokus", "Hemat", "Santai", "Saya"};
    static final String[] GLYPH = {"\u263E", "\u25CE", "\u25BD", "\u263C", "\u2605"};
    static final String[] DESC = {
            "Tema gelap, latar diredupkan, dan karakter jarang muncul.",
            "Jangan Ganggu menyala; bubble karakter dan efek dimatikan.",
            "Animasi, video banner, dan partikel dimatikan untuk menghemat baterai.",
            "Semua efek menyala penuh dan karakter lebih sering menyapa.",
            "Pengaturan buatanmu sendiri."};

    /** pengaturan yang diatur profil */
    private static final String[] KEYS = {"amoled", "dim", "particles", "con_bright", "con_anim", "con_video", "con_bokeh", "popFreq", "popOn"};
    private static final boolean[] BOOL = {true, false, true, false, true, true, true, false, true};
    private static final int[] DEFAULT = {0, 30, 0, 100, 1, 1, 0, 1, 1};
    /** nilai tiap profil bawaan; -1 = tidak diubah */
    private static final int[][] VAL = {
            {1, 70, 0, 55, -1, -1, -1, 0, -1},
            {-1, -1, 0, -1, -1, -1, 0, -1, 0},
            {1, -1, 0, -1, 0, 0, 0, 0, -1},
            {-1, -1, 1, 100, 1, 1, 1, 2, 1},
    };
    private static final int[] DND = {0, 1, 0, 0, 0};

    static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }

    static String active(Store s) { return s.gets("prof_active", ""); }

    static boolean hasCustom(Store s) { return !s.gets("prof_custom", "").isEmpty(); }

    private static int cur(Store s, int k) {
        return BOOL[k] ? (s.getb(KEYS[k], DEFAULT[k] == 1) ? 1 : 0) : s.geti(KEYS[k], DEFAULT[k]);
    }

    private static JSONObject snap(Store s) {
        JSONObject o = new JSONObject();
        try {
            for (int k = 0; k < KEYS.length; k++) o.put(KEYS[k], cur(s, k));
        } catch (JSONException ignored) {
        }
        return o;
    }

    private static void applyMap(Store s, JSONObject o) {
        for (int k = 0; k < KEYS.length; k++) {
            if (!o.has(KEYS[k])) continue;
            int v = o.optInt(KEYS[k], DEFAULT[k]);
            if (BOOL[k]) s.putb(KEYS[k], v != 0);
            else s.puti(KEYS[k], v);
        }
    }

    private static JSONObject parse(String t) {
        try {
            return t.isEmpty() ? new JSONObject() : new JSONObject(t);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static void restore(Store s) {
        applyMap(s, parse(s.gets("prof_prev", "")));
        s.puts("prof_prev", "");
    }

    /** menyimpan pengaturan sekarang sebagai profil Saya; hanya bila tidak ada profil yang menyala */
    static boolean saveCustom(Store s) {
        if (!active(s).isEmpty()) return false;
        s.puts("prof_custom", snap(s).toString());
        return true;
    }

    static boolean activate(Store s, String id, boolean manual) {
        int i = indexOf(id);
        if (i < 0) return false;
        if (i == 4 && !hasCustom(s)) return false;
        String cur = active(s);
        if (id.equals(cur)) {
            if (manual) s.putb("prof_manual", true);
            return true;
        }
        if (!cur.isEmpty()) restore(s);
        s.puts("prof_prev", snap(s).toString());
        JSONObject target;
        if (i == 4) target = parse(s.gets("prof_custom", ""));
        else {
            target = new JSONObject();
            try {
                for (int k = 0; k < KEYS.length; k++) if (VAL[i][k] >= 0) target.put(KEYS[k], VAL[i][k]);
            } catch (JSONException ignored) {
            }
        }
        applyMap(s, target);
        s.puts("prof_active", id);
        s.putb("prof_manual", manual);
        if (host != null) {
            host.dnd(DND[i]);
            host.changed(id, true, manual);
        }
        return true;
    }

    static void deactivate(Store s) {
        String cur = active(s);
        if (cur.isEmpty()) return;
        restore(s);
        s.puts("prof_active", "");
        s.putb("prof_manual", false);
        if (host != null) {
            host.dnd(0);
            host.changed(cur, false, false);
        }
    }

    // ---- pemicu otomatis

    private static boolean inHours(int h, int from, int to) {
        return from > to ? (h >= from || h < to) : (h >= from && h < to);
    }

    /** profil yang diinginkan pemicu otomatis: null bila otomatis mati, "" bila tidak ada pemicu yang cocok */
    static String want(Context c, Store s) {
        if (!s.getb("prof_auto", false)) return null;
        int pct = 100;
        boolean plugged = false;
        try {
            Intent bi = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (lv >= 0 && sc > 0) pct = lv * 100 / sc;
                plugged = bi.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            }
        } catch (Exception ignored) {
        }
        if (s.getb("prof_hemat_on", true) && !plugged && pct <= s.geti("prof_hemat_thr", 20)) return "hemat";
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (s.getb("prof_malam_on", true) && inHours(h, s.geti("prof_malam_from", 21), s.geti("prof_malam_to", 5))) return "malam";
        if (s.getb("prof_santai_on", true) && plugged) return "santai";
        return "";
    }

    /** dipanggil saat app dibuka, saat charger berubah, dan berkala */
    static void evaluate(Context c, Store s) {
        if (!s.getb("prof_auto", false)) return;
        if (s.getb("prof_manual", false)) return;
        String want = want(c, s);
        if (want == null) return;
        String cur = active(s);
        if (want.equals(cur)) return;
        if (want.isEmpty()) deactivate(s);
        else activate(s, want, false);
    }

    // ---- teks

    static String msgOn(String id) {
        int i = indexOf(id);
        return i < 0 ? "" : "Profil " + NAMES[i] + " aktif.";
    }

    static String msgOff(String id) {
        int i = indexOf(id);
        return i < 0 ? "" : "Profil " + NAMES[i] + " dimatikan.";
    }

    /** komentar karakter saat profil menyala atau mati */
    static String comment(String id, boolean on, boolean nova) {
        if (!on) return nova ? "Profil dimatikan… tampilan kembali seperti semula." : "Profil selesai, tampilan kembali seperti semula!";
        switch (id) {
            case "malam":
                return nova ? "A-anu… sudah malam, jadi kuredupkan layarnya. Jangan lupa istirahat…" : "Sudah malam, aku redupkan layarnya ya. Selamat bersantai!";
            case "fokus":
                return nova ? "Mode fokus aktif… aku tidak akan mengganggumu." : "Mode fokus nyala! Aku diam dulu ya, semangat!";
            case "hemat":
                return nova ? "Mode hemat aktif… animasi kumatikan supaya baterai bertahan." : "Baterai mulai menipis, aku hemat-hemat dulu ya!";
            case "santai":
                return nova ? "Tampilan penuh menyala… selagi baterai terisi." : "Lagi dicas ya? Yuk, nikmati tampilan penuh!";
            default:
                return nova ? "Profil Saya aktif… sesuai pengaturanmu." : "Profil Saya nyala! Pengaturanmu sendiri, keren!";
        }
    }

    /** perintah dari chat; null bila bukan perintah profil */
    static String command(Store s, String q) {
        if (!q.contains("profil")) return null;
        boolean off = q.matches(".*\\b(mati|matikan|off|selesai|batal|keluar)\\b.*");
        boolean onWord = q.matches(".*\\b(nyala|hidup|aktif|on|nyalakan)\\b.*");
        if (q.contains("otomatis")) {
            if (off) { s.putb("prof_auto", false); return "Profil otomatis dimatikan."; }
            if (onWord) { s.putb("prof_auto", true); return "Profil otomatis dinyalakan. Aturan jam dan baterai ada di Pengaturan > Profil."; }
            return s.getb("prof_auto", false) ? "Profil otomatis sedang nyala." : "Profil otomatis sedang mati. Ketik \"profil otomatis nyala\" untuk menyalakannya.";
        }
        for (int i = 0; i < IDS.length; i++) {
            if (!q.matches(".*\\b" + IDS[i] + "\\b.*")) continue;
            if (off && i != 4) { deactivate(s); return msgOff(IDS[i]); }
            if (i == 4 && !hasCustom(s)) return "Profil Saya belum disimpan. Atur dulu tampilanmu, lalu simpan lewat Pengaturan > Profil.";
            activate(s, IDS[i], true);
            return msgOn(IDS[i]);
        }
        if (off) {
            if (active(s).isEmpty()) return "Tidak ada profil yang sedang aktif.";
            deactivate(s);
            return "Profil dimatikan.";
        }
        if (q.matches(".*\\b(status|aktif|sekarang)\\b.*") || q.trim().equals("profil")) {
            String a = active(s);
            if (a.isEmpty()) return "Tidak ada profil aktif. Coba: profil malam, fokus, hemat, santai, atau saya.";
            return msgOn(a) + "\n" + (s.getb("prof_manual", false) ? "Dinyalakan manual." : "Dinyalakan otomatis.");
        }
        return null;
    }
}
