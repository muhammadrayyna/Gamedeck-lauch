package app.gamedeck;

import android.content.Context;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Paket tema: satu berkas ZIP berisi pengaturan tampilan + aset (wallpaper foto/video, banner,
 * karakter, foto profil, banner dan sampul game). Dibuat dan dipasang sepenuhnya di dalam AQXO.
 * Theme pack: one ZIP with look settings + assets, created and installed fully inside AQXO.
 */
final class ThemePack {
    static final String[] GROUPS_ID = {"Wallpaper foto/video", "Banner umum dan karakter", "Foto profil", "Banner dan sampul game"};
    static final String[] GROUPS_EN = {"Wallpaper photo/video", "General banner and character", "Profile photo", "Game banners and covers"};

    private static final long MAX_TOTAL = 320L * 1024 * 1024;
    private static final long MAX_VIDEO = 200L * 1024 * 1024;
    private static final long MAX_IMG = 25L * 1024 * 1024;
    private static final int MAX_ENTRIES = 700;
    private static final Pattern P_IMG = Pattern.compile("img/(wall\\.jpg|banner_g\\.jpg|char\\.png|avatar\\.png|wallv\\.mp4)");
    private static final Pattern P_GAME = Pattern.compile("(banners|covers)/([A-Za-z0-9_][A-Za-z0-9_.]{0,150})\\.jpg");
    private static final Pattern P_CON = Pattern.compile("console/([A-Za-z0-9_][A-Za-z0-9_.]{0,170}_(bn\\.jpg|bv\\.mp4|logo\\.png))");
    private static final String UNDO_DIR = "pack_undo";

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    // ------------------------------------------------------------ export

