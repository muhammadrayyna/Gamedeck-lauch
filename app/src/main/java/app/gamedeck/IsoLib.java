package app.gamedeck;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Inflater;

/**
 * Game PSP dari berkas ISO / CSO / PBP milik pengguna.
 * AQXO hanya MEMBACA judul dan ikon dari dalam berkas dan menjalankannya lewat
 * aplikasi emulator yang sudah terpasang (PPSSPP). Emulator tidak ikut dikemas.
 * Game PSP from the user's own ISO / CSO / PBP files. AQXO only reads the title and icon
 * and starts the game through the installed emulator app. No emulator code is bundled.
 */
public class IsoLib {
    public static final String PREFIX = "iso:";
    static final String ROOTS = "iso_roots";
    static final String ROOTS2 = "iso_roots_ps2";
    static final String[] EXT_PSP = {".iso", ".cso", ".pbp"};
    static final String[] EXT_PS2 = {".iso", ".chd", ".cso", ".gz", ".bin"};
    private static final String PS2_EMU = "xyz.aethersx2.android";
    private static final String PS2_ACT = "xyz.aethersx2.android.EmulationActivity";
    static final String HIDDEN = "iso_hidden";
    private static final int MAX_FILES = 400;
    private static final int MAX_DEPTH = 5;
    private static final String[] EMU = {"org.ppsspp.ppssppgold", "org.ppsspp.ppsspp"};
    private static final String EMU_ACT = "org.ppsspp.ppsspp.PpssppActivity";

    public static class Entry {
        String pkg, docUri, name, title, id, icon, plat = "psp";
        long size, mod;
    }

    private static volatile Map<String, Entry> live = new HashMap<>();
    public static volatile String lastError = "";
    public static volatile String lastPath = "";
    public static volatile boolean lastMissing = false;
    /** 0 = otomatis, 1 = path file, 2 = URI konten (content://) */
    public static volatile int mode = 0;
    private static volatile String lastEmuId = "org.ppsspp.ppsspp";

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    public static boolean isIso(String pkg) { return pkg != null && pkg.startsWith(PREFIX); }

    // ------------------------------------------------------------ folders

    public static boolean hasRoots(Store s) { return !s.getSet(ROOTS).isEmpty() || !s.getSet(ROOTS2).isEmpty(); }

    public static void addRoot(Context c, Store s, Uri tree) { addRoot(c, s, tree, "psp"); }

    public static void addRoot(Context c, Store s, Uri tree, String plat) {
        try {
            c.getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) { }
        String key = plat.equals("ps2") ? ROOTS2 : ROOTS;
        Set<String> r = s.getSet(key);
        r.add(tree.toString());
        s.putSet(key, r);
    }

    public static void clearRoots(Context c, Store s) {
        Set<String> all = s.getSet(ROOTS);
        all.addAll(s.getSet(ROOTS2));
        for (String u : all) {
            try {
                c.getContentResolver().releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) { }
        }
        s.putSet(ROOTS, new HashSet<String>());
        s.putSet(ROOTS2, new HashSet<String>());
        s.putSet(HIDDEN, new HashSet<String>());
        new File(c.getFilesDir(), "iso_index2.json").delete();
        live = new HashMap<>();
    }

    public static void hide(Store s, String pkg) {
        Set<String> h = s.getSet(HIDDEN);
        h.add(pkg);
        s.putSet(HIDDEN, h);
    }

    public static void unhideAll(Store s) { s.putSet(HIDDEN, new HashSet<String>()); }

    public static int hiddenCount(Store s) { return s.getSet(HIDDEN).size(); }

    // ------------------------------------------------------------ shelf integration

    /** dipanggil dari GameRepo.load (di thread latar) */
    public static void append(Context c, Store s, GameRepo.Result r) {
        mode = s.geti("iso_mode", 0);
        try {
            List<Entry> list = scan(c, s);
            Set<String> hid = s.getSet(HIDDEN);
            Map<String, Entry> m = new HashMap<>();
            for (Entry e : list) {
                if (hid.contains(e.pkg)) continue;
                m.put(e.pkg, e);
                GameInfo g = new GameInfo();
                g.pkg = e.pkg;
                g.defaultLabel = e.title;
                String custom = s.getName(e.pkg);
                g.label = custom.isEmpty() ? e.title : custom;
                g.icon = iconFor(c, e);
                r.games.add(g);
            }
            live = m;
        } catch (Throwable ignored) { }
    }

