package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Desain baru (v2): bilah menu di atas, beranda dengan korsel game, pustaka, Studio kustom,
 * latar/banner yang bisa diganti, dan karakter pendamping.
 */
final class HomeV2 extends FrameLayout implements Shell {
    interface Host {
        List<GameInfo> games();
        List<GameInfo> others();
        Drawable cover(GameInfo g);
        Drawable banner(GameInfo g);
        void launch(GameInfo g);
        void gameMenu(GameInfo g);
        View page(int oldTab);   // 1 statistik, 2 fokus
        View advanced();         // pengaturan lama (tema, LED, font, jam, intro)
        void settings();
        void quick();
        Set<String> favs();
        void toggleFav(String pkg);
        void tick();
        void random();
        boolean dnd();
        void setDnd(boolean on);
        boolean policyOk();
        void pick(int kind);
        void removeImage(int kind);
        void rebuild();
        boolean mediaGranted();
        void askMedia();
        String[] themeNames();
        int[] themeColors();
        int themeIndex();
        void setTheme(int i);
        int[] accents();
        void setAccent(int c);
        void assistant();
        void miru();
        void addApps();
        void pickFolder();
        void tool(int kind);
    }

    static int PAGE = 0;
    static boolean greeted = false;
    private static final String[] NAMES = {"Beranda", "Pustaka", "Statistik", "Fokus", "Studio", "Album"};
    private static final String[] ICONS = {"⌂", "▦", "▲", "◎", "✦", "▣"};
    private static final String[] LETTERS = {"B", "P", "S", "F", "T", "A"};
    static final int[] BADGE = {0xFFFF4D6D, 0xFF3DA9FF, 0xFF2ED47A, 0xFFFFC145, 0xFF9B6BFF, 0xFF1FD1C1};
    static final int[][] WALLS = {
            {0xFF12081F, 0xFF3B1450, 0xFF8A2F52},
            {0xFF04101F, 0xFF0A3558, 0xFF0F6B8A},
            {0xFF05140E, 0xFF0E3B2A, 0xFF2A7A4B},
            {0xFF05060C, 0xFF151A3A, 0xFF2B2F6B},
            {0xFF0A0510, 0xFF4A0A2E, 0xFFB8153F},
            {0xFF0B0C10, 0xFF191B22, 0xFF2A2D38}};

    private final Ui u;
    private final Store store;
    private final Host host;
    private final FrameLayout wallBox;
    private final ImageView bgImg;
    private final View shade;
    private final LinearLayout content;
    private final LinearLayout topBar;
    private final FrameLayout stage;
    private int sel = 0;
    private int libFilter = 0;
    private String query = "";
    private GameInfo curGame;
    private android.animation.ObjectAnimator kb;
    private final android.os.Handler hd = new android.os.Handler();
    private final Random rnd = new Random();

    // karakter
    private Avatar chv;
    private TextView bubble;
    private final Runnable hideBubble = () -> {
        if (bubble != null) bubble.animate().alpha(0f).setDuration(220).withEndAction(() -> bubble.setVisibility(View.GONE)).start();
        if (chv != null) chv.setTalking(false);
    };
    private final Runnable autoTalk = new Runnable() {
        @Override public void run() {
            int t = store.geti("charTalk", 1);
            if (chv != null && chv.view().isAttachedToWindow() && t > 0) say(null);
            hd.postDelayed(this, t == 2 ? 12000 + rnd.nextInt(8000) : 28000 + rnd.nextInt(20000));
        }
    };

