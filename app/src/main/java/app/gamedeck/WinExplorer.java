package app.gamedeck;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Environment;
import android.os.StatFs;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** penjelajah berkas gaya Windows: bilah samping, bilah alamat, folder cepat, dan drive */
final class WinExplorer extends FrameLayout {
    private final Context c;
    private final Ui u;
    private final LinearLayout content;
    private final TextView crumb;
    private final EditText search;
    private final LinearLayout side;
    private File cur;                         // null = Beranda
    private final List<File> back = new ArrayList<>();
    private final List<File> fwd = new ArrayList<>();
    private View viewer;
    private int cols = 4;
    private int gen;

    private static final String[][] QUICK = {
            {"Unduhan", Environment.DIRECTORY_DOWNLOADS, "\u2193"},
            {"Dokumen", Environment.DIRECTORY_DOCUMENTS, "\u2630"},
            {"Gambar", Environment.DIRECTORY_PICTURES, "\u25A8"},
            {"Musik", Environment.DIRECTORY_MUSIC, "\u266B"},
            {"Video", Environment.DIRECTORY_MOVIES, "\u25B6"}};

    WinExplorer(Context ctx, Ui ui) {
        super(ctx);
        c = ctx; u = ui;
        LinearLayout col = u.vbox();
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, u.dp(4));
        bBack = tool(27, () -> { if (back.isEmpty()) up(); else go(back, fwd); });
        bFwd = tool(28, () -> go(fwd, back));
        bUp = tool(26, this::up);
        bar.addView(bBack, u.lpm(u.dp(34), u.dp(34), 0, 0, 4, 0));
        bar.addView(bFwd, u.lpm(u.dp(34), u.dp(34), 0, 0, 4, 0));
        bar.addView(bUp, u.lpm(u.dp(34), u.dp(34), 0, 0, 4, 0));
        bar.addView(tool(1, this::render), u.lpm(u.dp(34), u.dp(34), 0, 0, 8, 0));
        crumb = u.tv("Beranda", 11, u.text, false);
        crumb.setSingleLine(true);
        crumb.setEllipsize(TextUtils.TruncateAt.START);
        crumb.setGravity(Gravity.CENTER_VERTICAL);
        crumb.setPadding(u.dp(10), 0, u.dp(10), 0);
        crumb.setBackground(u.rr(0x1AFFFFFF, 6));
        bar.addView(crumb, u.lp(0, u.dp(28), 1f));
        bar.addView(tool("+", this::newFolder), u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        search = new EditText(c);
        search.setHint(I18n.t("Cari"));
        search.setHintTextColor(u.muted);
        search.setTextColor(u.text);
        search.setTextSize(11);
        search.setSingleLine(true);
        search.setBackground(u.rr(0x1AFFFFFF, 6));
        search.setPadding(u.dp(8), 0, u.dp(8), 0);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            public void onTextChanged(CharSequence s, int a, int b, int d) { }
            public void afterTextChanged(Editable e) { render(); }
        });
        bar.addView(search, u.lpm(u.dp(90), u.dp(28), 6, 0, 0, 0));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = u.hbox();
        side = u.vbox();
        side.setPadding(0, 0, u.dp(6), 0);
        ScrollView ss = new ScrollView(c);
        ss.setVerticalScrollBarEnabled(false);
        ss.addView(side);
        row.addView(ss, new LinearLayout.LayoutParams(u.dp(104), -1));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        content = u.vbox();
        sv.addView(content);
        row.addView(sv, u.lp(0, -1, 1f));
        col.addView(row, u.lp(-1, 0, 1f));
        addView(col, new LayoutParams(-1, -1));
        render();
    }

    private View tool(int type, Runnable r) {
        FrameLayout f = new FrameLayout(c);
        f.addView(new DesktopV3.GIcon(c, type, u.text), new FrameLayout.LayoutParams(u.dp(18), u.dp(18), Gravity.CENTER));
        f.setBackground(u.rr(0x14FFFFFF, 8));
        f.setOnClickListener(v -> r.run());
        u.press(f);
        return f;
    }

    private View bBack, bFwd, bUp;

    private void navState() {
        if (bBack == null) return;
        bBack.setAlpha(back.isEmpty() && cur == null ? 0.35f : 1f);
        bFwd.setAlpha(fwd.isEmpty() ? 0.35f : 1f);
        bUp.setAlpha(cur == null ? 0.35f : 1f);
    }

    private static final int[] QI = {29, 17, 31, 32, 16};

    private TextView tool(String g, Runnable r) {
        TextView t = u.tv(g, 15, u.text, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(u.rr(0x14FFFFFF, 6));
        t.setOnClickListener(v -> r.run());
        return t;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        int n = Math.max(2, (w - u.dp(120)) / u.dp(78));
        if (n != cols) { cols = n; if (w > 0) post(this::render); }
    }

    boolean back() {
        if (viewer != null) { closeViewer(); return true; }
        if (cur != null) { up(); return true; }
        return false;
    }

    private boolean granted() {
        if (android.os.Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return c.checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") == 0;
    }

    private void askAccess() {
        try {
            Intent i;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + c.getPackageName()));
            } else {
                if (c instanceof android.app.Activity) ((android.app.Activity) c).requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE"}, 79);
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) { toast("Tidak bisa membuka pengaturan izin"); }
    }

    private void toast(String s) { I18n.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    private File quick(int i) { return Environment.getExternalStoragePublicDirectory(QUICK[i][1]); }

    private void nav(File f) {
        if (f == null ? cur == null : f.equals(cur)) { render(); return; }
        back.add(cur == null ? new File("") : cur);
        fwd.clear();
        cur = f;
        search.setText("");
        render();
    }

    private void go(List<File> from, List<File> to) {
        if (from.isEmpty()) return;
        File f = from.remove(from.size() - 1);
        to.add(cur == null ? new File("") : cur);
        cur = f.getPath().isEmpty() ? null : f;
        render();
    }

    private void up() {
        if (cur == null) return;
        File p = cur.getParentFile();
        File root = Environment.getExternalStorageDirectory();
        nav(cur.equals(root) || p == null ? null : p);
    }

    private void sidebar() {
        side.removeAllViews();
        side.addView(sideItem(14, "Beranda", cur == null, () -> nav(null)));
        for (int i = 0; i < QUICK.length; i++) {
            final File f = quick(i);
            side.addView(sideItem(QI[i], QUICK[i][0], f.equals(cur), () -> nav(f)));
        }
        View sep = new View(c);
        sep.setBackgroundColor(0x22FFFFFF);
        side.addView(sep, u.lpm(-1, 1, 4, 6, 4, 6));
        final File root = Environment.getExternalStorageDirectory();
        side.addView(sideItem(3, "PC Ini", root.equals(cur), () -> nav(root)));
    }

    private View sideItem(int type, String label, boolean on, final Runnable r) {
        LinearLayout h = u.hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(u.dp(10), u.dp(9), u.dp(6), u.dp(9));
        if (on) h.setBackground(u.rr(0x22FFFFFF, 8));
        h.addView(new DesktopV3.GIcon(c, type, u.accent), u.lpm(u.dp(18), u.dp(18), 0, 0, 10, 0));
        TextView t = u.tv(label, 11, u.text, on);
        t.setSingleLine(true);
        h.addView(t);
        h.setOnClickListener(v -> r.run());
        u.press(h);
        h.setLayoutParams(u.lpm(-1, -2, 0, 0, 0, 2));
        return h;
    }

    private void render() {
        navState();
        if (viewer != null) closeViewer();
        sidebar();
        content.removeAllViews();
        gen++;
        if (cur == null) { crumb.setText("Beranda"); home(); return; }
        String p = cur.getPath().replace(Environment.getExternalStorageDirectory().getPath(), "PC Ini");
        crumb.setText(p.replace("/", "  \u203A  "));
        if (!granted()) { banner(); return; }
        File[] fs = cur.listFiles();
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<File> l = new ArrayList<>();
        if (fs != null) for (File f : fs) if (q.isEmpty() || f.getName().toLowerCase(Locale.ROOT).contains(q)) l.add(f);
        Collections.sort(l, (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1) : a.getName().compareToIgnoreCase(b.getName()));
        if (l.isEmpty()) content.addView(u.tv(fs == null ? "Folder ini tidak bisa dibaca." : "Folder kosong.", 12, u.muted, false), u.lpm(-1, -2, 8, 10, 4, 0));
        grid(l);
    }

    private void banner() {
        content.addView(u.tv("AQXO butuh izin akses berkas untuk menampilkan isi penyimpanan.", 12, u.text, false), u.lpm(-1, -2, 6, 10, 6, 8));
        TextView b = u.tv("Beri izin", 12, 0xFF05060A, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        b.setBackground(u.rr(u.accent, 8));
        b.setOnClickListener(v -> askAccess());
        content.addView(b, u.lpm(-2, -2, 6, 0, 0, 0));
    }

    private void home() {
        content.addView(u.tv("Folder (" + QUICK.length + ")", 12, u.text, true), u.lpm(-2, -2, 6, 4, 0, 6));
        List<File> q = new ArrayList<>();
        for (int i = 0; i < QUICK.length; i++) q.add(quick(i));
        grid(q);
        content.addView(u.tv("Perangkat dan drive", 12, u.text, true), u.lpm(-2, -2, 6, 12, 0, 6));
        LinearLayout card = u.hbox();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(u.dp(10), u.dp(10), u.dp(10), u.dp(10));
        card.setBackground(u.rr(0x14FFFFFF, 8));
        card.addView(new DesktopV3.GIcon(c, 33, u.accent), u.lpm(u.dp(34), u.dp(34), 0, 0, 12, 0));
        LinearLayout tx = u.vbox();
        tx.addView(u.tv("Penyimpanan internal", 12, u.text, true));
        try {
            StatFs sf = new StatFs(Environment.getExternalStorageDirectory().getPath());
            long tot = sf.getTotalBytes(), fr = sf.getAvailableBytes();
            final float used = tot == 0 ? 0 : (float) (tot - fr) / tot;
            FrameLayout bar = new FrameLayout(c);
            bar.setBackground(u.rr(0x33FFFFFF, 3));
            View fill = new View(c);
            fill.setBackground(u.rr(used > 0.9f ? 0xFFEF4444 : u.accent, 3));
            bar.addView(fill, new FrameLayout.LayoutParams(0, -1));
            bar.post(() -> { FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fill.getLayoutParams(); lp.width = (int) (bar.getWidth() * used); fill.setLayoutParams(lp); });
            tx.addView(bar, u.lpm(-1, u.dp(6), 0, 5, 0, 4));
            tx.addView(u.tv(String.format(Locale.US, "%.1f GB bebas dari %.1f GB", fr / 1e9, tot / 1e9), 10, u.muted, false));
        } catch (Exception ignored) { }
        card.addView(tx, u.lp(0, -2, 1f));
        card.setOnClickListener(v -> nav(Environment.getExternalStorageDirectory()));
        u.press(card);
        content.addView(card, u.lpm(-1, -2, 4, 0, 4, 0));
        if (!granted()) banner2();
    }

    private void banner2() {
        TextView b = u.tv("Beri izin akses berkas agar folder bisa dibuka", 11, 0xFF05060A, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        b.setBackground(u.rr(u.accent, 8));
        b.setOnClickListener(v -> askAccess());
        content.addView(b, u.lpm(-2, -2, 4, 12, 0, 0));
    }

    private void grid(List<File> l) {
        LinearLayout row = null;
        int n = 0;
        for (File f : l) {
            if (n % cols == 0) { row = u.hbox(); content.addView(row); }
            row.addView(cell(f), u.lp(0, -2, 1f));
            n++;
        }
        if (row != null) while (n % cols != 0) { row.addView(new View(c), u.lp(0, 1, 1f)); n++; }
    }

    private static boolean isImg(String n) {
        n = n.toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".gif") || n.endsWith(".bmp");
    }

    private static boolean isTxt(String n) {
        n = n.toLowerCase(Locale.ROOT);
        for (String e : new String[]{".txt", ".md", ".json", ".log", ".xml", ".csv", ".ini", ".cfg", ".java", ".kt", ".html", ".js"}) if (n.endsWith(e)) return true;
        return false;
    }

    private View cell(final File f) {
        LinearLayout v = u.vbox();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(u.dp(2), u.dp(6), u.dp(2), u.dp(4));
        FrameLayout ic = new FrameLayout(c);
        final String name = f.getName();
        if (f.isDirectory()) {
            GradientDrawable g = u.rr(0xFFF7C948, 5);
            ic.setBackground(g);
            View tab = new View(c);
            tab.setBackground(u.rr(0xFFE0A91F, 3));
            ic.addView(tab, new FrameLayout.LayoutParams(u.dp(16), u.dp(5), Gravity.TOP | Gravity.START));
        } else {
            ic.setBackground(u.rr(0xFF3A4156, 5));
            String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT) : "";
            TextView t = u.tv(ext.length() > 4 ? ext.substring(0, 4) : ext, 9, u.text, true);
            t.setGravity(Gravity.CENTER);
            ic.addView(t, new FrameLayout.LayoutParams(-1, -1));
            if (isImg(name)) thumb(f, ic);
        }
        v.addView(ic, new LinearLayout.LayoutParams(u.dp(40), u.dp(32)));
        TextView t = u.tv(name, 10, u.text, false);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        v.addView(t, u.lpm(-1, -2, 0, 4, 0, 0));
        v.setOnClickListener(x -> open(f));
        v.setOnLongClickListener(x -> { menu(f); return true; });
        u.press(v);
        return v;
    }

    private void thumb(final File f, final FrameLayout ic) {
        final int g = gen;
        new Thread(() -> {
            Bitmap b = null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (FileInputStream is = new FileInputStream(f)) { BitmapFactory.decodeStream(is, null, o); }
                int sm = 1;
                while (Math.max(o.outWidth, o.outHeight) / sm > 160) sm *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sm;
                try (FileInputStream is = new FileInputStream(f)) { b = BitmapFactory.decodeStream(is, null, o2); }
            } catch (Throwable ignored) { }
            final Bitmap fb = b;
            if (fb != null) post(() -> {
                if (g != gen) return;
                ImageView iv = new ImageView(c);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(fb);
                iv.setClipToOutline(true);
                iv.setBackground(u.rr(0xFF000000, 5));
                ic.removeAllViews();
                ic.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            });
        }).start();
    }

    private void open(File f) {
        if (f.isDirectory()) { nav(f); return; }
        String n = f.getName();
        if (isImg(n)) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            showViewer(iv, n);
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (FileInputStream is = new FileInputStream(f)) { BitmapFactory.decodeStream(is, null, o); }
                int sm = 1;
                while (Math.max(o.outWidth, o.outHeight) / sm > 2048) sm *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sm;
                try (FileInputStream is = new FileInputStream(f)) { iv.setImageBitmap(BitmapFactory.decodeStream(is, null, o2)); }
            } catch (Throwable e) { toast("Gambar tidak bisa dibuka."); }
        } else if (isTxt(n)) {
            TextView tv = u.tv("", 11, u.text, false);
            tv.setTypeface(android.graphics.Typeface.MONOSPACE);
            tv.setTextIsSelectable(true);
            try (FileInputStream is = new FileInputStream(f)) {
                byte[] buf = new byte[120 * 1024];
                int k = 0, r;
                while (k < buf.length && (r = is.read(buf, k, buf.length - k)) > 0) k += r;
                tv.setText(new String(buf, 0, k, "UTF-8") + (k >= buf.length ? "\n\u2026 (dipotong 120 KB)" : ""));
            } catch (Exception e) { tv.setText("Tidak bisa membaca berkas."); }
            ScrollView sv = new ScrollView(c);
            sv.addView(tv);
            showViewer(sv, n);
        } else {
            toast("Jenis berkas ini belum bisa dibuka dari sini.");
        }
    }

    private void showViewer(View body, String title) {
        closeViewer();
        LinearLayout box = u.vbox();
        box.setBackgroundColor(0xFF0B0D13);
        box.setPadding(u.dp(6), u.dp(4), u.dp(6), u.dp(4));
        TextView t = u.tv("\u2039  " + title, 12, u.text, true);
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

    private interface Str { void run(String s); }

    private void ask(String title, String init, final Str ok) {
        final EditText et = new I18nEditText(c);
        et.setText(init);
        et.setSingleLine(true);
        new AlertDialog.Builder(c, R.style.GameDialog).setTitle(title).setView(et)
                .setPositiveButton(I18n.t("OK"), (d, w) -> { String s = et.getText().toString().trim(); if (!s.isEmpty()) ok.run(s); })
                .setNegativeButton(I18n.t("Batal"), null).show();
    }

    private void newFolder() {
        if (cur == null || !granted()) { toast("Buka sebuah folder dulu"); return; }
        ask("Folder baru", "", n -> { if (!new File(cur, n).mkdirs()) toast("Gagal membuat folder."); render(); });
    }

    private void menu(final File f) {
        final String[] it = {"Ganti nama", "Hapus"};
        new AlertDialog.Builder(c, R.style.GameDialog).setTitle(f.getName()).setItems(it, (dlg, w) -> {
            if (w == 0) ask("Ganti nama", f.getName(), n -> { if (!f.renameTo(new File(f.getParentFile(), n))) toast("Gagal mengganti nama."); render(); });
            else new AlertDialog.Builder(c, R.style.GameDialog).setTitle(I18n.t("Hapus ") + f.getName() + "?")
                    .setPositiveButton(I18n.t("Hapus"), (d2, w2) -> {
                        if (!deleteRec(f)) toast("Gagal menghapus.");
                        render();
                    }).setNegativeButton(I18n.t("Batal"), null).show();
        }).show();
    }

    private static boolean deleteRec(File f) {
        if (f.isDirectory()) { File[] k = f.listFiles(); if (k != null) for (File x : k) deleteRec(x); }
        return f.delete();
    }
}