    private static android.graphics.drawable.Drawable iconFor(Context c, Entry e) {
        Bitmap b = null;
        if (e.icon != null && !e.icon.isEmpty()) b = BitmapFactory.decodeFile(new File(iconDir(c), e.icon).getAbsolutePath());
        if (b == null) b = placeholder(e.title, e.plat.equals("ps2") ? "PS2" : "PSP");
        return new BitmapDrawable(c.getResources(), b);
    }

    private static File iconDir(Context c) {
        File d = new File(c.getFilesDir(), "iso_icons");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static Bitmap placeholder(String title, String label) {
        int n = 256;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int h = title == null ? 0 : Math.abs(title.hashCode());
        float hue = h % 360;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, n, n, Color.HSVToColor(new float[]{hue, 0.55f, 0.55f}),
                Color.HSVToColor(new float[]{(hue + 40) % 360, 0.7f, 0.25f}), Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, n, n, p);
        p.setShader(null);
        p.setColor(0xFFFFFFFF);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(88);
        String ch = (title == null || title.isEmpty()) ? "?" : title.substring(0, 1).toUpperCase();
        cv.drawText(ch, n / 2f, n / 2f + 20, p);
        p.setTextSize(30);
        p.setAlpha(190);
        cv.drawText(label, n / 2f, n - 26, p);
        return b;
    }

    private static Bitmap squareIcon(Bitmap src) {
        int n = 256;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // latar: potongan tengah yang diperbesar dan digelapkan
        int side = Math.min(src.getWidth(), src.getHeight());
        android.graphics.Rect sr = new android.graphics.Rect((src.getWidth() - side) / 2, (src.getHeight() - side) / 2,
                (src.getWidth() + side) / 2, (src.getHeight() + side) / 2);
        cv.drawBitmap(src, sr, new RectF(0, 0, n, n), p);
        cv.drawColor(0xAA000000);
        float w = n, hh = n * src.getHeight() / (float) src.getWidth();
        cv.drawBitmap(src, null, new RectF(0, (n - hh) / 2f, w, (n + hh) / 2f), p);
        return b;
    }

    // ------------------------------------------------------------ scanning

    private static List<Entry> scan(Context c, Store s) {
        List<Entry> out = new ArrayList<>();
        Set<String> roots = s.getSet(ROOTS), roots2 = s.getSet(ROOTS2);
        if (roots.isEmpty() && roots2.isEmpty()) return out;
        Map<String, Entry> old = readIndex(c);
        ContentResolver cr = c.getContentResolver();
        for (int pass = 0; pass < 2; pass++) {
            String plat = pass == 0 ? "psp" : "ps2";
            Set<String> rs = pass == 0 ? roots : roots2;
            int[] count = {0};
            Set<String> seen = new HashSet<>();
            for (String r : rs) {
                Uri tree = Uri.parse(r);
                try {
                    walk(c, cr, tree, DocumentsContract.getTreeDocumentId(tree), plat, old, out, count, seen);
                } catch (Throwable ignored) { }
            }
        }
        writeIndex(c, out);
        // buang ikon yang tidak terpakai
        try {
            Set<String> keep = new HashSet<>();
            for (Entry e : out) if (e.icon != null) keep.add(e.icon);
            File[] fs = iconDir(c).listFiles();
            if (fs != null) for (File f : fs) if (!keep.contains(f.getName())) f.delete();
        } catch (Throwable ignored) { }
        return out;
    }