    HomeV2(Context c, Ui ui, Store store, Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        setBackgroundColor(ui.bg);

        wallBox = new FrameLayout(c);
        addView(wallBox, new LayoutParams(-1, -1));
        bgImg = new ImageView(c);
        bgImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgImg.setAlpha(0f);
        addView(bgImg, new LayoutParams(-1, -1));
        shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{(ui.bg & 0xFFFFFF) | 0x55000000, (ui.bg & 0xFFFFFF) | 0x99000000, (ui.bg & 0xFFFFFF) | 0xE6000000}));
        addView(shade, new LayoutParams(-1, -1));

        content = ui.vbox();
        addView(content, new LayoutParams(-1, -1));
        topBar = ui.hbox();
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(topBar, ui.lp(-1, -2, 0f));
        stage = new FrameLayout(c);
        content.addView(stage, ui.lp(-1, 0, 1f));
        applyWall();
        buildTop();
        applyKenBurns();
        show(PAGE);
    }

    /** jarak aman (poni, tombol sistem) ditambah ruang untuk bingkai LED */
    public void setInsets(int l, int t, int r, int b) {
        int m = u.dp(12);
        content.setPadding(l + m, t + u.dp(8), r + m, b + u.dp(6));
    }

    // ---------------------------------------------------------------- latar dan banner

    private void applyWall() {
        wallBox.removeAllViews();
        int m = store.geti("v2wall", 0);
        File wf = store.img("wall.jpg");
        if (m == 1) {
            int[] w = WALLS[Math.max(0, Math.min(WALLS.length - 1, store.geti("wallPreset", 0)))];
            View v = new View(getContext());
            v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, w));
            wallBox.addView(v, new LayoutParams(-1, -1));
        } else if (m == 2) {
            wallBox.addView(new AuroraView(getContext(), u.bg, u.accent, blend(u.accent, 0xFF3A7BFF)), new LayoutParams(-1, -1));
        } else if (m == 3 && wf.exists()) {
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(BitmapFactory.decodeFile(wf.getAbsolutePath()));
            wallBox.addView(iv, new LayoutParams(-1, -1));
            View dim = new View(getContext());
            dim.setBackgroundColor(((store.dim() * 255 / 100) << 24));
            wallBox.addView(dim, new LayoutParams(-1, -1));
        } else if (m == 4 && store.img("wallv.mp4").exists()) {
            wallBox.addView(new VideoWallView(getContext(), store.img("wallv.mp4")), new LayoutParams(-1, -1));
            View dim = new View(getContext());
            dim.setBackgroundColor(((store.dim() * 255 / 100) << 24));
            wallBox.addView(dim, new LayoutParams(-1, -1));
        }
    }

    private static int blend(int a, int b) {
        return 0xFF000000 | ((((a >> 16) & 255) + ((b >> 16) & 255)) / 2 << 16)
                | ((((a >> 8) & 255) + ((b >> 8) & 255)) / 2 << 8) | (((a & 255) + (b & 255)) / 2);
    }

    private void applyKenBurns() {
        if (kb != null) kb.cancel();
        bgImg.setScaleX(1.1f);
        bgImg.setScaleY(1.1f);
        if (!store.getb("kenburns", true)) return;
        kb = android.animation.ObjectAnimator.ofPropertyValuesHolder(bgImg,
                android.animation.PropertyValuesHolder.ofFloat("scaleX", 1.1f, 1.22f),
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 1.1f, 1.22f));
        kb.setDuration(14000);
        kb.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        kb.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        kb.start();
    }

    private void setBackdrop(GameInfo g) {
        curGame = g;
        int mode = store.geti("bnMode", 1);
        float a = store.geti("bnDim", 55) / 100f;
        if (!store.glass()) a *= 0.7f;
        if (mode == 0 || (mode == 1 && g == null)) {
            bgImg.animate().alpha(0f).setDuration(250).start();
            return;
        }
        Drawable d = null;
        boolean sharp = false;
        if (mode == 2) {
            File f = store.img("banner_g.jpg");
            if (f.exists()) {
                d = new BitmapDrawable(getResources(), BitmapFactory.decodeFile(f.getAbsolutePath()));
                sharp = true;
            }
        } else {
            d = host.banner(g);
            if (d != null) sharp = true;
            else d = host.cover(g);
        }
        if (d == null) {
            bgImg.animate().alpha(0f).setDuration(250).start();
            return;
        }
        if (Build.VERSION.SDK_INT >= 31) {
            bgImg.setRenderEffect(sharp ? null
                    : android.graphics.RenderEffect.createBlurEffect(48f, 48f, android.graphics.Shader.TileMode.CLAMP));
        }
        bgImg.setImageDrawable(d);
        bgImg.setAlpha(0f);
        bgImg.animate().alpha(a).setDuration(420).start();
    }

    /** dipanggil dari Studio: segarkan latar, banner, bilah atas */
    public void look() {
        applyWall();
        applyKenBurns();
        buildTop();
        setBackdrop(curGame != null ? curGame : (ordered().isEmpty() ? null : ordered().get(Math.min(sel, ordered().size() - 1))));
    }

    // ---------------------------------------------------------------- bilah atas

    private void buildTop() {
        topBar.removeAllViews();
        TextView logo = u.tv("QXO", 14, u.accent, true);
        logo.setLetterSpacing(0.2f);
        topBar.addView(logo, u.lpm(-2, -2, 2, 0, 12, 0));
        HorizontalScrollView hs = new HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = u.hbox();
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(tabs);
        int iconStyle = store.geti("navIcon", 0);
        int labelStyle = store.geti("navLabel", 0);
        int shape = store.geti("navShape", 0);
        for (int i = 0; i < NAMES.length; i++) {
            final int k = i;
            boolean on = i == PAGE;
            LinearLayout t = u.hbox();
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(u.dp(10), u.dp(6), u.dp(10), u.dp(6));
            if (on && shape == 0) t.setBackground(u.rr((u.accent & 0xFFFFFF) | 0x33000000, 16));
            if (iconStyle != 3 && labelStyle != 2) {
                View ic = navIcon(i, on, iconStyle);
                t.addView(ic, u.lpm(-2, -2, 0, 0, labelStyle == 0 ? 6 : 0, 0));
            }
            if (labelStyle != 1 || iconStyle == 3) {
                t.addView(u.tv(NAMES[i], 12, on ? u.text : u.muted, true));
            }
            if (on && shape == 1) {
                View bar = new View(getContext());
                bar.setBackground(u.rr(u.accent, 2));
                LinearLayout wrap = u.vbox();
                wrap.addView(t);
                wrap.addView(bar, u.lpm(-1, u.dp(3), 10, 0, 10, 0));
                wrap.setOnClickListener(v -> go(k));
                u.press(wrap);
                tabs.addView(wrap, u.lpm(-2, -2, 0, 0, 2, 0));
                continue;
            }
            if (on && shape == 2) {
                LinearLayout wrap = u.vbox();
                wrap.setGravity(Gravity.CENTER_HORIZONTAL);
                wrap.addView(t);
                View dot = new View(getContext());
                dot.setBackground(u.rr(u.accent, 4));
                wrap.addView(dot, u.lpm(u.dp(6), u.dp(6), 0, 0, 0, 0));
                wrap.setOnClickListener(v -> go(k));
                u.press(wrap);
                tabs.addView(wrap, u.lpm(-2, -2, 0, 0, 2, 0));
                continue;
            }
            t.setOnClickListener(v -> go(k));
            u.press(t);
            tabs.addView(t, u.lpm(-2, -2, 0, 0, 2, 0));
        }
        topBar.addView(hs, u.lp(0, -2, 1f));
        TextClock tc = new TextClock(getContext());
        tc.setFormat24Hour("HH:mm");
        tc.setFormat12Hour("HH:mm");
        tc.setTextSize(15);
        tc.setTextColor(u.text);
        tc.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        topBar.addView(tc, u.lpm(-2, -2, 8, 0, 8, 0));
        topBar.addView(u.tv(batteryText(), 12, u.muted, true), u.lpm(-2, -2, 0, 0, 8, 0));
        topBar.addView(topBtn("☰", host::quick));
        topBar.addView(topBtn("⚙", host::settings));
    }

    private View navIcon(int i, boolean on, int style) {
        if (style == 1) {
            TextView b = u.tv(ICONS[i], 12, 0xFF05060A, true);
            b.setGravity(Gravity.CENTER);
            b.setBackground(u.rr(BADGE[i], 12));
            b.setLayoutParams(new LinearLayout.LayoutParams(u.dp(24), u.dp(24)));
            b.setAlpha(on ? 1f : 0.75f);
            return b;
        }
        if (style == 2) {
            TextView b = u.tv(LETTERS[i], 13, on ? u.accent : u.muted, true);
            b.setGravity(Gravity.CENTER);
            return b;
        }
        TextView b = u.tv(ICONS[i], 16, on ? u.accent : u.muted, true);
        if (on) {
            b.setScaleX(0.6f);
            b.setScaleY(0.6f);
            b.animate().scaleX(1.1f).scaleY(1.1f).setDuration(380).setInterpolator(new OvershootInterpolator(3f)).start();
        }
        return b;
    }

    private View topBtn(String g, final Runnable r) {
        TextView t = u.tv(g, 17, u.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(u.dp(10), u.dp(4), u.dp(10), u.dp(4));
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        return u.press(t);
    }

    private void go(int k) {
        if (k == PAGE) return;
        host.tick();
        show(k);
    }

    public void show(int p) {
        PAGE = p;
        buildTop();
        stage.removeAllViews();
        chv = null;
        bubble = null;
        hd.removeCallbacks(autoTalk);
        View v;
        switch (p) {
            case 0: v = home(); break;
            case 1: v = library(); break;
            case 2: v = host.page(1); break;
            case 3: v = host.page(2); break;
            case 5:
                setBackdrop(curGame);
                v = new AlbumPage(getContext(), u, new AlbumPage.Host() {
                    public boolean granted() { return host.mediaGranted(); }
                    public void ask() { host.askMedia(); }
                });
                break;
            default:
                setBackdrop(curGame);
                v = new StudioPage(getContext(), u, store, studioHost());
                break;
        }
        stage.addView(v, new LayoutParams(-1, -1));
        v.setAlpha(0f);
        v.setTranslationY(u.dp(10));
        v.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
    }

    public void reload() { show(PAGE); }

    public boolean back() { return false; }

    @Override
    protected void onDetachedFromWindow() {
        hd.removeCallbacksAndMessages(null);
        if (kb != null) kb.cancel();
        super.onDetachedFromWindow();
    }

    // ---------------------------------------------------------------- Studio host

    private StudioPage.Host studioHost() {
        return new StudioPage.Host() {
            public void look() { HomeV2.this.look(); }
            public void relayout() { show(0); }
            public void rebuild() { host.rebuild(); }
            public void pick(int k) { host.pick(k); }
            public void removeImage(int k) { host.removeImage(k); }
            public boolean hasImage(int k) {
                return store.img(k == 0 ? "wall.jpg" : k == 1 ? "banner_g.jpg" : k == 3 ? "wallv.mp4" : "char.png").exists();
            }
            public View advanced() { return host.advanced(); }
            public void say(String s) { toastSay(s); }
            public String[] themeNames() { return host.themeNames(); }
            public int[] themeColors() { return host.themeColors(); }
            public int themeIndex() { return host.themeIndex(); }
            public void setTheme(int i) { host.setTheme(i); }
            public int[] accents() { return host.accents(); }
            public void setAccent(int c) { host.setAccent(c); }
            public void charChanged() { }
        };
    }

    private void toastSay(String s) {
        android.widget.Toast.makeText(getContext(), s != null ? s : phrase(), android.widget.Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- beranda

    private List<GameInfo> ordered() {
        List<GameInfo> l = new ArrayList<>(host.games());
        Collections.sort(l, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        return l;
    }

    private Drawable cardBg(boolean on) {
        GradientDrawable g = u.rr(u.panel, store.geti("cardRound", 14));
        g.setStroke(u.dp(on ? 3 : 1), on ? u.accent : 0x33FFFFFF);
        return g;
    }

    /** cincin pilihan tipis yang mengikuti bentuk ikon, tanpa bingkai tebal */
    private Drawable ring(boolean on, float radDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x00000000);
        g.setCornerRadius(u.dp(radDp));
        if (on) g.setStroke(u.dp(2), u.accent);
        return g;
    }

    private void roundClip(View v, final float radDp) {
        final float rad = u.dp(radDp);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View vw, android.graphics.Outline o) {
                o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
            }
        });
        v.setClipToOutline(true);
    }

    private View home() {
        final List<GameInfo> list = ordered();
        if (sel >= list.size()) sel = 0;
        final int mode = store.screenMode();
        LinearLayout col = u.vbox();
        col.setPadding(0, u.dp(4), 0, 0);

        if (list.isEmpty()) {
            col.setGravity(Gravity.CENTER_VERTICAL);
            col.addView(u.tv("Rak masih kosong", 24, u.text, true));
            col.addView(u.tv("Buka Pustaka untuk memilih game dari aplikasi yang terpasang.", 13, u.muted, false), u.lpm(-2, -2, 0, 4, 0, 14));
            TextView b = u.button("Buka Pustaka", true);
            b.setOnClickListener(v -> go(1));
            col.addView(b);
            setBackdrop(null);
            return col;
        }

        // badan: [karakter] [isi] [karakter]
        LinearLayout body = u.hbox();
        boolean charOn = false; // karakter permanen dihapus: Miru muncul sebagai bubble
        int side = store.geti("charSide", 1);
        View charCol = charOn ? characterColumn() : null;
        if (charCol != null && side == 0) body.addView(charCol, u.lp(-2, -1, 0f));
        LinearLayout main = mode == 1 ? handheld(list) : carousel(list, mode);
        body.addView(main, u.lp(0, -1, 1f));
        if (charCol != null && side == 1) body.addView(charCol, u.lp(-2, -1, 0f));
        col.addView(body, u.lp(-1, 0, 1f));
        if (charOn && !greeted) {
            greeted = true;
            hd.postDelayed(() -> say(greeting()), 900);
        }
        if (charOn) hd.postDelayed(autoTalk, 20000);
        return col;
    }

    private LinearLayout carousel(final List<GameInfo> list, final int mode) {
        LinearLayout body = u.hbox();
        LinearLayout left = u.vbox();
        final HorizontalScrollView hs = new HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setClipChildren(false);
        hs.setFillViewport(true);
        final LinearLayout strip = u.hbox();
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setClipChildren(false);
        strip.setPadding(u.dp(30), 0, u.dp(30), 0);
        hs.addView(strip, new FrameLayout.LayoutParams(-2, -1));
        final TextView title = u.tv("", 22, u.text, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        final TextView sub = u.tv("", 11, u.muted, false);
        final TextView favBtn = u.button("", false);
        favBtn.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        final View[] cards = new View[list.size()];
        final Runnable apply = new Runnable() {
            @Override public void run() {
                GameInfo g = list.get(sel);
                title.setText(g.label);
                title.setAlpha(0f);
                title.setTranslationY(u.dp(8));
                title.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(new DecelerateInterpolator()).start();
                long lt = store.lastPlayed(g.pkg);
                sub.setText((lt > 0 ? "Terakhir " + Fmt.ago(lt) : "Belum pernah dimainkan") + "  ·  dibuka " + store.launchCount(g.pkg) + "x");
                favBtn.setText(host.favs().contains(g.pkg) ? "★" : "☆");
                for (int i = 0; i < cards.length; i++) {
                    boolean on = i == sel;
                    cards[i].animate().scaleX(on ? 1.1f : 0.9f).scaleY(on ? 1.1f : 0.9f).alpha(on ? 1f : 0.65f)
                            .translationY(on ? -u.dp(3) : 0f).setDuration(320).setInterpolator(new OvershootInterpolator(1.6f)).start();
                    ((FrameLayout) cards[i]).setForeground(ring(on, store.geti("cardRound", 14)));
                }
                setBackdrop(g);
            }
        };
        selectScroll = k -> {
            if (k < 0 || k >= cards.length) return;
            sel = k;
            host.tick();
            apply.run();
            hs.smoothScrollTo(Math.max(0, cards[k].getLeft() - (hs.getWidth() - cards[k].getWidth()) / 2), 0);
        };
        final int style = store.geti("cardStyle", 0);
        final float rad = store.geti("cardRound", 14);
        for (int i = 0; i < list.size(); i++) {
            final int k = i;
            final GameInfo g = list.get(i);
            FrameLayout cd = new FrameLayout(getContext());
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(host.cover(g));
            cd.setBackground(u.rr(0xFF0B0C12, rad));
            cd.addView(iv, new LayoutParams(-1, -1));
            roundClip(cd, rad);
            cd.setOnClickListener(v -> {
                if (sel == k) { host.launch(g); return; }
                selectScroll.accept(k);
            });
            cd.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
            cd.setAlpha(0f);
            cd.setTranslationX(u.dp(40));
            cards[i] = cd;
            strip.addView(cd, u.lpm(u.dp(80), u.dp(108), 0, 0, 12, 0));
        }
        hs.post(() -> {
            int h = hs.getHeight();
            if (h <= 0) return;
            float k = store.geti("cardSize", 100) / 100f;
            int ch = (int) (h / 1.3f * k);
            int cw = (int) (ch * (style == 0 ? 0.74f : style == 1 ? 1f : 1.55f));
            for (int i = 0; i < cards.length; i++) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cards[i].getLayoutParams();
                lp.width = cw;
                lp.height = ch;
                cards[i].setLayoutParams(lp);
                cards[i].setPivotX(cw / 2f);
                cards[i].setPivotY(ch / 2f);
                cards[i].animate().alpha(i == sel ? 1f : 0.65f).translationX(0f).setStartDelay(40L * i)
                        .setDuration(380).setInterpolator(new DecelerateInterpolator()).start();
            }
            hs.scrollTo(Math.max(0, sel * (cw + u.dp(12)) - (hs.getWidth() - cw) / 2), 0);
        });
        hs.getViewTreeObserver().addOnScrollChangedListener(() -> bgImg.setTranslationX(-hs.getScrollX() * 0.08f));
        left.addView(hs, u.lp(-1, 0, 1f));

        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = u.vbox();
        tx.addView(title);
        tx.addView(sub);
        row.addView(tx, u.lp(0, -2, 1f));
        favBtn.setOnClickListener(v -> { host.toggleFav(list.get(sel).pkg); apply.run(); });
        TextView rnd2 = u.button("⚄", false);
        rnd2.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
        rnd2.setOnClickListener(v -> host.random());
        TextView play = u.button("▶  Main", true);
        play.setPadding(u.dp(20), u.dp(8), u.dp(20), u.dp(8));
        play.setOnClickListener(v -> host.launch(list.get(sel)));
        row.addView(rnd2, u.lpm(-2, -2, 0, 0, 8, 0));
        row.addView(favBtn, u.lpm(-2, -2, 0, 0, 8, 0));
        row.addView(play);
        left.addView(row, u.lpm(-1, -2, 6, 2, 0, 2));
        if (mode == 2) {
            left.addView(u.tv("◀ ▶ pilih     A  main     X  menu     Y  acak", 10, u.muted, false), u.lpm(-2, -2, 6, 2, 0, 0));
        }
        body.addView(left, u.lp(0, -1, 1f));
        if (mode == 0) {
            LinearLayout side = u.vbox();
            side.setPadding(u.dp(8), u.dp(2), 0, 0);
            side.addView(infoCard(), u.lpm(-1, -2, 0, 0, 0, 8));
            side.addView(dndCard(), u.lpm(-1, -2, 0, 0, 0, 0));
            body.addView(side, u.lp(u.dp(150), -1, 0f));
        }
        apply.run();
        return body;
    }

    private LinearLayout glassCard() {
        LinearLayout c = u.vbox();
        c.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(10));
        GradientDrawable g = u.rr(store.glass() ? ((u.panel & 0xFFFFFF) | 0x99000000) : u.panel, 16);
        g.setStroke(u.dp(1), 0x26FFFFFF);
        c.setBackground(g);
        return c;
    }

    private View infoCard() {
        LinearLayout c = glassCard();
        c.addView(u.tv("PERANGKAT", 10, u.muted, true));
        c.addView(u.tv("Baterai  " + batteryText(), 13, u.text, true), u.lpm(-2, -2, 0, 4, 0, 0));
        try {
            android.os.StatFs sf = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            long free = sf.getAvailableBytes();
            long tot = sf.getTotalBytes();
            c.addView(u.tv("Kosong  " + String.format(java.util.Locale.US, "%.1f", free / 1073741824.0) + " GB", 12, u.text, false), u.lpm(-2, -2, 0, 2, 0, 6));
            android.widget.ProgressBar pb = new android.widget.ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(1000);
            pb.setProgress((int) (1000L * (tot - free) / Math.max(1, tot)));
            pb.getProgressDrawable().setColorFilter(u.accent, android.graphics.PorterDuff.Mode.SRC_IN);
            c.addView(pb, u.lp(-1, u.dp(6), 0f));
        } catch (Exception ignored) {
        }
        return c;
    }

    private View dndCard() {
        LinearLayout c = glassCard();
        c.addView(u.tv("PINTASAN", 10, u.muted, true));
        c.addView(u.toggleCompact("Jangan ganggu", host.dnd(), b -> host.setDnd(b)), u.lpm(-1, -2, 0, 6, 0, 6));
        if (!host.policyOk()) c.addView(u.tv("Izin belum aktif", 10, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 6));
        TextView rb = u.button("⚄  Acak game", false);
        rb.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(8));
        rb.setOnClickListener(v -> host.random());
        c.addView(rb, u.lp(-1, -2, 0f));
        return c;
    }

    // ---- Handheld: judul besar, tombol Mulai, sampul melayang
    private LinearLayout handheld(final List<GameInfo> list) {
        final GameInfo g = list.get(sel);
        setBackdrop(g);
        LinearLayout col = u.vbox();
        LinearLayout body = u.hbox();
        body.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = u.vbox();
        tx.setGravity(Gravity.CENTER_VERTICAL);
        tx.setPadding(u.dp(6), 0, 0, 0);
        tx.addView(u.tv("SEDANG DIPILIH", 10, u.accent, true));
        TextView t = u.tv(g.label, 30, u.text, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(t, u.lpm(-2, -2, 0, 2, 0, 2));
        long lt = store.lastPlayed(g.pkg);
        tx.addView(u.tv((lt > 0 ? "Terakhir " + Fmt.ago(lt) : "Belum pernah dimainkan") + "  ·  dibuka " + store.launchCount(g.pkg) + "x", 12, u.muted, false), u.lpm(-2, -2, 0, 0, 0, 12));
        LinearLayout br = u.hbox();
        TextView go = u.button("▶   MULAI", true);
        go.setTextSize(16);
        go.setPadding(u.dp(30), u.dp(11), u.dp(30), u.dp(11));
        go.setOnClickListener(v -> host.launch(g));
        br.addView(go, u.lpm(-2, -2, 0, 0, 10, 0));
        TextView nx = u.button("Game lain ›", false);
        nx.setOnClickListener(v -> { sel = (sel + 1) % list.size(); host.tick(); show(0); });
        br.addView(nx);
        tx.addView(br);
        body.addView(tx, u.lp(0, -2, 1f));

        final ImageView big = new ImageView(getContext());
        big.setScaleType(ImageView.ScaleType.CENTER_CROP);
        big.setImageDrawable(host.cover(g));
        roundClip(big, store.geti("cardRound", 14) + 8);
        big.setElevation(u.dp(10));
        int sz = u.dp(Math.round(130 * store.geti("cardSize", 100) / 100f));
        body.addView(big, u.lpm(sz, sz, 10, 0, 14, 0));
        android.animation.ObjectAnimator bob = android.animation.ObjectAnimator.ofFloat(big, "translationY", -u.dp(5), u.dp(5));
        bob.setDuration(2400);
        bob.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        bob.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        bob.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        bob.start();
        big.setOnClickListener(v -> host.launch(g));
        big.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        col.addView(body, u.lp(-1, 0, 1f));

        LinearLayout mini = u.hbox();
        mini.setGravity(Gravity.CENTER_VERTICAL);
        int n = Math.min(10, list.size());
        for (int i = 0; i < n; i++) {
            final int k = i;
            ImageView iv = new ImageView(getContext());
            iv.setImageDrawable(host.cover(list.get(i)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(u.rr(0xFF0B0C12, 10));
            roundClip(iv, 10);
            iv.setForeground(ring(i == sel, 10));
            iv.setScaleX(i == sel ? 1.12f : 0.92f);
            iv.setScaleY(i == sel ? 1.12f : 0.92f);
            iv.setAlpha(i == sel ? 1f : 0.65f);
            iv.setOnClickListener(v -> { sel = k; host.tick(); show(0); });
            mini.addView(iv, u.lpm(u.dp(36), u.dp(36), 0, 0, 8, 0));
        }
        HorizontalScrollView mh = new HorizontalScrollView(getContext());
        mh.setHorizontalScrollBarEnabled(false);
        mh.addView(mini);
        col.addView(mh, u.lpm(-1, -2, 6, 0, 0, 2));
        return col;
    }

    private java.util.function.IntConsumer selectScroll;

    /** tombol arah dan gamepad dari Activity; true bila dipakai */
    public boolean key(int code) {
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_R1) { go((PAGE + 1) % NAMES.length); return true; }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_L1) { go((PAGE + NAMES.length - 1) % NAMES.length); return true; }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_B && PAGE != 0) { go(0); return true; }
        if (PAGE != 0) return false;
        List<GameInfo> list = ordered();
        if (list.isEmpty()) return false;
        int mode = store.screenMode();
        if (code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (mode == 1) { sel = (sel + 1) % list.size(); host.tick(); show(0); }
            else if (selectScroll != null) selectScroll.accept(Math.min(list.size() - 1, sel + 1));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
            if (mode == 1) { sel = (sel - 1 + list.size()) % list.size(); host.tick(); show(0); }
            else if (selectScroll != null) selectScroll.accept(Math.max(0, sel - 1));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_A || code == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                || code == android.view.KeyEvent.KEYCODE_ENTER) {
            host.launch(list.get(Math.min(sel, list.size() - 1)));
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_Y) { host.random(); return true; }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_X) { host.quick(); return true; }
        return false;
    }

    /** pilih game acak lalu tampilkan di beranda */
    public void focusRandom(GameInfo g) {
        List<GameInfo> l = ordered();
        int k = l.indexOf(g);
        if (k < 0) return;
        sel = k;
        if (PAGE != 0 || store.screenMode() == 1) { show(0); return; }
        if (selectScroll != null) selectScroll.accept(k);
    }

    // ---------------------------------------------------------------- karakter

    private View characterColumn() {
        int kind = store.geti("charKind", 0);
        LinearLayout col = u.vbox();
        col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int size = u.dp(Math.round(96 * store.geti("charSize", 100) / 100f));
        bubble = u.tv("", 12, u.text, true);
        bubble.setMaxWidth(u.dp(150));
        bubble.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        GradientDrawable bg = u.rr((u.panel & 0xFFFFFF) | 0xEE000000, 14);
        bg.setStroke(u.dp(1), u.accent);
        bubble.setBackground(bg);
        bubble.setVisibility(View.GONE);
        col.addView(bubble, u.lpm(-2, -2, 0, 0, 0, 4));
        chv = AvatarFactory.make(getContext(), store, u.accent);
        chv.setOnTapListener(() -> { host.tick(); host.miru(); });
        chv.setOnLongListener(() -> { host.tick(); host.assistant(); });
        int[] csz = chv.size(size);
        col.addView(chv.view(), new LinearLayout.LayoutParams(csz[0], csz[1]));
        col.setPadding(u.dp(4), 0, u.dp(4), 0);
        return col;
    }

    private String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String g = h < 11 ? "Selamat pagi!" : h < 15 ? "Selamat siang!" : h < 18 ? "Selamat sore!" : "Selamat malam!";
        List<GameInfo> l = ordered();
        String nm = store.gets("charName", "Nova");
        if (!l.isEmpty() && store.lastPlayed(l.get(0).pkg) > 0) return g + " Aku " + nm + ". Lanjut main " + l.get(0).label + "?";
        return g + " Aku " + nm + ". Pilih game dulu yuk.";
    }

    private String phrase() {
        List<String> m = new ArrayList<>();
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi != null) {
            int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            int pct = lv * 100 / Math.max(1, sc);
            if (lv >= 0 && pct <= 20 && !chg) { m.add("Baterai tinggal " + pct + "%. Colok dulu ya."); m.add("Baterai " + pct + "%, jangan sampai mati di tengah game."); }
            if (chg) m.add("Lagi mengisi daya. Santai dulu.");
        }
        List<GameInfo> l = ordered();
        if (!l.isEmpty()) {
            long lt = store.lastPlayed(l.get(0).pkg);
            if (lt > 0) m.add("Terakhir kamu main " + l.get(0).label + " " + Fmt.ago(lt) + ".");
            m.add("Ada " + l.size() + " game di rakmu.");
        }
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (h >= 23 || h < 4) m.add("Sudah larut. Jangan lupa istirahat.");
        m.add("Tekan lama kartu game untuk ganti sampul dan banner.");
        m.add("Buka Studio untuk ganti latar, ikon, dan karakter.");
        m.add("Mau aku pilihkan game? Tekan tombol dadu.");
        m.add("Istirahat sebentar ya, mata juga perlu rehat.");
        m.add("Halo! Aku " + store.gets("charName", "Nova") + ".");
        return m.get(rnd.nextInt(m.size()));
    }

    void say(String msg) {
        if (bubble == null || chv == null) return;
        String s = msg != null ? msg : phrase();
        bubble.setText(s);
        String em = EmotionEngine.fromText(s);
        if (em != null) chv.emote(em);
        bubble.setVisibility(View.VISIBLE);
        bubble.setAlpha(0f);
        bubble.setScaleX(0.8f);
        bubble.setScaleY(0.8f);
        bubble.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(new OvershootInterpolator(2f)).start();
        chv.setTalking(true);
        chv.bounce();
        hd.removeCallbacks(hideBubble);
        hd.postDelayed(hideBubble, 4200);
    }

    // ---------------------------------------------------------------- pustaka

    private View library() {
        setBackdrop(curGame);
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(2), u.dp(2), u.dp(2), 0);
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final String[] fl = {"Game", "Favorit", "Semua aplikasi"};
        final LinearLayout chips = u.hbox();
        final LinearLayout grid = u.vbox();
        grid.setPadding(0, u.dp(4), 0, u.dp(10));
        final int cols = Math.max(4, (getResources().getDisplayMetrics().widthPixels - u.dp(70)) / u.dp(88));
        final Runnable[] fill = new Runnable[1];
        final Runnable[] paintChips = new Runnable[1];
        paintChips[0] = () -> {
            chips.removeAllViews();
            for (int i = 0; i < fl.length; i++) {
                final int k = i;
                TextView t = u.tv(fl[i], 12, i == libFilter ? 0xFF05060A : u.text, true);
                t.setPadding(u.dp(14), u.dp(7), u.dp(14), u.dp(7));
                GradientDrawable g = u.rr(i == libFilter ? u.accent : u.panel, 16);
                if (i != libFilter) g.setStroke(u.dp(1), 0x26FFFFFF);
                t.setBackground(g);
                t.setOnClickListener(v -> { libFilter = k; host.tick(); paintChips[0].run(); fill[0].run(); });
                u.press(t);
                chips.addView(t, u.lpm(-2, -2, 0, 0, 8, 0));
            }
        };
        fill[0] = () -> {
            grid.removeAllViews();
            Set<String> fv = host.favs();
            List<GameInfo> src = new ArrayList<>();
            if (libFilter == 2) { src.addAll(host.games()); src.addAll(host.others()); }
            else if (libFilter == 1) { for (GameInfo g : host.games()) if (fv.contains(g.pkg)) src.add(g); }
            else src.addAll(host.games());
            String q = query.trim().toLowerCase();
            int shape = store.shape();
            int isz = Math.round(56 * store.iconScale() / 100f);
            int n = 0;
            LinearLayout rowL = null;
            for (final GameInfo g : src) {
                if (!q.isEmpty() && !g.label.toLowerCase().contains(q)) continue;
                if (n % cols == 0) {
                    rowL = u.hbox();
                    grid.addView(rowL, u.lpm(-1, -2, 0, 0, 0, 4));
                }
                LinearLayout cell = u.vbox();
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(u.dp(4), u.dp(4), u.dp(4), u.dp(4));
                ImageView iv = new ImageView(getContext());
                iv.setImageDrawable(host.cover(g));
                iv.setBackground(u.rr(0xFF0B0C12, 12));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                final float rad = u.dp(isz) * (shape == 0 ? 0.5f : shape == 1 ? 0.24f : 0.06f);
                iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View vw, android.graphics.Outline o) {
                        o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), rad);
                    }
                });
                iv.setClipToOutline(true);
                cell.addView(iv, new LinearLayout.LayoutParams(u.dp(isz), u.dp(isz)));
                TextView nm = u.tv(g.label, 10, u.text, false);
                nm.setSingleLine(true);
                nm.setEllipsize(TextUtils.TruncateAt.END);
                nm.setGravity(Gravity.CENTER);
                cell.addView(nm, u.lpm(u.dp(76), -2, 0, 4, 0, 0));
                cell.setOnClickListener(v -> host.launch(g));
                cell.setOnLongClickListener(v -> { host.tick(); host.gameMenu(g); return true; });
                u.press(cell);
                cell.setAlpha(0f);
                cell.animate().alpha(1f).setStartDelay(Math.min(400, 18L * n++)).setDuration(220).start();
                rowL.addView(cell, new LinearLayout.LayoutParams(u.dp(84), -2));
            }
        };
        paintChips[0].run();
        bar.addView(chips, u.lp(0, -2, 1f));
        EditText et = new EditText(getContext());
        et.setHint("Cari");
        et.setHintTextColor(u.muted);
        et.setTextColor(u.text);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setText(query);
        et.setPadding(u.dp(14), u.dp(6), u.dp(14), u.dp(6));
        et.setBackground(u.rr(u.panel, 16));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { query = e.toString(); fill[0].run(); }
        });
        bar.addView(et, new LinearLayout.LayoutParams(u.dp(150), -2));
        col.addView(bar, u.lpm(-1, -2, 0, 0, 0, 6));
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(grid);
        col.addView(sv, u.lp(-1, 0, 1f));
        fill[0].run();
        return col;
    }

    // ---------------------------------------------------------------- util

    private String batteryText() {
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi == null) return "";
        int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
        return lv < 0 ? "" : (lv * 100 / Math.max(1, sc)) + "%" + (chg ? " ⚡" : "");
    }
}
