package app.gamedeck;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Mode Adem: mengurangi kerja GPU dan CPU saat AQXO terbuka supaya HP tidak panas.
 * 0 Mati, 1 Hemat (animasi latar 15 fps, layar 60 Hz), 2 Maksimal (semua animasi latar berhenti, layar 30 Hz bila didukung),
 * 3 Otomatis (mengikuti suhu baterai).
 */
final class Cool {
    static final String KEY = "coolMode";
    static final String[] NAMES = {"Mati", "Hemat", "Maksimal", "Otomatis"};

    private static int pref, eff, tempC10 = -1;
    private static WeakReference<Activity> act;
    private static final List<Runnable> subs = new CopyOnWriteArrayList<>();

    private Cool() { }

    /** tingkat yang sedang berlaku: 0 mati, 1 hemat, 2 maksimal */
    static int level() { return eff; }

    static int pref() { return pref; }

    /** suhu baterai dalam derajat Celsius, atau -1 bila tidak terbaca */
    static float temp() { return tempC10 < 0 ? -1f : tempC10 / 10f; }

    static void attach(Activity a) { act = new WeakReference<>(a); }

    static void load(Context c, Store s) {
        pref = s.geti(KEY, 0);
        refresh(c);
    }

    static void set(Context c, Store s, int p) {
        s.puti(KEY, p);
        pref = p;
        refresh(c);
    }

    static void listen(Runnable r) { if (!subs.contains(r)) subs.add(r); }

    static void unlisten(Runnable r) { subs.remove(r); }

    static void refresh(Context c) {
        tempC10 = readTemp(c);
        int n = pref == 3 ? auto() : pref;
        boolean changed = n != eff;
        eff = n;
        applyRate();
        if (changed) for (Runnable r : subs) { try { r.run(); } catch (Exception ignored) { } }
    }

    /** Otomatis: Hemat mulai 40 derajat, Maksimal mulai 43, kembali normal setelah di bawah 38 */
    private static int auto() {
        int t = tempC10;
        if (t < 0) return 0;
        int n = t >= 430 ? 2 : t >= 400 ? 1 : 0;
        if (t >= 380) n = Math.max(n, eff);
        return n;
    }

    private static int readTemp(Context c) {
        try {
            Intent i = c.getApplicationContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            return i == null ? -1 : i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        } catch (Exception e) {
            return -1;
        }
    }

    /** membatasi laju segar layar; sebagian HP mengabaikannya bila tidak punya mode yang cocok */
    private static void applyRate() {
        Activity a = act == null ? null : act.get();
        if (a == null) return;
        try {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            float want = eff == 0 ? 0f : eff == 1 ? 60f : 30f;
            if (lp.preferredRefreshRate != want) {
                lp.preferredRefreshRate = want;
                a.getWindow().setAttributes(lp);
            }
        } catch (Exception ignored) { }
    }

    /** teks status untuk pengaturan */
    static String info() {
        String t = temp() < 0 ? "?" : String.format(Locale.US, "%.1f", temp());
        String m = eff == 0 ? NAMES[0] : NAMES[eff];
        String s = (I18n.isEn() ? "Battery temperature " : "Suhu baterai ") + t + " \u00B0C  \u00B7  " + (I18n.isEn() ? "Active: " : "Aktif: ") + I18n.t(m);
        return s;
    }
}
