package app.gamedeck;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Miru muncul dari samping atau bawah, bicara dalam bubble beberapa kalimat, lalu pergi */
final class MiruPopup extends FrameLayout {
    private final Avatar av;
    private final Avatar av2;
    private final boolean duo;
    private final Store store;
    private final int accent;
    private final TextView nameTv;
    private final FrameLayout bubbleWrap;
    private final TextView txt;
    private final Handler hd = new Handler(Looper.getMainLooper());
    private final List<MiruCue.Line> lines = new ArrayList<>();
    private final boolean right, fromBottom;
    private final Runnable onChat, onGone;
    private final int popW, popH;
    private Avatar cur;
    private int idx = -1, shown, pokes;
    private long pokeAt;
    private String full = "";
    private boolean typing, ending, gone, openChat;

    MiruPopup(Context c, Store store, int accent, boolean right, boolean fromBottom, boolean duo, Runnable onChat, Runnable onGone) {
        super(c);
        this.duo = duo;
        this.store = store;
        this.accent = accent;
        this.right = right;
        this.fromBottom = fromBottom;
        this.onChat = onChat;
        this.onGone = onGone;
        final float d = c.getResources().getDisplayMetrics().density;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int sh = Math.min(dm.widthPixels, dm.heightPixels), sw = Math.max(dm.widthPixels, dm.heightPixels);
        setClipChildren(false);

        av = AvatarFactory.make(c, store, accent);
        if (av instanceof PngAvatar) ((PngAvatar) av).autoMood(false);
        int[] sz = av.size((int) (sh * 0.60f / 1.45f * (duo ? 0.82f : 1f)));
        int aw = sz[0], ah = sz[1];
        int bw = Math.min((int) (250 * d), (int) (sw * (duo ? 0.30f : 0.34f)));
        popW = bw + (int) (aw * (duo ? 1.40f : 0.78f));
        popH = ah;

        if (duo) {
            av2 = AvatarFactory.makeOther(c, store);
            LayoutParams blp2 = new LayoutParams(aw, ah, Gravity.BOTTOM | (right ? Gravity.END : Gravity.START));
            blp2.bottomMargin = -(int) (ah * 0.10f);
            if (right) blp2.setMarginEnd((int) (aw * 0.62f)); else blp2.setMarginStart((int) (aw * 0.62f));
            addView(av2.view(), blp2);
        } else av2 = null;
        LayoutParams alp = new LayoutParams(aw, ah, Gravity.BOTTOM | (right ? Gravity.END : Gravity.START));
        alp.bottomMargin = -(int) (ah * 0.10f);
        addView(av.view(), alp);

        bubbleWrap = new FrameLayout(c);
        int fill = 0xF7FFFFFF;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(16 * d);
        bg.setStroke(Math.max(1, (int) d), 0x26000000);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(bg);
        box.setPadding((int) (12 * d), (int) (8 * d), (int) (12 * d), (int) (11 * d));

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView nm = new I18nTextView(c);
        nameTv = nm;
        setName(Persona.name(store), accent);
        nm.setTextColor(0xFF666677);
        nm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        nm.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = new I18nTextView(c);
        x.setText("✕");
        x.setTextColor(0xFF888899);
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        x.setPadding((int) (10 * d), (int) (2 * d), (int) (2 * d), (int) (4 * d));
        x.setOnClickListener(v -> leave(false));
        head.addView(x);
        box.addView(head);

        txt = new I18nTextView(c);
        txt.setTextColor(0xFF1C1C28);
        txt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        txt.setLineSpacing(0, 1.12f);
        txt.setMinHeight((int) (36 * d));
        box.addView(txt, new LinearLayout.LayoutParams(-1, -2));
        box.setOnClickListener(v -> { if (typing) finishTyping(); else next(); });

        int tail = (int) (12 * d);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(bw - (int) (8 * d), -2,
                Gravity.TOP | (right ? Gravity.START : Gravity.END));
        bubbleWrap.addView(box, blp);
        View tv = new View(c);
        GradientDrawable tg = new GradientDrawable();
        tg.setColor(fill);
        tv.setBackground(tg);
        tv.setRotation(45);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(tail, tail, Gravity.TOP | (right ? Gravity.END : Gravity.START));
        tlp.topMargin = (int) (26 * d);
        tlp.setMarginEnd((int) (2 * d));
        tlp.setMarginStart((int) (2 * d));
        bubbleWrap.addView(tv, tlp);
        bubbleWrap.setAlpha(0f);
        LayoutParams wlp = new LayoutParams(bw, -2, Gravity.TOP | (right ? Gravity.START : Gravity.END));
        wlp.topMargin = (int) (ah * 0.12f);
        addView(bubbleWrap, wlp);

        final boolean mainNova = Persona.nova(store);
        av.setOnTapListener(() -> poke(mainNova));
        av.setOnLongListener(() -> leave(true));
        if (av2 != null) {
            av2.setOnTapListener(() -> poke(!mainNova));
            av2.setOnLongListener(() -> leave(true));
        }
    }

    private void setName(String n, int col) {
        SpannableString ns = new SpannableString("● " + n);
        ns.setSpan(new ForegroundColorSpan(col), 0, 1, 0);
        nameTv.setText(ns);
    }

