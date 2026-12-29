package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Karakter dari gambar PNG per ekspresi: assets/emo/idle.png, senang.png, sedih.png, marah.png, kepanasan.png,
 * lelah.png, kaget.png, malu.png, mengantuk.png, berpikir.png. Hanya idle.png yang wajib; ekspresi yang tidak ada
 * memakai idle. Gambar bernapas pelan dan berganti ekspresi dengan fade.
 */
final class PngAvatar extends FrameLayout implements Avatar {
    private static final Map<String, Set<String>> HAVE = new HashMap<>();
    private final String fixedDir;
    private static float ASPECT = 0f;

    private final Map<String, Bitmap> cache = new HashMap<>();
    private final Handler hd = new Handler(Looper.getMainLooper());
    private ImageView front, back;
    private String cur = "";
    private String mood;
    private Runnable onTap, onLong;
    private boolean longFired;
    private boolean talking;
    private boolean talkOpen;
    private boolean auto = true;
    private String base = "idle";
    private ValueAnimator breath;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            String m = EmotionEngine.mood(getContext());
            if ((m == null) != (mood == null) || (m != null && !m.equals(mood))) setMood(m);
            hd.postDelayed(this, 15000);
        }
    };
    private final Runnable longRun = new Runnable() {
        @Override public void run() {
            longFired = true;
            if (onLong != null) onLong.run();
        }
    };

    private static synchronized boolean has(Context c, String dir, String n) {
        Set<String> set = HAVE.get(dir);
        if (set == null) {
            set = new HashSet<>();
            try {
                String[] l = c.getAssets().list(dir);
                if (l != null) for (String f : l) if (f.endsWith(".png")) set.add(f.substring(0, f.length() - 4));
            } catch (Exception ignored) { }
            HAVE.put(dir, set);
        }
        return set.contains(n);
    }

    private String dir() { return fixedDir != null ? fixedDir : Skins.dir(); }

    private boolean hasF(String n) { return has(getContext(), dir(), n); }

    static boolean available(Context c) { return has(c, Skins.dir(), "idle"); }

    /** dipanggil saat skin berganti: kosongkan cache gambar, daftar ekspresi, dan rasio */
    static synchronized void reset() {
        synchronized (HAVE) { HAVE.clear(); }
        ASPECT = 0f;
    }

    PngAvatar(Context c) { this(c, null); }

    /** dir tetap (mis. "nova") dipakai untuk karakter pendamping kedua di bubble berdua */
    PngAvatar(Context c, String fixedDir) {
        super(c);
        this.fixedDir = fixedDir;
        setClipChildren(false);
        setClickable(true);
        front = layer(c);
        back = layer(c);
        addView(back, new LayoutParams(-1, -1));
        addView(front, new LayoutParams(-1, -1));
        back.setAlpha(0f);
        front.setAlpha(0f);
    }

    private ImageView layer(Context c) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    private Bitmap load(String name) {
        Bitmap b = cache.get(name);
        if (b != null) return b;
        try (InputStream is = getContext().getAssets().open(dir() + "/" + name + ".png")) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(is, null, o);
            int sm = 1;
            while (o.outHeight / sm > 2400) sm *= 2;
            try (InputStream is2 = getContext().getAssets().open(dir() + "/" + name + ".png")) {
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sm;
                b = BitmapFactory.decodeStream(is2, null, o2);
            }
        } catch (Exception ignored) { }
        if (b != null) cache.put(name, b);
        return b;
    }

    private static String norm(String e) {
        if (e == null) return "idle";
        switch (e) {
            case "senang": case "sedih": case "marah": case "kepanasan": case "lelah":
            case "kaget": case "malu": case "mengantuk": case "berpikir": case "paham":
                return e;
            default:
                return "idle";
        }
    }

    private void show(String name) {
        if (!hasF(name)) {
            // pengganti bila gambar ekspresi belum ada (mis. Nova belum punya sedih dan marah)
            if (name.equals("sedih") && hasF("lelah")) name = "lelah";
            else if (name.equals("marah") && hasF("kaget")) name = "kaget";
            else if (name.equals("paham") && hasF("berpikir")) name = "berpikir";
            else name = "idle";
        }
        if (name.equals(cur)) return;
        Bitmap bm = load(name);
        if (bm == null) return;
        cur = name;
        base = name;
        talkOpen = false;
        if (talking && name.equals("idle")) { hd.removeCallbacks(talkRun); hd.postDelayed(talkRun, 120); }
        final ImageView in = back, out = front;
        in.animate().cancel();
        out.animate().cancel();
        in.setImageBitmap(bm);
        in.setAlpha(0f);
        in.bringToFront();
        // gambar baru memudar masuk di atas gambar lama, jadi karakter tidak sempat tembus pandang
        in.animate().alpha(1f).setDuration(260).setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(() -> { if (in.getAlpha() >= 0.98f) { out.setAlpha(0f); out.setImageDrawable(null); } }).start();
        front = in;
        back = out;
    }

    /** matikan pemilihan ekspresi otomatis dari kondisi HP (dipanggil sebelum dipasang ke layar) */
    void autoMood(boolean on) { auto = on; }

    @Override
    public void pose(String e) {
        hd.removeCallbacks(backToMood);
        show(norm(e));
    }

    @Override
    public void emote(String e) {
        String n = norm(e);
        hd.removeCallbacks(backToMood);
        show(n);
        if (!n.equals("idle")) hd.postDelayed(backToMood, 4500);
    }

    private final Runnable backToMood = new Runnable() {
        @Override public void run() { show(mood != null ? norm(mood) : "idle"); }
    };

    private void setMood(String m) {
        mood = m == null ? null : norm(m);
        hd.removeCallbacks(backToMood);
        show(mood != null ? mood : "idle");
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (auto) {
            String m = EmotionEngine.mood(getContext());
            mood = m == null ? null : norm(m);
            show(mood != null ? mood : "idle");
            hd.postDelayed(poll, 15000);
        }
        breath = ValueAnimator.ofFloat(0f, 1f);
        breath.setDuration(2600);
        breath.setRepeatMode(ValueAnimator.REVERSE);
        breath.setRepeatCount(ValueAnimator.INFINITE);
        breath.setInterpolator(new AccelerateDecelerateInterpolator());
        breath.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            setScaleY(1f + 0.012f * f);
            setScaleX(1f + 0.004f * f);
        });
        going = false;
        Cool.listen(coolCb);
        sync();
    }

    private boolean going;
    private final Runnable coolCb = this::sync;

    /** napas halus hanya jalan bila layar terlihat dan Mode Adem mati */
    private void sync() {
        if (breath == null) return;
        boolean run = Cool.level() == 0 && getWindowVisibility() == VISIBLE && isAttachedToWindow();
        if (run && !going) {
            if (breath.isStarted()) breath.resume(); else breath.start();
            going = true;
        } else if (!run && going) {
            breath.pause();
            going = false;
            setScaleX(1f);
            setScaleY(1f);
        } else if (!run) {
            setScaleX(1f);
            setScaleY(1f);
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        sync();
    }

    @Override
    protected void onDetachedFromWindow() {
        hd.removeCallbacksAndMessages(null);
        Cool.unlisten(coolCb);
        going = false;
        if (breath != null) { breath.cancel(); breath = null; }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        setPivotX(w / 2f);
        setPivotY(h);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                longFired = false;
                hd.postDelayed(longRun, 550);
                return true;
            case MotionEvent.ACTION_UP:
                hd.removeCallbacks(longRun);
                if (!longFired && onTap != null) onTap.run();
                return true;
            case MotionEvent.ACTION_CANCEL:
                hd.removeCallbacks(longRun);
                return true;
            default:
                return true;
        }
    }

    @Override public View view() { return this; }
    /** saat bicara: bergantian idle dan bicara.png (mulut terbuka) bila gambarnya ada */
    private final Runnable talkRun = new Runnable() {
        @Override public void run() {
            if (!talking || !hasF("bicara") || !base.equals("idle")) return;
            talkOpen = !talkOpen;
            Bitmap b = load(talkOpen ? "bicara" : "idle");
            if (b != null) front.setImageBitmap(b);
            hd.postDelayed(this, 170);
        }
    };

    @Override
    public void setTalking(boolean t) {
        talking = t;
        hd.removeCallbacks(talkRun);
        if (t) {
            hd.post(talkRun);
        } else if (talkOpen) {
            talkOpen = false;
            Bitmap b = load(base);
            if (b != null) front.setImageBitmap(b);
        }
    }
    @Override public void setOnTapListener(Runnable r) { onTap = r; }
    @Override public void setOnLongListener(Runnable r) { onLong = r; }

    @Override
    public void bounce() {
        animate().cancel();
        animate().scaleX(1.04f).scaleY(1.04f).setDuration(110).withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
    }

    @Override
    public int[] size(int base) {
        if (ASPECT <= 0f) {
            ASPECT = 0.6f;
            try (InputStream is = getContext().getAssets().open(dir() + "/idle.png")) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeStream(is, null, o);
                if (o.outWidth > 0 && o.outHeight > 0) ASPECT = (float) o.outWidth / o.outHeight;
            } catch (Exception ignored) { }
        }
        int h = Math.round(base * 1.45f);
        return new int[]{Math.round(h * ASPECT), h};
    }
}
