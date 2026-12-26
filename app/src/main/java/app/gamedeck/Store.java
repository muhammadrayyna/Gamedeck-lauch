package app.gamedeck;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** Semua pengaturan dan data pengguna, disimpan di SharedPreferences. */
public class Store {
    private final SharedPreferences raw;
    private final java.io.File files;
    private final Sp p;

    public Store(Context c) {
        raw = c.getSharedPreferences("gamedeck", Context.MODE_PRIVATE);
        files = c.getFilesDir();
        p = new Sp();
        // fitur AI online sudah dihapus: buang kunci API yang pernah tersimpan
        raw.edit().remove("aiKey").remove("aiProv").remove("aiModel").apply();
    }

    /** Pengaturan tampilan dan Studio dipisah per tema: tiap tema punya nilainya sendiri. */
    private static final Set<String> SCOPED = new HashSet<>(java.util.Arrays.asList(
            "accent", "cols", "shape", "amoled", "ui", "wall", "dim", "particles", "frame", "font", "tscale", "cssfx",
            "topbar", "iconScale", "ledMode", "ledC1", "ledC2", "ledThick", "ledGlow", "ledRadius", "ledInset", "ledArm",
            "ledSpeed", "ledSides", "ledSafe", "clockStyle", "theme", "fxMode", "barStyle", "barColor", "barGlyph",
            "barLogo", "btnStyle", "screenMode", "glass", "v2wall", "wallPreset", "bnMode", "bnDim", "navIcon",
            "navLabel", "navShape", "cardStyle", "cardSize", "cardRound", "kenburns", "charOn", "emoOn", "charKind",
            "charName", "charSide", "charSize", "charTalk", "osStyle", "aqxoWall"));

    private int designRaw() {
        int d = raw.getInt("design", 1);
        return 2; // hanya tampilan Desktop yang tersisa
    }

    /** gambar pilihan pengguna (latar, banner, karakter): Desktop punya berkasnya sendiri */
    public java.io.File filesDir() { return files; }

    public java.io.File img(String base) {
        if (designRaw() == 2) {
            int i = base.lastIndexOf('.');
            return new java.io.File(files, base.substring(0, i) + "_d" + base.substring(i));
        }
        return new java.io.File(files, base);
    }

    private final class Sp {
        String key(String k) { return SCOPED.contains(k) ? "d" + designRaw() + "_" + k : k; }
        int getInt(String k, int d) { String kk = key(k); return raw.contains(kk) ? raw.getInt(kk, d) : raw.getInt(k, d); }
        boolean getBoolean(String k, boolean d) { String kk = key(k); return raw.contains(kk) ? raw.getBoolean(kk, d) : raw.getBoolean(k, d); }
        String getString(String k, String d) { String kk = key(k); return raw.contains(kk) ? raw.getString(kk, d) : raw.getString(k, d); }
        Set<String> getStringSet(String k, Set<String> d) { return raw.getStringSet(k, d); }
        Ed edit() { return new Ed(raw.edit()); }
    }

    private final class Ed {
        private final SharedPreferences.Editor e;
        private final Sp sp = new Sp();
        Ed(SharedPreferences.Editor e) { this.e = e; }
        Ed putInt(String k, int v) { e.putInt(sp.key(k), v); return this; }
        Ed putBoolean(String k, boolean v) { e.putBoolean(sp.key(k), v); return this; }
        Ed putString(String k, String v) { e.putString(sp.key(k), v); return this; }
        Ed putStringSet(String k, Set<String> v) { e.putStringSet(k, v); return this; }
        void apply() { e.apply(); }
    }

    // ---- himpunan paket: include, exclude, favs
    public Set<String> getSet(String key) {
        return new HashSet<>(p.getStringSet(key, new HashSet<String>()));
    }

    public void putSet(String key, Set<String> v) {
        p.edit().putStringSet(key, new HashSet<>(v)).apply();
    }

    public boolean toggle(String key, String v) {
        Set<String> s = getSet(key);
        boolean on;
        if (s.contains(v)) {
            s.remove(v);
            on = false;
        } else {
            s.add(v);
            on = true;
        }
        putSet(key, s);
        return on;
    }

