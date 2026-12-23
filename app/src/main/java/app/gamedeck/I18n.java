package app.gamedeck;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Terjemahan tampilan. Teks sumber dalam bahasa Indonesia; untuk bahasa Inggris, teks
 * diterjemahkan saat ditampilkan memakai kamus assets/i18n/en.json (frasa terpanjang lebih dulu).
 * Data yang disimpan (nama game, kunci pengaturan) tidak pernah diubah.
 */
final class I18n {
    private I18n() { }

    /** "" = ikuti bahasa HP, "id" = Indonesia, "en" = English */
    private static String pref = "";
    private static boolean en = false;
    private static Context appCtx;
    private static Map<String, String> dict = new HashMap<>();
    private static final Map<Character, List<String>> BUCKET = new HashMap<>();
    private static final Map<String, String> CACHE = new HashMap<>();
    private static boolean loaded = false;

    static void init(Context c) {
        appCtx = c.getApplicationContext();
        SharedPreferences sp = appCtx.getSharedPreferences("gamedeck", Context.MODE_PRIVATE);
        setPref(sp.getString("lang", ""));
        Persona.novaMain = "nova".equals(sp.getString("mainChar", "miru"));
    }

    static String pref() { return pref; }

    static void setPref(String p) {
        pref = p == null ? "" : p;
        String lang = pref;
        if (lang.isEmpty()) {
            String sys = Locale.getDefault().getLanguage();
            lang = ("in".equals(sys) || "id".equals(sys)) ? "id" : "en";
        }
        boolean wasEn = en;
        en = "en".equals(lang);
        Locale.setDefault(en ? Locale.ENGLISH : new Locale("id", "ID"));
        if (wasEn != en) CACHE.clear();
        if (en) load();
    }

    static boolean isEn() { return en; }

    static Locale locale() { return en ? Locale.ENGLISH : new Locale("id", "ID"); }

    private static synchronized void load() {
        if (loaded || appCtx == null) return;
        loaded = true;
        try {
            InputStream in = appCtx.getAssets().open("i18n/en.json");
            byte[] b = new byte[in.available()];
            int n = 0;
            while (n < b.length) { int r = in.read(b, n, b.length - n); if (r < 0) break; n += r; }
            in.close();
            JSONObject o = new JSONObject(new String(b, 0, n, "UTF-8"));
            Iterator<String> it = o.keys();
            Map<String, String> d = new HashMap<>();
            while (it.hasNext()) { String k = it.next(); d.put(k, o.getString(k)); }
            dict = d;
            for (String k : d.keySet()) {
                if (k.isEmpty()) continue;
                List<String> l = BUCKET.get(k.charAt(0));
                if (l == null) { l = new ArrayList<>(); BUCKET.put(k.charAt(0), l); }
                l.add(k);
            }
            for (List<String> l : BUCKET.values()) {
                Collections.sort(l, new Comparator<String>() {
                    @Override public int compare(String a, String b2) { return b2.length() - a.length(); }
                });
            }
        } catch (Exception ignored) {
            dict = new HashMap<>();
        }
    }

    /** terjemahkan satu frasa (dipakai langsung di kode) */
    static String t(String s) { return tr(s); }

    static CharSequence tr(CharSequence cs) {
        if (cs == null) return null;
        if (!(cs instanceof String)) return cs;
        return tr((String) cs);
    }

    /** terjemahan tanpa penggantian nama karakter (dialog berdua, tiap pembicara menyebut dirinya sendiri) */
    static String trKeep(String s) { return trCore(s); }

    static String tr(String s) {
        if (s == null || s.length() == 0) return s;
        return Persona.swap(trCore(s));
    }

