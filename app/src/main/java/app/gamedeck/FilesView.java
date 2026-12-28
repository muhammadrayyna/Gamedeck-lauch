package app.gamedeck;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** manajer berkas di dalam AQXO, memakai folder yang dipilih pengguna (Storage Access Framework) */
final class FilesView extends FrameLayout {
    interface Host { void pickFolder(); }

    private static WeakReference<FilesView> CUR;

    static void rootsChanged() {
        FilesView f = CUR == null ? null : CUR.get();
        if (f != null) f.post(f::refresh);
    }

    private static final class Ent {
        String id, name, mime;
        long size, mod;
        boolean dir;
    }

    private final Context c;
    private final Ui u;
    private final Store store;
    private final Host host;
    private final LinearLayout list;
    private final TextView pathTv;
    private final TextView backBtn, newBtn, addBtn;
    private Uri tree;
    /** mode penyimpanan perangkat: menelusuri semua folder lewat java.io.File (butuh izin Akses semua berkas) */
    private boolean local;
    private final List<String> ids = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private View viewer;
    private int gen;
    /** tampilan kisi ikon ala Finder (dipakai gaya Mac) */
    boolean grid;

    private LinearLayout side;

    FilesView(Context ctx, Ui ui, Store st, Host h) { this(ctx, ui, st, h, false); }