    // ---- JSON kecil
    private JSONObject obj(String key) {
        try {
            return new JSONObject(p.getString(key, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private void putObj(String key, JSONObject o) {
        p.edit().putString(key, o.toString()).apply();
    }

    // ---- nama kustom
    public String getName(String pkg) {
        return obj("names").optString(pkg, "");
    }

    public void setName(String pkg, String name) {
        JSONObject o = obj("names");
        try {
            if (name == null || name.trim().isEmpty()) o.remove(pkg);
            else o.put(pkg, name.trim());
        } catch (JSONException ignored) {
        }
        putObj("names", o);
    }

    // ---- kategori
    public List<String> categories() {
        JSONObject o = obj("cats");
        List<String> l = new ArrayList<>();
        Iterator<String> it = o.keys();
        while (it.hasNext()) l.add(it.next());
        Collections.sort(l, String.CASE_INSENSITIVE_ORDER);
        return l;
    }

    public void addCategory(String name) {
        JSONObject o = obj("cats");
        if (!o.has(name)) {
            try {
                o.put(name, new JSONArray());
            } catch (JSONException ignored) {
            }
            putObj("cats", o);
        }
    }

    public void deleteCategory(String name) {
        JSONObject o = obj("cats");
        o.remove(name);
        putObj("cats", o);
    }

    public boolean inCategory(String name, String pkg) {
        JSONArray a = obj("cats").optJSONArray(name);
        if (a == null) return false;
        for (int i = 0; i < a.length(); i++) {
            if (pkg.equals(a.optString(i))) return true;
        }
        return false;
    }

    public void setInCategory(String name, String pkg, boolean on) {
        JSONObject o = obj("cats");
        JSONArray a = o.optJSONArray(name);
        if (a == null) a = new JSONArray();
        JSONArray b = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i);
            if (!s.equals(pkg)) b.put(s);
        }
        if (on) b.put(pkg);
        try {
            o.put(name, b);
        } catch (JSONException ignored) {
        }
        putObj("cats", o);
    }

    // ---- riwayat peluncuran
    public void recordLaunch(String pkg) {
        JSONObject o = obj("launch");
        JSONArray a = o.optJSONArray(pkg);
        long count = a == null ? 0 : a.optLong(0);
        JSONArray n = new JSONArray();
        n.put(count + 1);
        n.put(System.currentTimeMillis());
        try {
            o.put(pkg, n);
        } catch (JSONException ignored) {
        }
        putObj("launch", o);
    }

    public long launchCount(String pkg) {
        JSONArray a = obj("launch").optJSONArray(pkg);
        return a == null ? 0 : a.optLong(0);
    }

    public long lastPlayed(String pkg) {
        JSONArray a = obj("launch").optJSONArray(pkg);
        return a == null ? 0 : a.optLong(1);
    }

    // ---- tampilan
    public int accent() { return p.getInt("accent", 0xFFFF2D4A); }
    public void setAccent(int v) { p.edit().putInt("accent", v).apply(); }

    public int cols() { return p.getInt("cols", 4); }
    public void setCols(int v) { p.edit().putInt("cols", v).apply(); }

    /** 0 bulat, 1 membulat, 2 kotak */
    public int shape() { return p.getInt("shape", 1); }
    public void setShape(int v) { p.edit().putInt("shape", v).apply(); }

    public boolean amoled() { return p.getBoolean("amoled", false); }
    public void setAmoled(boolean v) { p.edit().putBoolean("amoled", v).apply(); }

    // ---- mode fokus
    public boolean focusOn() { return p.getBoolean("focusOn", false); }
    public void setFocusOn(boolean v) { p.edit().putBoolean("focusOn", v).apply(); }

    /** 0 hanya prioritas, 1 hening total */
    public int focusLevel() { return p.getInt("focusLevel", 0); }
    public void setFocusLevel(int v) { p.edit().putInt("focusLevel", v).apply(); }

    public boolean focusActive() { return p.getBoolean("focusActive", false); }
    public void setFocusActive(boolean v) { p.edit().putBoolean("focusActive", v).apply(); }

    public int prevFilter() { return p.getInt("prevFilter", 1); }
    public void setPrevFilter(int v) { p.edit().putInt("prevFilter", v).apply(); }

    // 0 klasik, 1 PS5
    public int ui() { return p.getInt("ui", 1); }
    public void setUi(int v) { p.edit().putInt("ui", v).apply(); }

    // "none", nama bawaan, atau "custom"
    public String wall() { return p.getString("wall", "none"); }
    public void setWall(String v) { p.edit().putString("wall", v).apply(); }

    // persen redup 0..80
    public int dim() { return p.getInt("dim", 30); }
    public void setDim(int v) { p.edit().putInt("dim", v).apply(); }

    public int selected() { return p.getInt("sel", 0); }
    public void setSelected(int v) { p.edit().putInt("sel", v).apply(); }

    public boolean sound() { return p.getBoolean("sound", true); }
    public void setSound(boolean v) { p.edit().putBoolean("sound", v).apply(); }

    public boolean particles() { return p.getBoolean("particles", false); }
    public void setParticles(boolean v) { p.edit().putBoolean("particles", v).apply(); }

    public boolean frame() { return p.getBoolean("frame", true); }
    public void setFrame(boolean v) { p.edit().putBoolean("frame", v).apply(); }

    // 0 Gamer, 1 Bersih, 2 Retro, 3 Elegan, 4 Tebal
    public int font() { return p.getInt("font", 7); }
    public void setFont(int v) { p.edit().putInt("font", v).apply(); }

    // 0 kecil, 1 normal, 2 besar
    public int textScale() { return p.getInt("tscale", 1); }
    public void setTextScale(int v) { p.edit().putInt("tscale", v).apply(); }

    public boolean cssfx() { return p.getBoolean("cssfx", true); }
    public void setCssfx(boolean v) { p.edit().putBoolean("cssfx", v).apply(); }

    // bar atas: 0 pil, 1 minimal (indikator atas), 2 garis bawah, 3 nama + titik, 4 sembunyi
    public int topbar() { return p.getInt("topbar", 1); }
    public void setTopbar(int v) { p.edit().putInt("topbar", v).apply(); }

    // skala ikon dalam persen (60..115)
    public int iconScale() { return p.getInt("iconScale", 100); }
    public void setIconScale(int v) { p.edit().putInt("iconScale", v).apply(); }

    // LED: mode 0 sudut, 1 penuh, 2 garis, 3 pelangi, 4 napas, 5 kejar, 6 mati
    public int ledMode() { return p.getInt("ledMode", 0); }
    public void setLedMode(int v) { p.edit().putInt("ledMode", v).apply(); }
    public int ledC1() { return p.getInt("ledC1", 0); }
    public void setLedC1(int v) { p.edit().putInt("ledC1", v).apply(); }
    public int ledC2() { return p.getInt("ledC2", 0); }
    public void setLedC2(int v) { p.edit().putInt("ledC2", v).apply(); }
    public int ledThick() { return p.getInt("ledThick", 4); }
    public void setLedThick(int v) { p.edit().putInt("ledThick", v).apply(); }
    public int ledGlow() { return p.getInt("ledGlow", 60); }
    public void setLedGlow(int v) { p.edit().putInt("ledGlow", v).apply(); }
    public int ledRadius() { return p.getInt("ledRadius", 30); }
    public void setLedRadius(int v) { p.edit().putInt("ledRadius", v).apply(); }
    public int ledInset() { return p.getInt("ledInset", 3); }
    public void setLedInset(int v) { p.edit().putInt("ledInset", v).apply(); }
    public int ledArm() { return p.getInt("ledArm", 24); }
    public void setLedArm(int v) { p.edit().putInt("ledArm", v).apply(); }
    public int ledSpeed() { return p.getInt("ledSpeed", 1); }
    public void setLedSpeed(int v) { p.edit().putInt("ledSpeed", v).apply(); }
    public int ledSides() { return p.getInt("ledSides", 15); }
    public void setLedSides(int v) { p.edit().putInt("ledSides", v).apply(); }

    // hindari area kamera: bingkai LED berhenti di batas aman
    public boolean ledSafe() { return p.getBoolean("ledSafe", false); }
    public void setLedSafe(boolean v) { p.edit().putBoolean("ledSafe", v).apply(); }

    // model jam: 0 digital, 1 digital + tanggal, 2 analog, 3 besar + detik, 4 minimal, 5 sembunyi
    public int clockStyle() { return p.getInt("clockStyle", 1); }
    public void setClockStyle(int v) { p.edit().putInt("clockStyle", v).apply(); }

    // model tombol: 0 pil, 1 kaca, 2 garis, 3 solid, 4 ikon saja, 5 kotak
    public int theme() { return p.getInt("theme", 0); }
    public void setTheme(int v) { p.edit().putInt("theme", v).apply(); }
    public int fxMode() { return p.getInt("fxMode", 1); }
    public void setFxMode(int v) { p.edit().putInt("fxMode", v).apply(); }
    public int barStyle() { return p.getInt("barStyle", 0); }
    public void setBarStyle(int v) { p.edit().putInt("barStyle", v).apply(); }
    public int barColor() { return p.getInt("barColor", 0); }
    public void setBarColor(int v) { p.edit().putInt("barColor", v).apply(); }
    public int barGlyph() { return p.getInt("barGlyph", 0); }
    public void setBarGlyph(int v) { p.edit().putInt("barGlyph", v).apply(); }
    public boolean barLogo() { return p.getBoolean("barLogo", true); }
    public void setBarLogo(boolean v) { p.edit().putBoolean("barLogo", v).apply(); }
    public int introOpen() { return p.getInt("introOpen", 0); }
    public void setIntroOpen(int v) { p.edit().putInt("introOpen", v).apply(); }
    public int btnStyle() { return p.getInt("btnStyle", 0); }
    public void setBtnStyle(int v) { p.edit().putInt("btnStyle", v).apply(); }

    // ---- wizard dan mode (tahap 1)
    public boolean setupDone() { return p.getBoolean("setupDone", false); }
    public void setSetupDone(boolean v) { p.edit().putBoolean("setupDone", v).apply(); }
    // mode layar: 0 Jelajah, 1 Handheld, 2 Gamepad
    public int screenMode() { return p.getInt("screenMode", 0); }
    public void setScreenMode(int v) { p.edit().putInt("screenMode", v).apply(); }
    // panel dalam game: 0 samping, 1 mengambang, 2 bawah
    public int panelStyle() { return p.getInt("panelStyle", 0); }
    public void setPanelStyle(int v) { p.edit().putInt("panelStyle", v).apply(); }
    public boolean glass() { return p.getBoolean("glass", true); }
    public void setGlass(boolean v) { p.edit().putBoolean("glass", v).apply(); }
    public boolean panelOn() { return p.getBoolean("panelOn", true); }
    public void setPanelOn(boolean v) { p.edit().putBoolean("panelOn", v).apply(); }

    // desain antarmuka: 1 desain baru (v2), 2 Desktop PC (Tema v1 sudah dihapus)
    public int design() { return designRaw(); }
    public void setDesign(int v) { raw.edit().putInt("design", 2).apply(); }

    /** nilai tersimpan apa adanya (Integer, Boolean, String) mengikuti pembagian per tema; null bila belum pernah diatur */
    public Object getAny(String k) {
        java.util.Map<String, ?> all = raw.getAll();
        Object v = all.get(p.key(k));
        return v != null ? v : all.get(k);
    }

    // ---- akses umum untuk pengaturan desain baru
    public int geti(String k, int d) { return p.getInt(k, d); }
    public void puti(String k, int v) { p.edit().putInt(k, v).apply(); }
    public boolean getb(String k, boolean d) { return p.getBoolean(k, d); }
    public void putb(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    public String gets(String k, String d) { return p.getString(k, d); }
    public void puts(String k, String v) { p.edit().putString(k, v).apply(); }
}
