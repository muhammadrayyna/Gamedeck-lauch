package app.gamedeck;

import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Album: tangkapan layar dan rekaman dari galeri perangkat, dibaca langsung (tanpa salinan). */
final class AlbumPage extends LinearLayout {
    interface Host {
        boolean granted();
        void ask();
    }

    static int TYPE = 0; // 0 gambar, 1 video
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Ui u;
    private final Host host;
    private final LinearLayout grid;
    private boolean dead;

    AlbumPage(Context c, Ui ui, Host host) {
        super(c);
        this.u = ui;
        this.host = host;
        setOrientation(VERTICAL);
        if (!host.granted()) {
            setGravity(Gravity.CENTER_VERTICAL);
            addView(ui.tv("Album", 24, ui.text, true));
            addView(ui.tv("Tampilkan tangkapan layar dan rekaman game dari galeri HP. Foto hanya dibaca di perangkat ini, tidak disalin atau dikirim.", 13, ui.muted, false), ui.lpm(-2, -2, 0, 4, 0, 14));
            TextView b = ui.button("Beri izin galeri", true);
            b.setOnClickListener(v -> host.ask());
            addView(b);
            grid = null;
            return;
        }
        LinearLayout bar = ui.hbox();
        bar.addView(ui.chips(new String[]{"Gambar", "Video"}, TYPE, i -> { TYPE = i; load(); }), ui.lp(0, -2, 1f));
        addView(bar, ui.lpm(-1, -2, 0, 0, 0, 6));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        grid = ui.vbox();
        grid.setPadding(0, ui.dp(2), 0, ui.dp(8));
        sv.addView(grid);
        addView(sv, ui.lp(-1, 0, 1f));
        load();
    }

    @Override
    protected void onDetachedFromWindow() {
        dead = true;
        super.onDetachedFromWindow();
    }

    private int lastW = -1;

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (grid != null && Math.abs(w - lastW) > u.dp(40)) { lastW = w; load(); }
    }

    /** sel persegi: tinggi mengikuti lebar supaya semua petak rata */
    private static final class Sq extends ImageView {
        Sq(android.content.Context c) { super(c); }
        @Override protected void onMeasure(int wm, int hm) {
            super.onMeasure(wm, wm);
            int w = getMeasuredWidth();
            setMeasuredDimension(w, w);
        }
    }

    private void load() {
        if (getWidth() <= 0) { post(this::load); return; }
        lastW = getWidth();
        grid.removeAllViews();
        final boolean video = TYPE == 1;
        final Uri base = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        final List<Long> ids = new ArrayList<>();
        try (Cursor cur = getContext().getContentResolver().query(base, new String[]{MediaStore.MediaColumns._ID},
                null, null, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (cur != null && cur.moveToNext() && ids.size() < 80) ids.add(cur.getLong(0));
        } catch (Exception ignored) {
        }
        if (ids.isEmpty()) {
            grid.addView(u.tv(video ? "Belum ada video." : "Belum ada gambar.", 13, u.muted, false), u.lpm(-2, -2, 4, 8, 0, 0));
            return;
        }
        int gap = u.dp(8);
        int cols = Math.max(3, (getWidth() - getPaddingLeft() - getPaddingRight()) / u.dp(130));
        LinearLayout row = null;
        for (int i = 0; i < ids.size(); i++) {
            if (i % cols == 0) {
                row = u.hbox();
                grid.addView(row, u.lpm(-1, -2, 0, 0, 0, 8));
            }
            final long id = ids.get(i);
            final Uri uri = ContentUris.withAppendedId(base, id);
            final ImageView iv = new Sq(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(u.rr(u.panel, 12));
            final float rad = u.dp(12);
            iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
                }
            });
            iv.setClipToOutline(true);
            final int pos = i;
            iv.setOnClickListener(v -> {
                if (!(getContext() instanceof android.app.Activity)) return;
                List<Uri> all = new ArrayList<>();
                for (long x : ids) all.add(ContentUris.withAppendedId(base, x));
                MediaViewer.show((android.app.Activity) getContext(), u, all, pos, video);
            });
            u.press(iv);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            cl.rightMargin = i % cols == cols - 1 ? 0 : gap;
            row.addView(iv, cl);
            if (i == ids.size() - 1) {
                for (int k = i % cols + 1; k < cols; k++) {
                    View sp = new View(getContext());
                    LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, 1, 1f);
                    sl.rightMargin = k == cols - 1 ? 0 : gap;
                    row.addView(sp, sl);
                }
            }
            iv.setAlpha(0f);
            POOL.execute(() -> {
                Bitmap b = thumb(uri, id, video);
                main.post(() -> {
                    if (dead || b == null) return;
                    iv.setImageBitmap(b);
                    iv.animate().alpha(1f).setDuration(220).start();
                });
            });
        }
    }

    @SuppressWarnings("deprecation")
    private Bitmap thumb(Uri uri, long id, boolean video) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                return getContext().getContentResolver().loadThumbnail(uri, new Size(360, 360), null);
            }
            return video
                    ? MediaStore.Video.Thumbnails.getThumbnail(getContext().getContentResolver(), id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    : MediaStore.Images.Thumbnails.getThumbnail(getContext().getContentResolver(), id, MediaStore.Images.Thumbnails.MINI_KIND, null);
        } catch (Exception e) {
            return null;
        }
    }
}
