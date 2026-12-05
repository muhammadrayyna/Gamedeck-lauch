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
    private final SharedPreferences p;

    public Store(Context c) {
        p = c.getSharedPreferences("gamedeck", Context.MODE_PRIVATE);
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
    public int accent() { return p.getInt("accent", 0xFF4CC3FF); }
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
    public String wall() { return p.getString("wall", "wave"); }
    public void setWall(String v) { p.edit().putString("wall", v).apply(); }

    // persen redup 0..80
    public int dim() { return p.getInt("dim", 30); }
    public void setDim(int v) { p.edit().putInt("dim", v).apply(); }

    public int selected() { return p.getInt("sel", 0); }
    public void setSelected(int v) { p.edit().putInt("sel", v).apply(); }

    public boolean sound() { return p.getBoolean("sound", true); }
    public void setSound(boolean v) { p.edit().putBoolean("sound", v).apply(); }

    public boolean particles() { return p.getBoolean("particles", true); }
    public void setParticles(boolean v) { p.edit().putBoolean("particles", v).apply(); }

    public boolean frame() { return p.getBoolean("frame", true); }
    public void setFrame(boolean v) { p.edit().putBoolean("frame", v).apply(); }

    // 0 Gamer, 1 Bersih, 2 Retro, 3 Elegan, 4 Tebal
    public int font() { return p.getInt("font", 0); }
    public void setFont(int v) { p.edit().putInt("font", v).apply(); }

    // 0 kecil, 1 normal, 2 besar
    public int textScale() { return p.getInt("tscale", 1); }
    public void setTextScale(int v) { p.edit().putInt("tscale", v).apply(); }

    public boolean cssfx() { return p.getBoolean("cssfx", true); }
    public void setCssfx(boolean v) { p.edit().putBoolean("cssfx", v).apply(); }
}
