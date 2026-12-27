package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Layar game mini bersama karakter. Tiap game punya gaya dan animasinya sendiri:
 * Suit (arena hangat dengan tangan bergambar yang bergoyang), Tebak Game (sorotan biru: ikon berpiksel yang makin jelas
 * sambil menunggu) dan Kuis AQXO (kartu ungu dengan pengatur waktu dan rentetan jawaban benar).
 * Semua gambar digambar dengan kode; karakter memakai ekspresi miliknya sendiri. Teks dua bahasa lewat t(id, en).
 */
final class MiniGameView extends FrameLayout {
    static final int MENU = 0, RPS = 1, ICON = 2, QUIZ = 3;

    private final Context c;
    private final Ui u;
    private final Store s;
    private final List<GameInfo> games;
    private final Runnable tick, onClose;
    private final Handler hd = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final List<ValueAnimator> run = new ArrayList<>();
    private final FrameLayout stage, left;
    private final TextView titleTv, infoTv, bubble;
    private final ImageView bgImg;
    private final Avatar ch;
    private boolean closed;
    private int kind = MENU;

    // keadaan permainan
    private int round, score, bot, streak, bestStreak, answer, lockToken;
    private boolean locked;
    private List<String> opts = new ArrayList<>();
    private int[] qpick = new int[6];
    private List<Integer> order = new ArrayList<>();
    private ValueAnimator timer;

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private boolean nv() { return Persona.nova(s); }

    MiniGameView(Context c, Ui u, Store s, List<GameInfo> games, Runnable tick, Runnable onClose, int start) {
        super(c);
        this.c = c;
        this.u = u;
        this.s = s;
        this.games = games;
        this.tick = tick;
        this.onClose = onClose;
        setClickable(true);

        bgImg = new ImageView(c);
        bgImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgImg.setVisibility(View.GONE);
        addView(bgImg, new LayoutParams(-1, -1));
        LinearLayout root = u.vbox();
        addView(root, new LayoutParams(-1, -1));

        // bilah atas
        FrameLayout top = new FrameLayout(c);
        titleTv = plain("", 15, 0xFFFFFFFF, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL);
        tlp.leftMargin = u.dp(16);
        top.addView(titleTv, tlp);
        infoTv = plain("", 12, 0xCCFFFFFF, false);
        top.addView(infoTv, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        TextView x = plain("\u2715", 16, 0xFFFFFFFF, true);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(v -> { tick.run(); close(); });
        u.press(x);
        top.addView(x, new FrameLayout.LayoutParams(u.dp(48), u.dp(40), Gravity.END | Gravity.CENTER_VERTICAL));
        root.addView(top, new LinearLayout.LayoutParams(-1, u.dp(44)));

        // badan: karakter di kiri, panggung di kanan
        LinearLayout body = u.hbox();
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        left = new FrameLayout(c);
        body.addView(left, new LinearLayout.LayoutParams(0, -1, 3.2f));
        stage = new FrameLayout(c);
        stage.setPadding(u.dp(6), u.dp(4), u.dp(16), u.dp(10));
        body.addView(stage, new LinearLayout.LayoutParams(0, -1, 6.8f));

        ch = AvatarFactory.make(c, s, u.accent);
        ch.setOnTapListener(() -> ch.bounce());
        left.addView(ch.view(), new LayoutParams(-1, -1, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        bubble = plain("", 13, 0xFFFFFFFF, false);
        bubble.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        bubble.setBackground(u.rr(0xAA000000, 14));
        bubble.setAlpha(0f);
        // gelembung di bawah (di atas gaun gelap), supaya wajah karakter tidak tertutup
        LayoutParams blp = new LayoutParams(-1, -2, Gravity.BOTTOM);
        blp.leftMargin = u.dp(10);
        blp.rightMargin = u.dp(6);
        blp.bottomMargin = u.dp(14);
        left.addView(bubble, blp);

        setAlpha(0f);
        animate().alpha(1f).setDuration(220).start();
        go(start);
    }

    // ------------------------------------------------------------------ pembantu

    private TextView plain(String tx, float sp, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(tx);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return v;
    }

    private TextView button(String tx, int fill, int textColor, float sp) {
        TextView b = plain(tx, sp, textColor, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(8));
        b.setBackground(u.rr(fill, 14));
        b.setMaxLines(2);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        u.press(b);
        return b;
    }

    private void snd(String n) { Sfx.playLast(n); }

    /** gambar latar opsional: assets/mini/bg_<nama>.jpg atau .png; bila tidak ada, dipakai gradasi warna */
    private void bgImage(String name) {
        bgImg.setVisibility(View.GONE);
        if (name == null) return;
        for (String ext : new String[]{".jpg", ".png"}) {
            try {
                String path = "mini/bg_" + name + ext;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (java.io.InputStream in = c.getAssets().open(path)) { BitmapFactory.decodeStream(in, null, o); }
                int sample = 1;
                while (o.outWidth / sample > 1800) sample *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                Bitmap b;
                try (java.io.InputStream in = c.getAssets().open(path)) { b = BitmapFactory.decodeStream(in, null, o2); }
                if (b == null) continue;
                bgImg.setImageBitmap(b);
                bgImg.setColorFilter(0x88000000, android.graphics.PorterDuff.Mode.SRC_ATOP);
                bgImg.setVisibility(View.VISIBLE);
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    private void bg(int a, int b2, int c3) {
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{a, b2, c3}));
    }

    private void say(String idM, String enM, String idN, String enN, String emo) {
        String tx = nv() ? t(idN, enN) : t(idM, enM);
        bubble.setText(tx);
        bubble.animate().cancel();
        bubble.setAlpha(0f);
        bubble.animate().alpha(1f).setDuration(180).start();
        if (emo != null) ch.emote(emo);
        ch.setTalking(true);
        hd.postDelayed(() -> { if (!closed) ch.setTalking(false); }, Math.min(2500, 600 + tx.length() * 25L));
    }

    private void later(long ms, Runnable r) {
        hd.postDelayed(() -> { if (!closed) r.run(); }, ms);
    }

    private ValueAnimator anim(float a, float b2, long ms, ValueAnimator.AnimatorUpdateListener l, Runnable end) {
        ValueAnimator va = ValueAnimator.ofFloat(a, b2);
        va.setDuration(ms);
        va.addUpdateListener(l);
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator an) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator an) {
                run.remove(va);
                if (!cancelled && !closed && end != null) end.run();
            }
        });
        run.add(va);
        va.start();
        return va;
    }