    private static void walk(Context c, ContentResolver cr, Uri tree, String rootId, String plat,
                             Map<String, Entry> old, List<Entry> out, int[] count, Set<String> seen) {
        ArrayDeque<String[]> q = new ArrayDeque<>();
        q.add(new String[]{rootId, "0"});
        while (!q.isEmpty() && count[0] < MAX_FILES) {
            String[] cur = q.poll();
            int d = Integer.parseInt(cur[1]);
            Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, cur[0]);
            Cursor cu = null;
            try {
                cu = cr.query(kids, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null);
                if (cu == null) continue;
                while (cu.moveToNext() && count[0] < MAX_FILES) {
                    String id = cu.getString(0), name = cu.getString(1), mime = cu.getString(2);
                    long size = cu.isNull(3) ? 0 : cu.getLong(3), mod = cu.isNull(4) ? 0 : cu.getLong(4);
                    if (name == null) continue;
                    if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                        if (d < MAX_DEPTH && !name.startsWith(".")) q.add(new String[]{id, String.valueOf(d + 1)});
                        continue;
                    }
                    String low = name.toLowerCase();
                    boolean okExt = false;
                    for (String x : plat.equals("ps2") ? EXT_PS2 : EXT_PSP) if (low.endsWith(x)) okExt = true;
                    if (!okExt) continue;
                    Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                    String key = doc.toString();
                    if (!seen.add(key)) continue;
                    count[0]++;
                    Entry e = old.get(key);
                    if (e != null && !e.plat.equals(plat)) e = null;
                    if (e == null || e.size != size || e.mod != mod) {
                        e = parse(c, cr, doc, name, size, mod, plat);
                    }
                    if (e != null) out.add(e);
                }
            } catch (Throwable ignored) {
            } finally {
                if (cu != null) cu.close();
            }
        }
    }

    private static String baseName(String n) {
        int i = n.lastIndexOf('.');
        String b = i > 0 ? n.substring(0, i) : n;
        return b.replace('_', ' ').trim();
    }

    private static Entry parse(Context c, ContentResolver cr, Uri doc, String name, long size, long mod, String plat) {
        Entry e = new Entry();
        e.plat = plat;
        e.docUri = doc.toString();
        e.pkg = PREFIX + (plat.equals("ps2") ? "p2" : "") + Integer.toHexString(e.docUri.hashCode()) + Long.toHexString(size);
        e.name = name;
        e.size = size;
        e.mod = mod;
        e.title = baseName(name);
        e.id = "";
        e.icon = "";
        if (plat.equals("ps2")) return e; // judul dari nama berkas, tanpa membaca isi
        ParcelFileDescriptor pfd = null;
        try {
            pfd = cr.openFileDescriptor(doc, "r");
            if (pfd == null) return e;
            FileInputStream fis = new FileInputStream(pfd.getFileDescriptor());
            FileChannel ch = fis.getChannel();
            byte[] sfo = null, png = null;
            String low = name.toLowerCase();
            byte[] magic = readAt(ch, 0, 4);
            boolean isCso = magic != null && magic[0] == 'C' && magic[1] == 'I' && magic[2] == 'S' && magic[3] == 'O';
            boolean isPbp = magic != null && magic[0] == 0 && magic[1] == 'P' && magic[2] == 'B' && magic[3] == 'P';
            if (isPbp) {
                byte[] h = readAt(ch, 0, 40);
                if (h != null && h[0] == 0 && h[1] == 'P' && h[2] == 'B' && h[3] == 'P') {
                    ByteBuffer bb = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
                    long sfoOff = bb.getInt(8) & 0xFFFFFFFFL, iconOff = bb.getInt(12) & 0xFFFFFFFFL;
                    if (iconOff > sfoOff && iconOff - sfoOff < 65536) sfo = readAt(ch, sfoOff, (int) (iconOff - sfoOff));
                    long next = bb.getInt(16) & 0xFFFFFFFFL;
                    if (next > iconOff && next - iconOff < 4_000_000) png = readAt(ch, iconOff, (int) (next - iconOff));
                }
            } else {
                Src src = isCso ? Cso.open(ch) : new Plain(ch);
                if (src != null) {
                    long[] f = findFile(src, "PSP_GAME/PARAM.SFO");
                    if (f != null && f[1] < 65536) sfo = src.read(f[0] * 2048L, (int) f[1]);
                    long[] ic = findFile(src, "PSP_GAME/ICON0.PNG");
                    if (ic == null || ic[1] < 16) ic = findFile(src, "PSP_GAME/PIC1.PNG");
                    if (ic == null || ic[1] < 16) ic = findFile(src, "PSP_GAME/PIC0.PNG");
                    if (ic != null && ic[1] > 0 && ic[1] < 4_000_000) png = src.read(ic[0] * 2048L, (int) ic[1]);
                }
            }
            if (sfo != null) {
                String ti = sfoString(sfo, "TITLE");
                String di = sfoString(sfo, "DISC_ID");
                if (ti != null && !ti.trim().isEmpty()) e.title = ti.trim().replace('\n', ' ');
                if (di != null) e.id = di.trim();
            }
            if (png != null && png.length > 8) {
                Bitmap b = BitmapFactory.decodeByteArray(png, 0, png.length);
                if (b != null) {
                    Bitmap sq = squareIcon(b);
                    String fn = e.pkg.substring(PREFIX.length()) + ".png";
                    FileOutputStream fo = new FileOutputStream(new File(iconDir(c), fn));
                    sq.compress(Bitmap.CompressFormat.PNG, 100, fo);
                    fo.close();
                    e.icon = fn;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (pfd != null) pfd.close(); } catch (Exception ignored) { }
        }
        return e;
    }

    // ------------------------------------------------------------ readers

    interface Src { byte[] read(long pos, int len); }

    private static byte[] readAt(FileChannel ch, long pos, int len) {
        try {
            ByteBuffer bb = ByteBuffer.allocate(len);
            int got = 0;
            while (got < len) {
                int r = ch.read(bb, pos + got);
                if (r <= 0) break;
                got += r;
            }
            if (got < len) return null;
            return bb.array();
        } catch (Throwable t) { return null; }
    }

    static class Plain implements Src {
        final FileChannel ch;
        Plain(FileChannel ch) { this.ch = ch; }
        public byte[] read(long pos, int len) { return readAt(ch, pos, len); }
    }

    /** CSO: blok terkompresi deflate mentah, indeks 32-bit */
    static class Cso implements Src {
        final FileChannel ch;
        int bs, align;
        long total;
        int[] idx;
        byte[] cacheBuf;
        long cacheBlock = -1;

        static Cso open(FileChannel ch) {
            byte[] h = readAt(ch, 0, 24);
            if (h == null || h[0] != 'C' || h[1] != 'I' || h[2] != 'S' || h[3] != 'O') return null;
            ByteBuffer bb = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            Cso c = new Cso(ch);
            c.total = bb.getLong(8);
            c.bs = bb.getInt(16);
            c.align = h[21] & 0xFF;
            if (c.bs <= 0 || c.bs > (1 << 20) || c.total <= 0) return null;
            long blocks = (c.total + c.bs - 1) / c.bs;
            // hanya baca indeks sampai bagian awal berkas (judul dan ikon ada di awal)
            long need = Math.min(blocks + 1, 1_200_000L);
            byte[] ib = readAt(ch, 24, (int) (need * 4));
            if (ib == null) return null;
            ByteBuffer ibb = ByteBuffer.wrap(ib).order(ByteOrder.LITTLE_ENDIAN);
            c.idx = new int[(int) need];
            for (int i = 0; i < need; i++) c.idx[i] = ibb.getInt(i * 4);
            return c;
        }

        Cso(FileChannel ch) { this.ch = ch; }

        byte[] block(long n) {
            if (n == cacheBlock) return cacheBuf;
            if (n + 1 >= idx.length) return null;
            long a = (idx[(int) n] & 0x7FFFFFFFL) << align;
            long b = (idx[(int) n + 1] & 0x7FFFFFFFL) << align;
            boolean plain = (idx[(int) n] & 0x80000000) != 0;
            int len = (int) (b - a);
            if (len <= 0 || len > (1 << 21)) return null;
            byte[] raw = readAt(ch, a, len);
            if (raw == null) {
                // blok terakhir bisa lebih pendek dari yang diperkirakan
                return null;
            }
            byte[] outb;
            if (plain) {
                outb = raw;
            } else {
                try {
                    Inflater inf = new Inflater(true);
                    inf.setInput(raw);
                    outb = new byte[bs];
                    int got = 0;
                    while (got < bs && !inf.finished()) {
                        int r = inf.inflate(outb, got, bs - got);
                        if (r == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                        got += r;
                    }
                    inf.end();
                } catch (Throwable t) { return null; }
            }
            cacheBlock = n;
            cacheBuf = outb;
            return outb;
        }

        public byte[] read(long pos, int len) {
            byte[] res = new byte[len];
            int done = 0;
            while (done < len) {
                long p = pos + done;
                byte[] bl = block(p / bs);
                if (bl == null) return null;
                int off = (int) (p % bs);
                int n = Math.min(len - done, bl.length - off);
                if (n <= 0) return null;
                System.arraycopy(bl, off, res, done, n);
                done += n;
            }
            return res;
        }
    }

    /** cari berkas di ISO9660: kembalikan {LBA, ukuran} */
    private static long[] findFile(Src src, String path) {
        byte[] pvd = src.read(16 * 2048L, 2048);
        if (pvd == null || pvd[1] != 'C' || pvd[2] != 'D' || pvd[3] != '0' || pvd[4] != '0' || pvd[5] != '1') return null;
        ByteBuffer pb = ByteBuffer.wrap(pvd).order(ByteOrder.LITTLE_ENDIAN);
        long lba = pb.getInt(156 + 2) & 0xFFFFFFFFL;
        long size = pb.getInt(156 + 10) & 0xFFFFFFFFL;
        String[] parts = path.split("/");
        for (int pi = 0; pi < parts.length; pi++) {
            boolean last = pi == parts.length - 1;
            if (size <= 0 || size > 4_000_000) return null;
            byte[] dir = src.read(lba * 2048L, (int) size);
            if (dir == null) return null;
            long found = -1, fsize = 0;
            boolean isDir = false;
            int off = 0;
            while (off < dir.length) {
                int len = dir[off] & 0xFF;
                if (len == 0) {
                    off = (off / 2048 + 1) * 2048;
                    continue;
                }
                if (off + 33 > dir.length) break;
                ByteBuffer db = ByteBuffer.wrap(dir, off, Math.min(len, dir.length - off)).order(ByteOrder.LITTLE_ENDIAN);
                int nl = dir[off + 32] & 0xFF;
                if (off + 33 + nl <= dir.length) {
                    String nm = new String(dir, off + 33, nl, java.nio.charset.StandardCharsets.ISO_8859_1);
                    int sc = nm.indexOf(';');
                    if (sc >= 0) nm = nm.substring(0, sc);
                    if (nm.equalsIgnoreCase(parts[pi])) {
                        found = db.getInt(off + 2) & 0xFFFFFFFFL;
                        fsize = db.getInt(off + 10) & 0xFFFFFFFFL;
                        isDir = (dir[off + 25] & 2) != 0;
                        break;
                    }
                }
                off += len;
            }
            if (found < 0) return null;
            if (last) return isDir ? null : new long[]{found, fsize};
            if (!isDir) return null;
            lba = found;
            size = fsize;
        }
        return null;
    }

    private static String sfoString(byte[] d, String key) {
        try {
            if (d.length < 20 || d[1] != 'P' || d[2] != 'S' || d[3] != 'F') return null;
            ByteBuffer bb = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
            int keyStart = bb.getInt(8), dataStart = bb.getInt(12), n = bb.getInt(16);
            for (int i = 0; i < n && i < 64; i++) {
                int e = 20 + i * 16;
                int ko = bb.getShort(e) & 0xFFFF, fmt = bb.getShort(e + 2) & 0xFFFF;
                int len = bb.getInt(e + 4), doff = bb.getInt(e + 12);
                int ks = keyStart + ko, ke = ks;
                while (ke < d.length && d[ke] != 0) ke++;
                String k = new String(d, ks, ke - ks, java.nio.charset.StandardCharsets.US_ASCII);
                if (!k.equals(key) || fmt != 0x0204) continue;
                int ds = dataStart + doff, de = ds;
                while (de < d.length && de < ds + len && d[de] != 0) de++;
                return new String(d, ds, de - ds, java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) { }
        return null;
    }

    // ------------------------------------------------------------ index file

    private static Map<String, Entry> readIndex(Context c) {
        Map<String, Entry> m = new HashMap<>();
        try {
            File f = new File(c.getFilesDir(), "iso_index2.json");
            if (!f.exists()) return m;
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONArray a = new JSONArray(bo.toString("UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.pkg = o.getString("p");
                e.docUri = o.getString("u");
                e.name = o.optString("n");
                e.title = o.optString("t");
                e.id = o.optString("i");
                e.icon = o.optString("c");
                e.size = o.optLong("s");
                e.mod = o.optLong("m");
                e.plat = o.optString("k", "psp");
                m.put(e.docUri, e);
            }
        } catch (Throwable ignored) { }
        return m;
    }

    private static void writeIndex(Context c, List<Entry> l) {
        try {
            JSONArray a = new JSONArray();
            for (Entry e : l) {
                JSONObject o = new JSONObject();
                o.put("p", e.pkg);
                o.put("u", e.docUri);
                o.put("n", e.name);
                o.put("t", e.title);
                o.put("i", e.id);
                o.put("c", e.icon);
                o.put("s", e.size);
                o.put("m", e.mod);
                o.put("k", e.plat);
                a.put(o);
            }
            FileOutputStream fo = new FileOutputStream(new File(c.getFilesDir(), "iso_index2.json"));
            fo.write(a.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------ launching

    public static String emulatorPkg(Context c) {
        PackageManager pm = c.getPackageManager();
        for (String p : EMU) {
            try {
                pm.getPackageInfo(p, 0);
                return p;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    /** Intent untuk menjalankan game; null jika gagal (lihat lastError) */
    public static Intent intent(Context c, String pkg) {
        Entry e = live.get(pkg);
        if (e == null) {
            lastError = t("Game ini tidak ditemukan lagi. Buka Tambah > Folder ISO lalu pindai ulang.",
                    "This game was not found anymore. Open Add > ISO folder and rescan.");
            return null;
        }
        lastMissing = false;
        if (e.plat.equals("ps2")) {
            boolean has = false;
            try { c.getPackageManager().getPackageInfo(PS2_EMU, 0); has = true; } catch (Throwable ignored) { }
            if (!has) {
                lastMissing = true;
                lastEmuId = PS2_EMU;
                lastError = t("Emulator PS2 (NetherSX2 / AetherSX2) belum terpasang.", "The PS2 emulator (NetherSX2 / AetherSX2) is not installed.");
                return null;
            }
            // NetherSX2/AetherSX2 membaca tambahan teks bootPath berupa URI dokumen (folder harus sama dengan folder game di emulator)
            Intent p = new Intent(Intent.ACTION_MAIN);
            p.setClassName(PS2_EMU, PS2_ACT);
            p.putExtra("bootPath", e.docUri);
            p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            lastPath = "";
            return p;
        }
        lastEmuId = "org.ppsspp.ppsspp";
        String emu = emulatorPkg(c);
        if (emu == null) {
            lastMissing = true;
            lastError = t("PPSSPP belum terpasang. Pasang PPSSPP dulu, lalu ketuk game ini lagi.",
                    "PPSSPP is not installed. Install PPSSPP first, then tap this game again.");
            return null;
        }
        // Dua cara memberi game ke PPSSPP:
        //  - path file (/storage/emulated/0/...): berjalan di PPSSPP lama yang masih boleh membaca penyimpanan langsung
        //  - URI konten (content://): wajib di PPSSPP baru yang memakai akses penyimpanan terbatas (Android 11+)
        Uri du = Uri.parse(e.docUri);
        String path = null;
        try {
            String did = DocumentsContract.getDocumentId(du);
            int k = did.indexOf(':');
            if (k > 0) {
                String vol = did.substring(0, k), rel = did.substring(k + 1);
                path = vol.equals("primary") ? "/storage/emulated/0/" + rel : "/storage/" + vol + "/" + rel;
            }
        } catch (Throwable ignored) { }
        boolean useContent = mode == 2 || (mode == 0 && (path == null || emuIsNew(c, emu)));
        Intent i;
        if (!useContent && path != null) {
            try {
                android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder().build());
            } catch (Throwable ignored) { }
            i = new Intent(Intent.ACTION_VIEW, Uri.fromFile(new File(path)));
            i.setClassName(emu, EMU_ACT);
            // mulai PPSSPP dari awal supaya tidak memakai sesi lama
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            lastPath = path;
        } else {
            i = new Intent(Intent.ACTION_VIEW, du);
            i.setClassName(emu, EMU_ACT);
            i.setClipData(android.content.ClipData.newRawUri("game", du));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            try {
                c.grantUriPermission(emu, du, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) { }
            lastPath = "";
        }
        return i;
    }

    /** PPSSPP versi 1.16 ke atas (termasuk 2.x) memakai akses penyimpanan terbatas */
    private static boolean emuIsNew(Context c, String emu) {
        try {
            String vn = c.getPackageManager().getPackageInfo(emu, 0).versionName;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\.(\\d+)").matcher(vn == null ? "" : vn);
            if (m.find()) {
                int ma = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
                return ma > 1 || mi >= 16;
            }
        } catch (Throwable ignored) { }
        return true; // versi tidak terbaca: anggap baru
    }

    public static String modeLabel(boolean en) {
        return mode == 1 ? (en ? "File path" : "Path file") : mode == 2 ? (en ? "Content URI" : "URI konten") : (en ? "Auto" : "Otomatis");
    }

    /** buka halaman PPSSPP di toko jika belum terpasang */
    public static void openStore(Activity a) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + lastEmuId)));
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(lastEmuId.equals(PS2_EMU) ? "https://nethersx2.com/" : "https://www.ppsspp.org/download/")));
            } catch (Throwable ignored) { }
        }
    }
}