    /** menulis paket ke output; groups: indeks sesuai GROUPS_ID. Mengembalikan jumlah berkas aset, atau -1 bila gagal. */
    static int export(Context c, Store s, boolean[] groups, OutputStream os) {
        int n = 0;
        try {
            boolean wall = groups[0], gen = groups[1], av = groups[2], games = groups[3];
            ZipOutputStream z = new ZipOutputStream(new java.io.BufferedOutputStream(os));
            z.setLevel(Deflater.BEST_SPEED);
            JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("app", "AQXO");
            JSONObject k = ThemeShare.exportK(s, wall);
            if (k == null) return -1;
            root.put("k", k);
            if (wall && s.img("wall.jpg").exists() && s.wall().equals("custom")) root.put("wall", "custom");
            put(z, "theme.json", root.toString(2).getBytes("UTF-8"));
            List<String[]> items = new ArrayList<>();
            if (wall) { items.add(new String[]{"img/wall.jpg", s.img("wall.jpg").getPath()}); items.add(new String[]{"img/wallv.mp4", s.img("wallv.mp4").getPath()}); }
            if (gen) { items.add(new String[]{"img/banner_g.jpg", s.img("banner_g.jpg").getPath()}); items.add(new String[]{"img/char.png", s.img("char.png").getPath()}); }
            if (av) items.add(new String[]{"img/avatar.png", s.img("avatar.png").getPath()});
            File fd = c.getFilesDir();
            if (games) {
                for (String dn : new String[]{"banners", "covers"}) addDir(items, new File(fd, dn), dn + "/", ".jpg", P_GAME);
                addDir(items, new File(fd, "console"), "console/", "", P_CON);
            }
            for (String[] it : items) {
                File f = new File(it[1]);
                if (!f.isFile() || f.length() == 0) continue;
                if (f.length() > (it[0].endsWith(".mp4") ? MAX_VIDEO : MAX_IMG)) continue;
                z.setLevel(Deflater.NO_COMPRESSION);
                ZipEntry e = new ZipEntry(it[0]);
                z.putNextEntry(e);
                try (InputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = in.read(buf)) > 0) z.write(buf, 0, r);
                }
                z.closeEntry();
                n++;
            }
            z.finish();
            z.flush();
            return n;
        } catch (Throwable e) {
            return -1;
        }
    }

    private static void addDir(List<String[]> items, File dir, String prefix, String unused, Pattern p) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String name = prefix + f.getName();
            if (f.isFile() && p.matcher(name).matches()) items.add(new String[]{name, f.getPath()});
        }
    }

    private static void put(ZipOutputStream z, String name, byte[] b) throws java.io.IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(b);
        z.closeEntry();
    }

    // ------------------------------------------------------------ import

    private static class Item { String name; File tmp; File target; }

    /** memasang paket; mengembalikan pesan galat, atau null bila berhasil. count[0] = pengaturan, count[1] = aset */
    static String importPack(Context c, Store s, InputStream raw, int[] count) {
        File tmpDir = new File(c.getCacheDir(), "pack_tmp");
        deleteTree(tmpDir);
        tmpDir.mkdirs();
        List<Item> items = new ArrayList<>();
        JSONObject theme = null;
        try (ZipInputStream z = new ZipInputStream(new java.io.BufferedInputStream(raw))) {
            long total = 0;
            int entries = 0;
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                if (++entries > MAX_ENTRIES) return t("Paket terlalu banyak berkas.", "The pack has too many files.");
                String name = e.getName();
                boolean isTheme = name.equals("theme.json");
                Item it = target(c, s, name);
                if (!isTheme && it == null) continue; // nama tidak dikenal: abaikan
                long cap = isTheme ? 100_000 : name.endsWith(".mp4") ? MAX_VIDEO : MAX_IMG;
                File out = isTheme ? null : new File(tmpDir, "f" + items.size());
                ByteArrayOutputStream bo = isTheme ? new ByteArrayOutputStream() : null;
                OutputStream os = isTheme ? bo : new FileOutputStream(out);
                long got = 0;
                try {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = z.read(buf)) > 0) {
                        got += r;
                        total += r;
                        if (got > cap || total > MAX_TOTAL) return t("Paket terlalu besar.", "The pack is too large.");
                        os.write(buf, 0, r);
                    }
                } finally { os.close(); }
                if (isTheme) {
                    try { theme = new JSONObject(bo.toString("UTF-8")); } catch (Throwable x) { return t("theme.json rusak.", "theme.json is damaged."); }
                    continue;
                }
                if (got == 0 || !valid(name, out)) { out.delete(); continue; }
                it.name = name;
                it.tmp = out;
                items.add(it);
            }
        } catch (Throwable ex) {
            return t("Berkas itu bukan paket tema AQXO yang utuh.", "That file is not a complete AQXO theme pack.");
        }
        if (theme == null || theme.optInt("v", 0) != 1 || theme.optJSONObject("k") == null) {
            return t("Ini bukan paket tema AQXO (theme.json tidak ada).", "This is not an AQXO theme pack (theme.json missing).");
        }
        // cadangkan lalu pasang
        File ud = new File(s.filesDir(), UNDO_DIR);
        deleteTree(ud);
        ud.mkdirs();
        JSONArray backed = new JSONArray(), created = new JSONArray();
        File fd = s.filesDir();
        ThemeShare.saveUndo(s);
        int placed = 0;
        for (Item it : items) {
            try {
                String rel = fd.toURI().relativize(it.target.toURI()).getPath();
                it.target.getParentFile().mkdirs();
                if (it.target.exists()) {
                    String bn = "b" + backed.length();
                    copy(it.target, new File(ud, bn));
                    JSONObject o = new JSONObject();
                    o.put("t", rel);
                    o.put("b", bn);
                    backed.put(o);
                } else {
                    created.put(rel);
                }
                copy(it.tmp, it.target);
                placed++;
                if (it.name.equals("img/wallv.mp4") || it.name.equals("img/wall.jpg")) { /* dipakai lewat kunci tema */ }
            } catch (Throwable ex) { /* lewati satu berkas bermasalah */ }
        }
        try {
            JSONObject m = new JSONObject();
            m.put("backed", backed);
            m.put("created", created);
            FileOutputStream mo = new FileOutputStream(new File(ud, "manifest.json"));
            mo.write(m.toString().getBytes("UTF-8"));
            mo.close();
        } catch (Throwable ignored) { }
        int n = ThemeShare.applyK(s, theme.optJSONObject("k"));
        if ("custom".equals(theme.optString("wall")) && s.img("wall.jpg").exists()) s.setWall("custom");
        deleteTree(tmpDir);
        if (count != null && count.length > 1) { count[0] = n; count[1] = placed; }
        if (n == 0 && placed == 0) return t("Paket itu tidak berisi apa pun yang bisa dipakai.", "That pack has nothing usable.");
        return null;
    }

    private static Item target(Context c, Store s, String name) {
        Item it = new Item();
        File fd = c.getFilesDir();
        if (P_IMG.matcher(name).matches()) {
            it.target = s.img(name.substring(4));
            return it;
        }
        java.util.regex.Matcher m = P_GAME.matcher(name);
        if (m.matches()) {
            File d = new File(fd, m.group(1));
            it.target = new File(d, m.group(2) + ".jpg");
            return it;
        }
        m = P_CON.matcher(name);
        if (m.matches()) {
            it.target = new File(ConsoleMode.dir(c), m.group(1));
            return it;
        }
        return null;
    }

    private static boolean valid(String name, File f) {
        try {
            if (name.endsWith(".mp4")) {
                byte[] h = new byte[12];
                try (FileInputStream in = new FileInputStream(f)) {
                    if (in.read(h) < 12) return false;
                }
                return h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p';
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            return o.outWidth > 0 && o.outHeight > 0 && o.outWidth <= 10000 && o.outHeight <= 10000;
        } catch (Throwable t) { return false; }
    }

    // ------------------------------------------------------------ undo

    static void clearUndo(Store s) { deleteTree(new File(s.filesDir(), UNDO_DIR)); }

    static void undoAssets(Store s) {
        try {
            File fd = s.filesDir();
            File ud = new File(fd, UNDO_DIR);
            File mf = new File(ud, "manifest.json");
            if (!mf.exists()) return;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = new FileInputStream(mf)) {
                byte[] buf = new byte[4096];
                int r;
                while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            }
            JSONObject m = new JSONObject(bo.toString("UTF-8"));
            JSONArray created = m.optJSONArray("created"), backed = m.optJSONArray("backed");
            for (int i = 0; created != null && i < created.length(); i++) safeFile(fd, created.getString(i)).delete();
            for (int i = 0; backed != null && i < backed.length(); i++) {
                JSONObject o = backed.getJSONObject(i);
                copy(new File(ud, o.getString("b")), safeFile(fd, o.getString("t")));
            }
            deleteTree(ud);
        } catch (Throwable ignored) { }
    }

    /** path relatif hasil kita sendiri; tetap pastikan tidak keluar dari folder files */
    private static File safeFile(File base, String rel) throws java.io.IOException {
        File f = new File(base, rel);
        if (!f.getCanonicalPath().startsWith(base.getCanonicalPath() + File.separator)) throw new java.io.IOException("path");
        return f;
    }

    private static void copy(File a, File b) throws java.io.IOException {
        try (InputStream in = new FileInputStream(a); FileOutputStream out = new FileOutputStream(b)) {
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        }
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteTree(x);
        f.delete();
    }
}