    private void stopAll() {
        hd.removeCallbacksAndMessages(null);
        for (ValueAnimator a : new ArrayList<>(run)) a.cancel();
        run.clear();
        timer = null;
    }

    void close() {
        if (closed) return;
        closed = true;
        stopAll();
        animate().alpha(0f).setDuration(160).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
            if (onClose != null) onClose.run();
        }).start();
    }

    @Override protected void onDetachedFromWindow() {
        closed = true;
        stopAll();
        super.onDetachedFromWindow();
    }

    private void go(int k) {
        stopAll();
        infoTv.setText("");
        kind = k;
        locked = false;
        stage.removeAllViews();
        removeResult();
        switch (k) {
            case RPS: bgImage("rps"); bg(0xFF2A0F0A, 0xFF4A190F, 0xFF6B2A14); titleTv.setText(t("Suit", "Rock Paper Scissors")); startRps(); break;
            case ICON: bgImage("icon"); bg(0xFF061A22, 0xFF0A2C38, 0xFF0F4452); titleTv.setText(t("Tebak Game", "Guess the Game")); startIcon(); break;
            case QUIZ: bgImage("quiz"); bg(0xFF140B2A, 0xFF24104A, 0xFF3A1A6E); titleTv.setText(t("Kuis AQXO", "AQXO Quiz")); startQuiz(); break;
            default:
                bgImage(null);
                bg(0xFF0B0D18, 0xFF1A1230, 0xFF2A1638);
                titleTv.setText(t("Game Mini", "Mini Games"));
                infoTv.setText("");
                menu();
        }
    }

    // ------------------------------------------------------------------ menu

    private void menu() {
        say("Mau main apa? Aku siap!", "What shall we play? I'm ready!", "M-mau main yang mana\u2026?", "W-which one shall we play\u2026?", "senang");
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER);
        String[] ti = {t("Suit", "Rock Paper Scissors"), t("Tebak Game", "Guess the Game"), t("Kuis AQXO", "AQXO Quiz")};
        String[] su = {t("Menang 3 ronde duluan", "First to win 3 rounds"), t("Ikon berpiksel makin jelas", "The pixel icon gets clearer"), t("6 soal, lawan waktu", "6 questions, beat the clock")};
        String[] rec = {t("Menang ", "Wins ") + s.geti("mg_rps_win", 0) + "x", t("Rekor ", "Best ") + s.geti("mg_icon_best", 0) + "/5", t("Rekor ", "Best ") + s.geti("mg_quiz_best", 0) + "/6"};
        int[] col = {0xFFFF9A3D, 0xFF4FE3E0, 0xFFB07CFF};
        for (int i = 0; i < 3; i++) {
            final int k = i + 1;
            LinearLayout card = u.vbox();
            card.setGravity(Gravity.CENTER);
            card.setPadding(u.dp(8), u.dp(16), u.dp(8), u.dp(16));
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{(col[i] & 0x00FFFFFF) | 0x40000000, 0x22000000});
            g.setCornerRadius(u.dp(20));
            g.setStroke(u.dp(2), col[i]);
            card.setBackground(g);
            if (i == 0) {
                HandView hv = new HandView(c);
                hv.set(1, col[i], 0xFF3A2410, false);
                card.addView(hv, new LinearLayout.LayoutParams(u.dp(76), u.dp(76)));
            } else {
                TextView gl = plain(i == 1 ? "\uD83C\uDFAF" : "\uD83D\uDCA1", 44, 0xFFFFFFFF, false);
                gl.setGravity(Gravity.CENTER);
                card.addView(gl, new LinearLayout.LayoutParams(u.dp(76), u.dp(76)));
            }
            TextView tt = plain(ti[i], 16, 0xFFFFFFFF, true);
            tt.setGravity(Gravity.CENTER);
            card.addView(tt, u.lpm(-1, -2, 0, 8, 0, 4));
            TextView ss = plain(su[i], 11, 0xCCFFFFFF, false);
            ss.setGravity(Gravity.CENTER);
            card.addView(ss, u.lpm(-1, -2, 4, 0, 4, 8));
            TextView rr = plain(rec[i], 12, col[i], true);
            rr.setGravity(Gravity.CENTER);
            card.addView(rr);
            u.press(card);
            card.setOnClickListener(v -> { tick.run(); go(k); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(u.dp(5), 0, u.dp(5), 0);
            row.addView(card, lp);
            card.setAlpha(0f);
            card.setTranslationY(u.dp(24));
            card.animate().alpha(1f).translationY(0).setStartDelay(80L * i).setDuration(300).setInterpolator(new DecelerateInterpolator()).start();
        }
        stage.addView(row, new LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
    }

    // ------------------------------------------------------------------ tangan batu-gunting-kertas

    static final class HandView extends View {
        private int shape, color = 0xFFFFD58A, dark = 0xFF3A2410;
        private boolean mirror;
        private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), st = new Paint(Paint.ANTI_ALIAS_FLAG);

        private static Bitmap[] SPR;
        private static boolean sprTried;
        private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        /** gambar tangan opsional: assets/mini/hand_rock.png, hand_scissors.png, hand_paper.png (ketiganya harus ada) */
        private static synchronized void loadSprites(Context c) {
            if (sprTried) return;
            sprTried = true;
            String[] n = {"rock", "scissors", "paper"};
            Bitmap[] r = new Bitmap[3];
            for (int i = 0; i < 3; i++) {
                try (java.io.InputStream in = c.getAssets().open("mini/hand_" + n[i] + ".png")) {
                    Bitmap b = BitmapFactory.decodeStream(in);
                    if (b != null && b.getWidth() > 600) b = Bitmap.createScaledBitmap(b, 512, Math.max(1, b.getHeight() * 512 / b.getWidth()), true);
                    r[i] = b;
                } catch (Throwable ignored) {
                }
            }
            if (r[0] != null && r[1] != null && r[2] != null) SPR = r;
        }

        HandView(Context c) {
            super(c);
            st.setStyle(Paint.Style.STROKE);
            loadSprites(c);
        }

        void set(int shape, int color, int dark, boolean mirror) {
            this.shape = shape;
            this.color = color;
            this.dark = dark;
            this.mirror = mirror;
            invalidate();
        }

        void setShape(int s) { shape = s; invalidate(); }

        private void rr(Canvas cv, float l, float t, float r, float b, float rad) {
            RectF q = new RectF(l, t, r, b);
            cv.drawRoundRect(q, rad, rad, f);
            cv.drawRoundRect(q, rad, rad, st);
        }

        private void rot(Canvas cv, float deg, float px, float py, float l, float t, float r, float b, float rad) {
            cv.save();
            cv.rotate(deg, px, py);
            rr(cv, l, t, r, b, rad);
            cv.restore();
        }

        @Override protected void onDraw(Canvas cv) {
            float sz = Math.min(getWidth(), getHeight());
            if (sz <= 0) return;
            float k = sz / 100f;
            cv.save();
            cv.translate((getWidth() - sz) / 2f, (getHeight() - sz) / 2f);
            if (mirror) cv.scale(-1f, 1f, sz / 2f, sz / 2f);
            if (SPR != null) {
                cv.drawBitmap(SPR[Math.max(0, Math.min(2, shape))], null, new RectF(0, 0, sz, sz), bmp);
                cv.restore();
                return;
            }
            cv.scale(k, k);
            f.setColor(color);
            st.setColor(dark);
            st.setStrokeWidth(2.6f);
            switch (shape) {
                case 1: // gunting: dua jari terbuka membentuk V
                    rot(cv, -14, 42, 58, 33, 8, 45, 60, 6);
                    rot(cv, 14, 58, 58, 55, 8, 67, 60, 6);
                    rr(cv, 24, 50, 78, 92, 16);
                    rot(cv, 0, 0, 0, 62, 52, 78, 66, 7);
                    rr(cv, 30, 64, 66, 78, 7);
                    break;
                case 2: // kertas: telapak terbuka
                    rr(cv, 27, 46, 77, 92, 14);
                    float[] top = {22, 10, 6, 16};
                    for (int i = 0; i < 4; i++) rr(cv, 27 + i * 12.8f, top[i], 38 + i * 12.8f, 56, 5.5f);
                    rot(cv, -38, 24, 66, 10, 52, 30, 84, 6);
                    break;
                default: // batu: kepalan
                    rr(cv, 24, 38, 78, 92, 20);
                    for (int i = 0; i < 4; i++) {
                        float cx = 33 + i * 13f;
                        cv.drawCircle(cx, 44, 8.5f, f);
                        cv.drawCircle(cx, 44, 8.5f, st);
                    }
                    rr(cv, 30, 60, 70, 76, 8);
            }
            cv.restore();
        }
    }

    // ------------------------------------------------------------------ ledakan partikel

    static final class BurstView extends View {
        private final List<float[]> ps = new ArrayList<>(); // x, y, vx, vy, life, color
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random r = new Random();
        private long last;

        BurstView(Context c) { super(c); setClickable(false); }

        void burst(float x, float y, int color, int n) {
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                float sp = 2f + r.nextFloat() * 7f;
                int col = i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? color : 0xFFFFD54A;
                ps.add(new float[]{x, y, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp - 2f, 1f, col});
            }
            last = System.nanoTime();
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            if (ps.isEmpty()) return;
            long now = System.nanoTime();
            float dt = Math.min(2f, (now - last) / 16_000_000f);
            last = now;
            for (int i = ps.size() - 1; i >= 0; i--) {
                float[] q = ps.get(i);
                q[0] += q[2] * dt;
                q[1] += q[3] * dt;
                q[3] += 0.22f * dt;
                q[4] -= 0.016f * dt;
                if (q[4] <= 0) { ps.remove(i); continue; }
                p.setColor((int) q[5]);
                p.setAlpha((int) (255 * Math.max(0, Math.min(1, q[4]))));
                cv.drawCircle(q[0], q[1], 4f + 3f * q[4], p);
            }
            if (!ps.isEmpty()) postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ SUIT

    private HandView myHand, hisHand;
    private LinearLayout handsBox;
    private TextView banner, myPips, hisPips;
    private LinearLayout rpsBtns;
    private BurstView burst;

    private static String pips(int n, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < max; i++) b.append(i < n ? "\u25CF " : "\u25CB ");
        return b.toString().trim();
    }

    private void startRps() {
        round = 0; score = 0; bot = 0;
        infoTv.setText("");
        LinearLayout col = u.vbox();
        LinearLayout sc = u.hbox();
        sc.setGravity(Gravity.CENTER);
        myPips = plain(pips(0, 3), 16, 0xFFFFD54A, true);
        hisPips = plain(pips(0, 3), 16, 0xFF7FD2FF, true);
        TextView me = plain(t("Kamu  ", "You  "), 12, 0xFFFFFFFF, true);
        TextView vs = plain("   VS   ", 12, 0x99FFFFFF, true);
        TextView hm = plain(t("  Aku", "  Me"), 12, 0xFFFFFFFF, true);
        sc.addView(me); sc.addView(myPips); sc.addView(vs); sc.addView(hisPips); sc.addView(hm);
        col.addView(sc, new LinearLayout.LayoutParams(-1, u.dp(26)));

        FrameLayout arena = new FrameLayout(c);
        LinearLayout hands = u.hbox();
        hands.setGravity(Gravity.CENTER);
        myHand = new HandView(c);
        myHand.set(0, 0xFFFFD58A, 0xFF3A2410, false);
        hisHand = new HandView(c);
        hisHand.set(0, 0xFF9FD8FF, 0xFF10304A, true);
        hands.addView(myHand, new LinearLayout.LayoutParams(0, -1, 1f));
        hands.addView(hisHand, new LinearLayout.LayoutParams(0, -1, 1f));
        handsBox = hands;
        LayoutParams hlp = new LayoutParams(-1, -1);
        hlp.topMargin = u.dp(36);
        arena.addView(hands, hlp);
        banner = plain("", 22, 0xFFFFFFFF, true);
        banner.setGravity(Gravity.CENTER);
        banner.setShadowLayer(8f, 0, 2f, 0xFF000000);
        arena.addView(banner, new LayoutParams(-2, u.dp(36), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        burst = new BurstView(c);
        arena.addView(burst, new LayoutParams(-1, -1));
        col.addView(arena, new LinearLayout.LayoutParams(-1, 0, 1f));

        rpsBtns = u.hbox();
        String[] nm = {t("Batu", "Rock"), t("Gunting", "Scissors"), t("Kertas", "Paper")};
        for (int i = 0; i < 3; i++) {
            final int pick = i;
            LinearLayout b = u.vbox();
            b.setGravity(Gravity.CENTER);
            b.setPadding(u.dp(4), u.dp(4), u.dp(4), u.dp(4));
            b.setBackground(u.rr(0x33FFFFFF, 16));
            HandView h = new HandView(c);
            h.set(i, 0xFFFFD58A, 0xFF3A2410, false);
            b.addView(h, new LinearLayout.LayoutParams(u.dp(46), u.dp(46)));
            TextView l = plain(nm[i], 11, 0xFFFFFFFF, true);
            l.setGravity(Gravity.CENTER);
            b.addView(l);
            u.press(b);
            b.setOnClickListener(v -> rpsPick(pick));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, u.dp(76), 1f);
            lp.setMargins(u.dp(5), 0, u.dp(5), 0);
            rpsBtns.addView(b, lp);
        }
        col.addView(rpsBtns, new LinearLayout.LayoutParams(-1, -2));
        stage.addView(col, new LayoutParams(-1, -1));
        say("Suit! Siapa duluan menang 3 ronde. Pilih tanganmu!", "Rock paper scissors! First to win 3 rounds. Pick your hand!",
                "A-ayo suit\u2026 siapa duluan menang tiga ronde.", "L-let's play\u2026 first to win three rounds.", "senang");
    }

    private void rpsPick(final int me) {
        if (locked || kind != RPS) return;
        locked = true;
        tick.run();
        final int his = rnd.nextInt(3);
        round++;
        banner.setText("");
        myHand.setShape(0);
        hisHand.setShape(0);
        ch.emote("berpikir");
        final float amp = u.dp(16);
        anim(0f, 1f, 1000, a -> {
            float p = (float) a.getAnimatedValue();
            float dy = (float) Math.sin(p * Math.PI * 6) * amp;
            myHand.setTranslationY(dy);
            hisHand.setTranslationY(dy);
            myHand.setRotation(-dy * 0.4f);
            hisHand.setRotation(dy * 0.4f);
            int n = p < 0.33f ? 1 : p < 0.66f ? 2 : 3;
            String txt = String.valueOf(n);
            if (!txt.contentEquals(banner.getText())) {
                banner.setText(txt);
                banner.setScaleX(1.4f);
                banner.setScaleY(1.4f);
                banner.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
                snd("mg_count");
            }
        }, () -> rpsReveal(me, his));
    }

    private void rpsReveal(int me, int his) {
        myHand.setTranslationY(0); hisHand.setTranslationY(0);
        myHand.setRotation(0); hisHand.setRotation(0);
        myHand.setShape(me);
        hisHand.setShape(his);
        for (HandView h : new HandView[]{myHand, hisHand}) {
            h.setScaleX(0.6f);
            h.setScaleY(0.6f);
            h.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new OvershootInterpolator(2.6f)).start();
        }
        String txt;
        int col;
        if (me == his) {
            txt = t("SERI", "DRAW");
            col = 0xFFFFFFFF;
            snd("mg_go");
            ch.emote("kaget");
            say("Seri! Kita kompak banget.", "Draw! We're in sync.", "S-seri\u2026", "I-it's a draw\u2026", null);
        } else if ((me + 1) % 3 == his) {
            score++;
            txt = t("KAMU MENANG!", "YOU WIN!");
            col = 0xFFFFD54A;
            snd("mg_ok");
            ch.emote(nv() ? "malu" : "sedih");
            say("Yah, kamu menang ronde ini! Hmph.", "Aw, you won this round! Hmph.", "K-kamu hebat\u2026", "Y-you're good\u2026", null);
            burst.burst(myHand.getX() + myHand.getWidth() / 2f, handsBox.getTop() + myHand.getY() + myHand.getHeight() / 2f, 0xFFFFA14E, 26);
        } else {
            bot++;
            txt = t("AKU MENANG!", "I WIN!");
            col = 0xFF7FD2FF;
            snd("mg_bad");
            ch.emote("senang");
            say("Yey, aku menang ronde ini! Hehe.", "Yay, I won this round! Hehe.", "A-aku menang\u2026 maaf.", "I-I won\u2026 sorry.", null);
            burst.burst(hisHand.getX() + hisHand.getWidth() / 2f, handsBox.getTop() + hisHand.getY() + hisHand.getHeight() / 2f, 0xFF7FD2FF, 26);
        }
        banner.setTextColor(col);
        banner.setText(txt);
        banner.setScaleX(0.4f);
        banner.setScaleY(0.4f);
        banner.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new OvershootInterpolator(3f)).start();
        myPips.setText(pips(score, 3));
        hisPips.setText(pips(bot, 3));
        if (score >= 3 || bot >= 3) {
            later(1500, () -> rpsEnd(score >= 3));
        } else {
            later(1300, () -> { banner.setText(""); locked = false; });
        }
    }

    private void rpsEnd(boolean won) {
        if (won) s.puti("mg_rps_win", s.geti("mg_rps_win", 0) + 1);
        Bond.addMain(s, won ? 3 : 2);
        int stars = won ? (bot == 0 ? 3 : 2) : 1;
        result(won ? t("Kamu menang!", "You win!") : t("Aku yang menang!", "I win!"), score + " - " + bot, stars,
                won ? t("Hebat! Mau rematch?", "Great! Want a rematch?") : t("Ayo balas dendam?", "Want revenge?"), RPS,
                won ? "kaget" : "senang");
    }

    // ------------------------------------------------------------------ TEBAK GAME

    static final class PixelIconView extends View {
        private Bitmap src, small;
        private int n = 8, lastN = -1;
        private float ring;
        private int ringColor = 0xFF4FE3E0;
        private final Paint pix = new Paint(), ringP = new Paint(Paint.ANTI_ALIAS_FLAG), frame = new Paint(Paint.ANTI_ALIAS_FLAG);

        PixelIconView(Context c) {
            super(c);
            pix.setFilterBitmap(false);
            ringP.setStyle(Paint.Style.STROKE);
            ringP.setStrokeCap(Paint.Cap.ROUND);
            frame.setColor(0x33FFFFFF);
        }

        void setIcon(Drawable d) {
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            d.setBounds(0, 0, 96, 96);
            d.draw(cv);
            src = b;
            lastN = -1;
            n = 8;
            invalidate();
        }

        void setLevel(int px) {
            n = Math.max(2, Math.min(96, px));
            invalidate();
        }

        void setRing(float p, int color) { ring = p; ringColor = color; invalidate(); }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float pad = Math.min(w, h) * 0.1f;
            RectF r = new RectF(pad, pad, w - pad, h - pad);
            cv.drawRoundRect(r, w * 0.12f, w * 0.12f, frame);
            if (src != null) {
                if (small == null || lastN != n) {
                    small = Bitmap.createScaledBitmap(src, n, n, true);
                    lastN = n;
                }
                float in = Math.min(w, h) * 0.2f;
                cv.drawBitmap(small, null, new RectF(in, in, w - in, h - in), pix);
            }
            ringP.setStrokeWidth(Math.max(4f, w * 0.035f));
            ringP.setColor(0x22FFFFFF);
            cv.drawRoundRect(r, w * 0.12f, w * 0.12f, ringP);
            ringP.setColor(ringColor);
            Path path = new Path();
            path.addRoundRect(r, w * 0.12f, w * 0.12f, Path.Direction.CW);
            android.graphics.PathMeasure pm = new android.graphics.PathMeasure(path, false);
            Path seg = new Path();
            pm.getSegment(0, pm.getLength() * Math.max(0f, Math.min(1f, ring)), seg, true);
            cv.drawPath(seg, ringP);
        }
    }

    private PixelIconView pixel;
    private LinearLayout optBox;
    private final List<TextView> optViews = new ArrayList<>();
    private int iconPts;

    private void startIcon() {
        List<GameInfo> gs = new ArrayList<>();
        for (GameInfo g : games) if (g.icon != null) gs.add(g);
        if (gs.size() < 3) {
            say("Aku butuh minimal 3 game di rakmu. Tambah game dulu ya!", "I need at least 3 games on your shelf. Add some first!",
                    "A-aku butuh minimal tiga game di rakmu\u2026", "I-I need at least three games on your shelf\u2026", "sedih");
            TextView msg = plain(t("Tambah game ke rak dulu, lalu kembali ke sini.", "Add games to your shelf first, then come back."), 14, 0xFFFFFFFF, true);
            msg.setGravity(Gravity.CENTER);
            stage.addView(msg, new LayoutParams(-1, -1));
            return;
        }
        round = 0; score = 0; iconPts = 0;
        say("Tebak game dari ikonnya! Makin lama makin jelas, tapi poinnya makin kecil.", "Guess the game from its icon! It gets clearer over time, but the points shrink.",
                "A-ayo tebak game dari ikon\u2026 makin lama makin jelas.", "L-let's guess the game from the icon\u2026 it gets clearer.", "berpikir");
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout box = new FrameLayout(c);
        pixel = new PixelIconView(c);
        box.addView(pixel, new LayoutParams(-1, -1));
        burst = new BurstView(c);
        box.addView(burst, new LayoutParams(-1, -1));
        row.addView(box, new LinearLayout.LayoutParams(u.dp(150), u.dp(150)));
        optBox = u.vbox();
        optBox.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, -1, 1f);
        olp.leftMargin = u.dp(10);
        row.addView(optBox, olp);
        stage.addView(row, new LayoutParams(-1, -1));
        later(500, this::nextIcon);
    }

    private void nextIcon() {
        locked = false;
        List<GameInfo> gs = new ArrayList<>();
        for (GameInfo g : games) if (g.icon != null) gs.add(g);
        Collections.shuffle(gs, rnd);
        int n = Math.min(4, gs.size());
        List<GameInfo> pk = new ArrayList<>(gs.subList(0, n));
        GameInfo ok = pk.get(rnd.nextInt(n));
        opts = new ArrayList<>();
        for (GameInfo g : pk) opts.add(g.label);
        answer = pk.indexOf(ok);
        round++;
        infoTv.setText(t("Ronde ", "Round ") + round + "/5   \u00B7   " + t("Skor ", "Score ") + iconPts);
        pixel.setIcon(ok.icon);
        pixel.setScaleX(0.85f);
        pixel.setScaleY(0.85f);
        pixel.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(new OvershootInterpolator(2f)).start();
        optBox.removeAllViews();
        optViews.clear();
        int rows = (n + 1) / 2;
        for (int r = 0; r < rows; r++) {
            LinearLayout line = u.hbox();
            for (int k = 0; k < 2; k++) {
                int idx = r * 2 + k;
                if (idx >= n) { line.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f)); continue; }
                final int pick = idx;
                TextView b = button(opts.get(idx), 0x33FFFFFF, 0xFFFFFFFF, 12);
                b.setOnClickListener(v -> iconAnswer(pick));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, u.dp(54), 1f);
                lp.setMargins(u.dp(4), u.dp(4), u.dp(4), u.dp(4));
                line.addView(b, lp);
                optViews.add(b);
                b.setAlpha(0f);
                b.animate().alpha(1f).setStartDelay(60L * idx).setDuration(200).start();
            }
            optBox.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
        final long total = 9000;
        timer = anim(0f, 1f, total, a -> {
            float p = (float) a.getAnimatedValue();
            pixel.setLevel(5 + (int) (p * p * 40));
            pixel.setRing(1f - p, p < 0.6f ? 0xFF4FE3E0 : p < 0.85f ? 0xFFFFC857 : 0xFFFF6B6B);
        }, () -> { if (!locked) iconAnswer(-1); });
    }

    private float iconProgress() {
        return timer == null ? 1f : (float) timer.getAnimatedFraction();
    }

    private void iconAnswer(int pick) {
        if (locked) return;
        locked = true;
        float p = iconProgress();
        if (timer != null) { timer.cancel(); run.remove(timer); timer = null; }
        pixel.setLevel(96);
        pixel.setRing(0f, 0xFF4FE3E0);
        boolean ok = pick == answer;
        for (int i = 0; i < optViews.size(); i++) {
            TextView b = optViews.get(i);
            if (i == answer) b.setBackground(u.rr(0xFF2ECC71, 14));
            else if (i == pick) b.setBackground(u.rr(0xFFE5484D, 14));
            else b.setAlpha(0.45f);
        }
        snd(ok ? "mg_ok" : "mg_bad");
        if (ok) {
            score++;
            iconPts += 10 + Math.round((1f - p) * 10f);
            ch.emote("kaget");
            say("Benar! Hebat banget!", "Correct! Amazing!", "B-benar\u2026 hebat.", "C-correct\u2026 nice.", null);
            float[] xy = centerIn(pixel);
            burst.burst(pixel.getWidth() / 2f, pixel.getHeight() / 2f, 0xFF4FE3E0, 36);
            pixel.animate().scaleX(1.18f).scaleY(1.18f).setDuration(160).withEndAction(() ->
                    pixel.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new OvershootInterpolator(3f)).start()).start();
        } else {
            ch.emote(nv() ? "sedih" : "senang");
            say(pick < 0 ? "Waktu habis! Itu " + opts.get(answer) + "." : "Bukan! Itu " + opts.get(answer) + ".",
                    pick < 0 ? "Time's up! That was " + opts.get(answer) + "." : "Nope! That was " + opts.get(answer) + ".",
                    "S-salah\u2026 itu " + opts.get(answer) + ".", "W-wrong\u2026 that was " + opts.get(answer) + ".", null);
            pixel.animate().translationX(u.dp(10)).setDuration(60).withEndAction(() ->
                    pixel.animate().translationX(-u.dp(10)).setDuration(90).withEndAction(() ->
                            pixel.animate().translationX(0).setDuration(60).start()).start()).start();
        }
        infoTv.setText(t("Ronde ", "Round ") + round + "/5   \u00B7   " + t("Skor ", "Score ") + iconPts);
        if (round >= 5) later(1400, this::iconEnd);
        else later(1300, this::nextIcon);
    }

    private float[] centerIn(View v) { return new float[]{v.getWidth() / 2f, v.getHeight() / 2f}; }

    private void iconEnd() {
        int best = s.geti("mg_icon_best", 0);
        boolean rec = score > best;
        if (rec) s.puti("mg_icon_best", score);
        Bond.addMain(s, 2 + score / 2);
        int stars = score >= 5 ? 3 : score >= 3 ? 2 : score >= 1 ? 1 : 0;
        result(t("Selesai!", "Done!"), score + "/5", stars,
                (rec ? t("Rekor baru! ", "New record! ") : "") + t("Poin: ", "Points: ") + iconPts, ICON, score >= 4 ? "kaget" : "senang");
    }

    // ------------------------------------------------------------------ KUIS AQXO

    private View timerFill;
    private TextView qText, streakTv;
    private LinearLayout ansBox;
    private final List<TextView> ansViews = new ArrayList<>();

    private void startQuiz() {
        round = 0; score = 0; streak = 0; bestStreak = 0;
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < Minigames.QZ.length; i++) idx.add(i);
        Collections.shuffle(idx, rnd);
        for (int i = 0; i < 6; i++) qpick[i] = idx.get(i);
        say("Kuis AQXO! Enam soal, 15 detik tiap soal. Siap?", "AQXO quiz! Six questions, 15 seconds each. Ready?",
                "A-ayo kuis AQXO\u2026 enam soal.", "L-let's do the AQXO quiz\u2026 six questions.", "senang");
        LinearLayout col = u.vbox();
        LinearLayout head = u.hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        streakTv = plain("", 12, 0xFFFFC857, true);
        head.addView(streakTv);
        col.addView(head, new LinearLayout.LayoutParams(-1, u.dp(22)));
        FrameLayout card = new FrameLayout(c);
        card.setBackground(u.rr(0x26FFFFFF, 16));
        card.setPadding(u.dp(14), u.dp(10), u.dp(14), u.dp(14));
        qText = plain("", 17, 0xFFFFFFFF, true);
        qText.setLineSpacing(0f, 1.1f);
        card.addView(qText, new LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        FrameLayout track = new FrameLayout(c);
        track.setBackground(u.rr(0x33FFFFFF, 3));
        timerFill = new View(c);
        timerFill.setBackground(u.rr(0xFFB07CFF, 3));
        track.addView(timerFill, new LayoutParams(-1, -1));
        card.addView(track, new LayoutParams(-1, u.dp(6), Gravity.BOTTOM));
        col.addView(card, new LinearLayout.LayoutParams(-1, 0, 1f));
        ansBox = u.vbox();
        col.addView(ansBox, u.lpm(-1, -2, 0, 8, 0, 0));
        stage.addView(col, new LayoutParams(-1, -1));
        later(500, this::nextQuiz);
    }

    private void nextQuiz() {
        locked = false;
        String[] q = Minigames.QZ[qpick[round]];
        round++;
        infoTv.setText(t("Soal ", "Question ") + round + "/6");
        streakTv.setText(streak >= 2 ? "\uD83D\uDD25 " + t("Beruntun x", "Streak x") + streak : "");
        qText.setText(t(q[0], q[1]));
        order = new ArrayList<>();
        order.add(0); order.add(1); order.add(2);
        Collections.shuffle(order, rnd);
        answer = order.indexOf(0);
        ansBox.removeAllViews();
        ansViews.clear();
        String[] L = {"A", "B", "C"};
        for (int i = 0; i < 3; i++) {
            final int pick = i;
            int o = order.get(i);
            TextView b = button(L[i] + "   " + t(q[2 + o * 2], q[3 + o * 2]), 0x33FFFFFF, 0xFFFFFFFF, 13);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            b.setOnClickListener(v -> quizAnswer(pick));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, u.dp(40));
            lp.bottomMargin = u.dp(6);
            ansBox.addView(b, lp);
            ansViews.add(b);
            b.setAlpha(0f);
            b.setTranslationX(u.dp(40));
            b.animate().alpha(1f).translationX(0).setStartDelay(80L * i).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
        }
        qText.setAlpha(0f);
        qText.animate().alpha(1f).setDuration(240).start();
        timerFill.setPivotX(0f);
        timerFill.setScaleX(1f);
        timer = anim(0f, 1f, 15000, a -> {
            float p = (float) a.getAnimatedValue();
            timerFill.setScaleX(1f - p);
            timerFill.setBackground(u.rr(p < 0.6f ? 0xFFB07CFF : p < 0.85f ? 0xFFFFC857 : 0xFFFF6B6B, 3));
        }, () -> { if (!locked) quizAnswer(-1); });
    }

    private void quizAnswer(int pick) {
        if (locked) return;
        locked = true;
        if (timer != null) { timer.cancel(); run.remove(timer); timer = null; }
        boolean ok = pick == answer;
        for (int i = 0; i < ansViews.size(); i++) {
            TextView b = ansViews.get(i);
            if (i == answer) b.setBackground(u.rr(0xFF2ECC71, 14));
            else if (i == pick) b.setBackground(u.rr(0xFFE5484D, 14));
            else b.setAlpha(0.45f);
        }
        snd(ok ? "mg_ok" : "mg_bad");
        if (ok) {
            score++;
            streak++;
            bestStreak = Math.max(bestStreak, streak);
            ch.emote("senang");
            if (streak >= 3) say("Beruntun " + streak + "! Kamu jago!", "Streak of " + streak + "! You're good!", "B-beruntun " + streak + "\u2026 hebat.", "A streak of " + streak + "\u2026 amazing.", null);
            else say("Benar!", "Correct!", "B-benar\u2026", "C-correct\u2026", null);
            ansViews.get(answer).animate().scaleX(1.04f).scaleY(1.04f).setDuration(140).withEndAction(() ->
                    ansViews.get(answer).animate().scaleX(1f).scaleY(1f).setDuration(220).start()).start();
        } else {
            streak = 0;
            ch.emote(nv() ? "sedih" : "berpikir");
            String[] q = Minigames.QZ[qpick[round - 1]];
            say(pick < 0 ? "Waktu habis! Jawabannya " + q[2] + "." : "Belum tepat! Jawabannya " + q[2] + ".",
                    pick < 0 ? "Time's up! The answer is " + q[3] + "." : "Not quite! The answer is " + q[3] + ".",
                    "S-salah\u2026 jawabannya " + q[2] + ".", "W-wrong\u2026 the answer is " + q[3] + ".", null);
            if (pick >= 0) {
                final TextView w = ansViews.get(pick);
                w.animate().translationX(u.dp(8)).setDuration(60).withEndAction(() ->
                        w.animate().translationX(-u.dp(8)).setDuration(90).withEndAction(() ->
                                w.animate().translationX(0).setDuration(60).start()).start()).start();
            }
        }
        streakTv.setText(streak >= 2 ? "\uD83D\uDD25 " + t("Beruntun x", "Streak x") + streak : "");
        if (round >= 6) later(1500, this::quizEnd);
        else later(1500, this::nextQuiz);
    }

    private void quizEnd() {
        int best = s.geti("mg_quiz_best", 0);
        boolean rec = score > best;
        if (rec) s.puti("mg_quiz_best", score);
        Bond.addMain(s, 2 + score / 2);
        int stars = score >= 5 ? 3 : score >= 3 ? 2 : score >= 1 ? 1 : 0;
        result(t("Selesai!", "Done!"), score + "/6", stars,
                (rec ? t("Rekor baru! ", "New record! ") : "") + t("Beruntun terbaik x", "Best streak x") + bestStreak, QUIZ, score >= 5 ? "kaget" : "senang");
    }

    // ------------------------------------------------------------------ layar hasil

    private FrameLayout resultLayer;

    private void removeResult() {
        if (resultLayer != null) { removeView(resultLayer); resultLayer = null; }
    }

    private void result(String head, String big, int stars, String note, int again, String emo) {
        locked = true;
        removeResult();
        resultLayer = new FrameLayout(c);
        resultLayer.setBackgroundColor(0xCC000000);
        resultLayer.setClickable(true);
        LinearLayout card = u.vbox();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(u.dp(26), u.dp(16), u.dp(26), u.dp(16));
        card.setMinimumWidth(u.dp(300));
        GradientDrawable g = u.rr(0xF2181A28, 22);
        g.setStroke(u.dp(2), 0x55FFFFFF);
        card.setBackground(g);
        card.addView(plain(head, 18, 0xFFFFFFFF, true));
        TextView bg2 = plain(big, 40, 0xFFFFD54A, true);
        bg2.setGravity(Gravity.CENTER);
        card.addView(bg2, u.lpm(-2, -2, 0, 2, 0, 2));
        LinearLayout st = u.hbox();
        for (int i = 0; i < 3; i++) {
            TextView star = plain("\u2605", 30, i < stars ? 0xFFFFD54A : 0x44FFFFFF, false);
            star.setScaleX(0f);
            star.setScaleY(0f);
            star.animate().scaleX(1f).scaleY(1f).setStartDelay(250L + 220L * i).setDuration(360).setInterpolator(new OvershootInterpolator(3.5f)).start();
            if (i < stars) later(250L + 220L * i, () -> snd("mg_star"));
            st.addView(star, u.lpm(-2, -2, 3, 0, 3, 0));
        }
        card.addView(st);
        TextView nt = plain(note, 12, 0xCCFFFFFF, false);
        nt.setGravity(Gravity.CENTER);
        card.addView(nt, u.lpm(-2, -2, 0, 4, 0, 0));
        TextView bd = plain(t("Kedekatan dengan ", "Closeness with ") + Persona.name(s) + t(" bertambah", " grew"), 10, 0x99FFFFFF, false);
        card.addView(bd, u.lpm(-2, -2, 0, 2, 0, 10));
        LinearLayout btns = u.hbox();
        TextView again1 = button(t("Main lagi", "Play again"), u.accent, 0xFF05060A, 13);
        again1.setOnClickListener(v -> { tick.run(); go(again); });
        TextView menu1 = button(t("Menu", "Menu"), 0x33FFFFFF, 0xFFFFFFFF, 13);
        menu1.setOnClickListener(v -> { tick.run(); go(MENU); });
        btns.addView(again1, u.lpm(0, -2, 0, 0, 8, 0));
        ((LinearLayout.LayoutParams) again1.getLayoutParams()).weight = 1f;
        btns.addView(menu1, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        resultLayer.addView(card, new LayoutParams(-2, -2, Gravity.CENTER));
        addView(resultLayer, new LayoutParams(-1, -1));
        card.setScaleX(0.7f);
        card.setScaleY(0.7f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320).setInterpolator(new OvershootInterpolator(2.2f)).start();
        snd(stars >= 2 ? "mg_win" : "mg_lose");
        ch.emote(emo);
        if (stars >= 2) say("Seru banget! Main lagi yuk.", "That was so fun! Let's play again.", "S-seru sekali\u2026 main lagi?", "T-that was fun\u2026 play again?", null);
        else say("Tidak apa-apa, coba lagi!", "It's okay, try again!", "N-nanti kita coba lagi\u2026", "W-we'll try again later\u2026", null);
    }
}
