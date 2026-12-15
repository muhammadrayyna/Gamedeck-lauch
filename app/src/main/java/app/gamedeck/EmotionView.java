package app.gamedeck;

import android.content.Context;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.ImageDecoder;
import android.os.Build;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.Arrays;
import java.util.List;

/**
 * Karakter klip animasi (WebP transparan, API 28+). Satu klip per emosi, perpindahan dengan crossfade.
 * Suasana (kepanasan, lelah) berulang selama kondisinya ada; emosi sesaat diputar sekali lalu kembali.
 */
final class EmotionView extends FrameLayout implements Avatar {
    private static final List<String> CLIPS = Arrays.asList(
            "idle", "senang", "sedih", "marah", "kepanasan", "lelah", "kaget", "malu", "mengantuk", "berpikir");

    /** lebar/tinggi klip (kanvas lebar, sisi kosong transparan supaya lengan yang terangkat tidak terpotong) */
    static final float ASPECT = 1000f / 720f;
    /** lebar badan karakter terhadap tinggi, untuk tata letak gelembung chat */
    static final float BODY = 9f / 16f;

    static boolean available(Context c) {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            String[] l = c.getAssets().list("emo");
            return l != null && Arrays.asList(l).contains("idle.webp");
        } catch (Exception e) {
            return false;
        }
    }

    private final Handler hd = new Handler();
    private ImageView front, back;
    private String cur = "";
    private String mood = null;
    private Runnable onTap, onLong;
    private boolean longFired;
    private final Runnable longRun = () -> { longFired = true; if (onLong != null) onLong.run(); };
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            setMood(EmotionEngine.mood(getContext()));
            hd.postDelayed(this, 15000);
        }
    };

    EmotionView(Context c) {
        super(c);
        setClickable(true);
        setClipChildren(false);
        front = new ImageView(c);
        back = new ImageView(c);
        setClipChildren(false);
        setClipToPadding(false);
        for (ImageView v : new ImageView[]{back, front}) {
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LayoutParams lp = new LayoutParams(-1, -1);
            lp.gravity = android.view.Gravity.CENTER;
            addView(v, lp);
        }
        back.setAlpha(0f);
    }

    /** klip utuh 16:9 (tidak dipotong): kotak karakter tetap 9:16, gambar melebar keluar kotaknya supaya tangan/lengan tidak terpotong */
    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (h <= 0) return;
        int iw = Math.round(h * 1364f / 768f);
        for (ImageView v : new ImageView[]{back, front}) {
            LayoutParams lp = (LayoutParams) v.getLayoutParams();
            if (lp.width != iw || lp.height != h) { lp.width = iw; lp.height = h; v.setLayoutParams(lp); }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        // kanvas klip lebih lebar dari badan: biarkan meluber ke kiri-kanan, tepat di tengah
        for (ImageView v : new ImageView[]{front, back}) {
            LayoutParams lp = (LayoutParams) v.getLayoutParams();
            lp.width = Math.round(h * ASPECT);
            lp.height = h;
            lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            v.setLayoutParams(lp);
        }
    }

    @Override public View view() { return this; }
    @Override public void setTalking(boolean t) { }
    @Override public void setOnTapListener(Runnable r) { onTap = r; }
    @Override public void setOnLongListener(Runnable r) { onLong = r; }
    @Override public int[] size(int base) {
        int h = Math.round(base * 1.45f);
        return new int[]{Math.round(h * BODY), h};
    }

    @Override
    public void bounce() {
        animate().scaleX(1.04f).scaleY(1.04f).setDuration(110)
                .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(160).start()).start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                longFired = false;
                if (onLong != null) hd.postDelayed(longRun, 550);
                return true;
            case MotionEvent.ACTION_UP:
                hd.removeCallbacks(longRun);
                if (!longFired) {
                    bounce();
                    if (onTap != null) onTap.run();
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                hd.removeCallbacks(longRun);
                return true;
            default:
                return true;
        }
    }

    private static String norm(String e) {
        if (e == null) return "idle";
        switch (e) {
            case "netral": case "bicara": return "idle";
            default: return CLIPS.contains(e) ? e : "idle";
        }
    }

    /** emosi sesaat: diputar sekali lalu kembali ke suasana atau netral */
    @Override
    public void emote(String e) {
        String n = norm(e);
        if (n.equals("idle")) { request(mood != null ? norm(mood) : "idle", true); return; }
        request(n, false);
    }

    /** suasana yang bertahan (null = netral) */
    void setMood(String m) {
        String nm = m == null ? null : norm(m);
        if ((nm == null && mood == null) || (nm != null && nm.equals(mood))) return;
        mood = nm;
        request(nm != null ? nm : "idle", true);
    }

    // ---- pemutaran: pindah klip hanya di titik istirahat supaya pose cocok dan tidak melompat ----
    private static final java.util.concurrent.ExecutorService EX = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static java.util.Map<String, long[]> META;
    private final java.util.Map<String, Drawable> ready = new java.util.HashMap<>();
    private int seq;
    private String pName;
    private boolean pLoop;
    private long curStart;
    private Drawable curDrawable;
    private final Runnable swRun = new Runnable() { @Override public void run() { switchNow(); } };

    /** meta.txt: "nama durasiMs titikIstirahat..." per baris */
    private long[] meta(String name) {
        if (META == null) {
            java.util.Map<String, long[]> m = new java.util.HashMap<>();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
                    getContext().getAssets().open("emo/meta.txt")))) {
                String ln;
                while ((ln = r.readLine()) != null) {
                    String[] t = ln.trim().split("\\s+");
                    if (t.length < 2) continue;
                    long[] v = new long[t.length - 1];
                    for (int i = 1; i < t.length; i++) v[i - 1] = Long.parseLong(t[i]);
                    m.put(t[0], v);
                }
            } catch (Exception ignored) { }
            META = m;
        }
        long[] v = META.get(name);
        return v == null ? new long[]{0} : v;
    }

    private Drawable decode(String name) {
        try {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(getContext().getAssets(), "emo/" + name + ".webp"));
        } catch (Exception ex) {
            return null;
        }
    }

    /** siapkan klip di thread lain supaya pindah klip tidak tersendat */
    private void prefetch(final String name) {
        if (Build.VERSION.SDK_INT < 28 || ready.containsKey(name)) return;
        final int my = seq;
        final android.content.res.AssetManager am = getContext().getAssets();
        EX.execute(() -> {
            Drawable d = null;
            try { d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(am, "emo/" + name + ".webp")); } catch (Exception ignored) { }
            final Drawable dd = d;
            hd.post(() -> {
                if (dd != null && isAttachedToWindow() && !ready.containsKey(name)) ready.put(name, dd);
                if (pName != null && pName.equals(name) && my >= 0) scheduleSwitch();
            });
        });
    }

    private void request(String name, boolean loop) {
        if (Build.VERSION.SDK_INT < 28) return;
        if (cur.isEmpty()) { pName = name; pLoop = loop; cur = "_"; commit(); return; }
        if (name.equals(cur) && loop) { pName = null; hd.removeCallbacks(swRun); return; }
        if (name.equals(pName)) return;
        if (name.equals(cur) && !loop && !isLoopingNow()) return;
        pName = name; pLoop = loop;
        seq++;
        hd.removeCallbacks(swRun);
        prefetch(name);
        scheduleSwitch();
    }

    private boolean looping;
    private boolean isLoopingNow() { return looping; }

    /** kapan boleh pindah: di titik istirahat klip yang sedang main */
    private void scheduleSwitch() {
        if (pName == null || !ready.containsKey(pName)) return;
        hd.removeCallbacks(swRun);
        long now = android.os.SystemClock.uptimeMillis();
        long[] m = meta(cur);
        long total = m[0] <= 0 ? 1 : m[0];
        long wait;
        if (!looping) {
            return; // klip sekali putar: pindah saat selesai (callback akhir)
        }
        long phase = (now - curStart) % total;
        wait = total - phase; // akhir putaran = pose awal
        if (m.length > 1) {   // idle: titik istirahat di tengah putaran
            long best = Long.MAX_VALUE;
            for (int i = 1; i < m.length; i++) {
                long d = m[i] - phase;
                if (d < 40) d += total;
                if (d < best) best = d;
            }
            wait = best;
        }
        if (wait > 5000) wait = 0; // terlalu lama menunggu: pindah sekarang dengan fade
        hd.postDelayed(swRun, Math.max(0, wait));
    }

    private void switchNow() {
        if (pName == null) return;
        if (!ready.containsKey(pName)) { scheduleSwitch(); return; }
        commit();
    }

    private void commit() {
        String name = pName; boolean loop = pLoop;
        pName = null;
        if (name == null) name = "idle";
        Drawable d = ready.remove(name);
        if (d == null) d = decode(name);
        if (d != null) show(d, name, loop);
    }

    private void show(Drawable d, final String name, boolean loop) {
        cur = name;
        looping = loop;
        curStart = android.os.SystemClock.uptimeMillis();
        curDrawable = d;
        if (d instanceof AnimatedImageDrawable) {
            final AnimatedImageDrawable ad = (AnimatedImageDrawable) d;
            ad.setRepeatCount(loop ? AnimatedImageDrawable.REPEAT_INFINITE : 0);
            if (!loop) {
                ad.registerAnimationCallback(new android.graphics.drawable.Animatable2.AnimationCallback() {
                    @Override public void onAnimationEnd(Drawable dr) {
                        hd.post(() -> {
                            if (curDrawable != ad) return;
                            if (pName == null) { pName = mood != null ? norm(mood) : "idle"; pLoop = true; }
                            commit();
                        });
                    }
                });
                // klip berikutnya (suasana atau netral) disiapkan lebih dulu
                prefetch(mood != null ? norm(mood) : "idle");
            }
            ad.start();
        }
        final ImageView in = back, out = front;
        in.animate().cancel();
        out.animate().cancel();
        in.setImageDrawable(d);
        in.setAlpha(0f);
        in.bringToFront();
        // pose awal dan akhir semua klip sama, jadi cukup fade pendek; klip lama tetap utuh di bawah (tidak tembus pandang)
        in.animate().alpha(1f).setDuration(160)
                .withEndAction(() -> {
                    if (in.getAlpha() < 0.98f) return;
                    out.setAlpha(0f);
                    Drawable od = out.getDrawable();
                    if (Build.VERSION.SDK_INT >= 28 && od instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) od).stop();
                    out.setImageDrawable(null);
                }).start();
        front = in;
        back = out;
        if (pName != null) { prefetch(pName); scheduleSwitch(); }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        for (android.view.ViewParent p = getParent(); p instanceof android.view.ViewGroup; p = p.getParent()) {
            ((android.view.ViewGroup) p).setClipChildren(false);
            ((android.view.ViewGroup) p).setClipToPadding(false);
        }
        mood = null;
        cur = "";
        setMood(EmotionEngine.mood(getContext()));
        if (cur.isEmpty()) request("idle", true);
        hd.postDelayed(poll, 15000);
    }

    @Override
    protected void onDetachedFromWindow() {
        hd.removeCallbacksAndMessages(null);
        seq++;
        ready.clear();
        pName = null;
        for (ImageView v : new ImageView[]{front, back}) {
            Drawable d = v.getDrawable();
            if (Build.VERSION.SDK_INT >= 28 && d instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) d).stop();
            v.setImageDrawable(null);
        }
        super.onDetachedFromWindow();
    }
}