    private static String trCore(String s) {
        if (!en || s == null || s.length() == 0) return s;
        String c = CACHE.get(s);
        if (c != null) return c;
        if (!loaded) load();
        String out = translateNova(s);
        if (out.equals(s) && s.length() > 2 && s.equals(s.toUpperCase(Locale.ROOT)) && !s.equals(s.toLowerCase(Locale.ROOT))) {
            String cap = Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT);
            String r = translate(cap);
            if (!r.equals(cap)) out = r.toUpperCase(Locale.ROOT);
        }
        if (CACHE.size() > 3000) CACHE.clear();
        CACHE.put(s, out);
        return out;
    }

    private static final String[] NV_ID = {"Um… ", "A-anu… ", "E-eh, "};
    private static final String[] NV_EN = {"Um… ", "U-um… ", "E-eh, "};

    /** jawaban Nova diubah gaya bicaranya (awalan gagap, "!" jadi "."): kembalikan ke bentuk kamus lebih dulu */
    private static String translateNova(String s) {
        if (dict.get(s) != null) return translate(s);
        String pre = "", rest = s;
        for (int i = 0; i < NV_ID.length; i++) {
            if (s.startsWith(NV_ID[i])) { pre = NV_EN[i]; rest = s.substring(NV_ID[i].length()); break; }
        }
        if (pre.length() > 0 && dict.get(rest) != null) return pre + translate(rest);
        if (rest.indexOf('.') >= 0 && rest.indexOf('!') < 0) {
            String all = rest.replace('.', '!');
            int k = rest.lastIndexOf('.');
            String lastOnly = rest.substring(0, k) + "!" + rest.substring(k + 1);
            String[] cand = {all, lastOnly};
            for (String c : cand) {
                String w = dict.get(c);
                if (w != null) return pre + w.replace('!', '.');
            }
        }
        if (pre.length() > 0) return pre + translate(rest);
        return translate(s);
    }

    private static String translate(String s) {
        String whole = dict.get(s);
        if (whole != null) return whole;
        if (s.indexOf('\n') >= 0 && s.length() > 1) {
            StringBuilder sb2 = new StringBuilder();
            String[] ls = s.split("\n", -1);
            for (int li = 0; li < ls.length; li++) {
                if (li > 0) sb2.append('\n');
                String ln = ls[li];
                String bul = "";
                if (ln.startsWith("\u2022 ")) { bul = "\u2022 "; ln = ln.substring(2); }
                sb2.append(bul).append(ln.isEmpty() ? ln : translate(ln));
            }
            return sb2.toString();
        }
        StringBuilder sb = null;
        int n = s.length(), i = 0, last = 0;
        while (i < n) {
            List<String> l = BUCKET.get(s.charAt(i));
            String hit = null;
            if (l != null && !(i > 0 && Character.isLetterOrDigit(s.charAt(i - 1)) && Character.isLetter(s.charAt(i)))) {
                for (String k : l) {
                    int e = i + k.length();
                    if (e > n || !s.startsWith(k, i)) continue;
                    boolean frag = !k.equals(k.trim()) || !Character.isLetter(k.charAt(0)) || !Character.isLetter(k.charAt(k.length() - 1));
                    boolean oneWord = k.indexOf(' ') < 0 && !frag;
                    if (oneWord && !(i == 0 && e == n) && !(onlyWord(s, k) && (i == 0 || !Character.isLetter(s.charAt(i - 1))))) continue;
                    if (Character.isLetter(k.charAt(k.length() - 1)) && e < n && Character.isLetterOrDigit(s.charAt(e))) continue;
                    hit = k;
                    break;
                }
            }
            if (hit != null) {
                if (sb == null) sb = new StringBuilder(n + 16);
                sb.append(s, last, i).append(dict.get(hit));
                i += hit.length();
                last = i;
            } else {
                i++;
            }
        }
        if (sb == null) return s;
        sb.append(s, last, n);
        return sb.toString();
    }

    /** true bila satu-satunya huruf di s adalah kata k (mis. "\u2315  Cari"), jadi aman diterjemahkan */
    private static boolean onlyWord(String s, String k) {
        int a = 0, b = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) a++;
        for (int i = 0; i < k.length(); i++) if (Character.isLetter(k.charAt(i))) b++;
        return a == b;
    }

    private static boolean allLetters(String k) {
        for (int i = 0; i < k.length(); i++) if (!Character.isLetter(k.charAt(i))) return false;
        return true;
    }

    static Toast makeText(Context c, CharSequence t, int d) { return Toast.makeText(c, tr(t), d); }
}
