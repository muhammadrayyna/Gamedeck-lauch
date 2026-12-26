package app.gamedeck;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Tema bersama: tampilan AQXO (warna, gaya, bilah, ikon, widget, Konsol) dijadikan satu kode kecil "AQXO1:..."
 * yang bisa dikirim lewat chat apa pun dan ditempel di AQXO teman. Hanya pengaturan tampilan yang ikut: foto, video,
 * karakter, nama, dan data pribadi tidak pernah dibawa. Kode dari luar dianggap tidak tepercaya: hanya kunci dalam
 * daftar putih dengan jenis dan rentang yang benar yang diterima. Sebelum menerapkan, tampilan lama disimpan supaya
 * bisa diurungkan.
 */
final class ThemeShare {
    private ThemeShare() { }

    static final String PREFIX = "AQXO1:";
    private static final String UNDO = "theme_undo";

    /** jenis (i bilangan bulat, b ya/tidak, c warna ARGB) : nama kunci : nilai maksimum (untuk i) */
    private static final String[] KEYS = {
            "c:accent", "i:cols:12", "i:shape:15", "b:amoled", "i:ui:15", "i:dim:300", "b:particles", "b:frame", "i:font:30",
            "i:tscale:300", "b:cssfx", "i:topbar:15", "i:iconScale:300", "i:ledMode:15", "c:ledC1", "c:ledC2", "i:ledThick:300",
            "i:ledGlow:300", "i:ledRadius:300", "i:ledInset:300", "i:ledArm:300", "i:ledSpeed:300", "i:ledSides:15", "b:ledSafe",
            "i:clockStyle:5", "i:theme:5", "i:fxMode:15", "i:barStyle:15", "c:barColor", "i:barGlyph:15", "b:barLogo", "i:btnStyle:15",
            "b:glass", "b:panelOn", "i:panelStyle:15", "i:v2wall:5", "i:wallPreset:5", "i:cardStyle:15", "i:cardSize:15", "i:osStyle:15",
            "i:aqxoWall:1", "i:deskIconSize:15", "i:deskIconSide:15", "b:deskLabels", "b:deskWidget", "i:deskWidgetModel:15",
            "i:deskWidgetPos:15", "i:deskWidgetSize:15", "i:winRound:300", "i:winAlpha:300", "i:barAlpha:300", "b:bootGrid",
            "i:con_theme:15", "i:con_card:15", "i:con_bright:300", "b:con_bokeh", "b:con_anim", "i:con_titlesz:300",
            "i:con_scale:300", "i:con_layout:15"};

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    /** kode tema dari tampilan saat ini */
    static String export(Store s) { return exportCode(s, false); }

    static String exportCode(Store s, boolean keepWall) {
        try {
            JSONObject k = exportK(s, keepWall);
            JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("k", k);
            byte[] raw = root.toString().getBytes("UTF-8");
            Deflater d = new Deflater(Deflater.BEST_COMPRESSION, true);
            d.setInput(raw);
            d.finish();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            while (!d.finished()) bo.write(buf, 0, d.deflate(buf));
            d.end();
            return PREFIX + Base64.encodeToString(bo.toByteArray(), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        } catch (Throwable e) {
            return null;
        }
    }

    /** semua kunci tema sebagai JSON; keepWall=true mempertahankan pilihan latar foto/video (untuk paket ZIP) */
    static JSONObject exportK(Store s, boolean keepWall) {
        try {
            JSONObject k = new JSONObject();
            for (String spec : KEYS) {
                String[] p = spec.split(":");
                Object v = s.getAny(p[1]);
                if (v == null) continue;
                if (p[0].equals("b") && v instanceof Boolean) k.put(p[1], v);
                else if (!p[0].equals("b") && v instanceof Integer) {
                    int iv = (Integer) v;
                    if (!keepWall && p[1].equals("v2wall") && (iv == 3 || iv == 4)) iv = 5; // foto dan video tidak ikut
                    k.put(p[1], iv);
                }
            }
            return k;
        } catch (Throwable e) {
            return null;
        }
    }

    private static final Pattern CODE = Pattern.compile("AQXO1:[A-Za-z0-9_-]{8,8000}");

    /** kode tema pertama di dalam teks (boleh bercampur kalimat), atau null */
    static String find(String text) {
        if (text == null) return null;
        Matcher m = CODE.matcher(text);
        return m.find() ? m.group() : null;
    }

    private static JSONObject decode(String code) {
        try {
            byte[] z = Base64.decode(code.substring(PREFIX.length()), Base64.URL_SAFE | Base64.NO_WRAP);
            Inflater inf = new Inflater(true);
            inf.setInput(z);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                bo.write(buf, 0, n);
                if (bo.size() > 20000) { inf.end(); return null; }
            }
            inf.end();
            JSONObject root = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            if (root.optInt("v", 0) != 1) return null;
            return root.optJSONObject("k");
        } catch (Throwable e) {
            return null;
        }
    }

