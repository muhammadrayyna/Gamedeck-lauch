package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.util.Calendar;
import java.util.Locale;

/** menentukan emosi karakter dari kondisi HP dan isi obrolan (aturan kata kunci, tanpa internet) */
final class EmotionEngine {
    private EmotionEngine() { }

    /** suasana yang bertahan selama kondisinya ada; null berarti netral */
    static String mood(Context c) {
        Intent bi = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi != null) {
            float temp = bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            int pct = lv < 0 ? 100 : lv * 100 / Math.max(1, sc);
            if (temp >= 41f) return "kepanasan";
            if (pct <= 15 && !chg) return "lelah";
        }
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 0 && h < 4) return "mengantuk";
        return null;
    }

    private static boolean has(String q, String... ks) {
        for (String k : ks) if (q.contains(k)) return true;
        return false;
    }

    /** emosi dari sebuah kalimat; null bila tidak ada petunjuk */
    static String fromText(String raw) {
        if (raw == null) return null;
        String q = raw.toLowerCase(Locale.ROOT);
        if (has(q, "panas", "gerah", "overheat")) return "kepanasan";
        if (has(q, "marah", "kesal", "sebel", "sebal", "benci", "bodoh", "jelek", "nyebelin", "kampret")) return "marah";
        if (has(q, "cantik", "manis", "imut", "sayang", "cinta", "suka kamu", "pacar", "malu")) return "malu";
        if (has(q, "sedih", "kecewa", "maaf", "gagal", "kalah", "menyesal", "nangis", "kehilangan")) return "sedih";
        if (has(q, "ngantuk", "mengantuk", "tidur", "larut", "begadang")) return "mengantuk";
        if (has(q, "capek", "lelah", "lemas", "baterai tinggal", "colok", "istirahat")) return "lelah";
        if (has(q, "mikir", "bingung", "hmm", "kenapa", "bagaimana", "gimana", "apa ya", "menurutmu")) return "berpikir";
        if (has(q, "kaget", "astaga", "wow", "serius", "hah", "tidak mungkin", "masa")) return "kaget";
        if (has(q, "makasih", "terima kasih", "hebat", "keren", "bagus", "mantap", "senang", "asik", "asyik", "yey", "haha", "wkwk", "selamat", "menang", "halo", "hai")) return "senang";
        return null;
    }
}
