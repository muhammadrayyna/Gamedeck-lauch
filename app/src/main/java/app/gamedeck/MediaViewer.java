package app.gamedeck;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.net.Uri;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.InputStream;
import java.util.List;

/** penampil gambar (zoom, geser) dan video di dalam AQXO, tanpa membuka galeri */
final class MediaViewer extends FrameLayout {
    private static MediaViewer CUR;

    static void show(Activity a, Ui u, List<Uri> uris, int index, boolean video) {
        if (CUR != null) CUR.dismiss();
        MediaViewer v = new MediaViewer(a, u, uris, index, video);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(v, new FrameLayout.LayoutParams(-1, -1));
        CUR = v;
    }

    static boolean dismissCurrent() {
        if (CUR == null) return false;
        CUR.dismiss();
        return true;
    }

    private final Ui u;
    private final List<Uri> uris;
    private final boolean video;
    private int idx;
    private final FrameLayout stage;
    private final TextView counter;
    private VideoView vv;
    private int gen;

    private MediaViewer(Context c, Ui ui, List<Uri> uris, int index, boolean video) {
        super(c);
        u = ui;
        this.uris = uris;
        this.video = video;
        idx = Math.max(0, Math.min(uris.size() - 1, index));
        setBackgroundColor(0xFF000000);
        setClickable(true);
        stage = new FrameLayout(c);
        addView(stage, new LayoutParams(-1, -1));

        FrameLayout bar = new FrameLayout(c);
        bar.setBackgroundColor(0x88000000);
        bar.setPadding(u.dp(48), u.dp(6), u.dp(48), u.dp(6));
        TextView close = chip("‹  Tutup", this::dismiss);
        bar.addView(close, new LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL));
        counter = u.tv("", 12, 0xFFFFFFFF, true);
        bar.addView(counter, new LayoutParams(-2, -2, Gravity.CENTER));
        TextView share = chip("Bagikan", this::share);
        bar.addView(share, new LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        addView(bar, new LayoutParams(-1, -2, Gravity.TOP));

        TextView prev = chip("‹", () -> go(-1));
        prev.setTextSize(22);
        TextView next = chip("›", () -> go(1));
        next.setTextSize(22);
        LayoutParams pl = new LayoutParams(u.dp(40), u.dp(56), Gravity.START | Gravity.CENTER_VERTICAL);
        pl.leftMargin = u.dp(52);
        addView(prev, pl);
        LayoutParams nl = new LayoutParams(u.dp(40), u.dp(56), Gravity.END | Gravity.CENTER_VERTICAL);
        nl.rightMargin = u.dp(52);
        addView(next, nl);
        render();
    }

    private TextView chip(String t, Runnable r) {
        TextView v = u.tv(t, 13, 0xFFFFFFFF, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
        v.setBackground(u.rr(0x55000000, 16));
        v.setOnClickListener(x -> r.run());
        return v;
    }

    private void go(int d) {
        int n = idx + d;
        if (n < 0 || n >= uris.size()) return;
        idx = n;
        render();
    }

    private void share() {
        try {
            Intent i = new Intent(Intent.ACTION_SEND).setType(video ? "video/*" : "image/*")
                    .putExtra(Intent.EXTRA_STREAM, uris.get(idx)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getContext().startActivity(Intent.createChooser(i, "Bagikan"));
        } catch (Exception ignored) { }
    }

    private void render() {
        stopVideo();
        stage.removeAllViews();
        counter.setText((idx + 1) + " / " + uris.size());
        final Uri uri = uris.get(idx);
        if (video) {
            vv = new VideoView(getContext());
            MediaController mc = new MediaController(getContext());
            mc.setAnchorView(vv);
            vv.setMediaController(mc);
            vv.setVideoURI(uri);
            vv.setOnPreparedListener(m -> vv.start());
            stage.addView(vv, new LayoutParams(-1, -1, Gravity.CENTER));
            return;
        }
        final Zoom z = new Zoom(getContext(), d -> go(d));
        stage.addView(z, new LayoutParams(-1, -1));
        final int g = ++gen;
        new Thread(() -> {
            Bitmap b = null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream is = getContext().getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(is, null, o); }
                int sm = 1;
                while (Math.max(o.outWidth, o.outHeight) / sm > 2600) sm *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sm;
                try (InputStream is = getContext().getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(is, null, o2); }
            } catch (Exception ignored) { }
            final Bitmap fb = b;
            post(() -> { if (g == gen && fb != null) z.setBitmap(fb); });
        }).start();
    }

    private void stopVideo() {
        if (vv != null) { try { vv.stopPlayback(); } catch (Exception ignored) { } vv = null; }
    }

    void dismiss() {
        stopVideo();
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        if (CUR == this) CUR = null;
    }

    private interface Swipe { void go(int d); }

    /** gambar dengan cubit untuk zoom, geser, ketuk dua kali, dan usap kiri atau kanan untuk berpindah */
    private static final class Zoom extends ImageView {
        private final Matrix m = new Matrix();
        private final float[] v = new float[9];
        private final ScaleGestureDetector sg;
        private final GestureDetector gd;
        private float base = 1f;
        private Bitmap bmp;

        Zoom(Context c, final Swipe sw) {
            super(c);
            setScaleType(ScaleType.MATRIX);
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float s = cur();
                    float f = Math.max(base / s, Math.min(base * 5f / s, d.getScaleFactor()));
                    m.postScale(f, f, d.getFocusX(), d.getFocusY());
                    clamp();
                    setImageMatrix(m);
                    return true;
                }
            });
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    if (cur() > base * 1.02f) { m.postTranslate(-dx, -dy); clamp(); setImageMatrix(m); }
                    return true;
                }
                @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                    if (cur() <= base * 1.02f && Math.abs(vx) > 900 && Math.abs(vx) > Math.abs(vy)) sw.go(vx < 0 ? 1 : -1);
                    return true;
                }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (cur() > base * 1.02f) reset();
                    else { m.postScale(2.5f, 2.5f, e.getX(), e.getY()); clamp(); setImageMatrix(m); }
                    return true;
                }
            });
        }

        void setBitmap(Bitmap b) { bmp = b; setImageBitmap(b); reset(); }

        private float cur() { m.getValues(v); return v[Matrix.MSCALE_X]; }

        private void reset() {
            if (bmp == null || getWidth() == 0) return;
            base = Math.min((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
            m.reset();
            m.postScale(base, base);
            m.postTranslate((getWidth() - bmp.getWidth() * base) / 2f, (getHeight() - bmp.getHeight() * base) / 2f);
            setImageMatrix(m);
        }

        private void clamp() {
            if (bmp == null) return;
            RectF r = new RectF(0, 0, bmp.getWidth(), bmp.getHeight());
            m.mapRect(r);
            float dx = 0, dy = 0;
            if (r.width() <= getWidth()) dx = (getWidth() - r.width()) / 2f - r.left;
            else if (r.left > 0) dx = -r.left;
            else if (r.right < getWidth()) dx = getWidth() - r.right;
            if (r.height() <= getHeight()) dy = (getHeight() - r.height()) / 2f - r.top;
            else if (r.top > 0) dy = -r.top;
            else if (r.bottom < getHeight()) dy = getHeight() - r.bottom;
            m.postTranslate(dx, dy);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); reset(); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            sg.onTouchEvent(e);
            if (!sg.isInProgress()) gd.onTouchEvent(e);
            return true;
        }
    }
}