    /** avatar yang sedang bicara pada baris ini; tanpa pembicara = karakter utama */
    private Avatar speaker(MiruCue.Line l) {
        if (!duo || l.who == null) return av;
        boolean novaMain = Persona.nova(store);
        boolean novaSays = l.who.equals("n");
        return novaSays == novaMain ? av : av2;
    }

    private void focus(MiruCue.Line l) {
        if (!duo) return;
        Avatar sp = speaker(l);
        Avatar other = sp == av ? av2 : av;
        sp.view().animate().alpha(1f).setDuration(160).start();
        other.view().animate().alpha(0.82f).setDuration(160).start();
        other.pose("idle");
        boolean novaSays = l.who != null ? l.who.equals("n") : Persona.nova(store);
        setName(novaSays ? "Nova" : Persona.miruName(store), novaSays ? Persona.NOVA_COLOR : accent);
    }

    int width() { return popW; }
    int height() { return popH; }

    void play(List<MiruCue.Line> ls) {
        lines.addAll(ls);
        if (lines.isEmpty()) { finish(); return; }
        speaker(lines.get(0)).pose(lines.get(0).e);
        focus(lines.get(0));
        if (fromBottom) setTranslationY(popH * 1.05f);
        else setTranslationX((right ? 1 : -1) * popW * 1.1f);
        animate().translationX(0).translationY(0).setDuration(fromBottom ? 520 : 460)
                .setInterpolator(fromBottom ? new OvershootInterpolator(0.7f) : new DecelerateInterpolator(1.8f)).start();
        hd.postDelayed(() -> showLine(0), 560);
    }

    private void showLine(int i) {
        if (gone) return;
        hd.removeCallbacksAndMessages(null);
        if (i >= lines.size()) { leave(false); return; }
        idx = i;
        MiruCue.Line l = lines.get(i);
        cur = speaker(l);
        focus(l);
        cur.pose(l.e);
        full = l.who != null ? I18n.trKeep(l.t) : I18n.tr(l.t);
        shown = 0;
        typing = true;
        setTyped(0);
        bubbleWrap.setPivotX(right ? bubbleWrap.getWidth() : 0);
        bubbleWrap.setPivotY(bubbleWrap.getHeight() * 0.3f);
        bubbleWrap.setScaleX(0.88f);
        bubbleWrap.setScaleY(0.88f);
        bubbleWrap.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new OvershootInterpolator(1.4f)).start();
        cur.setTalking(true);
        hd.postDelayed(typeRun, 240);
    }

    private final Runnable typeRun = new Runnable() {
        @Override public void run() {
            shown = Math.min(full.length(), shown + 1);
            setTyped(shown);
            if (shown >= full.length()) { doneTyping(); return; }
            hd.postDelayed(this, 30);
        }
    };

    private void setTyped(int n) {
        SpannableString s = new SpannableString(full);
        if (n < full.length()) s.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), n, full.length(), 0);
        txt.setText(s);
    }

    private void finishTyping() {
        hd.removeCallbacks(typeRun);
        shown = full.length();
        setTyped(shown);
        doneTyping();
    }

    private void doneTyping() {
        typing = false;
        cur.setTalking(false);
        hd.postDelayed(this::next, Math.max(2400, 1500 + 55L * full.length()));
    }

    private void next() {
        if (ending) { leave(false); return; }
        showLine(idx + 1);
    }

    private void poke(boolean novaTapped) {
        if (gone || ending) return;
        long now = System.currentTimeMillis();
        pokes = now - pokeAt < 3000 ? pokes + 1 : 1;
        pokeAt = now;
        Bond.add(store, novaTapped, 1);
        (novaTapped == Persona.nova(store) ? av : (av2 != null ? av2 : av)).bounce();
        if (pokes >= 4) ending = true;
        MiruCue.Line pl = Persona.poke(novaTapped, Math.min(pokes, 4));
        lines.add(idx + 1, duo ? pl : MiruCue.L(pl.t, pl.e));
        showLine(idx + 1);
    }

    private void leave(boolean chat) {
        if (gone) return;
        gone = true;
        openChat = chat;
        hd.removeCallbacksAndMessages(null);
        av.setTalking(false);
        if (av2 != null) av2.setTalking(false);
        bubbleWrap.animate().alpha(0f).setDuration(150).start();
        ViewPropertyEnd();
    }

    private void ViewPropertyEnd() {
        ViewPropertyAnimatorHolder.run(this, fromBottom, right, popW, popH, this::finish);
    }

    private void finish() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        if (onGone != null) onGone.run();
        if (openChat && onChat != null) onChat.run();
    }

    @Override
    protected void onDetachedFromWindow() {
        hd.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    private static final class ViewPropertyAnimatorHolder {
        static void run(View v, boolean bottom, boolean right, int w, int h, Runnable end) {
            android.view.ViewPropertyAnimator a = v.animate().setStartDelay(120).setDuration(380).setInterpolator(new AccelerateInterpolator(1.5f));
            if (bottom) a.translationY(h * 1.05f); else a.translationX((right ? 1 : -1) * w * 1.1f);
            a.withEndAction(end).start();
        }
    }
}