    /** menerapkan kode tema; mengembalikan pesan hasil untuk pengguna. Jumlah kunci yang diterapkan di {@code count[0]} */
    static String apply(Store s, String text, int[] count) {
        String code = find(text);
        if (code == null) return t("Aku tidak menemukan kode tema (diawali AQXO1:) di teks itu.", "I couldn't find a theme code (starting with AQXO1:) in that text.");
        JSONObject k = decode(code);
        if (k == null) return t("Kode tema itu rusak atau terpotong. Minta kirim ulang dan salin utuh.", "That theme code is damaged or cut off. Ask for it again and copy it in full.");
        String before = export(s);
        int n = applyK(s, k);
        if (count != null && count.length > 0) count[0] = n;
        if (n == 0) return t("Kode tema itu tidak berisi pengaturan yang bisa dipakai.", "That theme code has no usable settings.");
        if (before != null) s.puts(UNDO, before);
        ThemePack.clearUndo(s);
        return null;
    }

    /** simpan tampilan sekarang supaya bisa diurungkan */
    static void saveUndo(Store s) {
        String before = exportCode(s, true);
        if (before != null) s.puts(UNDO, before);
    }

    /** menerapkan kunci tema yang valid saja; mengembalikan jumlah yang dipakai */
    static int applyK(Store s, JSONObject k) {
        int n = 0;
        for (String spec : KEYS) {
            String[] p = spec.split(":");
            if (!k.has(p[1])) continue;
            Object v = k.opt(p[1]);
            if (p[0].equals("b")) {
                if (v instanceof Boolean) { s.putb(p[1], (Boolean) v); n++; }
            } else if (v instanceof Number && !(v instanceof Double) && !(v instanceof Float)) {
                long lv = ((Number) v).longValue();
                if (lv < Integer.MIN_VALUE || lv > Integer.MAX_VALUE) continue;
                if (p[0].equals("i")) {
                    int max = Integer.parseInt(p[2]);
                    if (lv < 0 || lv > max) continue;
                }
                s.puti(p[1], (int) lv);
                n++;
            }
        }
        return n;
    }

    static boolean canUndo(Store s) { return !s.gets(UNDO, "").isEmpty(); }

    /** mengembalikan tampilan sebelum impor terakhir; true bila ada yang dikembalikan */
    static boolean undo(Store s) {
        String code = s.gets(UNDO, "");
        if (code.isEmpty()) return false;
        JSONObject k = decode(code);
        if (k == null) return false;
        for (String spec : KEYS) {
            String[] p = spec.split(":");
            if (!k.has(p[1])) continue;
            Object v = k.opt(p[1]);
            if (p[0].equals("b") && v instanceof Boolean) s.putb(p[1], (Boolean) v);
            else if (!p[0].equals("b") && v instanceof Number) s.puti(p[1], ((Number) v).intValue());
        }
        s.puts(UNDO, "");
        ThemePack.undoAssets(s);
        return true;
    }

    /** menyalin kode ke papan klip dan membuka menu bagikan; mengembalikan panjang kode, atau -1 bila gagal */
    static int copyAndShare(Context c, Store s) {
        String txt = shareText(s);
        if (txt == null) return -1;
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("AQXO", txt));
        } catch (Throwable ignored) {
        }
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, txt);
            Intent ch = Intent.createChooser(i, null);
            ch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(ch);
        } catch (Throwable ignored) {
        }
        return txt.length();
    }

    /** teks yang sedang ada di papan klip, atau "" */
    static String clipboard(Context c) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) return "";
            CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(c);
            return cs == null ? "" : cs.toString();
        } catch (Throwable e) {
            return "";
        }
    }

    /** teks siap kirim: ajakan singkat dan kode */
    static String shareText(Store s) {
        String code = export(s);
        if (code == null) return null;
        return t("Tema AQXO-ku! Di AQXO ketik \"impor tema\" setelah menyalin pesan ini.\n\n", "My AQXO theme! In AQXO, type \"import theme\" after copying this message.\n\n") + code;
    }
}
