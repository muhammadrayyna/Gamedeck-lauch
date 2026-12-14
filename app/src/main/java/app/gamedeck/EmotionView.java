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
        front = new ImageView(c);
        back = new ImageView(c);
        for (ImageView v : new ImageView[]{back, front}) {
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(v, new LayoutParams(-1, -1));
        }
        back.setAlpha(0f);
    }

    @Override public View view() { return this; }
    @Override public void setTalking(boolean t) { }
    @Override public void setOnTapListener(Runnable r) { onTap = r; }
    @Override public void setOnLongListener(Runnable r) { onLong = r; }
    @Override public int[] size(int base) {
        int h = Math.round(base * 1.45f);
        return new int[]{Math.round(h * 9f / 16f), h};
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
        if (n.equals("idle")) { play(mood != null ? norm(mood) : "idle", true); return; }
        play(n, false);
    }

    /** suasana yang bertahan (null = netral) */
    void setMood(String m) {
        String nm = m == null ? null : norm(m);
        if ((nm == null && mood == null) || (nm != null && nm.equals(mood))) return;
        mood = nm;
        play(nm != null ? nm : "idle", true);
    }

    private void play(final String name, final boolean loop) {
        if (Build.VERSION.SDK_INT < 28) return;
        if (name.equals(cur) && loop) return;
        try {
            ImageDecoder.Source s = ImageDecoder.createSource(getContext().getAssets(), "emo/" + name + ".webp");
            Drawable d = ImageDecoder.decodeDrawable(s);
            if (d instanceof AnimatedImageDrawable) {
                final AnimatedImageDrawable ad = (AnimatedImageDrawable) d;
                ad.setRepeatCount(loop ? AnimatedImageDrawable.REPEAT_INFINITE : 0);
                if (!loop) {
                    ad.registerAnimationCallback(new android.graphics.drawable.Animatable2.AnimationCallback() {
                        @Override public void onAnimationEnd(Drawable dr) {
                            if (cur.equals(name)) play(mood != null ? norm(mood) : "idle", true);
                        }
                    });
                }
                ad.start();
            }
            cur = name;
            back.setImageDrawable(d);
            final ImageView in = back, out = front;
            in.animate().cancel();
            out.animate().cancel();
            in.setAlpha(0f);
            in.animate().alpha(1f).setDuration(220).start();
            out.animate().alpha(0f).setDuration(220).start();
            front = in;
            back = out;
        } catch (Exception ex) {
            // klip tidak bisa dimuat: biarkan klip sebelumnya
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mood = null;
        cur = "";
        setMood(EmotionEngine.mood(getContext()));
        if (cur.isEmpty()) play("idle", true);
        hd.postDelayed(poll, 15000);
    }

    @Override
    protected void onDetachedFromWindow() {
        hd.removeCallbacksAndMessages(null);
        for (ImageView v : new ImageView[]{front, back}) {
            Drawable d = v.getDrawable();
            if (Build.VERSION.SDK_INT >= 28 && d instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) d).stop();
            v.setImageDrawable(null);
        }
        super.onDetachedFromWindow();
    }
}
