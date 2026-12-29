package app.gamedeck;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Album khusus mode Mac: bilah samping Pustaka dan kisi foto dikelompokkan per tanggal (terpisah dari AlbumPage mode lain). */
final class MacAlbumPage extends LinearLayout {
    private static int TYPE = 0; // 0 gambar, 1 video
    private static final int BLUE = 0xFF2F6BFF;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Ui u;
    private final AlbumPage.Host host;
    private LinearLayout body;
    private TextView title, count;
    private final LinearLayout[] rows = new LinearLayout[2];
    private final TextView[] rowLbl = new TextView[2];
    private final TextView[] rowCnt = new TextView[2];
    private boolean dead;
    private int lastW = -1;

    MacAlbumPage(Context c, Ui ui, AlbumPage.Host host) {
        super(c);
        this.u = ui;
        this.host = host;
        setOrientation(HORIZONTAL);
        if (!host.granted()) {
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(u.dp(24), 0, u.dp(24), 0);
            addView(u.tv(I18n.t("Album"), 24, u.text, true));
            addView(u.tv(I18n.t("Tampilkan tangkapan layar dan rekaman game dari galeri HP. Foto hanya dibaca di perangkat ini, tidak disalin atau dikirim."), 13, u.muted, false), u.lpm(-2, -2, 0, 4, 0, 14));
            TextView b = u.button(I18n.t("Beri izin galeri"), true);
            b.setOnClickListener(v -> host.ask());
            addView(b, new LayoutParams(-2, -2));
            return;
        }
        // bilah samping
        LinearLayout side = u.vbox();
        side.setBackgroundColor(0x22000000);
        side.setPadding(u.dp(10), u.dp(14), u.dp(10), u.dp(10));
        TextView hd = u.tv(I18n.t("Pustaka").toUpperCase(Locale.ROOT), 10, u.muted, true);
        hd.setLetterSpacing(0.08f);
        side.addView(hd, u.lpm(-2, -2, 6, 0, 0, 6));
        String[] names = {"Gambar", "Video"};
        int[] ico = {42, 44};
        for (int i = 0; i < 2; i++) {
            final int k = i;
            LinearLayout r = u.hbox();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(u.dp(8), u.dp(7), u.dp(8), u.dp(7));
            r.addView(new DesktopV3.GIcon(c, ico[i], 0xFFFFFFFF), new LayoutParams(u.dp(16), u.dp(16)));
            TextView l = u.tv(I18n.t(names[i]), 13, u.text, true);
            r.addView(l, u.lpm(0, -2, 8, 0, 0, 0));
            ((LayoutParams) l.getLayoutParams()).weight = 1;
            TextView n = u.tv("", 11, u.muted, false);
            r.addView(n);
            r.setOnClickListener(v -> { TYPE = k; sync(); load(); });
            u.press(r);
            side.addView(r, u.lpm(-1, -2, 0, 0, 0, 2));
            rows[i] = r;
            rowLbl[i] = l;
            rowCnt[i] = n;
        }
        addView(side, new LayoutParams(u.dp(150), -1));
        // isi
        LinearLayout main2 = u.vbox();
        LinearLayout top = u.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(u.dp(18), u.dp(12), u.dp(18), u.dp(8));
        title = u.tv("", 20, u.text, true);
        top.addView(title);
        count = u.tv("", 12, u.muted, false);
        top.addView(count, u.lpm(-2, -2, 10, 3, 0, 0));
        main2.addView(top, new LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        body = u.vbox();
        body.setPadding(u.dp(14), 0, u.dp(14), u.dp(14));
        sv.addView(body);
        main2.addView(sv, new LayoutParams(-1, 0, 1f));
        addView(main2, new LayoutParams(0, -1, 1f));
        for (int i = 0; i < 2; i++) rowCnt[i].setText(String.valueOf(total(i)));
        sync();
        load();
    }

    private int total(int type) {
        Uri b = type == 1 ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        try (Cursor cur = getContext().getContentResolver().query(b, new String[]{MediaStore.MediaColumns._ID}, null, null, null)) {
            return cur == null ? 0 : cur.getCount();
        } catch (Exception e) {
            return 0;
        }
    }

    private void sync() {
        for (int i = 0; i < 2; i++) {
            boolean on = i == TYPE;
            rows[i].setBackground(on ? u.rr(BLUE, 8) : null);
            rowLbl[i].setTextColor(on ? 0xFFFFFFFF : u.text);
            rowCnt[i].setTextColor(on ? 0xCCFFFFFF : u.muted);
        }
        title.setText(I18n.t(TYPE == 1 ? "Video" : "Gambar"));
    }

    @Override
    protected void onDetachedFromWindow() {
        dead = true;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (body != null && Math.abs(w - lastW) > u.dp(40)) { lastW = w; load(); }
    }

    private static final class Sq extends ImageView {
        Sq(Context c) { super(c); }
        @Override protected void onMeasure(int wm, int hm) {
            super.onMeasure(wm, wm);
            int w = getMeasuredWidth();
            setMeasuredDimension(w, w);
        }
    }

    private String section(long sec) {
        Calendar now = Calendar.getInstance();
        now.set(Calendar.HOUR_OF_DAY, 0);
        now.set(Calendar.MINUTE, 0);
        now.set(Calendar.SECOND, 0);
        now.set(Calendar.MILLISECOND, 0);
        long t0 = now.getTimeInMillis();
        long ms = sec * 1000L;
        if (ms >= t0) return I18n.t("Hari ini");
        if (ms >= t0 - 86400000L) return I18n.t("Kemarin");
        if (ms >= t0 - 6 * 86400000L) return I18n.t("Minggu ini");
        return new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(new java.util.Date(ms));
    }

    private void load() {
        if (getWidth() <= 0) { post(this::load); return; }
        lastW = getWidth();
        body.removeAllViews();
        final boolean video = TYPE == 1;
        final Uri base = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        final List<Long> ids = new ArrayList<>();
        final List<Long> dates = new ArrayList<>();
        try (Cursor cur = getContext().getContentResolver().query(base, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED},
                null, null, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (cur != null && cur.moveToNext() && ids.size() < 240) { ids.add(cur.getLong(0)); dates.add(cur.getLong(1)); }
        } catch (Exception ignored) {
        }
        count.setText(ids.isEmpty() ? "" : ids.size() + (ids.size() >= 240 ? "+" : "") + " " + I18n.t("item"));
        if (ids.isEmpty()) {
            body.addView(u.tv(I18n.t(video ? "Belum ada video." : "Belum ada gambar."), 13, u.muted, false), u.lpm(-2, -2, 4, 8, 0, 0));
            return;
        }
        final List<Uri> all = new ArrayList<>();
        for (long x : ids) all.add(ContentUris.withAppendedId(base, x));
        final int gap = u.dp(3);
        int cols = Math.max(4, (getWidth() - u.dp(150) - u.dp(28)) / u.dp(92));
        String cur = null;
        LinearLayout sect = null, row = null;
        int inSect = 0;
        for (int i = 0; i < ids.size(); i++) {
            String s = section(dates.get(i));
            if (!s.equals(cur)) {
                if (row != null) fillRow(row, inSect % cols, cols, gap);
                cur = s;
                TextView h = u.tv(s, 13, u.text, true);
                body.addView(h, u.lpm(-2, -2, 4, 12, 0, 6));
                sect = u.vbox();
                body.addView(sect, new LayoutParams(-1, -2));
                row = null;
                inSect = 0;
            }
            if (inSect % cols == 0) {
                if (row != null && inSect > 0) { /* baris sebelumnya sudah penuh */ }
                row = u.hbox();
                sect.addView(row, u.lpm(-1, -2, 0, 0, 0, 3));
            }
            final long id = ids.get(i);
            final Uri uri = all.get(i);
            final ImageView iv = new Sq(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(u.rr(u.panel, 6));
            final float rad = u.dp(6);
            iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
                }
            });
            iv.setClipToOutline(true);
            final int pos = i;
            iv.setOnClickListener(v -> {
                if (getContext() instanceof android.app.Activity) MediaViewer.show((android.app.Activity) getContext(), u, all, pos, video);
            });
            u.press(iv);
            FrameLayout cell = new FrameLayout(getContext());
            cell.addView(iv, new FrameLayout.LayoutParams(-1, -2));
            if (video) {
                TextView pl = u.tv("\u25B6", 10, 0xFFFFFFFF, true);
                pl.setPadding(u.dp(5), u.dp(2), u.dp(5), u.dp(2));
                pl.setBackground(u.rr(0x99000000, 8));
                FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
                pp.setMargins(u.dp(4), 0, 0, u.dp(4));
                cell.addView(pl, pp);
            }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            cl.rightMargin = inSect % cols == cols - 1 ? 0 : gap;
            row.addView(cell, cl);
            inSect++;
            iv.setAlpha(0f);
            POOL.execute(() -> {
                Bitmap b = thumb(uri, id, video);
                main.post(() -> {
                    if (dead || b == null) return;
                    iv.setImageBitmap(b);
                    iv.animate().alpha(1f).setDuration(160).start();
                });
            });
        }
        if (row != null) fillRow(row, inSect % cols, cols, gap);
    }

    /** menambah petak kosong agar baris terakhir tiap bagian selebar baris lain */
    private void fillRow(LinearLayout row, int used, int cols, int gap) {
        if (used == 0) return;
        for (int k = used; k < cols; k++) {
            View sp = new View(getContext());
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, 1, 1f);
            sl.rightMargin = k == cols - 1 ? 0 : gap;
            row.addView(sp, sl);
        }
    }

    @SuppressWarnings("deprecation")
    private Bitmap thumb(Uri uri, long id, boolean video) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return getContext().getContentResolver().loadThumbnail(uri, new Size(300, 300), null);
            return video
                    ? MediaStore.Video.Thumbnails.getThumbnail(getContext().getContentResolver(), id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    : MediaStore.Images.Thumbnails.getThumbnail(getContext().getContentResolver(), id, MediaStore.Images.Thumbnails.MINI_KIND, null);
        } catch (Exception e) {
            return null;
        }
    }
}