    FilesView(Context ctx, Ui ui, Store st, Host h, boolean mac) {
        super(ctx);
        c = ctx; u = ui; store = st; host = h;
        grid = mac;
        LinearLayout col = u.vbox();
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, u.dp(4));
        backBtn = chip("‹", () -> up());
        bar.addView(backBtn, u.lpm(u.dp(30), u.dp(28), 0, 0, 6, 0));
        pathTv = u.tv("Berkas", 12, u.text, true);
        pathTv.setSingleLine(true);
        pathTv.setEllipsize(TextUtils.TruncateAt.START);
        bar.addView(pathTv, u.lp(0, -2, 1f));
        newBtn = chip("+ Folder", this::newFolder);
        newBtn.setPadding(u.dp(10), 0, u.dp(10), 0);
        bar.addView(newBtn, u.lpm(-2, u.dp(28), 6, 0, 0, 0));
        addBtn = chip("Pilih folder", host::pickFolder);
        addBtn.setPadding(u.dp(10), 0, u.dp(10), 0);
        bar.addView(addBtn, u.lpm(-2, u.dp(28), 6, 0, 0, 0));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        list = u.vbox();
        sv.addView(list);
        col.addView(sv, u.lp(-1, 0, 1f));
        if (mac) {
            LinearLayout both = u.hbox();
            side = u.vbox();
            side.setPadding(u.dp(8), u.dp(8), u.dp(6), u.dp(6));
            side.setBackgroundColor(0x33000000);
            ScrollView ss = new ScrollView(c);
            ss.setVerticalScrollBarEnabled(false);
            ss.addView(side);
            both.addView(ss, new LinearLayout.LayoutParams(u.dp(118), -1));
            both.addView(col, u.lpm(0, -1, 0, 0, 0, 0));
            ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1f;
            col.setPadding(u.dp(8), u.dp(4), u.dp(4), u.dp(2));
            addView(both, new LayoutParams(-1, -1));
        } else {
            addView(col, new LayoutParams(-1, -1));
        }
        refresh();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); CUR = new WeakReference<>(this); }

    private TextView chip(String t, Runnable r) {
        TextView v = u.tv(t, 12, u.text, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(u.rr(0x22FFFFFF, 14));
        v.setOnClickListener(x -> r.run());
        return v;
    }

    private List<String> roots() {
        List<String> l = new ArrayList<>();
        for (String s : store.gets("filesRoots", "").split("\n")) if (!s.trim().isEmpty()) l.add(s.trim());
        return l;
    }

    static void addRoot(Store store, Uri t) {
        String cur = store.gets("filesRoots", "");
        String s = t.toString();
        for (String x : cur.split("\n")) if (x.equals(s)) return;
        store.puts("filesRoots", cur.isEmpty() ? s : cur + "\n" + s);
    }

    private String rootName(String uri) {
        try {
            String id = DocumentsContract.getTreeDocumentId(Uri.parse(uri));
            int i = id.lastIndexOf('/');
            String n = i >= 0 ? id.substring(i + 1) : id.substring(id.indexOf(':') + 1);
            return n.isEmpty() ? "Penyimpanan" : n;
        } catch (Exception e) { return uri; }
    }

    private boolean hasAll() {
        if (android.os.Build.VERSION.SDK_INT >= 30) return android.os.Environment.isExternalStorageManager();
        return c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void askAll() {
        toast("Izinkan \"Akses semua berkas\" untuk AQXO, lalu kembali ke sini.");
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + c.getPackageName()));
                c.startActivity(i);
            } else if (c instanceof android.app.Activity) {
                ((android.app.Activity) c).requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 9301);
            }
        } catch (Exception ex) {
            try { c.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Exception ignored) { }
        }
    }

    private void openLocal(String path, String name) {
        if (!hasAll()) { askAll(); return; }
        File f = new File(path);
        if (!f.isDirectory()) { toast("Folder tidak ditemukan."); return; }
        tree = null;
        local = true;
        ids.clear();
        names.clear();
        File root = android.os.Environment.getExternalStorageDirectory();
        ids.add(root.getAbsolutePath());
        names.add("Penyimpanan");
        if (!f.getAbsolutePath().equals(root.getAbsolutePath()) && f.getAbsolutePath().startsWith(root.getAbsolutePath())) {
            ids.add(f.getAbsolutePath());
            names.add(name);
        }
        refresh();
    }

    private String curLocal() { return local && !ids.isEmpty() ? ids.get(ids.size() - 1) : null; }

    private List<Ent> queryLocal(String path) {
        List<Ent> out = new ArrayList<>();
        File[] fs = new File(path).listFiles();
        if (fs != null) for (File f : fs) {
            Ent e = new Ent();
            e.id = f.getAbsolutePath();
            e.name = f.getName();
            e.dir = f.isDirectory();
            e.size = f.length();
            e.mod = f.lastModified();
            String n = e.name.toLowerCase(Locale.ROOT);
            int dot = n.lastIndexOf('.');
            String ext = dot >= 0 ? n.substring(dot + 1) : "";
            e.mime = e.dir ? DocumentsContract.Document.MIME_TYPE_DIR : android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            out.add(e);
        }
        Collections.sort(out, (a, b) -> a.dir != b.dir ? (a.dir ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private void sidebar() {
        if (side == null) return;
        side.removeAllViews();
        TextView h = u.tv("Perangkat", 10, u.muted, true);
        side.addView(h, u.lpm(-2, -2, 6, 0, 0, 4));
        File ext = android.os.Environment.getExternalStorageDirectory();
        String[][] fav = {{"Penyimpanan", ext.getAbsolutePath()}, {"Download", new File(ext, "Download").getAbsolutePath()},
                {"DCIM", new File(ext, "DCIM").getAbsolutePath()}, {"Dokumen", new File(ext, "Documents").getAbsolutePath()},
                {"Gambar", new File(ext, "Pictures").getAbsolutePath()}, {"Musik", new File(ext, "Music").getAbsolutePath()},
                {"Film", new File(ext, "Movies").getAbsolutePath()}};
        for (final String[] fv : fav) {
            boolean on = local && curLocal() != null && curLocal().equals(fv[1]);
            LinearLayout it = u.hbox();
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
            if (on) it.setBackground(u.rr(0x33FFFFFF, 7));
            it.addView(fileIcon("", true, null, 20), u.lpm(u.dp(20), u.dp(20), 0, 0, 8, 0));
            TextView n = u.tv(fv[0], 12, u.text, false);
            n.setSingleLine(true);
            it.addView(n);
            it.setOnClickListener(v -> openLocal(fv[1], fv[0]));
            u.press(it);
            side.addView(it, u.lpm(-1, -2, 0, 0, 0, 2));
        }
        TextView h2 = u.tv("Favorit", 10, u.muted, true);
        side.addView(h2, u.lpm(-2, -2, 6, 8, 0, 4));
        for (final String r : roots()) {
            boolean on = tree != null && r.equals(tree.toString());
            LinearLayout it = u.hbox();
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
            if (on) it.setBackground(u.rr(0x33FFFFFF, 7));
            it.addView(fileIcon("", true, null, 20), u.lpm(u.dp(20), u.dp(20), 0, 0, 8, 0));
            TextView n = u.tv(rootName(r), 12, u.text, false);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            it.addView(n);
            it.setOnClickListener(v -> openRoot(r));
            u.press(it);
            side.addView(it, u.lpm(-1, -2, 0, 0, 0, 2));
        }
        TextView add = u.tv("＋ Pilih folder", 11.5f, 0xFF4DA3FF, true);
        add.setPadding(u.dp(6), u.dp(8), u.dp(6), u.dp(8));
        add.setOnClickListener(v -> host.pickFolder());
        u.press(add);
        side.addView(add);
    }

    private void refresh() {
        sidebar();
        list.removeAllViews();
        final boolean home = tree == null && !local;
        backBtn.setVisibility(home ? GONE : VISIBLE);
        newBtn.setVisibility(home ? GONE : VISIBLE);
        addBtn.setVisibility(home ? VISIBLE : GONE);
        if (home) {
            pathTv.setText("Berkas");
            List<String> rs = roots();
            LinearLayout lrow = row("▤", "Penyimpanan perangkat", "", true);
            lrow.setOnClickListener(v -> openLocal(android.os.Environment.getExternalStorageDirectory().getAbsolutePath(), "Penyimpanan"));
            list.addView(lrow);
            if (rs.isEmpty()) {
                list.addView(u.tv("Belum ada folder. Ketuk \"Pilih folder\" lalu izinkan satu folder (misalnya DCIM, Download > subfolder, atau Documents).", 12, u.muted, false), u.lpm(-1, -2, 4, 10, 4, 0));
                list.addView(u.tv("Catatan: Android 11 ke atas tidak mengizinkan memilih akar penyimpanan atau folder Download itu sendiri.", 11, u.muted, false), u.lpm(-1, -2, 4, 8, 4, 0));
            }
            LinearLayout hrow = null;
            int hn = 0;
            for (final String r : rs) {
                if (grid) {
                    if (hn % 4 == 0) { hrow = u.hbox(); list.addView(hrow, u.lpm(-1, -2, 0, 0, 0, 6)); }
                    hn++;
                    LinearLayout tl = tile("▤", rootName(r), true);
                    tl.setOnClickListener(v -> openRoot(r));
                    hrow.addView(tl, new LinearLayout.LayoutParams(0, -2, 1f));
                    continue;
                }
                LinearLayout row = row("▤", rootName(r), "", true);
                row.setOnClickListener(v -> openRoot(r));
                row.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(c, R.style.GameDialog).setTitle(rootName(r))
                            .setItems(new String[]{I18n.t("Lepas folder dari daftar")}, (d, w) -> {
                                List<String> n = roots();
                                n.remove(r);
                                store.puts("filesRoots", TextUtils.join("\n", n));
                                refresh();
                            }).show();
                    return true;
                });
                list.addView(row);
            }
            return;
        }
        pathTv.setText(TextUtils.join(" / ", names));
        final int g = ++gen;
        final String parent = ids.get(ids.size() - 1);
        final Uri t = tree;
        final boolean lc = local;
        new Thread(() -> {
            final List<Ent> es = lc ? queryLocal(parent) : query(t, parent);
            post(() -> { if (g == gen) fill(es); });
        }).start();
    }

    private List<Ent> query(Uri t, String parent) {
        List<Ent> out = new ArrayList<>();
        Uri ch = DocumentsContract.buildChildDocumentsUriUsingTree(t, parent);
        try (Cursor cu = c.getContentResolver().query(ch, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            while (cu != null && cu.moveToNext()) {
                Ent e = new Ent();
                e.id = cu.getString(0);
                e.name = cu.getString(1);
                e.mime = cu.getString(2);
                e.size = cu.getLong(3);
                e.mod = cu.getLong(4);
                e.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(e.mime);
                out.add(e);
            }
        } catch (Exception ignored) { }
        Collections.sort(out, (a, b) -> a.dir != b.dir ? (a.dir ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private void fill(List<Ent> es) {
        list.removeAllViews();
        if (es.isEmpty()) list.addView(u.tv("Folder kosong.", 12, u.muted, false), u.lpm(-1, -2, 4, 10, 4, 0));
        LinearLayout grow = null;
        int gn = 0;
        final int gcols = 4;
        for (final Ent e : es) {
            String sub = e.dir ? "" : size(e.size);
            if (grid) {
                if (gn % gcols == 0) {
                    grow = u.hbox();
                    list.addView(grow, u.lpm(-1, -2, 0, 0, 0, 6));
                }
                gn++;
                LinearLayout tile = tile(e.dir ? "▤" : e.mime != null && e.mime.startsWith("image/") ? "▨" : "▫", e.name, e.dir);
                tile.setOnClickListener(v -> {
                    if (e.dir) { ids.add(e.id); names.add(e.name); refresh(); } else open(e);
                });
                tile.setOnLongClickListener(v -> { menu(e); return true; });
                grow.addView(tile, new LinearLayout.LayoutParams(0, -2, 1f));
                continue;
            }
            LinearLayout row = row(e.dir ? "▤" : e.mime != null && e.mime.startsWith("image/") ? "▨" : "▫", e.name, sub, e.dir);
            row.setOnClickListener(v -> {
                if (e.dir) { ids.add(e.id); names.add(e.name); refresh(); } else open(e);
            });
            row.setOnLongClickListener(v -> { menu(e); return true; });
            list.addView(row);
        }
    }

    private View fileIcon(String glyph, boolean dir, String name, int dp) {
        int type = 41, col = 0xFF8A93A8;
        if (dir) { type = 40; col = 0xFF4DA3FF; }
        else if (name != null) {
            String n = name.toLowerCase(Locale.ROOT);
            if (n.matches(".*\\.(png|jpe?g|gif|webp|bmp|heic)$")) { type = 42; col = 0xFF34C47C; }
            else if (n.matches(".*\\.(mp3|wav|ogg|flac|m4a|aac|opus)$")) { type = 43; col = 0xFFFF6B8B; }
            else if (n.matches(".*\\.(mp4|mkv|webm|avi|mov|3gp)$")) { type = 44; col = 0xFFB16CFF; }
            else if (n.matches(".*\\.(zip|rar|7z|tar|gz|iso|cso)$")) { type = 45; col = 0xFFFFA14E; }
            else if (n.matches(".*\\.(apk|xapk|apks)$")) { type = 46; col = 0xFF6EE0A8; }
            else if (n.matches(".*\\.(txt|md|json|log|xml|csv|ini|cfg|pdf)$")) { type = 41; col = 0xFF59B7FF; }
        }
        View v = new DesktopV3.GIcon(c, type, col);
        v.setLayoutParams(new LinearLayout.LayoutParams(u.dp(dp), u.dp(dp)));
        return v;
    }

    private LinearLayout tile(String glyph, String name, boolean dir) {
        LinearLayout t = u.vbox();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(u.dp(3), u.dp(6), u.dp(3), u.dp(6));
        t.addView(fileIcon(glyph, dir, name, 38));
        TextView n = u.tv(name, 10.5f, u.text, false);
        n.setMaxLines(2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        n.setGravity(Gravity.CENTER);
        t.addView(n, u.lpm(-1, -2, 0, 2, 0, 0));
        t.setBackground(u.rr(0x0DFFFFFF, 8));
        u.press(t);
        return t;
    }

    private LinearLayout row(String glyph, String name, String sub, boolean dir) {
        LinearLayout r = u.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(u.dp(8), u.dp(7), u.dp(8), u.dp(7));
        View ic = fileIcon(glyph, dir, name, 24);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = u.dp(8);
        r.addView(ic);
        TextView n = u.tv(name, 12.5f, u.text, false);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(n, u.lp(0, -2, 1f));
        if (!sub.isEmpty()) r.addView(u.tv(sub, 10.5f, u.muted, false), u.lpm(-2, -2, 8, 0, 0, 0));
        r.setBackground(u.rr(0x0DFFFFFF, 8));
        LinearLayout.LayoutParams lp = u.lpm(-1, -2, 0, 0, 0, 3);
        r.setLayoutParams(lp);
        return r;
    }

    private static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        if (b < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", b / 1048576.0);
        return String.format(Locale.US, "%.2f GB", b / 1073741824.0);
    }

    private void openRoot(String uri) {
        tree = Uri.parse(uri);
        local = false;
        ids.clear();
        names.clear();
        ids.add(DocumentsContract.getTreeDocumentId(tree));
        names.add(rootName(uri));
        refresh();
    }

    private void up() {
        if (ids.size() > 1) { ids.remove(ids.size() - 1); names.remove(names.size() - 1); }
        else { tree = null; local = false; ids.clear(); names.clear(); }
        refresh();
    }

    boolean back() {
        if (viewer != null) { closeViewer(); return true; }
        if (tree != null || local) { up(); return true; }
        return false;
    }

    private Uri docUri(String id) { return local ? Uri.fromFile(new File(id)) : DocumentsContract.buildDocumentUriUsingTree(tree, id); }

    private void toast(String s) { I18n.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    private void open(Ent e) {
        final Uri d = docUri(e.id);
        String n = e.name.toLowerCase(Locale.ROOT);
        if (e.mime != null && e.mime.startsWith("image/")) { showImage(d); return; }
        if ((e.mime != null && e.mime.startsWith("text/")) || n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".json")
                || n.endsWith(".log") || n.endsWith(".xml") || n.endsWith(".csv") || n.endsWith(".ini") || n.endsWith(".cfg")) {
            showText(d);
            return;
        }
        external(d, e.mime);
    }

    private void external(Uri d, String mime) {
        try {
            if ("file".equals(d.getScheme())) android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder().build());
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(d, mime == null ? "*/*" : mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(i);
        } catch (Exception ex) { toast("Tidak ada aplikasi untuk membuka berkas ini."); }
    }

    private void showViewer(View body, String title) {
        closeViewer();
        LinearLayout box = u.vbox();
        box.setBackgroundColor(0xFF0B0D13);
        box.setPadding(u.dp(6), u.dp(4), u.dp(6), u.dp(4));
        TextView t = u.tv("‹  " + title, 12, u.text, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(u.dp(6), u.dp(4), u.dp(6), u.dp(6));
        t.setOnClickListener(v -> closeViewer());
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        box.addView(body, u.lp(-1, 0, 1f));
        viewer = box;
        addView(box, new LayoutParams(-1, -1));
    }

    private void closeViewer() {
        if (viewer != null) { removeView(viewer); viewer = null; }
    }

    private void showImage(final Uri d) {
        final ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        showViewer(iv, "Gambar");
        new Thread(() -> {
            Bitmap b = null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream is = c.getContentResolver().openInputStream(d)) { BitmapFactory.decodeStream(is, null, o); }
                int sm = 1;
                while (Math.max(o.outWidth, o.outHeight) / sm > 2048) sm *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sm;
                try (InputStream is = c.getContentResolver().openInputStream(d)) { b = BitmapFactory.decodeStream(is, null, o2); }
            } catch (Exception ignored) { }
            final Bitmap fb = b;
            post(() -> { if (fb != null) iv.setImageBitmap(fb); else toast("Gambar tidak bisa dibuka."); });
        }).start();
    }

    private void showText(final Uri d) {
        final TextView tv = u.tv("Memuat…", 11, u.text, false);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(c);
        sv.addView(tv);
        showViewer(sv, "Teks");
        new Thread(() -> {
            String s;
            try (InputStream is = c.getContentResolver().openInputStream(d)) {
                byte[] buf = new byte[120 * 1024];
                int n = 0, r;
                while (n < buf.length && (r = is.read(buf, n, buf.length - n)) > 0) n += r;
                s = new String(buf, 0, n, "UTF-8") + (n >= buf.length ? "\n… (dipotong 120 KB)" : "");
            } catch (Exception ex) { s = "Tidak bisa membaca berkas."; }
            final String fs = s;
            post(() -> tv.setText(fs));
        }).start();
    }

    private void menu(final Ent e) {
        final Uri d = docUri(e.id);
        String[] it = e.dir ? new String[]{"Ganti nama", "Hapus"} : new String[]{"Buka dengan aplikasi lain", "Ganti nama", "Hapus"};
        new AlertDialog.Builder(c, R.style.GameDialog).setTitle(e.name).setItems(it, (dlg, w) -> {
            String s = it[w];
            if (s.startsWith("Buka")) external(d, e.mime);
            else if (s.equals("Ganti nama")) ask("Ganti nama", e.name, n -> {
                try {
                    if (local) { if (!new File(e.id).renameTo(new File(new File(e.id).getParentFile(), n))) toast("Gagal mengganti nama."); }
                    else DocumentsContract.renameDocument(c.getContentResolver(), d, n);
                } catch (Exception ex) { toast("Gagal mengganti nama."); }
                refresh();
            });
            else new AlertDialog.Builder(c, R.style.GameDialog).setTitle(I18n.t("Hapus ") + e.name + "?")
                    .setPositiveButton(I18n.t("Hapus"), (d2, w2) -> {
                        try {
                            if (local) { if (!delRec(new File(e.id))) toast("Gagal menghapus."); }
                            else DocumentsContract.deleteDocument(c.getContentResolver(), d);
                        } catch (Exception ex) { toast("Gagal menghapus."); }
                        refresh();
                    }).setNegativeButton(I18n.t("Batal"), null).show();
        }).show();
    }

    private interface Str { void run(String s); }

    private void ask(String title, String init, final Str ok) {
        final EditText et = new I18nEditText(c);
        et.setText(init);
        et.setSingleLine(true);
        new AlertDialog.Builder(c, R.style.GameDialog).setTitle(title).setView(et)
                .setPositiveButton(I18n.t("OK"), (d, w) -> { String s = et.getText().toString().trim(); if (!s.isEmpty()) ok.run(s); })
                .setNegativeButton(I18n.t("Batal"), null).show();
    }

    private boolean delRec(File f) {
        File[] ch = f.listFiles();
        if (ch != null) for (File x : ch) if (!delRec(x)) return false;
        return f.delete();
    }

    private void newFolder() {
        if (local && curLocal() != null) {
            final String base = curLocal();
            ask("Folder baru", "", n -> { if (!new File(base, n).mkdirs()) toast("Gagal membuat folder."); refresh(); });
            return;
        }
        if (tree == null) return;
        final Uri parent = docUri(ids.get(ids.size() - 1));
        ask("Folder baru", "", n -> {
            try { DocumentsContract.createDocument(c.getContentResolver(), parent, DocumentsContract.Document.MIME_TYPE_DIR, n); }
            catch (Exception ex) { toast("Gagal membuat folder."); }
            refresh();
        });
    }
}
