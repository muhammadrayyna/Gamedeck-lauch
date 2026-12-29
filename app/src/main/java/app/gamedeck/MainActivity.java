package app.gamedeck;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import java.util.Locale;
import android.widget.ProgressBar;
import android.os.BatteryManager;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.os.Build;
import android.content.res.ColorStateList;
import android.view.DisplayCutout;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * Gamedeck: launcher game. Satu Activity, seluruh tampilan dibuat lewat kode
 * supaya proyek tetap kecil dan tanpa dependensi tambahan.
 */
public class MainActivity extends Activity {
    private static final int REQ_COVER = 2001;
    private static final int REQ_WALL = 2002;
    private static final int REQ_BANNER = 2003;
    private static final int REQ_BANNER_G = 2005;
    private static final int REQ_CHAR = 2006;
    private static final int REQ_AVATAR = 2010;
    private static final int REQ_WALLV = 2007;
    private static final int MP = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WC = ViewGroup.LayoutParams.WRAP_CONTENT;
    /** 30 warna aksen: tujuh bawaan lama, lalu 23 warna tambahan (sama dengan warna tema Konsol) */
    private static final int[] ACCENTS = buildAccents();

    private static int[] buildAccents() {
        int[] base = {0xFFFF2D4A, 0xFF2DA8FF, 0xFFF2F2F2, 0xFF9B7BFF, 0xFF2EE6A6, 0xFFFFB020, 0xFFFF5FA2};
        int[] skip = {0, 2, 4, 8, 11, 18, 27};
        int[] out = new int[30];
        int n = 0;
        for (int c : base) out[n++] = c;
        for (int i = 0; i < ConsoleMode.THEME_C.length && n < 30; i++) {
            boolean sk = false;
            for (int k : skip) if (k == i) sk = true;
            if (!sk) out[n++] = ConsoleMode.THEME_C[i];
        }
        return out;
    }
    // aksen, aksen 2, latar, panel, teks, teks redup
    private static final int[][] THEMES = {
            {0xFFFF2D4A, 0xFFFF7A5B, 0xFF05060A, 0xFF12131A, 0xFFF2F3F7, 0xFF8A8F9E},
            {0xFF2DA8FF, 0xFF6BE7FF, 0xFF04070D, 0xFF0F141D, 0xFFF2F6FA, 0xFF8794A8},
            {0xFFF2F2F2, 0xFF9AA0A6, 0xFF000000, 0xFF121212, 0xFFFFFFFF, 0xFF8A8A8A},
            {0xFF9B7BFF, 0xFFFF5FD2, 0xFF07050E, 0xFF15111F, 0xFFF4F0FF, 0xFF9088A8},
            {0xFF2EE6A6, 0xFF2DC8FF, 0xFF030908, 0xFF0D1614, 0xFFEFFAF6, 0xFF7F9A92},
            {0xFFFFB020, 0xFFFF5A3D, 0xFF080602, 0xFF17120A, 0xFFFFF6E6, 0xFFA39274}
    };
    private static final String[] THEME_NAMES = {"AQXO Merah", "AQXO Biru", "Mono", "Violet", "Mint", "Amber"};
    private static final String[] FX_NAMES = {"Mati", "Gelombang", "Piksel", "Hujan", "Blok", "Glitch", "Grid"};

    private Store store;
    private Sfx sfx;
    private FrameLayout outer, launchLayer;
    private Shell v2;
    private DeskHost.Host deskHost;
    private BackdropView backdrop;
    private WebView fxWeb;
    private boolean fxReady;
    private final StringBuilder fxPending = new StringBuilder();
    private final Map<String, Typeface> faces = new HashMap<>();
    private boolean launching;
    private String pendingBannerPkg;
    private final Map<String, Bitmap> bannerCache = new HashMap<>();
    private float density;
    private int accent, bg, panel, text, muted;

    private LinearLayout root, navBar, navWrap;
    private android.animation.ObjectAnimator scrollAnim;
    private final android.os.Handler uiH = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable bdRun = () -> updateBackdropNow();
    private FrameLayout content;
    private int tab = 0;

    private GameRepo.Result data = new GameRepo.Result();
    private String filter = "all";
    private String query = "";
    private final Map<String, Drawable> covers = new HashMap<>();
    private String pendingCoverPkg;

    // tab Rak
    private EditText searchBox;
    private LinearLayout chipsRow, recentWrap;
    private LinearLayout grid;
    private TextView emptyText;
    private List<GameInfo> shown = new ArrayList<>();
    private Set<String> favCache = new HashSet<>();

    // tampilan PS5
    private LinearLayout psRow;
    private HorizontalScrollView psScroll;
    private TextView psTitle, psSub;
    private final List<FrameLayout> psCards = new ArrayList<>();
    private final Map<String, Integer> domCache = new HashMap<>();
    private final Map<String, Bitmap> blurCache = new HashMap<>();
    private GameInfo psCurrent;
    private LinearLayout psRow2;
    private LinearLayout gamesWrap;
    private ScrollView accScroll;
    private HorizontalScrollView chipsHs;
    private GestureDetector swipe;
    private boolean psDragging;
    private boolean rowTouch;
    private float rowDownX;
    private int rowStepped;
    private int psLastX = -1;
    private int slideX, slideY;
    private String prevTabKey = "all";
    private int insL, insT, insR, insB;
    private final Runnable snapper = new Runnable() {
        @Override
        public void run() {
            if (psScroll == null) return;
            int x = psScroll.getScrollX();
            if (x == psLastX) {
                psLastX = -1;
                psDragging = false;
                scrollToSel(true);
            } else {
                psLastX = x;
                psScroll.postDelayed(this, 70);
            }
        }
    };
    private FrameLayout featured;
    private final Map<String, Bitmap> thumbs = new HashMap<>();

    // tab Statistik
    private LinearLayout statsCol;

    // ------------------------------------------------------------ siklus hidup

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashLog();
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams wl = getWindow().getAttributes();
            wl.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(wl);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        store = new Store(this);
        sfx = new Sfx(this, store);
        density = getResources().getDisplayMetrics().density;
        applyTheme();
        buildUi();
        popHd.postDelayed(this::showLastCrash, 1500);
        if (savedInstanceState == null) playSplash();
        else {
            DesktopV3.bootReady();
            // activity dibuat ulang (misalnya setelah game berat ditutup): kembalikan Konsol bila sebelumnya terbuka
            if (store.geti("startMode", 0) == 1 && store.setupDone() && !NameGate.get(store).isEmpty()) {
                outer.post(() -> showConsole(true, true));
            }
        }
        if (!store.setupDone()) outer.postDelayed(this::showWizard, introRaw(true) != 0 ? 6800 : 200);
        else if (NameGate.get(store).isEmpty()) outer.postDelayed(this::showNameGate, 1800);
    }

    private Ui newUi() {
        return new Ui(this, accent, bg, panel, text, muted);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 77 && v2 != null) v2.reload();
    }

    private boolean overlayOpen() {
        for (int i = 0; i < outer.getChildCount(); i++) {
            View c = outer.getChildAt(i);
            if (c instanceof SettingsPanel || c instanceof QuickMenu || c instanceof SetupWizard) return true;
        }
        return false;
    }

    private void playRandomV2() {
        if (data.games.isEmpty()) {
            toast("Rak masih kosong.");
            return;
        }
        GameInfo g = data.games.get(new Random().nextInt(data.games.size()));
        sfx.play("ok");
        if (v2 != null) v2.focusRandom(g);
        toast("Acak: " + g.label);
    }

    private void scheduleReminder(int minutes, final String text) {
        final String t = text == null || text.trim().isEmpty() ? "Waktunya!" : text.trim();
        final String who = NameGate.get(store);
        popHd.postDelayed(() -> {
            if (brain == null) return;
            brain.addUrgent(MiruCue.of(MiruCue.L(I18n.t("Pengingat") + (who.isEmpty() ? "" : I18n.t(" untuk ") + who) + ":", "kaget"), MiruCue.L(t, "senang")));
        }, minutes * 60000L);
    }

    private void showNameGate() {
        for (int i = 0; i < outer.getChildCount(); i++) if (outer.getChildAt(i) instanceof NameGate) return;
        outer.addView(new NameGate(this, newUi(), store, false, n -> toast("Halo, " + n + "!")), new FrameLayout.LayoutParams(MP, MP));
    }

    private void showWizard() {
        SetupWizard w = new SetupWizard(this, newUi(), store, sfx, () -> {
            rebuildTheme();
            if (store.geti("startMode", 0) == 1) { store.putb("conOpen", true); autoConsoleDone = false; outer.post(this::maybeAutoConsole); }
        });
        outer.addView(w, new FrameLayout.LayoutParams(MP, MP));
    }

    private SettingsPanel.Host settingsHost() {
        return new SettingsPanel.Host() {
            public void restartWizard() { store.setSetupDone(false); showWizard(); }
            public void changed() { if (v2 != null) v2.reload(); }
            public void rebuild() { rebuildTheme(); }
            public void openStudio() { if (v2 != null) v2.show(4); }
            public void conMode(int m) { setMode(m); }
            public void designChanged() { rebuildTheme(); }
            public void addApps() { pickGamesDialog(); }
            public void tool(int kind) { showTool(kind); }
            public void openMiru() { showMiru(); }
            public void testMiru() { host_popupTest(); }
        };
    }

    private void showSettings() {
        if (v2 instanceof DesktopV3 && ((DesktopV3) v2).openWinSettings()) return;
        SettingsPanel sp = new SettingsPanel(this, newUi(), store, sfx, settingsHost());
        outer.addView(sp, new FrameLayout.LayoutParams(MP, MP));
    }

    private static final int REQ_CON = 9051;
    private String conPkg;
    private int conKind;

    private void conPickMedia(String pkg, int kind) {
        conPkg = pkg;
        conKind = kind;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (kind == 0) {
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        } else {
            i.setType("image/*");
        }
        try { startActivityForResult(i, REQ_CON); } catch (Exception e) { toast("Tidak bisa membuka pemilih berkas."); }
    }

    private Bitmap decodeSampled(Uri uri, int max) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(in, null, o);
        if (in != null) in.close();
        int sm = 1;
        while (o.outWidth / sm > max || o.outHeight / sm > max) sm *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sm;
        in = getContentResolver().openInputStream(uri);
        Bitmap b = BitmapFactory.decodeStream(in, null, o2);
        if (in != null) in.close();
        return b;
    }

    /** menyimpan banner (gambar atau video) atau logo judul kustom milik satu game untuk mode Konsol */
    private void saveConsoleMedia(final Uri uri) {
        final String pkg = conPkg;
        final int kind = conKind;
        if (pkg == null) return;
        new Thread(() -> {
            boolean ok = false;
            try {
                String mt = getContentResolver().getType(uri);
                if (mt == null) mt = "";
                if (kind == 0 && mt.startsWith("video/")) {
                    File out = ConsoleMode.bannerVid(this, pkg);
                    try (InputStream in = getContentResolver().openInputStream(uri); FileOutputStream os = new FileOutputStream(out)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while (in != null && (n = in.read(buf)) > 0) os.write(buf, 0, n);
                    }
                    ConsoleMode.bannerImg(this, pkg).delete();
                    ok = out.length() > 0;
                } else {
                    Bitmap bm = decodeSampled(uri, kind == 0 ? 2000 : 1000);
                    if (bm != null) {
                        File out = kind == 0 ? ConsoleMode.bannerImg(this, pkg) : ConsoleMode.logoFile(this, pkg);
                        try (FileOutputStream os = new FileOutputStream(out)) {
                            bm.compress(kind == 0 ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, 90, os);
                        }
                        if (kind == 0) ConsoleMode.bannerVid(this, pkg).delete();
                        ok = true;
                    }
                }
            } catch (Exception ignored) { }
            final boolean fin = ok;
            runOnUiThread(() -> {
                ConsoleMode c = topConsole();
                if (c != null) c.refresh();
                toast(fin ? "Tersimpan." : "Gagal menyimpan berkas.");
            });
        }).start();
    }

    private static boolean autoConsoleDone;

    /** beralih mode AQXO: 0 Desktop, 1 Konsol. Mode yang tidak aktif tidak dibuat dan tidak berjalan sama sekali. */
    private void setMode(int m) {
        doSetMode(m);
        if (store.introOpen() == 2) return;
        try {
            // video peralihan menutupi layar; mode baru disiapkan di bawahnya
            final FrameLayout[] h = new FrameLayout[1];
            final FrameLayout o = outer;
            h[0] = playIntroVideo(R.raw.mode_switch, 7500, () -> {
                final FrameLayout sp = h[0];
                if (sp != null) sp.animate().alpha(0f).setDuration(380).withEndAction(() -> o.removeView(sp)).start();
            });
            final FrameLayout fl = h[0];
            outer.post(fl::bringToFront);
            outer.postDelayed(fl::bringToFront, 400);
        } catch (Exception ignored) { }
    }

    private void doSetMode(int m) {
        store.puti("startMode", m);
        store.putb("conOpen", m == 1);
        autoConsoleDone = false;
        rebuildTheme();
        if (m == 1) outer.post(() -> showConsole(true, false));
    }

    /** bila "Mode saat dibuka" = Konsol: buka Konsol sekali saat AQXO dimulai, setelah intro selesai */
    private void maybeAutoConsole() {
        boolean resume = store.getb("conOpen", false) && store.getb("con_afterGame", false);
        store.putb("con_afterGame", false);
        if (autoConsoleDone || (store.geti("startMode", 0) != 1 && !resume)) return;
        if (!store.setupDone() || NameGate.get(store).isEmpty()) return;
        autoConsoleDone = true;
        showConsole(true, resume);
    }

    private void showConsole() { showConsole(false, false); }

    private void showConsole(boolean instant, boolean resume) {
        if (deskHost == null) return;
        for (int i = 0; i < outer.getChildCount(); i++) if (outer.getChildAt(i) instanceof ConsoleMode) return;
        outer.addView(new ConsoleMode(this, newUi(), store, deskHost, instant, resume), new FrameLayout.LayoutParams(MP, MP));
    }

    private ConsoleMode findConsole() {
        if (outer == null) return null;
        for (int i = outer.getChildCount() - 1; i >= 0; i--) if (outer.getChildAt(i) instanceof ConsoleMode) return (ConsoleMode) outer.getChildAt(i);
        return null;
    }

    private ConsoleMode topConsole() {
        int n = outer == null ? 0 : outer.getChildCount();
        if (n == 0) return null;
        View t = outer.getChildAt(n - 1);
        return t instanceof ConsoleMode ? (ConsoleMode) t : null;
    }

    private void showMiru() {
        for (int i = 0; i < outer.getChildCount(); i++) if (outer.getChildAt(i) instanceof MiruRoom) return;
        outer.addView(new MiruRoom(this, newUi(), store, new Bot.Host() {
            public List<GameInfo> games() { return data.games; }
            public void launch(GameInfo g) { MainActivity.this.launch(g); }
            public void open(int page) { if (v2 != null) v2.show(page); }
            public void settings() { showSettings(); }
            public void console() { setMode(1); }
            public void conPick(String pkg, int kind) { MainActivity.this.conPickMedia(pkg, kind); }
            public void conClose() { moveTaskToBack(true); }
            public void conMode(int m) { setMode(m); }
            public void conCmd(String c) { ConsoleMode cm = findConsole(); if (cm != null) cm.botCmd(c); }
            public void quick() { showQuickMenu(); }
            public void random() { playRandomV2(); }
            public boolean dnd() { return policyOk() && nm().getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL; }
            public void setDnd(boolean on) {
                if (!policyOk()) {
                    toast("Aktifkan izin Jangan ganggu dulu.");
                    try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); } catch (Exception ignored) { }
                    return;
                }
                nm().setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_NONE : NotificationManager.INTERRUPTION_FILTER_ALL);
            }
            public String[] themeNames() { return THEME_NAMES; }
            public void setTheme(int i) { store.setTheme(i); store.setAccent(THEMES[i][0]); rebuildTheme(); }
            public int[] accents() { return ACCENTS; }
            public void setAccent(int c) { store.setAccent(c); rebuildTheme(); }
            public void rebuild() { rebuildTheme(); }
            public void tick() { sfx.play("tick"); }
            public void popupTest() {
                if (Persona.duo(store) && popTestN++ % 2 == 0) showPopup(Duet.random(new Random()));
                else showPopup(MiruCue.demo(store));
            }
            public void tool(int kind) { showTool(kind); }
            public void addApps() { pickGamesDialog(); }
            public void remind(int minutes, String text) { scheduleReminder(minutes, text); }
            public void smartPanel() { SmartPanelUi.show(MainActivity.this, store); }
        }, () -> sfx.play("tick"), store.geti("osStyle", 0) == 1 && store.design() != 0 && store.geti("startMode", 0) != 1), new FrameLayout.LayoutParams(MP, MP));
    }

    // ---- Miru muncul sebagai bubble
    private MiruCue.Brain brain;
    private int popTestN;

    private void host_popupTest() {
        if (Persona.duo(store) && popTestN++ % 2 == 0) showPopup(Duet.random(new Random()));
        else showPopup(MiruCue.demo(store));
    }
    private MiruPopup popup;
    private final android.os.Handler popHd = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable popTick = new Runnable() {
        @Override public void run() {
            try {
                if (brain != null && popupAllowed() && offerTour()) {
                    // tawaran tur sudah ditampilkan
                } else if (brain != null && popupAllowed()) {
                    List<MiruCue.Line> l = brain.tick(data.games);
                    if (l != null) showPopup(l);
                }
            } catch (Exception ignored) { }
            try { Profiles.evaluate(MainActivity.this, store); } catch (Exception ignored) { }
            try { Cool.refresh(MainActivity.this); } catch (Exception ignored) { }
            popHd.postDelayed(this, 20000);
        }
    };

    /** sekali per mode: Miru menawarkan tur panduan untuk pengguna baru */
    private boolean offerTour() {
        if (!store.getb("popOn", true) || NameGate.get(store).isEmpty()) return false;
        boolean con = store.geti("startMode", 0) == 1;
        String key = con ? "tour_con_offered" : "tour_desk_offered";
        if (store.getb(key, false)) {
            // pengguna lama: kabarkan fitur versi 2 sekali saja
            if (store.getb("whatsnew_2", false)) {
                // lalu perkenalan Nova berdua dengan Miru, sekali saja
                if (store.getb("nova_intro", false) || !Persona.duo(store)) return false;
                store.putb("nova_intro", true);
                store.puts("miruPending", "yang baru");
                store.puts("miruPendingAt", String.valueOf(System.currentTimeMillis()));
                showPopup(Duet.intro());
                return true;
            }
            store.putb("whatsnew_2", true);
            store.puts("miruPending", "yang baru");
            store.puts("miruPendingAt", String.valueOf(System.currentTimeMillis()));
            showPopup(MiruCue.of(MiruCue.L(Persona.nova(store) ? "AQXO sekarang versi 2.0. Ketuk aku… nanti kuceritakan yang baru." : "AQXO sekarang versi 2.0! Ketuk aku, kuceritakan yang baru.", "senang")));
            return true;
        }
        store.putb("whatsnew_2", true);
        store.putb(key, true);
        store.puts("miruPending", "tur");
        store.puts("miruPendingAt", String.valueOf(System.currentTimeMillis()));
        final boolean nv = Persona.nova(store);
        final String md = con ? "Konsol" : "Desktop";
        showPopup(MiruCue.of(MiruCue.L(nv
                ? "A-anu… halo. Aku Nova. Baru pertama di mode " + md + "? Ketuk aku, nanti kupandu pelan-pelan."
                : "Hai! Aku Miru. Baru pertama di mode " + md + "? Ketuk aku, kupandu cara pakainya.", nv ? "malu" : "senang")));
        return true;
    }

    private boolean popupAllowed() {
        if (outer == null || popup != null || launching || !store.setupDone() || DesktopV3.isBooting() || launchLayer != null) return false;
        for (int i = 0; i < outer.getChildCount(); i++) {
            View c = outer.getChildAt(i);
            if (c instanceof SettingsPanel || c instanceof QuickMenu || c instanceof SetupWizard || c instanceof MiruRoom || c instanceof ToolOverlay || c instanceof NameGate || (c instanceof ConsoleMode && ((ConsoleMode) c).busyForPopup())) return false;
        }
        return true;
    }

    private void showPopup(List<MiruCue.Line> lines) {
        if (outer == null || popup != null || lines == null || lines.isEmpty()) return;
        Random r = new Random();
        boolean right = r.nextInt(10) < 7;
        boolean duo = lines.get(0).who != null;
        final MiruPopup p = new MiruPopup(this, store, accent, right, r.nextBoolean(), duo,
                this::showMiru, () -> popup = null);
        popup = p;
        if (brain != null) brain.markShown();
        outer.addView(p, new FrameLayout.LayoutParams(p.width(), p.height(), Gravity.BOTTOM | (right ? Gravity.END : Gravity.START)));
        p.play(lines);
    }

    /** dulu asisten offline terpisah; sekarang satu bot chat Miru */
    private void showAssistant() { showMiru(); }

    private static final int REQ_TREE = 9201;

    private void pickFilesFolder() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            startActivityForResult(i, REQ_TREE);
        } catch (Exception e) { toast("Pemilih folder tidak tersedia."); }
    }

    /** browser dan Berkas: jendela di Desktop, layar penuh di tema lain */
    private void showTool(int kind) {
        if (v2 instanceof DesktopV3) { v2.show(kind); return; }
        for (int i = 0; i < outer.getChildCount(); i++) if (outer.getChildAt(i) instanceof ToolOverlay) return;
        Ui ui = newUi();
        View body = kind == 8 ? new BrowserView(this, ui, store) : new FilesView(this, ui, store, this::pickFilesFolder);
        outer.addView(new ToolOverlay(this, ui, kind == 8 ? "Browser" : "Berkas", body), new FrameLayout.LayoutParams(MP, MP));
    }

    private void showQuickMenu() {
        QuickMenu q = new QuickMenu(this, newUi(), store, sfx, new QuickMenu.Host() {
            public void openSettings() { showSettings(); }
            public void changed() { if (v2 != null) v2.reload(); }
            public void openMiru() { showMiru(); }
            public void addApps() { pickGamesDialog(); }
            public void tool(int kind) { showTool(kind); }
        });
        outer.addView(q, new FrameLayout.LayoutParams(MP, MP));
    }

    @Override
    protected void onDestroy() {
        sfx.release();
        if (fxWeb != null) {
            fxWeb.destroy();
            fxWeb = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Cool.attach(this);
        Cool.load(this, store);
        if (fxWeb != null) fxWeb.onResume();
        launching = false;
        if (PanelService.running()) PanelService.stop(this);
        clearLaunchLayer();
        endFocus();
        loadData();
        try { profilesStart(); } catch (Exception ignored) { }
        if (brain == null) brain = new MiruCue.Brain(this, store);
        brain.noteResume();
        popHd.removeCallbacks(popTick);
        popHd.postDelayed(popTick, 9000);
    }

    @Override
    public void onBackPressed() {
        // sebagai launcher, tombol kembali tidak keluar dari layar utama
        if (MediaViewer.dismissCurrent()) return;
        if (BrowserView.handleBack()) return;
        int n = outer.getChildCount();
        if (n > 0) {
            View top = outer.getChildAt(n - 1);
            if (top instanceof ConsoleMode) { ((ConsoleMode) top).back(); return; }
            if (top instanceof SettingsPanel) { ((SettingsPanel) top).dismiss(); return; }
            if (top instanceof QuickMenu) { ((QuickMenu) top).dismiss(); return; }
            if (top instanceof MiruRoom) { ((MiruRoom) top).dismiss(); return; }
            if (top instanceof ToolOverlay) { ((ToolOverlay) top).dismiss(); return; }
            if (top instanceof SetupWizard) return;
        }
        if (v2 != null && v2.back()) return;
        if (tab != 0) showTab(0);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (Intent.ACTION_MAIN.equals(i.getAction()) && i.hasCategory(Intent.CATEGORY_HOME)) {
            store.setSelected(0);
            showTab(0);
        }
    }

    private void loadData() {
        new Thread(() -> {
            final GameRepo.Result r = GameRepo.load(MainActivity.this, store);
            runOnUiThread(() -> {
                data = r;
                ConsoleMode cm = findConsole();
                if (cm != null) cm.reloadGames();
                if (v2 != null) v2.reload();
                else if (tab == 0) refreshShelf();
                else if (tab == 1 || tab == 2 || tab == 4) showTab(tab);
            });
        }).start();
    }

    // ------------------------------------------------------------ tema dan helper UI

    private void applyTheme() {
        int[] th = THEMES[Math.max(0, Math.min(THEMES.length - 1, store.theme()))];
        accent = store.accent();
        bg = th[2];
        text = th[4];
        muted = th[5];
        boolean w = hasWall();
        panel = (w ? 0xB0000000 : 0xFF000000) | (th[3] & 0xFFFFFF);
        getWindow().setStatusBarColor(w ? Color.TRANSPARENT : bg);
        getWindow().setNavigationBarColor(w ? Color.TRANSPARENT : panel);
        getWindow().setBackgroundDrawable(w
                ? new BitmapDrawable(getResources(), makeWall())
                : new ColorDrawable(bg));
    }

    private boolean hasWall() {
        return store.wall().equals("custom") && store.img("wall.jpg").exists();
    }

    private Bitmap makeWall() {
        int W = screenW();
        int H = screenH();
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(bg);
        Bitmap src = null;
        try {
            String w = store.wall();
            if (w.equals("custom")) {
                src = BitmapFactory.decodeFile(store.img("wall.jpg").getAbsolutePath());
            } else {
                InputStream in = getAssets().open("wallpapers/" + w + ".jpg");
                src = BitmapFactory.decodeStream(in);
                in.close();
            }
        } catch (Exception ignored) {
        }
        if (src != null) {
            float s = Math.max((float) W / src.getWidth(), (float) H / src.getHeight());
            float dw = src.getWidth() * s;
            float dh = src.getHeight() * s;
            c.drawBitmap(src, null, new RectF((W - dw) / 2f, (H - dh) / 2f, (W + dw) / 2f, (H + dh) / 2f),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            src.recycle();
            c.drawColor((store.dim() * 255 / 100) << 24);
        }
        return out;
    }

    private Bitmap thumb(String key) {
        Bitmap b = thumbs.get(key);
        if (b != null) return b;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 8;
            if (key.equals("custom")) {
                b = BitmapFactory.decodeFile(store.img("wall.jpg").getAbsolutePath(), o);
            } else {
                InputStream in = getAssets().open("wallpapers/" + key + ".jpg");
                b = BitmapFactory.decodeStream(in, null, o);
                in.close();
            }
        } catch (Exception ignored) {
        }
        if (b != null && !key.equals("custom")) thumbs.put(key, b);
        return b;
    }

    /** layar dikunci lanskap: sisi panjang selalu dianggap lebar */
    private int screenW() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return Math.max(m.widthPixels, m.heightPixels);
    }

    private int screenH() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return Math.min(m.widthPixels, m.heightPixels);
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private GradientDrawable rr(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new I18nTextView(this);
        t.setText(s);
        t.setTextSize(sp * scale());
        t.setTextColor(color);
        t.setTypeface(fBody(bold));
        return t;
    }

    private static final String[] FONT_NAMES = {
            "Gamer", "Bersih", "Retro", "Elegan", "Tebal",
            "Pixel", "Silkscreen", "Tektur", "Jura", "Big Shoulders",
            "Anton", "Archivo Black", "Erica One", "Outfit", "JetBrains Mono"
    };
    // berkas biasa, berkas tebal, penyesuaian ukuran (indeks font 5 dan seterusnya)
    private static final String[][] FONT_FILES = {
            {"PixelifySans-Medium", "PixelifySans-Medium", "1.0"},
            {"Silkscreen-Regular", "Silkscreen-Regular", "0.8"},
            {"Tektur-Regular", "Tektur-Medium", "0.95"},
            {"Jura-Light", "Jura-Medium", "1.0"},
            {"BigShoulders-Regular", "BigShoulders-Bold", "1.12"},
            {"Anton-Regular", "Anton-Regular", "0.95"},
            {"ArchivoBlack-Regular", "ArchivoBlack-Regular", "0.88"},
            {"EricaOne-Regular", "EricaOne-Regular", "0.85"},
            {"Outfit-Regular", "Outfit-Bold", "1.0"},
            {"JetBrainsMono-Regular", "JetBrainsMono-Bold", "0.95"}
    };

    private float scale() {
        float base = new float[]{0.9f, 1f, 1.15f}[store.textScale()];
        int f = store.font();
        if (f >= 5 && f - 5 < FONT_FILES.length) base *= Float.parseFloat(FONT_FILES[f - 5][2]);
        return base;
    }

    private Typeface asset(String name) {
        Typeface t = faces.get(name);
        if (t != null) return t;
        try {
            t = Typeface.createFromAsset(getAssets(), "fonts/" + name + ".ttf");
        } catch (Exception e) {
            t = Typeface.DEFAULT_BOLD;
        }
        faces.put(name, t);
        return t;
    }

    /** role: 0 teks biasa, 1 teks tebal, 2 label, 3 judul */
    private Typeface faceFor(int idx, int role) {
        if (idx >= 5 && idx - 5 < FONT_FILES.length) {
            String[] f = FONT_FILES[idx - 5];
            return asset(role == 0 ? f[0] : f[1]);
        }
        boolean bold = role != 0;
        int st = bold ? Typeface.BOLD : Typeface.NORMAL;
        switch (idx) {
            case 1:
                return role >= 2 ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                        : Typeface.create("sans-serif", st);
            case 2:
                return Typeface.create(Typeface.MONOSPACE, st);
            case 3:
                return Typeface.create(Typeface.SERIF, st);
            case 4:
                return bold ? Typeface.create("sans-serif-black", Typeface.NORMAL)
                        : Typeface.create("sans-serif", Typeface.NORMAL);
            default:
                if (role == 2) return Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
                if (role == 3) return Typeface.create("sans-serif-condensed", Typeface.BOLD);
                return Typeface.create("sans-serif", st);
        }
    }

    private Typeface fBody(boolean bold) {
        return faceFor(store.font(), bold ? 1 : 0);
    }

    private Typeface fLabel() {
        return faceFor(store.font(), 2);
    }

    private Typeface fTitle() {
        return faceFor(store.font(), 3);
    }

    private String hex(int c) {
        return String.format("#%06X", c & 0xFFFFFF);
    }

    private int accent2() {
        int t = Math.max(0, Math.min(THEMES.length - 1, store.theme()));
        if (accent == THEMES[t][0]) return THEMES[t][1];
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        hsv[0] = (hsv[0] + 55f) % 360f;
        return Color.HSVToColor(hsv);
    }

    private void fxCall(String js) {
        if (fxWeb == null) return;
        if (fxReady) fxWeb.evaluateJavascript(js, null);
        else fxPending.append(js);
    }

    private int[] ledInsets() {
        return store.ledSafe() ? new int[]{insL, insT, insR, insB} : new int[]{0, 0, 0, 0};
    }

    private void goImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goImmersive();
    }

    @Override
    protected void onPause() {
        profilesStop();
        AqxoWidget.refreshAll(this);
        popHd.removeCallbacks(popTick);
        if (popup != null && outer != null) { outer.removeView(popup); popup = null; }
        if (fxWeb != null) fxWeb.onPause();
        super.onPause();
    }

    private <T extends View> T press(T v) {
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1f).scaleY(1f).setDuration(130).start();
            return false;
        });
        return v;
    }

    private int blendC(int a, int b, float t) {
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int x = (a >>> sh) & 0xFF;
            int y = (b >>> sh) & 0xFF;
            r |= (Math.round(x + (y - x) * t) & 0xFF) << sh;
        }
        return r;
    }

    private String glyphFor(String s) {
        String l = s.toLowerCase();
        if (l.contains("favorit")) return "\u2605";
        if (l.contains("nama")) return "\u270E";
        if (l.contains("sampul")) return "\u25A3";
        if (l.contains("banner")) return "\u25A4";
        if (l.contains("kategori")) return "\u2630";
        if (l.contains("keluarkan")) return "\u2715";
        if (l.contains("info")) return "i";
        if (l.contains("tambah game")) return "+";
        if (l.contains("statistik")) return "\u25B2";
        if (l.contains("fokus")) return "\u25CE";
        if (l.contains("kustom")) return "\u2726";
        if (l.contains("tampilan")) return "\u25A6";
        return "\u25CF";
    }

    /** Menu pilihan berwarna (pengganti dialog abu-abu). */
    private void sheet(String title, List<String> items, final IntConsumer cb) {
        final android.app.Dialog dlg = new android.app.Dialog(this, R.style.GameSheet);
        LinearLayout box = vbox();
        box.setPadding(dp(18), dp(16), dp(18), dp(18));
        GradientDrawable bgd = rr(0xF4090B10, 18);
        bgd.setStroke(dp(1), 0x33FFFFFF);
        box.setBackground(bgd);
        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        View mark = new View(this);
        mark.setBackground(rr(accent, 2));
        head.addView(mark, lpm(dp(4), dp(18), 0, 0, 10, 0));
        TextView t = tv(title.toUpperCase(), 14, 0xFFFFFFFF, true);
        t.setTypeface(fTitle());
        t.setLetterSpacing(0.14f);
        head.addView(t);
        View hl = new View(this);
        hl.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams hlp = lpm(0, dp(1), 12, 0, 0, 0);
        hlp.weight = 1f;
        head.addView(hl, hlp);
        box.addView(head, lpm(MP, WC, 0, 0, 0, 12));
        LinearLayout list = vbox();
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % 2 == 0) {
                row = hbox();
                list.addView(row, lpm(MP, WC, 0, 0, 0, 8));
            }
            final int idx = i;
            LinearLayout it = hbox();
            it.setGravity(Gravity.CENTER_VERTICAL);
            it.setPadding(dp(12), dp(12), dp(12), dp(12));
            GradientDrawable ig = rr(0x14FFFFFF, 12);
            ig.setStroke(dp(1), 0x22FFFFFF);
            it.setBackground(ig);
            TextView gl = tv(glyphFor(items.get(i)), 15, accent, true);
            gl.setGravity(Gravity.CENTER);
            it.addView(gl, lp(dp(24), WC));
            TextView lb = tv(items.get(i), 13, 0xFFFFFFFF, true);
            lb.setTypeface(fLabel());
            lb.setPadding(dp(8), 0, 0, 0);
            it.addView(lb, lp(0, WC, 1f));
            it.setOnClickListener(v -> {
                dlg.dismiss();
                cb.accept(idx);
            });
            press(it);
            row.addView(it, lpm(0, WC, 0, 0, i % 2 == 0 ? 8 : 0, 0));
            ((LinearLayout.LayoutParams) it.getLayoutParams()).weight = 1f;
        }
        if (items.size() % 2 == 1) {
            View sp = new View(this);
            row.addView(sp, lp(0, 1, 1f));
        }
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list);
        box.addView(sv, lp(MP, WC));
        dlg.setContentView(box);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.62f), WindowManager.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.7f);
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        box.setAlpha(0f);
        box.setTranslationY(dp(14));
        dlg.show();
        box.animate().alpha(1f).translationY(0f).setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        goImmersive();
    }

    private View heading(String s) {
        LinearLayout h = hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        GradientDrawable hb = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{accent, accent2()});
        hb.setCornerRadius(dp(2));
        bar.setBackground(hb);
        h.addView(bar, lpm(dp(4), dp(24), 0, 0, 10, 0));
        TextView t = tv(s.toUpperCase(), 22, text, true);
        t.setTypeface(fTitle());
        t.setLetterSpacing(0.08f);
        h.addView(t);
        View ul = new View(this);
        ul.setBackgroundColor(0x22FFFFFF);
        h.addView(ul, lpm(0, dp(1), 14, 0, 0, 0));
        ((LinearLayout.LayoutParams) ul.getLayoutParams()).weight = 1f;
        return h;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setBaselineAligned(false);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    /** margin dalam dp */
    private LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private LinearLayout.LayoutParams lpw(float weight, int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WC, weight);
        p.setMargins(dp(leftDp), 0, 0, 0);
        return p;
    }

    private TextView pill(String s, boolean selected) {
        TextView t = tv(s, 13, selected ? 0xFF05060A : text, true);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable pg = rr(selected ? accent : panel, 20);
        if (!selected) pg.setStroke(dp(1), 0x26FFFFFF);
        t.setBackground(pg);
        return press(t);
    }

    private LinearLayout card() {
        LinearLayout c = vbox();
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable cg = rr(panel, 14);
        cg.setStroke(dp(1), 0x26FFFFFF);
        c.setBackground(cg);
        return c;
    }

    private TextView label(String s) {
        TextView t = tv(s.toUpperCase(), 11, muted, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private void toast(String s) {
        I18n.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private View segmented(String[] labels, int sel, IntConsumer cb) {
        LinearLayout row = hbox();
        GradientDrawable sg = rr(panel, 12);
        sg.setStroke(dp(1), 0x26FFFFFF);
        row.setBackground(sg);
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = tv(labels[i], 13, i == sel ? 0xFF05060A : text, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, dp(10));
            if (i == sel) t.setBackground(rr(accent, 9));
            t.setOnClickListener(v -> cb.accept(idx));
            row.addView(t, lp(0, WC, 1f));
        }
        return row;
    }

    private void shape(View v) {
        final int shp = store.shape();
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (shp == 0) o.setOval(0, 0, w, h);
                else if (shp == 1) o.setRoundRect(0, 0, w, h, w * 0.24f);
                else o.setRoundRect(0, 0, w, h, w * 0.06f);
            }
        });
        v.setClipToOutline(true);
    }

    private ImageView iconView(GameInfo g, int sizePx) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setImageDrawable(cover(g));
        iv.setLayoutParams(new ViewGroup.LayoutParams(sizePx, sizePx));
        shape(iv);
        return iv;
    }

    // ------------------------------------------------------------ kerangka dan navigasi

    private void buildUi() {
        root = vbox();
        root.setBackgroundColor(Color.TRANSPARENT);
        content = new FrameLayout(this);
        root.addView(content, lp(MP, 0, 1f));

        navBar = hbox();
        navBar.setBackgroundColor(panel);
        navBar.setPadding(dp(8), dp(5), dp(8), dp(5));
        String[] names = {"\u25A3  Rak", "\u25B2  Statistik", "\u25CE  Fokus", "\u2726  Kustom", "\u25C8  Jelajah"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = tv(names[i], 13, muted, true);
            t.setTypeface(fLabel());
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, dp(10));
            t.setOnClickListener(v -> {
                if (idx != tab) sfx.play("tick");
                showTab(idx);
            });
            navBar.addView(press(t), lpm(0, WC, 3, 0, 3, 0));
            ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1f;
        }
        navWrap = vbox();
        View navLine = new View(this);
        navLine.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00000000, accent, accent2(), 0x00000000}));
        navWrap.addView(navLine, lp(MP, dp(2)));
        navWrap.addView(navBar, lp(MP, WC));
        root.addView(navWrap, lp(MP, WC));
        if (fxWeb != null) {
            fxWeb.destroy();
            fxWeb = null;
        }
        fxReady = false;
        fxPending.setLength(0);
        outer = new FrameLayout(this);
        popup = null;
        backdrop = null;
        if (store.ui() != 0) {
            backdrop = new BackdropView(this);
            backdrop.setAlpha(0f);
            outer.addView(backdrop, new FrameLayout.LayoutParams(MP, MP));
        }
        Cool.attach(this);
        Cool.load(this, store);
        // Desktop berlatar penuh menutupi efek di belakangnya; menggambarnya tiap frame hanya membuang daya dan membuat HP panas
        int wm = store.geti("v2wall", 5);
        boolean conStart = store.geti("startMode", 0) == 1 && store.setupDone() && !NameGate.get(store).isEmpty();
        boolean deskCovers = store.design() != 0 && !conStart
                && (wm == 0 || wm == 1 || wm == 2 || wm == 5 || (wm == 3 && store.img("wall.jpg").exists()) || (wm == 4 && store.img("wallv.mp4").exists()));
        if (store.fxMode() > 0 && !deskCovers) {
            FxView fx = new FxView(this);
            fx.config(store.fxMode(), accent, accent2());
            outer.addView(fx, new FrameLayout.LayoutParams(MP, MP));
        }
        if (store.particles() && !deskCovers) {
            ParticleView pv = new ParticleView(this);
            pv.setColor(accent);
            try {
                InputStream ti = getAssets().open("tex/dots.png");
                pv.setTexture(BitmapFactory.decodeStream(ti));
                ti.close();
            } catch (Exception ignored) {
            }
            outer.addView(pv, new FrameLayout.LayoutParams(MP, MP));
        }
        outer.addView(root, new FrameLayout.LayoutParams(MP, MP));
        v2 = null;
        if (store.design() != 0) {
            root.setVisibility(View.GONE);
            final DeskHost.Host hostImpl = new DeskHost.Host() {
                public List<GameInfo> games() { return data.games; }
                public List<GameInfo> others() { return data.others; }
                public Drawable cover(GameInfo g) { return MainActivity.this.cover(g); }
                public Drawable banner(GameInfo g) {
                    Bitmap b = MainActivity.this.banner(g.pkg);
                    return b == null ? null : new android.graphics.drawable.BitmapDrawable(getResources(), b);
                }
                public void launch(GameInfo g) { MainActivity.this.launch(g); }
                public void reloadGames() { MainActivity.this.loadData(); }
                public void smartPanel() { SmartPanelUi.show(MainActivity.this, store); }
                public void packExport() { MainActivity.this.packExportDialog(); }
                public void packImport() { MainActivity.this.packImportPick(); }
                public void gameMenu(GameInfo g) {
                    favCache = store.getSet("favs");
                    MainActivity.this.gameMenu(g);
                }
                public View page(int t) { return t == 1 ? buildStats() : buildFocus(); }
                public View statsMac() { return buildStatsMac(); }
                public View advanced() { return buildCustom(); }
                public void settings() { showSettings(); }
                public View settingsPane(int cat, android.view.ViewGroup gate, Runnable dismiss) {
                    if (cat == 6) {
                        int old = openCust;
                        custOnly = true;
                        openCust = -1;
                        View v = buildCustom();
                        custOnly = false;
                        openCust = old;
                        return v;
                    }
                    return new SettingsPanel(MainActivity.this, newUi(), store, sfx, settingsHost(), cat, gate, dismiss); }
            public void console() { setMode(1); }
            public void conPick(String pkg, int kind) { MainActivity.this.conPickMedia(pkg, kind); }
            public void conClose() { moveTaskToBack(true); }
            public void conMode(int m) { setMode(m); }
                public void quick() { showQuickMenu(); }
                public void assistant() { showAssistant(); }
                public void miru() { showMiru(); }
                public void addApps() { pickGamesDialog(); }
                public void pickFolder() { pickFilesFolder(); }
                public void tool(int kind) { showTool(kind); }
                public Set<String> favs() { return store.getSet("favs"); }
                public void toggleFav(String pkg) { store.toggle("favs", pkg); }
                public void tick() { sfx.play("tick"); }
                public void random() { playRandomV2(); }
                public boolean dnd() { return policyOk() && nm().getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL; }
                public void setDnd(boolean on) {
                    if (!policyOk()) {
                        toast("Aktifkan izin Jangan ganggu dulu.");
                        try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); } catch (Exception ignored) { }
                        return;
                    }
                    nm().setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_NONE : NotificationManager.INTERRUPTION_FILTER_ALL);
                }
                public boolean policyOk() { return MainActivity.this.policyOk(); }
                public void pick(int kind) { pickImage(kind); }
                public void removeImage(int kind) { removeImg(kind); }
                public void rebuild() { rebuildTheme(); }
                public boolean mediaGranted() {
                    if (Build.VERSION.SDK_INT >= 33) return checkSelfPermission("android.permission.READ_MEDIA_IMAGES") == PackageManager.PERMISSION_GRANTED;
                    return checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED;
                }
                public void askMedia() {
                    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO"}, 77);
                    else requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE"}, 77);
                }
                public String[] themeNames() { return THEME_NAMES; }
                public int[] themeColors() {
                    int[] c = new int[THEMES.length];
                    for (int i = 0; i < c.length; i++) c[i] = THEMES[i][0];
                    return c;
                }
                public int themeIndex() { return Math.max(0, Math.min(THEMES.length - 1, store.theme())); }
                public void setTheme(int i) {
                    store.setTheme(i);
                    store.setAccent(THEMES[i][0]);
                    rebuildTheme();
                }
                public int[] accents() { return ACCENTS; }
                public void setAccent(int c) {
                    store.setAccent(c);
                    rebuildTheme();
                }
            };
            deskHost = hostImpl;
            // mode Konsol: Desktop dimatikan total (tidak dibuat sama sekali); mode Desktop: Konsol tidak dibuka
            boolean conMode = store.geti("startMode", 0) == 1 && store.setupDone() && !NameGate.get(store).isEmpty();
            v2 = conMode ? new NullShell(this) : new DesktopV3(this, newUi(), store, hostImpl);
            outer.addView((View) v2, new FrameLayout.LayoutParams(MP, MP));
        }
        applyLed();
        outer.setOnApplyWindowInsetsListener((v, ins) -> {
            int l = ins.getSystemWindowInsetLeft();
            int t = ins.getSystemWindowInsetTop();
            int r = ins.getSystemWindowInsetRight();
            int b = ins.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 28) {
                DisplayCutout dc = ins.getDisplayCutout();
                if (dc != null) {
                    l = Math.max(l, dc.getSafeInsetLeft());
                    t = Math.max(t, dc.getSafeInsetTop());
                    r = Math.max(r, dc.getSafeInsetRight());
                    b = Math.max(b, dc.getSafeInsetBottom());
                }
            }
            insL = l;
            insT = t;
            insR = r;
            insB = b;
            root.setPadding(l, t, r, b);
            if (v2 != null) v2.setInsets(l, t, r, b);
            return ins;
        });
        setContentView(outer);
        goImmersive();
        outer.requestApplyInsets();
        showTab(tab);
    }

    /** LED tepi layar sudah dihapus; dibiarkan kosong supaya pemanggilan lama tetap aman */
    private void applyLed() { }

    private void refreshCustom() {
        int sy = 0;
        if (content.getChildCount() > 0 && content.getChildAt(0) instanceof ScrollView) {
            sy = ((ScrollView) content.getChildAt(0)).getScrollY();
        }
        final int keep = sy;
        showTab(3);
        content.post(() -> {
            if (content.getChildCount() > 0 && content.getChildAt(0) instanceof ScrollView) {
                ((ScrollView) content.getChildAt(0)).scrollTo(0, keep);
            }
        });
    }

    private View seek(String title, int min, int max, int val, final IntConsumer onChange, final String unit) {
        LinearLayout box = vbox();
        LinearLayout head = hbox();
        TextView t = tv(title, 12, muted, false);
        final TextView v = tv(val + unit, 12, text, true);
        head.addView(t, lp(0, WC, 1f));
        head.addView(v);
        box.addView(head);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, val - min)));
        sb.setProgressTintList(ColorStateList.valueOf(accent));
        sb.setThumbTintList(ColorStateList.valueOf(accent));
        final int mn = min;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int pr, boolean fromUser) {
                v.setText((mn + pr) + unit);
                if (fromUser) onChange.accept(mn + pr);
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
            }
        });
        box.addView(sb, lpm(MP, WC, 0, 2, 0, 0));
        box.setPadding(0, dp(8), 0, 0);
        return box;
    }

    private View pillRow(String[] names, int sel, final IntConsumer cb) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView p = pill(names[i], i == sel);
            p.setOnClickListener(v -> cb.accept(idx));
            row.addView(p, lpm(WC, WC, 0, 0, 8, 0));
        }
        hs.addView(row);
        return hs;
    }

    private static final int[] LED_SWATCHES = {
            0, 0xFFFF3B3B, 0xFFFF8A3D, 0xFFF2C14E, 0xFF7BE05A, 0xFF2EC4B6,
            0xFF4CC3FF, 0xFF4D6BFF, 0xFF9B7BFF, 0xFFFF5CF0, 0xFFFFFFFF
    };

    private View swatchRow(String title, final int cur, final IntConsumer setter) {
        LinearLayout box = vbox();
        box.addView(tv(title, 12, muted, false), lpm(WC, WC, 0, 12, 0, 6));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        for (final int c : LED_SWATCHES) {
            TextView sw = new I18nTextView(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (c == 0) {
                g.setColors(new int[]{accent, accent2()});
                sw.setText("A");
                sw.setTextColor(0xFF0A1020);
                sw.setTextSize(12);
                sw.setTypeface(Typeface.DEFAULT_BOLD);
                sw.setGravity(Gravity.CENTER);
            } else {
                g.setColor(c);
            }
            if (c == cur) g.setStroke(dp(3), text);
            else g.setStroke(dp(1), 0x44FFFFFF);
            sw.setBackground(g);
            sw.setOnClickListener(x -> {
                setter.accept(c);
                applyLed();
                refreshCustom();
            });
            row.addView(press(sw), lpm(dp(34), dp(34), 0, 0, 10, 0));
        }
        hs.addView(row);
        box.addView(hs);
        return box;
    }

    private float hueOf(int c) {
        if (c == 0) c = accent;
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        return hsv[0];
    }

    private View fontPicker() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        for (int idx = 0; idx < FONT_NAMES.length; idx++) {
            final int k = idx;
            boolean on = store.font() == k;
            LinearLayout tile = vbox();
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable g = rr(on ? (accent & 0x00FFFFFF) | 0x33000000 : panel, 14);
            g.setStroke(dp(on ? 2 : 1), on ? accent : 0x22FFFFFF);
            tile.setBackground(g);
            TextView aa = new I18nTextView(this);
            aa.setText("Aa");
            aa.setTextSize(26);
            aa.setTextColor(on ? accent : text);
            aa.setTypeface(faceFor(k, 3));
            TextView nm = new I18nTextView(this);
            nm.setText(FONT_NAMES[k]);
            nm.setTextSize(10);
            nm.setTextColor(muted);
            nm.setTypeface(faceFor(k, 0));
            nm.setSingleLine(true);
            tile.addView(aa);
            tile.addView(nm);
            tile.setOnClickListener(v -> {
                store.setFont(k);
                sfx.play("tick");
                rebuildTheme();
            });
            row.addView(press(tile), lpm(dp(92), WC, 0, 0, 8, 0));
        }
        hs.addView(row);
        return hs;
    }

    private void showTab(int t) {
        if (v2 != null) {
            tab = t;
            v2.show(t == 0 || t == 4 ? 0 : t + 1);
            return;
        }
        boolean first = content.getChildCount() == 0;
        int old = tab;
        tab = t;
        content.removeAllViews();
        View v;
        if (t == 0) v = buildShelf();
        else if (t == 1) v = buildStats();
        else if (t == 2) v = buildFocus();
        else if (t == 4) v = buildExplore();
        else v = buildCustom();
        content.addView(v, new FrameLayout.LayoutParams(MP, MP));
        if (!first && t != old) {
            v.setAlpha(0f);
            v.setTranslationX(dp(t > old ? 36 : -36));
            v.animate().alpha(1f).translationX(0f).setDuration(240)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        for (int i = 0; i < navBar.getChildCount(); i++) {
            TextView n = (TextView) navBar.getChildAt(i);
            boolean on = i == t;
            n.setTextColor(on ? accent : muted);
            n.setBackground(on ? rr((accent & 0x00FFFFFF) | 0x33000000, 18) : null);
        }
        navWrap.setVisibility(store.ui() != 0 && t == 0 ? View.GONE : View.VISIBLE);
        if (backdrop != null) {
            backdrop.animate().alpha(t == 0 ? 1f : 0f).setDuration(260).start();
        }
    }

    private void rebuildTheme() {
        covers.clear();
        synchronized (this) { bannerCache.clear(); }
        boolean miruOpen = false;
        for (int i = 0; i < outer.getChildCount(); i++) if (outer.getChildAt(i) instanceof MiruRoom) miruOpen = true;
        final boolean reopen = miruOpen;
        int sy = 0;
        if (content != null && content.getChildCount() > 0 && content.getChildAt(0) instanceof ScrollView) {
            sy = ((ScrollView) content.getChildAt(0)).getScrollY();
        }
        final int keep = sy;
        applyTheme();
        buildUi();
        if (reopen) showMiru();
        if (keep > 0) {
            content.post(() -> {
                if (content.getChildCount() > 0 && content.getChildAt(0) instanceof ScrollView) {
                    ((ScrollView) content.getChildAt(0)).scrollTo(0, keep);
                }
            });
        }
    }

    // ------------------------------------------------------------ tab Rak

    private View buildShelf() {
        if (store.ui() != 0) return buildPs();
        LinearLayout col = vbox();
        col.setPadding(dp(16), dp(14), dp(16), 0);

        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView rk = tv("RAK GAME", 22, text, true);
        rk.setTypeface(fTitle());
        rk.setLetterSpacing(0.08f);
        head.addView(rk, lp(0, WC, 1f));
        TextView add = pill("+ Tambah", true);
        add.setOnClickListener(v -> pickGamesDialog());
        head.addView(add);
        col.addView(head, lp(MP, WC));

        searchBox = new I18nEditText(this);
        searchBox.setHint(I18n.t("Cari game"));
        searchBox.setHintTextColor(muted);
        searchBox.setTextColor(text);
        searchBox.setTextSize(15);
        searchBox.setSingleLine(true);
        searchBox.setPadding(dp(16), 0, dp(16), 0);
        searchBox.setBackground(rr(panel, 14));
        searchBox.setText(query);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                query = e.toString();
                refreshShelf();
            }
        });
        col.addView(searchBox, lpm(MP, dp(46), 0, 12, 0, 0));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chipsRow = hbox();
        hs.addView(chipsRow);
        col.addView(hs, lpm(MP, WC, 0, 10, 0, 0));

        recentWrap = vbox();
        col.addView(recentWrap, lp(MP, WC));

        grid = vbox();
        grid.setPadding(0, dp(6), 0, dp(24));
        col.addView(grid, lp(MP, WC));

        emptyText = tv("", 14, muted, false);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(24), dp(48), dp(24), dp(24));
        col.addView(emptyText, lp(MP, WC));

        refreshShelf();
        ScrollView page = new ScrollView(this);
        page.setVerticalScrollBarEnabled(false);
        page.setFillViewport(true);
        page.addView(col, new FrameLayout.LayoutParams(MP, WC));
        return page;
    }

    private void fillGrid() {
        grid.removeAllViews();
        int cols = Math.max(1, store.cols());
        int gw = grid.getWidth() > 0 ? grid.getWidth() : screenW() - dp(32);
        int cell = gw / cols;
        float isc = store.iconScale() / 100f;
        int cw = Math.min(cell - dp(12), (int) (dp(100) * Math.max(1f, isc)));
        cw = (int) (cw * Math.min(1f, isc));
        int ch = (int) (cw / 0.72f);
        for (int start = 0; start < shown.size(); start += cols) {
            LinearLayout row = hbox();
            for (int k = 0; k < cols; k++) {
                int idx = start + k;
                if (idx >= shown.size()) {
                    row.addView(new View(this), lp(0, 1, 1f));
                    continue;
                }
                final GameInfo g = shown.get(idx);
                FrameLayout card = vCard(g, cw, ch);
                card.setOnClickListener(v -> launch(g));
                card.setOnLongClickListener(v -> {
                    gameMenu(g);
                    return true;
                });
                FrameLayout wrap = new FrameLayout(this);
                wrap.addView(press(card), new FrameLayout.LayoutParams(cw, ch, Gravity.CENTER_HORIZONTAL));
                row.addView(wrap, lp(0, WC, 1f));
            }
            grid.addView(row, lpm(MP, WC, 0, start == 0 ? 8 : 14, 0, 0));
        }
    }

    private List<GameInfo> visible() {
        List<GameInfo> out = new ArrayList<>();
        String q = query.trim().toLowerCase();
        for (GameInfo g : data.games) {
            if (filter.equals("fav") && !favCache.contains(g.pkg)) continue;
            if (filter.startsWith("cat:") && !store.inCategory(filter.substring(4), g.pkg)) continue;
            if (!q.isEmpty() && !g.label.toLowerCase().contains(q)) continue;
            out.add(g);
        }
        if (filter.equals("all")) {
            Collections.sort(out, (a, b) -> {
                boolean fa = favCache.contains(a.pkg);
                boolean fb = favCache.contains(b.pkg);
                if (fa != fb) return fa ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            });
        }
        return out;
    }

    private TextView psPill(String s, boolean selected) {
        TextView t = tv(s.toUpperCase(), 12, selected ? 0xFF0A1020 : text, true);
        t.setTypeface(fLabel());
        t.setLetterSpacing(0.14f);
        t.setPadding(dp(18), dp(9), dp(18), dp(9));
        t.setBackground(rr(selected ? accent : Color.TRANSPARENT, 22));
        return press(t);
    }

    private List<String[]> tabs() {
        List<String[]> t = new ArrayList<>();
        t.add(new String[]{"all", "Semua"});
        t.add(new String[]{"fav", "Favorit"});
        for (String c : store.categories()) t.add(new String[]{"cat:" + c, c});
        if (store.ui() != 0) t.add(new String[]{"acc", "Aksesori"});
        return t;
    }

    private List<String> tabKeys() {
        List<String> k = new ArrayList<>();
        for (String[] t : tabs()) k.add(t[0]);
        return k;
    }

    private void setFilter(String key, int dx, int dy) {
        if (key.equals(filter)) return;
        if (!filter.equals("acc")) prevTabKey = filter;
        filter = key;
        slideX = dx;
        slideY = dy;
        store.setSelected(0);
        sfx.play("tick");
        refreshShelf();
    }

    private void tabClick(String key) {
        List<String> ks = tabKeys();
        setFilter(key, Integer.signum(ks.indexOf(key) - ks.indexOf(filter)), 0);
    }

    private void tabLong(final String key) {
        if (!key.startsWith("cat:")) return;
        final String name = key.substring(4);
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(I18n.t("Hapus kategori \"") + name + "\"?")
                .setMessage(I18n.t("Game di dalamnya tidak ikut terhapus."))
                .setPositiveButton(I18n.t("Hapus"), (d, w) -> {
                    store.deleteCategory(name);
                    if (filter.equals(key)) filter = "all";
                    refreshShelf();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private View makeTab(String label, final String key, int style) {
        boolean sel = filter.equals(key);
        View out;
        if (style == -1) {
            out = pill(label, sel);
        } else if (style == 0) {
            out = psPill(label, sel);
        } else {
            LinearLayout box = vbox();
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setPadding(dp(6), dp(2), dp(6), dp(2));
            TextView t = tv(label.toUpperCase(), sel ? 13 : 12, sel ? 0xFFFFFFFF : muted, sel);
            t.setTypeface(fLabel());
            t.setLetterSpacing(0.14f);
            if (style == 1) {
                View bar = new View(this);
                bar.setBackground(rr(sel ? 0xFFFFFFFF : Color.TRANSPARENT, 2));
                box.addView(bar, lpm(dp(24), dp(3), 0, 0, 0, 5));
                box.addView(t);
            } else {
                box.addView(t);
                View bar = new View(this);
                bar.setBackground(rr(sel ? accent : Color.TRANSPARENT, 2));
                box.addView(bar, lpm(MP, dp(3), 0, 5, 0, 0));
            }
            out = press(box);
        }
        out.setOnClickListener(v -> tabClick(key));
        if (key.startsWith("cat:")) {
            out.setOnLongClickListener(v -> {
                tabLong(key);
                return true;
            });
        }
        return out;
    }

    private void fillChips() {
        chipsRow.removeAllViews();
        int style = store.ui() == 0 ? -1 : store.topbar();
        if (chipsHs != null) chipsHs.setBackground(style == 0 ? rr(0x55000000, 26) : null);
        chipsRow.setGravity(Gravity.CENTER_VERTICAL);
        List<String[]> ts = tabs();
        if (style == 3) {
            chipsRow.setGravity(Gravity.CENTER);
            String cur = "";
            for (String[] t : ts) if (t[0].equals(filter)) cur = t[1];
            LinearLayout box = vbox();
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView nm = tv(cur.toUpperCase(), 13, 0xFFFFFFFF, true);
            nm.setTypeface(fLabel());
            nm.setLetterSpacing(0.2f);
            box.addView(nm);
            LinearLayout dots = hbox();
            for (String[] t : ts) {
                View dot = new View(this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(t[0].equals(filter) ? accent : 0x55FFFFFF);
                dot.setBackground(g);
                dots.addView(dot, lpm(dp(6), dp(6), 3, 0, 3, 0));
            }
            box.addView(dots, lpm(WC, WC, 0, 6, 0, 0));
            box.setOnClickListener(v -> cycleCat(1));
            chipsRow.addView(box);
            return;
        }
        for (String[] t : ts) {
            chipsRow.addView(makeTab(t[1], t[0], style), lpm(WC, WC, 0, 0, style <= 0 ? 8 : 12, 0));
        }
        View plus;
        if (style == -1) plus = pill("+ Kategori", false);
        else if (style == 0) plus = psPill("+", false);
        else {
            TextView pt = tv("+", 15, muted, true);
            pt.setPadding(dp(8), dp(2), dp(8), dp(2));
            plus = press(pt);
        }
        plus.setOnClickListener(v -> newCategoryDialog());
        chipsRow.addView(plus, lpm(WC, WC, 0, 0, 8, 0));
    }

    // ------------------------------------------------------------ tampilan PS5

    /** Baris yang digeser lewat langkah: geser kiri = pilihan ke kiri, geser kanan = ke kanan. */
    private class SwipeRow extends HorizontalScrollView {
        private float downX, downY;
        private boolean dragging;
        private int stepped;

        SwipeRow(Context c) {
            super(c);
        }

        private int stepPx() {
            return dp(64);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (swipe != null) swipe.onTouchEvent(ev);
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    rowTouch = true;
                    downX = ev.getX();
                    downY = ev.getY();
                    dragging = false;
                    stepped = 0;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging && Math.abs(ev.getX() - downX) > dp(10)
                            && Math.abs(ev.getX() - downX) > Math.abs(ev.getY() - downY)) {
                        dragging = true;
                    }
                    return dragging;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    rowTouch = false;
                    return false;
                default:
                    return dragging;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (swipe != null) swipe.onTouchEvent(ev);
            int unit = store.ui() == 2 ? 2 : 1;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) {
                        int steps = (int) ((ev.getX() - downX) / stepPx());
                        if (steps != stepped) {
                            psSelect(curSel() + (steps - stepped) * unit);
                            stepped = steps;
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging && stepped == 0 && Math.abs(ev.getX() - downX) > dp(24)) {
                        psSelect(curSel() + (ev.getX() > downX ? unit : -unit));
                    }
                    dragging = false;
                    rowTouch = false;
                    return true;
                default:
                    return true;
            }
        }
    }

    private int glyphColor(String g) {
        switch (g) {
            case "A": return 0xFF2ED573;
            case "X": return 0xFF4C8DFF;
            case "Y": return 0xFFFFC107;
            case "B": return 0xFFEF5350;
            default: return 0xFF8E7CFF;
        }
    }

    private View keyChip(String t, View.OnClickListener cl) {
        int st = store.btnStyle();
        boolean solid = st == 3;
        TextView k = tv(t, 12, solid ? 0xFF10131F : text, true);
        k.setTypeface(fLabel());
        k.setGravity(Gravity.CENTER);
        k.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable g;
        switch (st) {
            case 1:
                g = rr(0x30FFFFFF, 14);
                g.setStroke(dp(1), 0x77FFFFFF);
                break;
            case 2:
                g = rr(0x00000000, 14);
                g.setStroke(dp(2), accent);
                break;
            case 3:
                g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, accent2()});
                g.setCornerRadius(dp(14));
                break;
            case 5:
                g = rr(0x33000000, 4);
                g.setStroke(dp(1), accent);
                break;
            default:
                g = rr(0x22FFFFFF, 10);
                g.setStroke(dp(1), 0x88FFFFFF);
        }
        k.setBackground(g);
        k.setOnClickListener(cl);
        return press(k);
    }

    private int bc() {
        return store.barColor() != 0 ? store.barColor() : accent;
    }

    private View hintBtn(String glyph, String label, View.OnClickListener cl) {
        int st = store.btnStyle();
        LinearLayout p = hbox();
        p.setGravity(Gravity.CENTER_VERTICAL);
        boolean iconOnly = st == 4;
        p.setPadding(dp(5), dp(5), dp(iconOnly ? 5 : 13), dp(5));
        GradientDrawable bgd;
        switch (st) {
            case 1:
                bgd = rr(0x30FFFFFF, 24);
                bgd.setStroke(dp(1), 0x66FFFFFF);
                break;
            case 2:
                bgd = rr(0x22000000, 24);
                bgd.setStroke(dp(2), bc());
                break;
            case 3:
                bgd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{bc(), accent2()});
                bgd.setCornerRadius(dp(24));
                break;
            case 4:
                bgd = rr(0x00000000, 24);
                break;
            case 5:
                bgd = rr(panel, 6);
                bgd.setStroke(dp(1), (bc() & 0xFFFFFF) | 0x88000000);
                break;
            default:
                bgd = rr(panel, 24);
        }
        p.setBackground(bgd);
        TextView g = tv(glyph, 13, store.barGlyph() == 1 ? 0xFF05060A : 0xFFFFFFFF, true);
        g.setGravity(Gravity.CENTER);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(st == 5 ? GradientDrawable.RECTANGLE : GradientDrawable.OVAL);
        if (st == 5) gd.setCornerRadius(dp(4));
        gd.setColor(st == 3 ? 0x55000000 : store.barGlyph() == 1 ? bc() : glyphColor(glyph));
        g.setBackground(gd);
        p.addView(g, lp(dp(iconOnly ? 32 : 28), dp(iconOnly ? 32 : 28)));
        if (!iconOnly) {
            TextView l = tv(label, 11, st == 3 ? 0xFF10131F : text, true);
            l.setTypeface(fLabel());
            l.setLetterSpacing(0.1f);
            l.setPadding(dp(10), 0, 0, 0);
            p.addView(l);
        }
        p.setOnClickListener(cl);
        return press(p);
    }

    private View makeClock(boolean compact) {
        int st = store.clockStyle();
        if (st == 5) return new View(this);
        ClockView cv = new ClockView(this);
        cv.setup(st, accent, text, muted, scale(), fLabel(),
                getResources().getDisplayMetrics().density, compact);
        return cv;
    }

    private View buildPs() {
        grid = null;
        searchBox = null;
        query = "";
        LinearLayout col = vbox();
        col.setPadding(dp(30), dp(14), dp(30), dp(12));

        // bar atas: L1 [tab kategori] R1
        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(keyChip("L1", v -> cycleCat(-1)));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chipsRow = hbox();
        chipsRow.setGravity(Gravity.CENTER_VERTICAL);
        chipsRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        hs.addView(chipsRow);
        hs.setFillViewport(true);
        chipsHs = hs;
        top.addView(hs, lpm(0, WC, 10, 0, 10, 0));
        ((LinearLayout.LayoutParams) hs.getLayoutParams()).weight = 1f;
        top.addView(keyChip("R1", v -> cycleCat(1)));
        if (store.topbar() == 4) top.setVisibility(View.GONE);
        col.addView(top, lp(MP, WC));

        final int ui = store.ui();
        gamesWrap = vbox();
        gamesWrap.setClipChildren(false);
        col.setClipChildren(false);
        psTitle = tv("", 24, text, true);
        psTitle.setTypeface(fTitle());
        psTitle.setMaxLines(1);
        psTitle.setEllipsize(TextUtils.TruncateAt.END);
        psTitle.setShadowLayer(8f, 0f, 2f, 0xAA000000);
        psSub = tv("", 12, muted, false);
        psRow2 = null;
        featured = null;
        psScroll = new SwipeRow(this);
        psScroll.setHorizontalScrollBarEnabled(false);
        psScroll.setClipChildren(false);
        psScroll.setClipToPadding(false);
        psScroll.setFillViewport(true);
        psRow = hbox();
        psRow.setClipChildren(false);
        psRow.setClipToPadding(false);
        if (ui == 2) {
            // gaya Xbox: kartu besar di kiri, kisi ubin di kanan
            top.addView(makeClock(true), lpm(WC, WC, 12, 0, 0, 0));
            LinearLayout body = hbox();
            featured = new FrameLayout(this);
            final float fr = dp(16);
            featured.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline o) {
                    o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), fr);
                }
            });
            featured.setClipToOutline(true);
            featured.setBackground(rr(0x66000000, 16));
            featured.setOnClickListener(v -> {
                if (psCurrent != null) launch(psCurrent);
            });
            body.addView(featured, lp(0, MP, 0.9f));
            LinearLayout g2 = vbox();
            g2.setGravity(Gravity.CENTER_VERTICAL);
            g2.setClipChildren(false);
            g2.setClipToPadding(false);
            psRow2 = hbox();
            psRow2.setClipChildren(false);
            g2.addView(psRow);
            g2.addView(psRow2, lpm(WC, WC, 0, 12, 0, 0));
            g2.setPadding(dp(14), dp(12), dp(14), dp(12));
            psScroll.addView(g2, new FrameLayout.LayoutParams(WC, MP));
            body.addView(psScroll, lpm(0, MP, 14, 0, 0, 0));
            ((LinearLayout.LayoutParams) psScroll.getLayoutParams()).weight = 1.5f;
            LinearLayout.LayoutParams bp = lpm(MP, 0, 0, 12, 0, 0);
            bp.weight = 1f;
            gamesWrap.addView(body, bp);
        } else {
            LinearLayout titleRow = hbox();
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout titleCol = vbox();
            if (ui == 4) {
                psTitle.setGravity(Gravity.CENTER);
                psSub.setGravity(Gravity.CENTER);
            }
            titleCol.addView(psTitle, lp(MP, WC));
            titleCol.addView(psSub, lpm(MP, WC, 0, 1, 0, 0));
            titleRow.addView(titleCol, lp(0, WC, 1f));
            titleRow.addView(makeClock(false));
            gamesWrap.addView(titleRow, lpm(MP, WC, 4, 12, 4, 0));
            psRow.setPadding(dp(30), dp(20), dp(30), dp(20));
            psRow.setGravity(Gravity.CENTER_VERTICAL);
            psScroll.addView(psRow, new FrameLayout.LayoutParams(WC, MP));
            gamesWrap.addView(psScroll, lp(MP, 0, 1f));
        }
        col.addView(gamesWrap, lp(MP, 0, 1f));
        accScroll = new ScrollView(this);
        accScroll.setVisibility(View.GONE);
        accScroll.setVerticalScrollBarEnabled(false);
        col.addView(accScroll, lp(MP, 0, 1f));

        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null) return false;
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > dp(50) && Math.abs(vx) > 300) {
                    if (!rowTouch && !filter.equals("acc")) {
                        psSelect(curSel() + (store.ui() == 2 ? 2 : 1) * (dx < 0 ? -1 : 1));
                    }
                    return true;
                }
                if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > dp(40) && Math.abs(vy) > 300) {
                    List<String> ks = tabKeys();
                    int ci = ks.indexOf(filter);
                    int ni = ci + (dy < 0 ? 1 : -1);
                    if (ni >= 0 && ni < ks.size()) setFilter(ks.get(ni), 0, dy < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
        col.setOnTouchListener((v, e) -> swipe.onTouchEvent(e));
        accScroll.setOnTouchListener((v, e) -> {
            swipe.onTouchEvent(e);
            return false;
        });

        // bar bawah: logo kiri, tombol bantuan kanan
        LinearLayout hint = hbox();
        hint.setGravity(Gravity.CENTER_VERTICAL);
        int bst = store.barStyle();
        boolean boxed = bst == 1 || bst == 2;
        if (bst == 1) {
            GradientDrawable hg = rr(panel, 22);
            hg.setStroke(dp(1), 0x26FFFFFF);
            hint.setBackground(hg);
        } else if (bst == 2) {
            GradientDrawable hg = rr(0x30FFFFFF, 22);
            hg.setStroke(dp(1), 0x55FFFFFF);
            hint.setBackground(hg);
        }
        hint.setPadding(dp(boxed ? 10 : 4), dp(boxed ? 6 : 0), dp(boxed ? 10 : 6), dp(boxed ? 6 : 0));
        TextView logo = tv("AQXO", 18, bc(), true);
        logo.setTypeface(fLabel());
        logo.setLetterSpacing(0.2f);
        logo.setShadowLayer(10f, 0f, 0f, bc());
        if (!store.barLogo()) logo.setVisibility(View.INVISIBLE);
        hint.addView(logo, lp(0, WC, 1f));
        hint.addView(hintBtn("\u2261", "MENU", v -> sectionMenu()), lpm(WC, WC, 0, 0, 6, 0));
        hint.addView(hintBtn("X", "OPSI", v -> {
            if (psCurrent != null) gameMenu(psCurrent);
        }), lpm(WC, WC, 0, 0, 6, 0));
        hint.addView(hintBtn("Y", "MAIN ACAK", v -> playRandom()), lpm(WC, WC, 0, 0, 6, 0));
        hint.addView(hintBtn("A", "MAIN", v -> {
            if (psCurrent != null) launch(psCurrent);
        }));
        if (bst == 3) {
            View bl = new View(this);
            bl.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00000000, bc(), accent2(), 0x00000000}));
            col.addView(bl, lpm(MP, dp(2), 0, 4, 0, 0));
        }
        col.addView(hint, lpm(MP, WC, 0, bst == 3 ? 6 : 4, 0, 0));

        refreshShelf();
        return col;
    }

    private void sectionMenu() {
        sheet("Menu", java.util.Arrays.asList("Tambah game ke rak", "Statistik", "Mode Fokus", "Kustom", "Tampilan menu game"), w -> {
            if (w == 0) pickGamesDialog();
            else if (w == 4) uiDialog();
            else showTab(w);
        });
    }

    private void cycleCat(int dir) {
        List<String> keys = tabKeys();
        int i = Math.max(0, keys.indexOf(filter));
        i = (i + dir + keys.size()) % keys.size();
        setFilter(keys.get(i), dir, 0);
    }

    private void goAcc(boolean up) {
        if (up) {
            setFilter("acc", 0, 1);
        } else {
            String k = prevTabKey != null && tabKeys().contains(prevTabKey) ? prevTabKey : "all";
            setFilter(k, 0, -1);
        }
    }

    private void psSelectQuiet(int i) {
        if (shown.isEmpty()) return;
        i = Math.max(0, Math.min(i, shown.size() - 1));
        if (i == curSel()) return;
        store.setSelected(i);
        sfx.play("tick");
        styleCards(true);
        updatePsHeader(true);
    }

    private void playSlide(View v) {
        if (slideX == 0 && slideY == 0) return;
        v.setAlpha(0f);
        v.setTranslationX(slideX * dp(70));
        v.setTranslationY(slideY * dp(50));
        v.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator()).start();
        slideX = 0;
        slideY = 0;
    }

    private View accTile(String glyph, String label, int color, View.OnClickListener cl) {
        LinearLayout t = vbox();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bgd = rr(0x33000000, 16);
        bgd.setStroke(dp(1), 0x22FFFFFF);
        t.setBackground(bgd);
        TextView g = tv(glyph, 24, 0xFFFFFFFF, true);
        g.setGravity(Gravity.CENTER);
        g.setBackground(rr(color, 16));
        t.addView(g, lp(dp(60), dp(60)));
        TextView l = tv(label, 11, text, true);
        l.setGravity(Gravity.CENTER);
        l.setMaxLines(2);
        l.setPadding(0, dp(6), 0, 0);
        t.addView(l, lp(dp(70), WC));
        t.setOnClickListener(cl);
        t.setFocusable(true);
        return press(t);
    }

    private View accRow(View... tiles) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = hbox();
        for (View v : tiles) r.addView(v, lpm(WC, WC, 0, 0, 12, 0));
        hs.addView(r);
        return hs;
    }

    private void uiDialog() {
        final int[] map = {1, 2, 3, 4, 0};
        sheet("Tampilan menu game", java.util.Arrays.asList("PS5", "Xbox", "Switch", "Carousel", "Klasik"), w -> {
            store.setUi(map[w]);
            rebuildTheme();
        });
    }

    private void buildAccessories() {
        accScroll.removeAllViews();
        LinearLayout col = vbox();
        col.setPadding(dp(4), dp(8), dp(4), dp(70));
        TextView s1 = tv("PERSONALISASI", 15, text, true);
        s1.setTypeface(fTitle());
        s1.setLetterSpacing(0.1f);
        col.addView(s1, lpm(WC, WC, 0, 0, 0, 8));
        col.addView(accRow(
                accTile("\u2699", "Preferensi", 0xFF2ED573, v -> showTab(3)),
                accTile("\u25A6", "Tampilan", 0xFFEF5350, v -> uiDialog()),
                accTile("\u25A4", "Wallpaper", 0xFFFF9800, v -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("image/*");
                    startActivityForResult(i, REQ_WALL);
                }),
                accTile("Aa", "Gaya Teks", 0xFF26C6DA, v -> showTab(3))));
        TextView s2 = tv("UTILITAS", 15, text, true);
        s2.setTypeface(fTitle());
        s2.setLetterSpacing(0.1f);
        col.addView(s2, lpm(WC, WC, 0, 18, 0, 8));
        col.addView(accRow(
                accTile("\u25B2", "Statistik", 0xFF29B6F6, v -> showTab(1)),
                accTile("\u25CE", "Mode Fokus", 0xFF66BB6A, v -> showTab(2)),
                accTile("+", "Tambah Game", 0xFFFFCA28, v -> pickGamesDialog()),
                accTile("\u21BB", "Main Acak", 0xFFAB47BC, v -> playRandom()),
                accTile("\u2302", "Layar Utama", 0xFF8D6E63, v -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                    } catch (Exception e) {
                        toast("Buka Pengaturan > Aplikasi > Aplikasi default.");
                    }
                })));
        accScroll.addView(col);
    }

    private FrameLayout addTile(int w, int h) {
        FrameLayout f = new FrameLayout(this);
        final float rad = dp(14);
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rad);
            }
        });
        f.setClipToOutline(true);
        f.setBackground(rr(0x66101830, 14));
        LinearLayout c = vbox();
        c.setGravity(Gravity.CENTER);
        TextView plus = tv("+", 34, accent, true);
        plus.setGravity(Gravity.CENTER);
        c.addView(plus);
        TextView l = tv("TAMBAH", 10, muted, true);
        l.setTypeface(fLabel());
        l.setLetterSpacing(0.14f);
        l.setGravity(Gravity.CENTER);
        c.addView(l);
        f.addView(c, new FrameLayout.LayoutParams(MP, MP));
        f.setOnClickListener(v -> pickGamesDialog());
        f.setAlpha(0.85f);
        return f;
    }

    private void playRandom() {
        if (shown.isEmpty()) return;
        launch(shown.get(new Random().nextInt(shown.size())));
    }

    private int curSel() {
        return Math.max(0, Math.min(store.selected(), Math.max(0, shown.size() - 1)));
    }

    private void psSelect(int i) {
        if (shown.isEmpty()) return;
        i = Math.max(0, Math.min(i, shown.size() - 1));
        if (i == curSel()) return;
        store.setSelected(i);
        sfx.play("tick");
        styleCards(true);
        updatePsHeader(true);
        scrollToSel(true);
    }

    private int domColor(Drawable d) {
        try {
            Bitmap b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, 8, 8);
            d.draw(c);
            long r = 0, g = 0, bl = 0, n = 0;
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    int p = b.getPixel(x, y);
                    if (Color.alpha(p) < 128) continue;
                    r += Color.red(p);
                    g += Color.green(p);
                    bl += Color.blue(p);
                    n++;
                }
            }
            b.recycle();
            if (n == 0) return 0xFF2A3350;
            return Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
        } catch (Exception e) {
            return 0xFF2A3350;
        }
    }

    private FrameLayout posterCard(GameInfo g, int w, int h) {
        FrameLayout f = new FrameLayout(this);
        final float rad = dp(14);
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rad);
            }
        });
        f.setClipToOutline(true);
        boolean custom = coverFile(g.pkg).exists();
        if (custom) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(cover(g));
            f.addView(iv, new FrameLayout.LayoutParams(w, h));
        } else {
            int dc;
            Integer cached = domCache.get(g.pkg);
            if (cached != null) {
                dc = cached;
            } else {
                dc = domColor(g.icon);
                domCache.put(g.pkg, dc);
            }
            float[] hsv = new float[3];
            Color.colorToHSV(dc, hsv);
            hsv[1] = Math.min(1f, hsv[1] * 1.1f);
            hsv[2] = Math.max(0.35f, Math.min(0.75f, hsv[2]));
            int top = Color.HSVToColor(hsv);
            hsv[2] *= 0.35f;
            int bot = Color.HSVToColor(hsv);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bot});
            f.setBackground(bg);
            int isz = (int) (w * 0.72f);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(g.icon);
            shape(iv);
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(isz, isz, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            ip.topMargin = (int) ((h * 0.78f - isz) / 2f);
            f.addView(iv, ip);
        }
        // gradasi + nama di bawah
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xCC000000}));
        f.addView(scrim, new FrameLayout.LayoutParams(w, (int) (h * 0.42f), Gravity.BOTTOM));
        TextView l = tv(g.label, 12, 0xFFFFFFFF, true);
        l.setMaxLines(2);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setPadding(dp(10), 0, dp(10), dp(10));
        f.addView(l, new FrameLayout.LayoutParams(w, WC, Gravity.BOTTOM));
        if (favCache.contains(g.pkg)) {
            TextView star = tv("★", 15, accent, true);
            star.setShadowLayer(4f, 0f, 0f, 0xFF000000);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(WC, WC, Gravity.TOP | Gravity.END);
            sp.setMargins(0, dp(4), dp(8), 0);
            f.addView(star, sp);
        }
        return f;
    }

    private Bitmap blurOf(GameInfo g) {
        Bitmap b = blurCache.get(g.pkg);
        if (b != null) return b;
        b = Bitmap.createBitmap(14, 14, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(0xFF10131A);
        try {
            g.icon.setBounds(0, 0, 14, 14);
            g.icon.draw(cv);
        } catch (Exception ignored) {
        }
        blurCache.put(g.pkg, b);
        return b;
    }

    /** kartu vertikal: ikon di tengah, latar kabur dari warna ikonnya, nama di bawah */
    private FrameLayout vCard(GameInfo g, int w, int h) {
        FrameLayout f = new FrameLayout(this);
        final float rad = dp(14);
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rad);
            }
        });
        f.setClipToOutline(true);
        f.setBackgroundColor(0xFF10131A);
        if (coverFile(g.pkg).exists()) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(cover(g));
            f.addView(iv, new FrameLayout.LayoutParams(w, h));
        } else {
            ImageView bgv = new ImageView(this);
            bgv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            bgv.setImageBitmap(blurOf(g));
            f.addView(bgv, new FrameLayout.LayoutParams(w, h));
            View dim = new View(this);
            dim.setBackgroundColor(0x4D000000);
            f.addView(dim, new FrameLayout.LayoutParams(w, h));
            int isz = (int) (w * 0.78f);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(g.icon);
            shape(iv);
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(isz, isz, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            ip.topMargin = (int) ((h * 0.80f - isz) / 2f);
            f.addView(iv, ip);
        }
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xE0000000}));
        f.addView(scrim, new FrameLayout.LayoutParams(w, (int) (h * 0.36f), Gravity.BOTTOM));
        TextView l = tv(g.label, 11, 0xFFFFFFFF, true);
        l.setMaxLines(2);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setPadding(dp(8), 0, dp(8), dp(8));
        f.addView(l, new FrameLayout.LayoutParams(w, WC, Gravity.BOTTOM));
        if (favCache.contains(g.pkg)) {
            TextView star = tv("\u2605", 14, accent, true);
            star.setShadowLayer(4f, 0f, 0f, 0xFF000000);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(WC, WC, Gravity.TOP | Gravity.END);
            sp.setMargins(0, dp(4), dp(7), 0);
            f.addView(star, sp);
        }
        return f;
    }

    private int domOf(GameInfo g) {
        Integer c = domCache.get(g.pkg);
        if (c == null) {
            c = domColor(g.icon);
            domCache.put(g.pkg, c);
        }
        return c;
    }

    private GradientDrawable domGradient(int dc) {
        float[] hsv = new float[3];
        Color.colorToHSV(dc, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.1f);
        hsv[2] = Math.max(0.35f, Math.min(0.75f, hsv[2]));
        int top = Color.HSVToColor(hsv);
        hsv[2] *= 0.35f;
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, Color.HSVToColor(hsv)});
    }

    private FrameLayout tileCard(GameInfo g, int size, boolean full) {
        FrameLayout f = new FrameLayout(this);
        final float rad = dp(full ? 18 : 12);
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rad);
            }
        });
        f.setClipToOutline(true);
        f.setBackground(domGradient(domOf(g)));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setImageDrawable(cover(g));
        if (full) {
            f.addView(iv, new FrameLayout.LayoutParams(size, size));
        } else {
            int isz = (int) (size * 0.72f);
            shape(iv);
            f.addView(iv, new FrameLayout.LayoutParams(isz, isz, Gravity.CENTER));
        }
        if (favCache.contains(g.pkg)) {
            TextView star = tv("\u2605", 13, accent, true);
            star.setShadowLayer(4f, 0f, 0f, 0xFF000000);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(WC, WC, Gravity.TOP | Gravity.END);
            sp.setMargins(0, dp(3), dp(6), 0);
            f.addView(star, sp);
        }
        return f;
    }

    private void updateFeatured(boolean animate) {
        if (featured == null) return;
        featured.removeAllViews();
        if (psCurrent == null) return;
        GameInfo g = psCurrent;
        Bitmap bn = banner(g.pkg);
        if (bn != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(bn);
            featured.setBackground(rr(0x66000000, 16));
            featured.addView(iv, new FrameLayout.LayoutParams(MP, MP));
        } else {
            featured.setBackground(domGradient(domOf(g)));
            int isz = Math.max(dp(64), Math.min(screenH() - dp(24 + 190 + 90), dp(120)));
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(cover(g));
            shape(iv);
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(isz, isz, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            ip.topMargin = dp(18);
            featured.addView(iv, ip);
        }
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xDD000000}));
        featured.addView(scrim, new FrameLayout.LayoutParams(MP, MP));
        LinearLayout info = vbox();
        info.setPadding(dp(16), 0, dp(16), dp(14));
        TextView t = tv(g.label.toUpperCase(), 19, 0xFFFFFFFF, true);
        t.setTypeface(fTitle());
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(t);
        long last = store.lastPlayed(g.pkg);
        TextView sub = tv(last > 0 ? "Dimainkan " + Fmt.ago(last) : "Belum pernah dimainkan", 11, 0xCCFFFFFF, false);
        info.addView(sub, lpm(WC, WC, 0, 2, 0, 8));
        TextView go = tv("A   MULAI", 12, 0xFF0A1020, true);
        go.setTypeface(fLabel());
        go.setLetterSpacing(0.12f);
        go.setPadding(dp(16), dp(8), dp(16), dp(8));
        go.setBackground(rr(accent, 20));
        info.addView(go, lp(WC, WC));
        featured.addView(info, new FrameLayout.LayoutParams(MP, WC, Gravity.BOTTOM));
        if (animate) {
            featured.setAlpha(0.2f);
            featured.animate().alpha(1f).setDuration(220).start();
        }
    }

    private void styleCards(boolean animate) {
        int sel = curSel();
        int ui = store.ui();
        for (int i = 0; i < psCards.size(); i++) {
            FrameLayout c = psCards.get(i);
            boolean on = i == sel;
            int dist = i - sel;
            if (on) {
                GradientDrawable ring = new GradientDrawable();
                ring.setColor(Color.TRANSPARENT);
                ring.setStroke(dp(ui == 3 ? 4 : 3), ui == 2 ? 0xFFFFFFFF : accent);
                ring.setCornerRadius(dp(14));
                c.setForeground(ring);
            } else {
                c.setForeground(null);
            }
            float sc;
            float al;
            float ry = 0f;
            switch (ui) {
                case 2:
                    sc = on ? 1.07f : 1f;
                    al = on ? 1f : 0.8f;
                    break;
                case 3:
                    sc = on ? 1.14f : 1f;
                    al = on ? 1f : 0.88f;
                    break;
                case 4: {
                    int d = Math.abs(dist);
                    sc = Math.max(0.62f, 1.18f - 0.22f * d);
                    al = Math.max(0.3f, 1f - 0.28f * d);
                    ry = dist == 0 ? 0f : (dist > 0 ? -38f : 38f);
                    c.setCameraDistance(getResources().getDisplayMetrics().density * 9000f);
                    c.setTranslationZ(on ? dp(6) : 0f);
                    break;
                }
                default:
                    sc = on ? 1.1f : 0.93f;
                    al = on ? 1f : 0.72f;
                    break;
            }
            if (animate) {
                c.animate().scaleX(sc).scaleY(sc).alpha(al).rotationY(ry).setDuration(240)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            } else {
                c.setScaleX(sc);
                c.setScaleY(sc);
                c.setAlpha(al);
                c.setRotationY(ry);
            }
        }
    }

    private void updatePsHeader(boolean animate) {
        if (shown.isEmpty()) return;
        psCurrent = shown.get(curSel());
        psTitle.setText(psCurrent.label.toUpperCase());
        long last = store.lastPlayed(psCurrent.pkg);
        psSub.setText(last > 0
                ? "Terakhir dimainkan " + Fmt.ago(last) + "  \u00B7  dibuka " + store.launchCount(psCurrent.pkg) + "x"
                : "Belum pernah dimainkan dari sini");
        if (animate) {
            for (View x : new View[]{psTitle, psSub}) {
                x.setAlpha(0f);
                x.setTranslationX(-dp(14));
                x.animate().alpha(1f).translationX(0f).setDuration(220)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
        updateBackdrop(animate);
        if (store.ui() == 2) updateFeatured(animate);
    }

    private File bannerFile(String pkg) {
        return new File(new File(getFilesDir(), "banners"), pkg + ".jpg");
    }

    private synchronized Bitmap bannerCached(String pkg) {
        return bannerCache.get(pkg);
    }

    private synchronized Bitmap banner(String pkg) {
        Bitmap b = bannerCache.get(pkg);
        if (b != null) return b;
        File f = bannerFile(pkg);
        if (!f.exists()) return null;
        b = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (b != null) {
            if (bannerCache.size() >= 4) bannerCache.clear();
            bannerCache.put(pkg, b);
        }
        return b;
    }

    private void updateBackdrop(boolean animate) {
        uiH.removeCallbacks(bdRun);
        if (!animate) updateBackdropNow();
        else uiH.postDelayed(bdRun, 90);
    }

    private void updateBackdropNow() {
        if (backdrop == null || psCurrent == null) return;
        final GameInfo cur = psCurrent;
        Integer tint = domCache.get(psCurrent.pkg);
        if (tint == null) {
            tint = domColor(psCurrent.icon);
            domCache.put(psCurrent.pkg, tint);
        }
        final int tn = tint;
        Bitmap bb = bannerCached(cur.pkg);
        if (bb != null || !bannerFile(cur.pkg).exists()) {
            backdrop.show(bb, tn, true);
        } else {
            backdrop.show(null, tn, true);
            new Thread(() -> {
                final Bitmap nb = banner(cur.pkg);
                if (nb != null) uiH.post(() -> {
                    if (psCurrent == cur && backdrop != null) backdrop.show(nb, tn, true);
                });
            }).start();
        }
        fxCall("setTint('" + hex(tn) + "');");
    }

    private void scrollToSel(final boolean smooth) {
        final int sel = curSel();
        final boolean x2 = store.ui() == 2;
        psScroll.post(() -> {
            LinearLayout r = x2 ? (sel % 2 == 0 ? psRow : psRow2) : psRow;
            int ci = x2 ? sel / 2 : sel;
            if (r == null || ci >= r.getChildCount()) return;
            View v = r.getChildAt(ci);
            int x = Math.max(0, v.getLeft() - (psScroll.getWidth() - v.getWidth()) / 2);
            if (scrollAnim != null) scrollAnim.cancel();
            if (smooth) {
                scrollAnim = android.animation.ObjectAnimator.ofInt(psScroll, "scrollX", psScroll.getScrollX(), x);
                scrollAnim.setDuration(300);
                scrollAnim.setInterpolator(new DecelerateInterpolator(1.8f));
                scrollAnim.start();
            } else {
                psScroll.scrollTo(x, 0);
            }
        });
    }

    private void refreshPs() {
        if (psRow == null || chipsRow == null) return;
        if (filter.startsWith("cat:") && !store.categories().contains(filter.substring(4))) filter = "all";
        shown = visible();
        fillChips();
        final boolean acc = filter.equals("acc");
        gamesWrap.setVisibility(acc ? View.GONE : View.VISIBLE);
        accScroll.setVisibility(acc ? View.VISIBLE : View.GONE);
        if (acc) {
            psCurrent = null;
            buildAccessories();
            if (backdrop != null) backdrop.show(null, 0, true);
            playSlide(accScroll);
            return;
        }
        psRow.removeAllViews();
        if (psRow2 != null) psRow2.removeAllViews();
        psCards.clear();
        final int ui = store.ui();
        if (shown.isEmpty()) {
            psCurrent = null;
            psTitle.setText(data.games.isEmpty() ? "RAK MASIH KOSONG" : "TIDAK ADA GAME DI SINI");
            psSub.setText(data.games.isEmpty()
                    ? "Ketuk MENU lalu Tambah game ke rak untuk memilih game."
                    : "Coba pilih kategori lain.");
            if (featured != null) {
                featured.removeAllViews();
                TextView e = tv(psTitle.getText().toString(), 16, text, true);
                e.setGravity(Gravity.CENTER);
                featured.addView(e, new FrameLayout.LayoutParams(MP, MP));
            }
            return;
        }
        float isc = store.iconScale() / 100f;
        int availH = screenH() - dp(175);
        int posterH = (int) ((availH - dp(36)) / (ui == 4 ? 1.24f : 1.14f));
        posterH = (int) (Math.max(dp(100), Math.min(posterH, dp(210))) * isc);
        posterH = Math.min(posterH, (int) ((availH - dp(28)) / (ui == 4 ? 1.24f : 1.14f)));
        final int cw, ch, gap;
        if (ui == 2) {
            ch = (int) (Math.max(dp(72), Math.min((int) ((screenH() - dp(24 + 200)) / 2f - dp(6)), dp(120))) * isc);
            cw = (int) (ch * 0.74f);
            gap = 12;
        } else if (ui == 3) {
            ch = (int) (posterH * 0.92f);
            cw = (int) (ch * 0.72f);
            gap = 10;
        } else {
            ch = posterH;
            cw = (int) (posterH * 0.68f);
            gap = 14;
        }
        for (int i = 0; i < shown.size(); i++) {
            final int idx = i;
            final GameInfo g = shown.get(i);
            FrameLayout card = vCard(g, cw, ch);
            card.setOnClickListener(v -> {
                if (idx == curSel()) launch(g);
                else psSelect(idx);
            });
            card.setOnLongClickListener(v -> {
                gameMenu(g);
                return true;
            });
            if (ui == 2) (i % 2 == 0 ? psRow : psRow2).addView(card, lpm(cw, ch, 0, 0, gap, 0));
            else psRow.addView(card, lpm(cw, ch, 0, 0, gap, 0));
            psCards.add(card);
        }
        if (ui == 2) (shown.size() % 2 == 0 ? psRow : psRow2).addView(addTile(cw, ch), lpm(cw, ch, 0, 0, gap, 0));
        else psRow.addView(addTile(cw, ch), lpm(cw, ch, 0, 0, gap, 0));
        store.setSelected(curSel());
        styleCards(false);
        updatePsHeader(false);
        scrollToSel(false);
        playSlide(gamesWrap);
    }

    @Override
    public boolean onKeyDown(int k, KeyEvent e) {
        ConsoleMode cm = topConsole();
        if (cm != null) return cm.key(k) || super.onKeyDown(k, e);
        if (v2 != null && !overlayOpen() && v2.key(k)) return true;
        if (tab == 0 && store.ui() != 0 && psCurrent != null) {
            if (store.ui() == 2) {
                int cs = curSel();
                if (k == KeyEvent.KEYCODE_DPAD_LEFT) {
                    psSelect(cs - 2);
                    return true;
                } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    psSelect(cs + 2);
                    return true;
                } else if (k == KeyEvent.KEYCODE_DPAD_UP) {
                    if (cs % 2 == 1) psSelect(cs - 1);
                    return true;
                } else if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (cs % 2 == 0) psSelect(cs + 1);
                    return true;
                }
            }
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    psSelect(curSel() - 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    psSelect(curSel() + 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_BUTTON_A:
                case KeyEvent.KEYCODE_ENTER:
                    launch(psCurrent);
                    return true;
                case KeyEvent.KEYCODE_BUTTON_X:
                    gameMenu(psCurrent);
                    return true;
                case KeyEvent.KEYCODE_BUTTON_Y:
                    playRandom();
                    return true;
                case KeyEvent.KEYCODE_BUTTON_L1:
                    cycleCat(-1);
                    return true;
                case KeyEvent.KEYCODE_BUTTON_R1:
                    cycleCat(1);
                    return true;
                default:
                    break;
            }
        }
        return super.onKeyDown(k, e);
    }

    private void refreshShelf() {
        if (v2 != null) { v2.reload(); return; }
        if (tab != 0) return;
        favCache = store.getSet("favs");
        if (store.ui() != 0) {
            refreshPs();
            return;
        }
        if (grid == null) return;
        if (filter.startsWith("cat:") && !store.categories().contains(filter.substring(4))) filter = "all";
        shown = visible();

        fillChips();

        recentWrap.removeAllViews();
        if (filter.equals("all") && query.trim().isEmpty()) {
            List<GameInfo> rec = new ArrayList<>();
            for (GameInfo g : data.games) if (store.lastPlayed(g.pkg) > 0) rec.add(g);
            Collections.sort(rec, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
            if (!rec.isEmpty()) {
                recentWrap.addView(label("Lanjutkan bermain"), lpm(WC, WC, 0, 14, 0, 8));
                HorizontalScrollView hs = new HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = hbox();
                for (int i = 0; i < Math.min(6, rec.size()); i++) {
                    final GameInfo g = rec.get(i);
                    int rsz = (int) (dp(56) * store.iconScale() / 100f);
                    ImageView iv = iconView(g, rsz);
                    iv.setOnClickListener(v -> launch(g));
                    row.addView(iv, lpm(rsz, rsz, 0, 0, 12, 0));
                }
                hs.addView(row);
                recentWrap.addView(hs, lp(MP, WC));
            }
        }

        fillGrid();
        boolean empty = shown.isEmpty();
        grid.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        emptyText.setText(data.games.isEmpty()
                ? "Belum ada game terdeteksi. Ketuk + Tambah untuk memilih game dari aplikasi yang terpasang."
                : "Tidak ada game di sini.");
    }

    // ------------------------------------------------------------ meluncurkan game dan mode fokus

    private void launch(GameInfo g) {
        final boolean iso = IsoLib.isIso(g.pkg);
        final Intent i = iso ? IsoLib.intent(this, g.pkg) : getPackageManager().getLaunchIntentForPackage(g.pkg);
        if (i == null) {
            if (iso) {
                toast(IsoLib.lastError);
                if (IsoLib.lastMissing) IsoLib.openStore(this);
            } else toast("Tidak bisa membuka " + g.label);
            return;
        }
        if (launching) return;
        if (store.getb("sp_on", false) && PanelService.canDraw(this)) PanelService.start(this, g.label, false);
        launching = true;
        sfx.play("ok");
        startFocusIfNeeded();
        store.recordLaunch(g.pkg);
        if (brain != null) brain.noteLaunch(g.label);
        final Runnable go = () -> {
            try {
                startActivity(i);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            } catch (Exception e) {
                launching = false;
                clearLaunchLayer();
                toast("Tidak bisa membuka game.");
            }
        };
        final int raw = introRaw(false);
        if (raw != 0) {
            launchLayer = playIntroVideo(raw, 7500, go);
        } else {
            showLaunchOverlay(g);
            outer.postDelayed(go, 480);
        }
    }

    private void showLaunchOverlay(GameInfo g) {
        final FrameLayout l = new FrameLayout(this);
        l.setBackgroundColor(0xF0060912);
        l.setClickable(true);
        l.setAlpha(0f);
        LinearLayout c = vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout stack = new FrameLayout(this);
        final View ring = new View(this);
        GradientDrawable rg = new GradientDrawable();
        rg.setShape(GradientDrawable.OVAL);
        rg.setColor(Color.TRANSPARENT);
        rg.setStroke(dp(3), accent);
        ring.setBackground(rg);
        stack.addView(ring, new FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER));
        ImageView iv = iconView(g, dp(96));
        stack.addView(iv, new FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER));
        c.addView(stack, lp(dp(96), dp(96)));
        TextView small = tv("MEMULAI", 11, accent, true);
        small.setTypeface(fLabel());
        small.setLetterSpacing(0.3f);
        c.addView(small, lpm(WC, WC, 0, 18, 0, 0));
        TextView name = tv(g.label, 20, text, true);
        name.setTypeface(fTitle());
        name.setGravity(Gravity.CENTER);
        c.addView(name, lpm(WC, WC, 0, 2, 0, 0));
        l.addView(c, new FrameLayout.LayoutParams(WC, WC, Gravity.CENTER));
        outer.addView(l, new FrameLayout.LayoutParams(MP, MP));
        launchLayer = l;
        l.animate().alpha(1f).setDuration(200).start();
        iv.setScaleX(0.7f);
        iv.setScaleY(0.7f);
        iv.animate().scaleX(1.1f).scaleY(1.1f).setDuration(480)
                .setInterpolator(new OvershootInterpolator()).start();
        ring.setAlpha(0.9f);
        ring.animate().scaleX(2.4f).scaleY(2.4f).alpha(0f).setDuration(650).start();
    }

    private void clearLaunchLayer() {
        if (launchLayer == null) return;
        final View l = launchLayer;
        final FrameLayout o = outer;
        launchLayer = null;
        l.animate().alpha(0f).setDuration(250).withEndAction(() -> o.removeView(l)).start();
    }

    private int introRaw(boolean open) {
        int v = store.introOpen();
        if (v == 2) return 0; // dimatikan
        return open ? R.raw.intro_open_1 : R.raw.intro_start_1;
    }

    /** memutar video intro layar penuh; done dipanggil sekali saat selesai, gagal, atau layar diketuk */
    private FrameLayout playIntroVideo(int raw, long maxMs, final Runnable done) {
        final FrameLayout l = new FrameLayout(this);
        l.setBackgroundColor(0xFF000000);
        l.setClickable(true);
        final boolean[] fin = {false};
        final Runnable end = () -> {
            if (fin[0]) return;
            fin[0] = true;
            done.run();
        };
        final IntroVideoView vv = new IntroVideoView(this, raw, end);
        l.addView(vv, new FrameLayout.LayoutParams(MP, MP));
        l.setOnClickListener(v -> end.run());
        outer.addView(l, new FrameLayout.LayoutParams(MP, MP));
        l.postDelayed(end, maxMs);
        return l;
    }

    private void playSplash() {
        final int raw = introRaw(true);
        if (raw == 0) {
            DesktopV3.bootReady();
            maybeAutoConsole();
            return;
        }
        root.setAlpha(0f);
        final FrameLayout[] holder = new FrameLayout[1];
        final FrameLayout o = outer;
        holder[0] = playIntroVideo(raw, 7500, () -> {
            DesktopV3.bootReady();
            maybeAutoConsole();
            final FrameLayout sp = holder[0];
            if (sp != null) sp.animate().alpha(0f).setDuration(380).withEndAction(() -> o.removeView(sp)).start();
            root.setTranslationY(dp(18));
            root.animate().alpha(1f).translationY(0f).setDuration(420)
                    .setInterpolator(new DecelerateInterpolator()).start();
        });
    }

    /** pratinjau intro dari Pengaturan */
    private void previewIntro(int raw) {
        final FrameLayout[] holder = new FrameLayout[1];
        final FrameLayout o = outer;
        holder[0] = playIntroVideo(raw, 7500, () -> {
            final FrameLayout sp = holder[0];
            if (sp != null) sp.animate().alpha(0f).setDuration(250).withEndAction(() -> o.removeView(sp)).start();
        });
    }

    private NotificationManager nm() {
        return (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private boolean policyOk() {
        return nm().isNotificationPolicyAccessGranted();
    }

    // ------------------------------------------------------------ catatan galat

    /** menyimpan jejak galat di HP ini saja (tidak dikirim ke mana pun) supaya bisa dilihat saat AQXO dibuka lagi */
    private void installCrashLog() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        final Context ctx = getApplicationContext();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                String s = sw.toString();
                ctx.getSharedPreferences("crashlog", 0).edit().putString("last", s.length() > 3500 ? s.substring(0, 3500) : s).commit();
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    private void showLastCrash() {
        try {
            final android.content.SharedPreferences sp = getSharedPreferences("crashlog", 0);
            final String last = sp.getString("last", "");
            if (last.isEmpty()) return;
            sp.edit().remove("last").apply();
            TextView body = tv(last, 10, text, false);
            body.setTypeface(Typeface.MONOSPACE);
            body.setTextIsSelectable(true);
            body.setPadding(dp(16), dp(8), dp(16), dp(8));
            ScrollView sv = new ScrollView(this);
            sv.addView(body);
            new android.app.AlertDialog.Builder(this)
                    .setTitle(I18n.t("AQXO berhenti tak terduga tadi"))
                    .setView(sv)
                    .setPositiveButton(I18n.t("Salin"), (d, w) -> {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("galat", last));
                        toast("Disalin.");
                    })
                    .setNegativeButton(I18n.t("Tutup"), null)
                    .show();
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------ profil mode

    private final android.content.BroadcastReceiver profRx = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // data baterai terbaru baru tersedia sesaat setelah charger berubah
            popHd.postDelayed(() -> Profiles.evaluate(MainActivity.this, store), 1500);
        }
    };
    private boolean profRxOn;

    private void profilesStart() {
        Profiles.host = new Profiles.Host() {
            @Override public void dnd(int level) { applyProfileDnd(level); }

            @Override public void changed(String id, boolean on, boolean manual) {
                runOnUiThread(() -> {
                    if (!launching) rebuildTheme();
                    toast(on ? Profiles.msgOn(id) : Profiles.msgOff(id));
                    if (popupAllowed()) {
                        List<MiruCue.Line> l = new ArrayList<>();
                        l.add(MiruCue.L(Profiles.comment(id, on, Persona.nova(store)), on ? "senang" : "idle"));
                        showPopup(l);
                    }
                });
            }
        };
        if (!profRxOn) {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_POWER_CONNECTED);
            f.addAction(Intent.ACTION_POWER_DISCONNECTED);
            try {
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(profRx, f, Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(profRx, f);
                profRxOn = true;
            } catch (Exception ignored) { }
        }
        try { Profiles.evaluate(this, store); } catch (Exception ignored) { }
    }

    private void profilesStop() {
        if (profRxOn) {
            try { unregisterReceiver(profRx); } catch (Exception ignored) { }
            profRxOn = false;
        }
    }

    /** Jangan Ganggu milik profil: terpisah dari mode Fokus game */
    private void applyProfileDnd(int level) {
        if (!policyOk()) return;
        NotificationManager n = nm();
        if (level > 0) {
            if (!store.getb("prof_dnd", false)) store.setPrevFilter(n.getCurrentInterruptionFilter());
            n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            store.putb("prof_dnd", true);
        } else if (store.getb("prof_dnd", false)) {
            int prev = store.prevFilter();
            if (prev <= 0) prev = NotificationManager.INTERRUPTION_FILTER_ALL;
            n.setInterruptionFilter(prev);
            store.putb("prof_dnd", false);
        }
    }

    private void startFocusIfNeeded() {
        if (!store.focusOn()) return;
        if (!policyOk()) {
            toast("Mode Fokus butuh izin Jangan Ganggu. Buka tab Fokus.");
            return;
        }
        NotificationManager n = nm();
        if (!store.focusActive()) store.setPrevFilter(n.getCurrentInterruptionFilter());
        n.setInterruptionFilter(store.focusLevel() == 1
                ? NotificationManager.INTERRUPTION_FILTER_NONE
                : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        store.setFocusActive(true);
    }

    private void endFocus() {
        if (!store.focusActive()) return;
        if (policyOk()) {
            int prev = store.prevFilter();
            if (prev <= 0) prev = NotificationManager.INTERRUPTION_FILTER_ALL;
            nm().setInterruptionFilter(prev);
        }
        store.setFocusActive(false);
    }

    // ------------------------------------------------------------ menu dan dialog game

    private File coverFile(String pkg) {
        return new File(new File(getFilesDir(), "covers"), pkg + ".jpg");
    }

    private Drawable cover(GameInfo g) {
        Drawable d = covers.get(g.pkg);
        if (d != null) return d;
        File f = coverFile(g.pkg);
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) {
                d = new BitmapDrawable(getResources(), b);
                covers.put(g.pkg, d);
                return d;
            }
        }
        return g.icon;
    }

    private void gameMenu(final GameInfo g) {
        final boolean fav = favCache.contains(g.pkg);
        final boolean hasCover = coverFile(g.pkg).exists();
        final List<String> items = new ArrayList<>();
        items.add(fav ? "Hapus dari favorit" : "Tambah ke favorit");
        items.add("Ganti nama");
        items.add("Ganti sampul");
        if (hasCover) items.add("Hapus sampul");
        items.add("Ganti banner");
        if (bannerFile(g.pkg).exists()) items.add("Hapus banner");
        items.add("Atur kategori");
        items.add("Keluarkan dari rak");
        items.add("Info aplikasi");
        sheet(g.label, items, w -> {
                    String s = items.get(w);
                    if (s.startsWith("Tambah ke favorit") || s.startsWith("Hapus dari favorit")) {
                        store.toggle("favs", g.pkg);
                        refreshShelf();
                    } else if (s.equals("Ganti nama")) {
                        renameDialog(g);
                    } else if (s.equals("Ganti sampul")) {
                        pendingCoverPkg = g.pkg;
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("image/*");
                        startActivityForResult(i, REQ_COVER);
                    } else if (s.equals("Hapus sampul")) {
                        coverFile(g.pkg).delete();
                        covers.remove(g.pkg);
                        refreshShelf();
                    } else if (s.equals("Ganti banner")) {
                        pendingBannerPkg = g.pkg;
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("image/*");
                        startActivityForResult(i, REQ_BANNER);
                    } else if (s.equals("Hapus banner")) {
                        bannerFile(g.pkg).delete();
                        bannerCache.remove(g.pkg);
                        updateBackdrop(true);
                        if (v2 != null) v2.reload();
                    } else if (s.equals("Atur kategori")) {
                        categoryDialog(g);
                    } else if (s.equals("Keluarkan dari rak")) {
                        Set<String> inc = store.getSet("include");
                        Set<String> exc = store.getSet("exclude");
                        inc.remove(g.pkg);
                        exc.add(g.pkg);
                        store.putSet("include", inc);
                        store.putSet("exclude", exc);
                        loadData();
                    } else if (s.equals("Info aplikasi")) {
                        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + g.pkg));
                        startActivity(i);
                    }
                });
    }

    private EditText input(String hint, String value) {
        EditText e = new I18nEditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setSelection(e.getText().length());
        return e;
    }

    private void renameDialog(final GameInfo g) {
        final EditText e = input(g.defaultLabel, g.label.equals(g.defaultLabel) ? "" : g.label);
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(I18n.t("Ganti nama"))
                .setMessage(I18n.t("Kosongkan untuk memakai nama asli."))
                .setView(e)
                .setPositiveButton(I18n.t("Simpan"), (d, w) -> {
                    store.setName(g.pkg, e.getText().toString());
                    loadData();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private void newCategoryDialog() {
        final EditText e = input("Misalnya Balapan", "");
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(I18n.t("Kategori baru"))
                .setView(e)
                .setPositiveButton(I18n.t("Buat"), (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (n.isEmpty()) return;
                    store.addCategory(n);
                    filter = "cat:" + n;
                    refreshShelf();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private void categoryDialog(final GameInfo g) {
        final List<String> cats = store.categories();
        if (cats.isEmpty()) {
            toast("Buat kategori dulu lewat tombol + Kategori.");
            return;
        }
        final boolean[] on = new boolean[cats.size()];
        for (int i = 0; i < on.length; i++) on[i] = store.inCategory(cats.get(i), g.pkg);
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(I18n.t("Kategori untuk ") + g.label)
                .setMultiChoiceItems(cats.toArray(new String[0]), on, (d, w, checked) -> on[w] = checked)
                .setPositiveButton(I18n.t("Simpan"), (d, w) -> {
                    for (int i = 0; i < on.length; i++) store.setInCategory(cats.get(i), g.pkg, on[i]);
                    refreshShelf();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private void pickGamesDialog() {
        final List<GameInfo> others = data.others;
        if (others.isEmpty()) {
            isoDialog();
            return;
        }
        String[] names = new String[others.size()];
        for (int i = 0; i < names.length; i++) names[i] = others.get(i).label;
        final boolean[] on = new boolean[names.length];
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(I18n.t("Tambah ke rak game"))
                .setMultiChoiceItems(names, on, (d, w, checked) -> on[w] = checked)
                .setPositiveButton(I18n.t("Tambah"), (d, w) -> {
                    Set<String> inc = store.getSet("include");
                    Set<String> exc = store.getSet("exclude");
                    for (int i = 0; i < on.length; i++) {
                        if (on[i]) {
                            inc.add(others.get(i).pkg);
                            exc.remove(others.get(i).pkg);
                        }
                    }
                    store.putSet("include", inc);
                    store.putSet("exclude", exc);
                    loadData();
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .setNeutralButton("ISO / PSP", (d, w) -> isoDialog())
                .show();
    }

    private static final int REQ_ISO = 9202;
    private static final int REQ_ISO2 = 9205;
    private static final int REQ_PACK_X = 9203;
    private static final int REQ_PACK_I = 9204;
    private boolean[] packGroups;

    private void packExportDialog() {
        final boolean en = I18n.isEn();
        final String[] names = en ? ThemePack.GROUPS_EN : ThemePack.GROUPS_ID;
        final boolean[] on = {true, true, true, true};
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(en ? "Export theme pack (ZIP)" : "Ekspor paket tema (ZIP)")
                .setMultiChoiceItems(names, on, (d, w, checked) -> on[w] = checked)
                .setPositiveButton(en ? "Save…" : "Simpan…", (d, w) -> {
                    packGroups = on.clone();
                    try {
                        Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        it.addCategory(Intent.CATEGORY_OPENABLE);
                        it.setType("application/zip");
                        it.putExtra(Intent.EXTRA_TITLE, "AQXO-Theme.zip");
                        startActivityForResult(it, REQ_PACK_X);
                    } catch (Exception e) { toast(en ? "Cannot open the save dialog." : "Tidak bisa membuka jendela simpan."); }
                })
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    private void packImportPick() {
        final boolean en = I18n.isEn();
        try {
            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            it.setType("*/*");
            startActivityForResult(it, REQ_PACK_I);
        } catch (Exception e) { toast(en ? "Cannot open the file picker." : "Tidak bisa membuka pemilih berkas."); }
    }

    private void packWrite(final Uri uri) {
        final boolean[] g = packGroups == null ? new boolean[]{true, true, true, true} : packGroups;
        final boolean en = I18n.isEn();
        toast(en ? "Creating pack…" : "Membuat paket…");
        new Thread(() -> {
            int n = -1;
            try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os != null) n = ThemePack.export(this, store, g, os);
            } catch (Exception ignored) { }
            final int fn = n;
            runOnUiThread(() -> toast(fn < 0 ? (en ? "Failed to create the pack." : "Gagal membuat paket.")
                    : en ? "Pack saved (" + fn + " asset files). Send the ZIP to your friend." : "Paket tersimpan (" + fn + " berkas aset). Kirim ZIP-nya ke temanmu."));
        }).start();
    }

    private void packRead(final Uri uri) {
        final boolean en = I18n.isEn();
        toast(en ? "Installing pack…" : "Memasang paket…");
        new Thread(() -> {
            final int[] cnt = new int[2];
            String err;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                err = in == null ? "?" : ThemePack.importPack(this, store, in, cnt);
            } catch (Exception e) { err = en ? "Cannot read that file." : "Berkas itu tidak bisa dibaca."; }
            final String ferr = err;
            runOnUiThread(() -> {
                if (ferr != null) { toast(ferr); return; }
                toast(en ? "Theme pack installed (" + cnt[0] + " settings, " + cnt[1] + " files). You can undo it in Studio."
                        : "Paket tema terpasang (" + cnt[0] + " pengaturan, " + cnt[1] + " berkas). Bisa diurungkan di Studio.");
                loadData();
                rebuildTheme();
            });
        }).start();
    }

    private void isoDialog() {
        final boolean en = I18n.isEn();
        final List<String> labels = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        labels.add(en ? "Add ISO folder (PSP)" : "Tambah folder ISO (PSP)");
        acts.add(() -> {
            try {
                Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                startActivityForResult(it, REQ_ISO);
            } catch (Exception e) { toast(en ? "Folder picker unavailable." : "Pemilih folder tidak tersedia."); }
        });
        labels.add(en ? "Add PS2 folder (NetherSX2)" : "Tambah folder PS2 (NetherSX2)");
        acts.add(() -> {
            try {
                Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                toast(en ? "Pick the SAME folder that is set as the game folder in NetherSX2." : "Pilih folder yang SAMA dengan folder game di NetherSX2.");
                startActivityForResult(it, REQ_ISO2);
            } catch (Exception e) { toast(en ? "Folder picker unavailable." : "Pemilih folder tidak tersedia."); }
        });
        labels.add((en ? "PPSSPP open mode: " : "Cara buka PPSSPP: ") + IsoLib.modeLabel(en));
        acts.add(() -> {
            int nm = (store.geti("iso_mode", 0) + 1) % 3;
            store.puti("iso_mode", nm);
            IsoLib.mode = nm;
            toast((en ? "Open mode: " : "Cara buka: ") + IsoLib.modeLabel(en)
                    + (en ? ". Tap a game to test; change again if it fails." : ". Coba ketuk game; ganti lagi kalau gagal."));
        });
        if (IsoLib.hasRoots(store)) {
            labels.add(en ? "Rescan" : "Pindai ulang");
            acts.add(this::loadData);
            if (IsoLib.hiddenCount(store) > 0) {
                labels.add(en ? "Show hidden games" : "Tampilkan game yang disembunyikan");
                acts.add(() -> { IsoLib.unhideAll(store); loadData(); });
            }
            labels.add(en ? "Remove all ISO folders" : "Lepas semua folder ISO");
            acts.add(() -> { IsoLib.clearRoots(this, store); loadData(); });
        }
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(en ? "PSP / PS2 games" : "Game PSP / PS2")
                .setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run())
                .setNegativeButton(I18n.t("Batal"), null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent d) {
        super.onActivityResult(requestCode, resultCode, d);
        if (requestCode == REQ_PACK_X && resultCode == RESULT_OK && d != null && d.getData() != null) { packWrite(d.getData()); return; }
        if (requestCode == REQ_PACK_I && resultCode == RESULT_OK && d != null && d.getData() != null) { packRead(d.getData()); return; }
        if (requestCode == REQ_ISO2 && resultCode == RESULT_OK && d != null && d.getData() != null) {
            IsoLib.addRoot(this, store, d.getData(), "ps2");
            toast(I18n.isEn() ? "Scanning folder…" : "Memindai folder…");
            loadData();
            return;
        }
        if (requestCode == REQ_ISO && resultCode == RESULT_OK && d != null && d.getData() != null) {
            IsoLib.addRoot(this, store, d.getData());
            toast(I18n.isEn() ? "Scanning folder…" : "Memindai folder…");
            loadData();
            return;
        }
        if (requestCode == REQ_TREE && resultCode == RESULT_OK && d != null && d.getData() != null) {
            try {
                getContentResolver().takePersistableUriPermission(d.getData(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) { }
            FilesView.addRoot(store, d.getData());
            FilesView.rootsChanged();
            return;
        }
        if (requestCode == REQ_COVER && resultCode == RESULT_OK && d != null
                && d.getData() != null && pendingCoverPkg != null) {
            saveCover(pendingCoverPkg, d.getData());
        } else if (requestCode == REQ_BANNER && resultCode == RESULT_OK && d != null
                && d.getData() != null && pendingBannerPkg != null) {
            saveBanner(pendingBannerPkg, d.getData());
        } else if (requestCode == REQ_WALLV && resultCode == RESULT_OK && d != null && d.getData() != null) {
            saveWallVideo(d.getData());
        } else if (requestCode == REQ_WALL && resultCode == RESULT_OK && d != null && d.getData() != null) {
            saveWall(d.getData());
        } else if (requestCode == REQ_BANNER_G && resultCode == RESULT_OK && d != null && d.getData() != null) {
            saveGlobalImage(d.getData(), "banner_g.jpg", 1600, false);
        } else if (requestCode == REQ_CHAR && resultCode == RESULT_OK && d != null && d.getData() != null) {
            saveGlobalImage(d.getData(), "char.png", 700, true);
        } else if (requestCode == REQ_AVATAR && resultCode == RESULT_OK && d != null && d.getData() != null) {
            saveAvatar(d.getData());
        } else if (requestCode == REQ_CON && resultCode == RESULT_OK && d != null && d.getData() != null) {
            saveConsoleMedia(d.getData());
        }
    }

    private void saveBanner(String pkg, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int s = 1;
            while (o.outWidth / s > 2400 || o.outHeight / s > 2400) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            in = getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (b == null) throw new IOException("decode");
            float target = (float) screenW() / screenH();
            int bw = b.getWidth();
            int bh = b.getHeight();
            int cw = bw;
            int ch = bh;
            if ((float) bw / bh > target) cw = Math.round(bh * target);
            else ch = Math.round(bw / target);
            Bitmap crop = Bitmap.createBitmap(b, (bw - cw) / 2, (bh - ch) / 2, cw, ch);
            if (crop.getWidth() > 1600) {
                crop = Bitmap.createScaledBitmap(crop, 1600, Math.round(1600f * ch / cw), true);
            }
            File dir = new File(getFilesDir(), "banners");
            dir.mkdirs();
            FileOutputStream out = new FileOutputStream(new File(dir, pkg + ".jpg"));
            crop.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.close();
            bannerCache.remove(pkg);
            if (psCurrent != null && psCurrent.pkg.equals(pkg)) updateBackdrop(true);
            if (v2 != null) v2.reload();
            toast("Banner disimpan.");
        } catch (Exception e) {
            toast("Gambar tidak bisa dibaca.");
        }
    }

    /** salin video pilihan ke penyimpanan app (maksimal 200 MB) lalu aktifkan sebagai latar */
    private void saveWallVideo(final Uri uri) {
        toast("Menyalin video…");
        final File dest = store.img("wallv.mp4");
        new Thread(() -> {
            boolean ok = false;
            String err = "Video tidak bisa dibaca.";
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[256 * 1024];
                long tot = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    tot += n;
                    if (tot > 200L * 1024 * 1024) { err = "Video terlalu besar (maksimal 200 MB)."; throw new IOException("big"); }
                    out.write(buf, 0, n);
                }
                ok = tot > 0;
            } catch (Exception e) { /* gagal */ }
            final boolean fok = ok;
            final String ferr = err;
            if (!ok) dest.delete();
            runOnUiThread(() -> {
                if (fok) {
                    store.puti("v2wall", 4);
                    if (v2 != null) v2.look();
                    toast("Video latar diaktifkan.");
                } else toast(ferr);
            });
        }).start();
    }

    private void saveWall(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int s = 1;
            while (o.outWidth / s > 2400 || o.outHeight / s > 2400) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            in = getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (b == null) throw new IOException("decode");
            int sw = screenW();
            int sh = screenH();
            float target = (float) sw / sh;
            int bw = b.getWidth();
            int bh = b.getHeight();
            int cw = bw;
            int ch = bh;
            if ((float) bw / bh > target) cw = Math.round(bh * target);
            else ch = Math.round(bw / target);
            Bitmap crop = Bitmap.createBitmap(b, (bw - cw) / 2, (bh - ch) / 2, cw, ch);
            FileOutputStream out = new FileOutputStream(store.img("wall.jpg"));
            crop.compress(Bitmap.CompressFormat.JPEG, 90, out);
            out.close();
            store.setWall("custom");
            store.puti("v2wall", 3);
            rebuildTheme();
            toast("Wallpaper diganti.");
        } catch (Exception e) {
            toast("Gambar tidak bisa dibaca.");
        }
    }

    private void saveCover(String pkg, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int s = 1;
            while (o.outWidth / s > 1024 || o.outHeight / s > 1024) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            in = getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (b == null) throw new IOException("decode");
            int side = Math.min(b.getWidth(), b.getHeight());
            Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
            Bitmap fin = Bitmap.createScaledBitmap(sq, 384, 384, true);
            File dir = new File(getFilesDir(), "covers");
            dir.mkdirs();
            FileOutputStream out = new FileOutputStream(new File(dir, pkg + ".jpg"));
            fin.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.close();
            covers.remove(pkg);
            refreshShelf();
            toast("Sampul disimpan.");
        } catch (Exception e) {
            toast("Gambar tidak bisa dibaca.");
        }
    }

    // ------------------------------------------------------------ tab Statistik

    private boolean hasUsageAccess() {
        AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private boolean statsMac;

    private LinearLayout macCard() {
        LinearLayout c = vbox();
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        GradientDrawable g = rr(0x14FFFFFF, 14);
        g.setStroke(dp(1), 0x1AFFFFFF);
        c.setBackground(g);
        return c;
    }

    private TextView macSmall(String s) {
        TextView t = tv(I18n.t(s).toUpperCase(Locale.ROOT), 10, muted, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private LinearLayout.LayoutParams macW(float w, int leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, w);
        p.leftMargin = dp(leftDp);
        return p;
    }

    /** Statistik khusus mode Mac: dasbor lebar, terpisah dari halaman mode lain (datanya sama) */
    View buildStatsMac() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = vbox();
        col.setPadding(dp(22), dp(18), dp(22), dp(24));
        sv.addView(col);
        if (!hasUsageAccess()) {
            col.addView(tv(I18n.t("Statistik"), 24, text, true));
            LinearLayout c = macCard();
            c.addView(tv(I18n.t("Butuh izin akses penggunaan"), 16, text, true));
            TextView d = tv(I18n.t("Android menyimpan lama pemakaian tiap aplikasi. Beri izin supaya AQXO bisa menghitung lama kamu bermain. Datanya hanya dibaca di HP ini."), 13, muted, false);
            d.setPadding(0, dp(6), 0, dp(14));
            c.addView(d);
            TextView b = pill(I18n.t("Beri izin"), true);
            b.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            c.addView(b, lp(WC, WC));
            col.addView(c, lpm(MP, WC, 0, 16, 0, 0));
            statsCol = null;
            return sv;
        }
        statsCol = col;
        statsMac = true;
        col.addView(tv(I18n.t("Memuat data..."), 14, muted, false), lpm(WC, WC, 0, 16, 0, 0));
        loadStats(col);
        return sv;
    }

    private void renderStatsMac(LinearLayout col, long[] days, String[] lab, Map<String, Long> week, long prevTotal, long[] hours) {
        if (statsCol != col) return;
        try {
            renderStatsMac0(col, days, lab, week, prevTotal, hours);
        } catch (Exception e) {
            col.removeAllViews();
            col.addView(tv(I18n.t("Gagal menampilkan rekap.") + " (" + e.getClass().getSimpleName() + ")", 13, muted, false), lpm(WC, WC, 0, 16, 0, 0));
        }
    }

    private void renderStatsMac0(LinearLayout col, long[] days, String[] lab, final Map<String, Long> week, long prevTotal, long[] hours) {
        col.removeAllViews();
        final int blue = 0xFF3B82F6;
        long sum = 0;
        int active = 0, bestDay = 0;
        for (int i = 0; i < 7; i++) {
            sum += days[i];
            if (days[i] > 60000) active++;
            if (days[i] > days[bestDay]) bestDay = i;
        }
        int peak = 0;
        long hsum = 0;
        for (int i = 0; i < 24; i++) {
            hsum += hours[i];
            if (hours[i] > hours[peak]) peak = i;
        }
        List<GameInfo> list = new ArrayList<>();
        for (GameInfo g : data.games) if ((week.containsKey(g.pkg) ? week.get(g.pkg) : 0) > 0) list.add(g);
        Collections.sort(list, (a, b) -> Long.compare(week.containsKey(b.pkg) ? week.get(b.pkg) : 0, week.containsKey(a.pkg) ? week.get(a.pkg) : 0));

        col.addView(tv(I18n.t("Statistik"), 24, text, true));
        col.addView(tv(I18n.t("7 hari terakhir"), 12, muted, false), lpm(WC, WC, 0, 2, 0, 0));

        // baris 1: total dan grafik harian
        LinearLayout r1 = hbox();
        LinearLayout tot = macCard();
        tot.addView(macSmall("Total minggu ini"));
        tot.addView(tv(sum > 0 ? Fmt.dur(sum) : "0 m", 38, text, true), lpm(WC, WC, 0, 6, 0, 0));
        String cmp;
        int cc = muted;
        if (prevTotal <= 0 && sum > 0) cmp = I18n.t("Minggu pertamamu, selamat datang!");
        else if (prevTotal <= 0) cmp = I18n.t("Belum ada data minggu ini.");
        else {
            long pct = Math.round(Math.abs(sum - prevTotal) * 100.0 / prevTotal);
            cmp = (sum >= prevTotal ? "\u25B2 " : "\u25BC ") + pct + "% " + I18n.t("dibanding 7 hari sebelumnya");
            cc = sum >= prevTotal ? 0xFF34C759 : 0xFFFF9F0A;
        }
        TextView cm = tv(cmp, 12, cc, true);
        tot.addView(cm, lpm(WC, WC, 0, 8, 0, 0));
        r1.addView(tot, macW(1f, 0));
        LinearLayout ch = macCard();
        ch.addView(macSmall("7 hari terakhir"));
        BarChartView bc = new BarChartView(this);
        bc.setData(days, lab, blue, muted);
        ch.addView(bc, lpm(MP, dp(120), 0, 8, 0, 0));
        r1.addView(ch, macW(1.6f, 12));
        col.addView(r1, lpm(MP, WC, 0, 16, 0, 0));

        // baris 2: tiga angka ringkas
        LinearLayout r2 = hbox();
        String[][] tiles = {
                {"Hari aktif", active + "/7"},
                {"Hari tersibuk", sum > 0 ? lab[bestDay] + " " + Fmt.shortDur(days[bestDay]) : "-"},
                {"Jam favorit", hsum > 0 ? hourRange(peak) : "-"}};
        for (int i = 0; i < 3; i++) {
            LinearLayout t = macCard();
            t.addView(macSmall(tiles[i][0]));
            t.addView(tv(tiles[i][1], 18, text, true), lpm(WC, WC, 0, 4, 0, 0));
            r2.addView(t, macW(1f, i == 0 ? 0 : 12));
        }
        col.addView(r2, lpm(MP, WC, 0, 12, 0, 0));

        // baris 3: jam bermain dan peringkat
        LinearLayout r3 = hbox();
        LinearLayout hc = macCard();
        hc.addView(macSmall("Jam bermain"));
        HourChartView hv = new HourChartView(this);
        hv.setData(hours, blue, muted);
        hc.addView(hv, lpm(MP, dp(110), 0, 8, 0, 0));
        r3.addView(hc, macW(1f, 0));
        LinearLayout rank = macCard();
        rank.addView(macSmall("Peringkat 7 hari"));
        if (list.isEmpty()) {
            TextView e = tv(I18n.t("Belum ada data. Mainkan game dari Rak, lalu kembali ke sini."), 13, muted, false);
            e.setPadding(0, dp(10), 0, 0);
            rank.addView(e);
        } else {
            long top = Math.max(1, week.get(list.get(0).pkg));
            for (int i = 0; i < Math.min(5, list.size()); i++) {
                GameInfo g = list.get(i);
                long w = week.get(g.pkg);
                LinearLayout r = hbox();
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(tv(String.valueOf(i + 1), 13, muted, true), lpm(dp(16), WC, 0, 0, 6, 0));
                r.addView(iconView(g, dp(34)), lpm(dp(34), dp(34), 0, 0, 10, 0));
                LinearLayout mid = vbox();
                LinearLayout nr = hbox();
                nr.addView(tv(g.label, 13, text, true), lp(0, WC, 1f));
                nr.addView(tv(Fmt.dur(w), 12, muted, false));
                mid.addView(nr);
                float p = (float) w / (float) top;
                LinearLayout bar = hbox();
                View fill = new View(this);
                fill.setBackground(rr(blue, 3));
                bar.addView(fill, lp(0, dp(4), p));
                bar.addView(new View(this), lp(0, dp(4), 1f - p));
                mid.addView(bar, lpm(MP, dp(4), 0, 5, 0, 0));
                r.addView(mid, lp(0, WC, 1f));
                rank.addView(r, lpm(MP, WC, 0, 10, 0, 0));
            }
        }
        r3.addView(rank, macW(1.4f, 12));
        col.addView(r3, lpm(MP, WC, 0, 12, 0, 0));

        TextView note = tv(I18n.t("Waktu dihitung oleh Android dari lamanya aplikasi tampil di layar. Angka harian bisa meleset beberapa menit."), 11, muted, false);
        note.setPadding(0, dp(12), 0, 0);
        col.addView(note);
    }

    private View buildStats() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = vbox();
        col.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(col);
        col.addView(heading("Rekap Mingguan"));

        if (!hasUsageAccess()) {
            LinearLayout c = card();
            c.addView(tv("Butuh izin akses penggunaan", 16, text, true));
            TextView d = tv("Android menyimpan lama pemakaian tiap aplikasi. Beri izin supaya AQXO bisa menghitung lama kamu bermain. Datanya hanya dibaca di HP ini.", 13, muted, false);
            d.setPadding(0, dp(6), 0, dp(14));
            c.addView(d);
            TextView b = pill("Beri izin", true);
            b.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            c.addView(b, lp(WC, WC));
            col.addView(c, lpm(MP, WC, 0, 16, 0, 0));
            statsCol = null;
            return sv;
        }

        statsCol = col;
        statsMac = false;
        col.addView(tv("Memuat data...", 14, muted, false), lpm(WC, WC, 0, 16, 0, 0));
        loadStats(col);
        return sv;
    }

    private void loadStats(final LinearLayout col) {
        final boolean mac = statsMac;
        new Thread(() -> {
            try {
                UsageStatsManager um = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
                Set<String> pk = new HashSet<>();
                for (GameInfo g : data.games) pk.add(g.pkg);
                final long day = 86400000L;
                Calendar c = Calendar.getInstance();
                c.set(Calendar.HOUR_OF_DAY, 0);
                c.set(Calendar.MINUTE, 0);
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                long t0 = c.getTimeInMillis();
                long now = System.currentTimeMillis();
                int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
                String[] nm = {"Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"};
                final long[] days = new long[7];
                final String[] lab = new String[7];
                for (int i = 0; i < 7; i++) {
                    long b = t0 - (6 - i) * day;
                    long e = i == 6 ? now : b + day;
                    lab[i] = I18n.t(nm[(((dow - (6 - i)) % 7) + 7) % 7]);
                    Map<String, UsageStats> m = um.queryAndAggregateUsageStats(b, e);
                    for (Map.Entry<String, UsageStats> en : m.entrySet()) {
                        if (pk.contains(en.getKey())) days[i] += en.getValue().getTotalTimeInForeground();
                    }
                }
                final Map<String, Long> week = new HashMap<>();
                Map<String, UsageStats> wm = um.queryAndAggregateUsageStats(t0 - 6 * day, now);
                for (Map.Entry<String, UsageStats> en : wm.entrySet()) {
                    if (pk.contains(en.getKey())) week.put(en.getKey(), en.getValue().getTotalTimeInForeground());
                }
                // 7 hari sebelumnya, untuk perbandingan
                long prev = 0;
                Map<String, UsageStats> pm = um.queryAndAggregateUsageStats(t0 - 13 * day, t0 - 6 * day);
                for (Map.Entry<String, UsageStats> en : pm.entrySet()) {
                    if (pk.contains(en.getKey())) prev += en.getValue().getTotalTimeInForeground();
                }
                final long prevTotal = prev;
                // sebaran jam main, dari kejadian buka dan tutup aplikasi
                final long[] hours = new long[24];
                try {
                    android.app.usage.UsageEvents ev = um.queryEvents(t0 - 6 * day, now);
                    android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
                    Map<String, Long> open = new HashMap<>();
                    while (ev.hasNextEvent()) {
                        ev.getNextEvent(e);
                        String p = e.getPackageName();
                        if (!pk.contains(p)) continue;
                        int ty = e.getEventType();
                        if (ty == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) open.put(p, e.getTimeStamp());
                        else if (ty == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED) {
                            Long st = open.remove(p);
                            if (st != null) addHours(hours, st, e.getTimeStamp());
                        }
                    }
                    for (Long st : open.values()) addHours(hours, st, now);
                } catch (Exception ignored) {
                }
                runOnUiThread(() -> { if (mac) renderStatsMac(col, days, lab, week, prevTotal, hours); else renderStats(col, days, lab, week, prevTotal, hours); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal membaca statistik."));
            }
        }).start();
    }

    /** membagi rentang waktu main ke ember per jam */
    private static void addHours(long[] h, long s, long e) {
        if (e <= s || e - s > 12L * 3600000L) return;
        Calendar c = Calendar.getInstance();
        while (s < e) {
            c.setTimeInMillis(s);
            int hr = c.get(Calendar.HOUR_OF_DAY);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            long next = c.getTimeInMillis() + 3600000L;
            h[hr] += Math.min(e, next) - s;
            s = next;
        }
    }

    // ---- gaya Rekap Mingguan: font Outfit (teks) dan Big Shoulders (angka besar), serta animasi masuk

    private TextView rt(String s, int sp, int color, boolean bold) {
        TextView t = tv(s, sp, color, bold);
        t.setTypeface(asset(bold ? "Outfit-Bold" : "Outfit-Regular"));
        return t;
    }

    private TextView rn(String s, int sp, int color) {
        TextView t = tv(s, sp, color, true);
        t.setTypeface(asset("BigShoulders-Bold"));
        return t;
    }

    /** bagian muncul bergantian: memudar sambil naik */
    private void enter(View v, int index, boolean anim) {
        if (!anim) return;
        v.setAlpha(0f);
        v.setTranslationY(dp(28));
        v.animate().alpha(1f).translationY(0f).setStartDelay(90L * index).setDuration(560)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    private android.animation.ValueAnimator tween(long delay, long dur, android.animation.ValueAnimator.AnimatorUpdateListener l) {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setStartDelay(delay);
        a.setDuration(dur);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f));
        a.addUpdateListener(l);
        a.start();
        return a;
    }

    private View statCard(String title, String value) {
        LinearLayout c = card();
        c.setPadding(dp(12), dp(12), dp(12), dp(12));
        c.addView(rt(title, 11, muted, false));
        TextView v = rn(value, 24, accent);
        v.setPadding(0, dp(4), 0, 0);
        c.addView(v);
        return c;
    }

    private String hourRange(int h) {
        return String.format(Locale.US, "%02d.00-%02d.00", h, (h + 1) % 24);
    }

    private void renderStats(LinearLayout col, long[] days, String[] lab, final Map<String, Long> week, long prevTotal, long[] hours) {
        if (statsCol != col) return;
        try {
            renderStats0(col, days, lab, week, prevTotal, hours);
        } catch (Exception e) {
            col.removeAllViews();
            col.addView(heading("Rekap Mingguan"));
            col.addView(tv(I18n.t("Gagal menampilkan rekap.") + " (" + e.getClass().getSimpleName() + ")", 13, muted, false), lpm(WC, WC, 0, 16, 0, 0));
        }
    }

    private void renderStats0(LinearLayout col, long[] days, String[] lab, final Map<String, Long> week, long prevTotal, long[] hours) {
        col.removeAllViews();
        final boolean anim = store.getb("con_anim", true);
        final boolean nova = Persona.nova(store);
        View hd = heading("Rekap Mingguan");
        if (hd instanceof LinearLayout && ((LinearLayout) hd).getChildCount() > 1 && ((LinearLayout) hd).getChildAt(1) instanceof TextView)
            ((TextView) ((LinearLayout) hd).getChildAt(1)).setTypeface(asset("Outfit-Bold"));
        col.addView(hd);

        long sum = 0;
        int active = 0, bestDay = 0;
        for (int i = 0; i < 7; i++) {
            sum += days[i];
            if (days[i] > 60000) active++;
            if (days[i] > days[bestDay]) bestDay = i;
        }
        int peak = 0;
        long hsum = 0;
        for (int i = 0; i < 24; i++) {
            hsum += hours[i];
            if (hours[i] > hours[peak]) peak = i;
        }
        List<GameInfo> list = new ArrayList<>();
        for (GameInfo g : data.games) {
            if ((week.containsKey(g.pkg) ? week.get(g.pkg) : 0) > 0) list.add(g);
        }
        Collections.sort(list, (a, b) -> Long.compare(week.containsKey(b.pkg) ? week.get(b.pkg) : 0, week.containsKey(a.pkg) ? week.get(a.pkg) : 0));
        long topTime = list.isEmpty() ? 0 : week.get(list.get(0).pkg);
        int big = 0;
        for (GameInfo g : list) if (sum > 0 && week.get(g.pkg) * 10 >= sum) big++;
        final long sumF = sum;
        int idx = 0;

        // ---- bagian yang bisa dibagikan sebagai gambar
        final LinearLayout share = vbox();
        share.setPadding(dp(2), dp(2), dp(2), dp(2));

        // kartu utama dengan lingkaran hias yang melayang pelan
        final android.widget.FrameLayout hero = new android.widget.FrameLayout(this);
        GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accent, 0xFF6366F1});
        hg.setCornerRadius(dp(22));
        hero.setBackground(hg);
        hero.setClipToOutline(true);
        View c1 = new View(this);
        GradientDrawable o1 = new GradientDrawable();
        o1.setShape(GradientDrawable.OVAL);
        o1.setColor(0x22FFFFFF);
        c1.setBackground(o1);
        hero.addView(c1, new android.widget.FrameLayout.LayoutParams(dp(170), dp(170), Gravity.END | Gravity.TOP));
        ((android.widget.FrameLayout.LayoutParams) c1.getLayoutParams()).setMargins(0, -dp(60), -dp(40), 0);
        View c2 = new View(this);
        GradientDrawable o2 = new GradientDrawable();
        o2.setShape(GradientDrawable.OVAL);
        o2.setColor(0x16FFFFFF);
        c2.setBackground(o2);
        hero.addView(c2, new android.widget.FrameLayout.LayoutParams(dp(110), dp(110), Gravity.END | Gravity.BOTTOM));
        ((android.widget.FrameLayout.LayoutParams) c2.getLayoutParams()).setMargins(0, 0, dp(70), -dp(46));
        LinearLayout hi = vbox();
        hi.setPadding(dp(20), dp(16), dp(20), dp(18));
        hi.addView(rt(I18n.t("MINGGU INI").toUpperCase(Locale.ROOT), 11, 0xCCFFFFFF, true));
        final TextView total = rn(sum > 0 ? Fmt.dur(anim ? 0 : sum) : "0 m", 54, 0xFFFFFFFF);
        hi.addView(total);
        String cmp;
        if (prevTotal <= 0 && sum > 0) cmp = I18n.t("Minggu pertamamu, selamat datang!");
        else if (prevTotal <= 0) cmp = I18n.t("Belum ada data minggu ini.");
        else {
            long pct = Math.round(Math.abs(sum - prevTotal) * 100.0 / prevTotal);
            cmp = (sum >= prevTotal ? "\u25B2 " : "\u25BC ") + pct + "% " + I18n.t("dibanding 7 hari sebelumnya");
        }
        final TextView cmpTv = rt(cmp, 13, 0xFFFFFFFF, true);
        cmpTv.setPadding(dp(12), dp(5), dp(12), dp(5));
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(20));
        pill.setColor(0x33FFFFFF);
        cmpTv.setBackground(pill);
        hi.addView(cmpTv, lpm(WC, WC, 0, 8, 0, 0));
        hero.addView(hi, new android.widget.FrameLayout.LayoutParams(-1, -2));
        share.addView(hero);
        enter(hero, idx++, anim);
        if (anim) {
            if (sum > 0) tween(250, 1400, a -> total.setText(Fmt.dur((long) (sumF * (float) a.getAnimatedValue()))));
            cmpTv.setScaleX(0.6f);
            cmpTv.setScaleY(0.6f);
            cmpTv.setAlpha(0f);
            cmpTv.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(700).setDuration(450)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
            final android.animation.ObjectAnimator f1 = android.animation.ObjectAnimator.ofFloat(c1, "translationY", 0f, dp(14));
            final android.animation.ObjectAnimator f2 = android.animation.ObjectAnimator.ofFloat(c2, "translationX", 0f, -dp(18));
            for (android.animation.ObjectAnimator f : new android.animation.ObjectAnimator[]{f1, f2}) {
                f.setDuration(3200);
                f.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                f.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                f.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
                f.start();
            }
            hero.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                public void onViewAttachedToWindow(View v) { }
                public void onViewDetachedFromWindow(View v) { f1.cancel(); f2.cancel(); }
            });
        }

        // julukan dan komentar karakter
        String title, comment, glyph;
        int band = hsum <= 0 ? -1 : (peak >= 22 || peak <= 3) ? 0 : peak <= 10 ? 1 : peak <= 14 ? 2 : 3;
        if (sum <= 0) {
            title = "Belum Mulai"; glyph = "\u2026";
            comment = nova ? "A-anu… belum ada data minggu ini. Mainlah dulu, nanti kuceritakan hasilnya." : "Belum ada data minggu ini. Ayo main dulu, nanti kuceritain hasilnya!";
        } else if (topTime * 100 >= sum * 60) {
            title = "Setia pada Satu Game"; glyph = "\u2665";
            comment = nova ? "Waktumu sebagian besar tertuju pada satu game… aku salut dengan kesetiaanmu." : "Kamu setia banget sama satu game! Dia pasti senang kamu terus balik.";
        } else if (big >= 4) {
            title = "Sang Penjelajah"; glyph = "\u2736";
            comment = nova ? "E-eh, kamu mencoba banyak game minggu ini. Aku suka melihat keberagamannya." : "Wah, kamu keliling banyak game minggu ini! Seru banget!";
        } else if (active >= 7) {
            title = "Konsisten Harian"; glyph = "\u2714";
            comment = nova ? "Tujuh hari berturut-turut… itu kebiasaan yang rapi. Jangan lupa istirahat, ya." : "Main tiap hari, keren! Tapi jangan lupa istirahat juga ya!";
        } else if (band == 0) {
            title = "Pemain Malam"; glyph = "\u263E";
            comment = nova ? "A-anu… mainmu banyak di larut malam. Tolong jangan lupa tidur…" : "Kamu jagoan begadang! Tapi tidur cukup itu penting, lho!";
        } else if (band == 1) {
            title = "Pejuang Pagi"; glyph = "\u2600";
            comment = nova ? "Kamu aktif di pagi hari. Awal yang baik untuk hari-harimu." : "Semangat pagi! Main di pagi hari itu keren banget!";
        } else if (band == 2) {
            title = "Gamer Siang"; glyph = "\u263C";
            comment = nova ? "Siang hari waktu favoritmu. Semoga tetap ingat minum air." : "Siang-siang main game, asyik! Jangan lupa makan siang ya!";
        } else {
            title = "Santai Sore"; glyph = "\u2726";
            comment = nova ? "Sore dan malam awal waktu terbaikmu bermain. Ritme yang menyenangkan." : "Sore-sore waktunya santai sambil main. Mantap!";
        }
        LinearLayout jul = card();
        LinearLayout jr = hbox();
        jr.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge = rt(glyph, 22, 0xFFFFFFFF, true);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bg2 = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accent, 0xFF6366F1});
        bg2.setShape(GradientDrawable.OVAL);
        badge.setBackground(bg2);
        jr.addView(badge, lpm(dp(54), dp(54), 0, 0, 14, 0));
        LinearLayout jm = vbox();
        jm.addView(rt(I18n.t("Julukanmu minggu ini"), 11, muted, false));
        jm.addView(rt(I18n.t(title), 22, text, true));
        jr.addView(jm, lp(0, WC, 1f));
        jul.addView(jr);
        TextView jc = rt(I18n.t(comment), 13, muted, false);
        jc.setPadding(0, dp(10), 0, 0);
        jc.setLineSpacing(0f, 1.15f);
        jul.addView(jc);
        share.addView(jul, lpm(MP, WC, 0, 12, 0, 0));
        enter(jul, idx++, anim);
        if (anim) {
            badge.setScaleX(0f);
            badge.setScaleY(0f);
            badge.animate().scaleX(1f).scaleY(1f).setStartDelay(450).setDuration(600)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2.4f)).start();
        }

        // 7 hari: lingkaran terisi bila hari itu ada main
        LinearLayout wk = card();
        wk.addView(label(I18n.t("Aktivitas 7 hari")));
        LinearLayout dr = hbox();
        for (int i = 0; i < 7; i++) {
            LinearLayout cell = vbox();
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            boolean on = days[i] > 60000;
            TextView dot = rt(on ? "\u2713" : "", 14, 0xFFFFFFFF, true);
            dot.setGravity(Gravity.CENTER);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(on ? accent : 0x22FFFFFF);
            dot.setBackground(dg);
            cell.addView(dot, lpm(dp(34), dp(34), 0, 0, 0, 0));
            cell.addView(rt(lab[i], 11, i == 6 ? text : muted, i == 6), lpm(WC, WC, 0, 6, 0, 0));
            cell.addView(rt(days[i] > 0 ? Fmt.shortDur(days[i]) : "-", 10, muted, false));
            dr.addView(cell, lp(0, WC, 1f));
            if (anim && on) {
                dot.setScaleX(0f);
                dot.setScaleY(0f);
                dot.animate().scaleX(1f).scaleY(1f).setStartDelay(500 + 80L * i).setDuration(450)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
            }
        }
        wk.addView(dr, lpm(MP, WC, 0, 12, 0, 0));
        share.addView(wk, lpm(MP, WC, 0, 12, 0, 0));
        enter(wk, idx++, anim);

        LinearLayout row = hbox();
        row.addView(statCard(I18n.t("Hari aktif"), active + "/7"), lpw(1f, 0));
        row.addView(statCard(I18n.t("Hari tersibuk"), sum > 0 ? lab[bestDay] + " " + Fmt.shortDur(days[bestDay]) : "-"), lpw(1f, 10));
        row.addView(statCard(I18n.t("Jam favorit"), hsum > 0 ? hourRange(peak) : "-"), lpw(1f, 10));
        share.addView(row, lpm(MP, WC, 0, 12, 0, 0));
        enter(row, idx++, anim);

        if (!list.isEmpty()) {
            GameInfo g = list.get(0);
            LinearLayout tg = card();
            tg.addView(rt(I18n.t("Game terfavorit"), 11, muted, false));
            LinearLayout r = hbox();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(iconView(g, dp(56)), lpm(dp(56), dp(56), 0, 0, 14, 0));
            LinearLayout mid = vbox();
            mid.addView(rt(g.label, 17, text, true));
            long share100 = sum > 0 ? Math.round(topTime * 100.0 / sum) : 0;
            mid.addView(rt(Fmt.dur(topTime) + " \u00B7 " + share100 + "% " + I18n.t("dari waktu mainmu"), 12, muted, false));
            r.addView(mid, lp(0, WC, 1f));
            tg.addView(r, lpm(MP, WC, 0, 10, 0, 0));
            share.addView(tg, lpm(MP, WC, 0, 12, 0, 0));
            enter(tg, idx++, anim);
        }
        TextView mark = rt("AQXO by RYN23", 10, muted, false);
        mark.setGravity(Gravity.END);
        share.addView(mark, lpm(MP, WC, 0, 8, 4, 0));
        col.addView(share, lpm(MP, WC, 0, 14, 0, 0));
        final int bgc = 0xFF0A0D16;
        if (android.os.Build.VERSION.SDK_INT >= 29 && sum > 0) {
            TextView sb = pill(I18n.t("Bagikan sebagai gambar"), true);
            sb.setTypeface(asset("Outfit-Bold"));
            sb.setOnClickListener(v -> shareView(share, bgc));
            col.addView(sb, lpm(WC, WC, 0, 12, 0, 0));
            enter(sb, idx++, anim);
        }

        LinearLayout chart = card();
        chart.addView(label(I18n.t("7 hari terakhir")));
        final BarChartView bc = new BarChartView(this);
        bc.setData(days, lab, accent, muted);
        chart.addView(bc, lpm(MP, dp(170), 0, 10, 0, 0));
        col.addView(chart, lpm(MP, WC, 0, 12, 0, 0));
        enter(chart, idx++, anim);
        if (anim) { bc.setProgress(0f); tween(500, 1000, a -> bc.setProgress((float) a.getAnimatedValue())); }

        LinearLayout hc = card();
        hc.addView(label(I18n.t("Jam bermain")));
        final HourChartView hv = new HourChartView(this);
        hv.setData(hours, accent, muted);
        hc.addView(hv, lpm(MP, dp(110), 0, 10, 0, 0));
        col.addView(hc, lpm(MP, WC, 0, 12, 0, 0));
        enter(hc, idx++, anim);
        if (anim) { hv.setProgress(0f); tween(650, 1000, a -> hv.setProgress((float) a.getAnimatedValue())); }

        LinearLayout rank = card();
        rank.addView(label(I18n.t("Peringkat 7 hari")));
        if (list.isEmpty()) {
            TextView e = tv("Belum ada data. Mainkan game dari Rak, lalu kembali ke sini.", 13, muted, false);
            e.setPadding(0, dp(10), 0, 0);
            rank.addView(e);
        } else {
            long top = Math.max(1, topTime);
            int[] medal = {0xFFFFC107, 0xFFB0BEC5, 0xFFCD7F32};
            for (int i = 0; i < Math.min(8, list.size()); i++) {
                GameInfo g = list.get(i);
                long w = week.get(g.pkg);
                LinearLayout r = hbox();
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(rn(String.valueOf(i + 1), 22, i < 3 ? medal[i] : muted), lpm(dp(24), WC, 0, 0, 6, 0));
                r.addView(iconView(g, dp(40)), lpm(dp(40), dp(40), 0, 0, 12, 0));
                LinearLayout mid = vbox();
                mid.addView(rt(g.label, 14, text, true));
                mid.addView(rt(Fmt.dur(w) + " \u00B7 " + store.launchCount(g.pkg) + "x " + I18n.t("dibuka") + " \u00B7 " + Fmt.ago(store.lastPlayed(g.pkg)), 11, muted, false));
                final float p = (float) w / (float) top;
                LinearLayout bar = hbox();
                final View fill = new View(this);
                GradientDrawable fg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, 0xFF6366F1});
                fg.setCornerRadius(dp(3));
                fill.setBackground(fg);
                final View rest = new View(this);
                bar.addView(fill, lp(0, dp(5), anim ? 0f : p));
                bar.addView(rest, lp(0, dp(5), anim ? 1f : 1f - p));
                mid.addView(bar, lpm(MP, dp(5), 0, 6, 0, 0));
                if (anim) tween(800 + 110L * i, 900, a -> {
                    float q = p * (float) a.getAnimatedValue();
                    ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = q;
                    ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = 1f - q;
                    fill.requestLayout();
                });
                r.addView(mid, lp(0, WC, 1f));
                rank.addView(r, lpm(MP, WC, 0, 14, 0, 0));
            }
        }
        col.addView(rank, lpm(MP, WC, 0, 12, 0, 0));
        enter(rank, idx++, anim);

        TextView note = rt("Waktu dihitung oleh Android dari lamanya aplikasi tampil di layar. Angka harian bisa meleset beberapa menit.", 11, muted, false);
        note.setPadding(0, dp(12), 0, 0);
        col.addView(note);
    }

    /** menyimpan bagian rekap sebagai gambar di galeri lalu membuka menu bagikan */
    private void shareView(View v, int bg) {
        try {
            Bitmap bmp = Bitmap.createBitmap(Math.max(1, v.getWidth()), Math.max(1, v.getHeight()), Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            cv.drawColor(bg);
            v.draw(cv);
            android.content.ContentValues cvs = new android.content.ContentValues();
            cvs.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "AQXO-rekap-" + System.currentTimeMillis() + ".png");
            cvs.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
            cvs.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AQXO");
            Uri uri = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cvs);
            if (uri == null) throw new java.io.IOException("uri");
            try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
            Intent in = new Intent(Intent.ACTION_SEND);
            in.setType("image/png");
            in.putExtra(Intent.EXTRA_STREAM, uri);
            in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(in, I18n.t("Bagikan rekap")));
        } catch (Exception e) {
            toast(I18n.t("Gagal membuat gambar."));
        }
    }

    // ------------------------------------------------------------ tab Fokus

    private View buildFocus() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = vbox();
        col.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(col);
        col.addView(heading("Mode Fokus"));
        TextView d = tv("Saat aktif, AQXO menyalakan mode Jangan Ganggu ketika kamu membuka game dari sini, lalu mengembalikannya begitu kamu kembali ke AQXO. Notifikasi tidak muncul di tengah permainan.", 13, muted, false);
        d.setPadding(0, dp(8), 0, 0);
        col.addView(d);

        LinearLayout c1 = card();
        LinearLayout r1 = hbox();
        r1.setGravity(Gravity.CENTER_VERTICAL);
        r1.addView(tv("Aktifkan saat membuka game", 15, text, true), lp(0, WC, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(store.focusOn());
        sw.setOnCheckedChangeListener((b, on) -> {
            store.setFocusOn(on);
            if (on && !policyOk()) askPolicy();
        });
        r1.addView(sw);
        c1.addView(r1);
        col.addView(c1, lpm(MP, WC, 0, 16, 0, 0));

        LinearLayout c2 = card();
        c2.addView(label("Izin Jangan Ganggu"));
        boolean ok = policyOk();
        TextView st = tv(ok ? "Sudah diberikan" : "Belum diberikan", 15, ok ? accent : text, true);
        st.setPadding(0, dp(6), 0, dp(ok ? 0 : 12));
        c2.addView(st);
        if (!ok) {
            TextView b = pill("Beri izin", true);
            b.setOnClickListener(v -> askPolicy());
            c2.addView(b, lp(WC, WC));
        }
        col.addView(c2, lpm(MP, WC, 0, 12, 0, 0));

        col.addView(label("Tingkat gangguan"), lpm(WC, WC, 0, 18, 0, 8));
        col.addView(segmented(new String[]{"Hanya prioritas", "Hening total"}, store.focusLevel(), i -> {
            store.setFocusLevel(i);
            showTab(2);
        }));
        TextView hint = tv(store.focusLevel() == 0
                ? "Panggilan dan alarm dari kontak prioritas tetap masuk."
                : "Semua suara dan getar dimatikan, termasuk alarm dan panggilan.", 12, muted, false);
        hint.setPadding(0, dp(8), 0, 0);
        col.addView(hint);

        TextView off = pill("Matikan fokus sekarang", false);
        off.setGravity(Gravity.CENTER);
        off.setOnClickListener(v -> {
            if (store.focusActive()) {
                endFocus();
                toast("Mode Fokus dimatikan.");
            } else {
                toast("Fokus sedang tidak berjalan.");
            }
        });
        col.addView(off, lpm(MP, WC, 0, 20, 0, 0));
        return sv;
    }

    private void askPolicy() {
        new AlertDialog.Builder(this, R.style.GameDialog)
                .setTitle(I18n.t("Izin Jangan Ganggu dibutuhkan"))
                .setMessage(I18n.t("Android meminta kamu memberi izin ini secara manual. Cari AQXO di daftar lalu aktifkan."))
                .setPositiveButton(I18n.t("Buka pengaturan"), (d, w) ->
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)))
                .setNegativeButton(I18n.t("Nanti"), null)
                .show();
    }

    // ------------------------------------------------------------ tab Kustom

    private int openCust = 0;
    private boolean custOnly;

    private void custSection(LinearLayout col, final List<View> contents, final List<TextView> chevs,
                             String glyph, String title, String subtitle, LinearLayout content) {
        if (custOnly && !title.equals("Intro dan suara") && !title.equals("Layar utama")) return;
        final int myIdx = contents.size();
        boolean open = openCust == myIdx;
        LinearLayout card = card();
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView ic = tv(glyph, 16, accent, true);
        ic.setGravity(Gravity.CENTER);
        GradientDrawable g = rr((accent & 0xFFFFFF) | 0x22000000, 10);
        g.setStroke(dp(1), (accent & 0xFFFFFF) | 0x66000000);
        ic.setBackground(g);
        head.addView(ic, lpm(dp(36), dp(36), 0, 0, 12, 0));
        LinearLayout tx = vbox();
        TextView tt = tv(title.toUpperCase(), 14, text, true);
        tt.setTypeface(fLabel());
        tt.setLetterSpacing(0.08f);
        tx.addView(tt);
        TextView sub = tv(subtitle, 11, muted, false);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(sub);
        head.addView(tx, lp(0, WC, 1f));
        TextView ch = tv(open ? "▾" : "▸", 18, muted, true);
        head.addView(ch);
        card.addView(head);
        content.setVisibility(open ? View.VISIBLE : View.GONE);
        content.setPadding(0, dp(6), 0, dp(2));
        card.addView(content);
        contents.add(content);
        chevs.add(ch);
        head.setOnClickListener(v -> {
            boolean show = contents.get(myIdx).getVisibility() != View.VISIBLE;
            for (int j = 0; j < contents.size(); j++) {
                boolean on = j == myIdx && show;
                contents.get(j).setVisibility(on ? View.VISIBLE : View.GONE);
                chevs.get(j).setText(on ? "▾" : "▸");
            }
            openCust = show ? myIdx : -1;
        });
        press(head);
        col.addView(card, lpm(MP, WC, 0, 0, 0, 10));
    }

    private View buildCustom() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = vbox();
        col.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(col);
        if (!custOnly) col.addView(heading("Kustom"), lpm(MP, WC, 0, 0, 0, 12));
        LinearLayout quick = hbox();
        TextView qm = pill("Menu cepat", false);
        qm.setOnClickListener(v -> showQuickMenu());
        TextView qs = pill("Pengaturan", true);
        qs.setOnClickListener(v -> showSettings());
        quick.addView(qm, lpm(WC, WC, 0, 0, 10, 0));
        quick.addView(qs, lp(WC, WC));
        if (!custOnly) col.addView(quick, lpm(MP, WC, 0, 0, 0, 12));
        final List<View> contents = new ArrayList<>();
        final List<TextView> chevs = new ArrayList<>();

        // ---- 0. tema
        LinearLayout s0 = vbox();
        HorizontalScrollView ths = new HorizontalScrollView(this);
        ths.setHorizontalScrollBarEnabled(false);
        LinearLayout trow = hbox();
        final int curTheme = Math.max(0, Math.min(THEMES.length - 1, store.theme()));
        for (int k = 0; k < THEMES.length; k++) {
            final int tk = k;
            boolean on = k == curTheme;
            LinearLayout tile = vbox();
            tile.setPadding(dp(8), dp(8), dp(8), dp(8));
            GradientDrawable tg = rr(THEMES[k][3], 12);
            tg.setStroke(dp(on ? 2 : 1), on ? THEMES[k][0] : 0x26FFFFFF);
            tile.setBackground(tg);
            View bar = new View(this);
            GradientDrawable bgr = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{THEMES[k][0], THEMES[k][1]});
            bgr.setCornerRadius(dp(4));
            bar.setBackground(bgr);
            tile.addView(bar, lp(MP, dp(26)));
            TextView nm = tv(THEME_NAMES[k], 11, THEMES[k][4], true);
            nm.setTypeface(fLabel());
            nm.setPadding(0, dp(6), 0, 0);
            tile.addView(nm);
            tile.setOnClickListener(v -> {
                store.setTheme(tk);
                store.setAccent(THEMES[tk][0]);
                rebuildTheme();
            });
            trow.addView(press(tile), lpm(dp(96), WC, 0, 0, 8, 0));
        }
        ths.addView(trow);
        s0.addView(ths);
        s0.addView(label("Warna aksen"), lpm(WC, WC, 0, 14, 0, 8));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout sw = hbox();
        for (final int c : ACCENTS) {
            View v = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c);
            if (c == accent) g.setStroke(dp(3), text);
            v.setBackground(g);
            v.setOnClickListener(x -> {
                store.setAccent(c);
                rebuildTheme();
            });
            sw.addView(v, lpm(dp(36), dp(36), 0, 0, 12, 0));
        }
        hs.addView(sw);
        s0.addView(hs);
        custSection(col, contents, chevs, "◐", "Tema dan warna", THEME_NAMES[curTheme], s0);

        // ---- 1. latar dan efek
        LinearLayout s1 = vbox();
        s1.addView(label("Efek latar"), lpm(WC, WC, 0, 2, 0, 8));
        s1.addView(pillRow(FX_NAMES, store.fxMode(), i -> {
            store.setFxMode(i);
            rebuildTheme();
        }));
        s1.addView(label("Partikel"), lpm(WC, WC, 0, 14, 0, 8));
        s1.addView(segmented(new String[]{"Hidup", "Mati"}, store.particles() ? 0 : 1, i -> {
            store.setParticles(i == 0);
            rebuildTheme();
        }));
        s1.addView(label("Foto latar"), lpm(WC, WC, 0, 14, 0, 8));
        boolean hasPhoto = store.img("wall.jpg").exists();
        s1.addView(segmented(new String[]{"Polos", "Foto sendiri"}, hasWall() ? 1 : 0, i -> {
            if (i == 0) {
                store.setWall("none");
                rebuildTheme();
            } else if (store.img("wall.jpg").exists()) {
                store.setWall("custom");
                rebuildTheme();
            } else {
                pickWallPhoto();
            }
        }));
        TextView pickW = pill(hasPhoto ? "Ganti foto latar" : "Pilih foto latar", false);
        pickW.setOnClickListener(x -> pickWallPhoto());
        s1.addView(pickW, lpm(WC, WC, 0, 10, 0, 0));
        if (hasWall()) {
            s1.addView(label("Keredupan foto"), lpm(WC, WC, 0, 14, 0, 8));
            int d0 = store.dim();
            s1.addView(segmented(new String[]{"Terang", "Sedang", "Gelap"}, d0 < 20 ? 0 : d0 < 45 ? 1 : 2, i -> {
                store.setDim(new int[]{10, 30, 55}[i]);
                rebuildTheme();
            }));
        }
        custSection(col, contents, chevs, "▦", "Latar dan efek", FX_NAMES[Math.max(0, Math.min(FX_NAMES.length - 1, store.fxMode()))]
                + (hasWall() ? "  ·  foto" : ""), s1);

        // ---- 2. tampilan menu game
        LinearLayout s2 = vbox();
        final int[] uiMap = {1, 2, 3, 4, 0};
        final String[] uiNames = {"PS5", "Xbox", "Switch", "Carousel", "Klasik"};
        int curIdx = 4;
        for (int q = 0; q < uiMap.length; q++) if (uiMap[q] == store.ui()) curIdx = q;
        s2.addView(segmented(uiNames, curIdx, i -> {
            store.setUi(uiMap[i]);
            rebuildTheme();
        }));
        s2.addView(label("Ukuran kartu game"), lpm(WC, WC, 0, 14, 0, 0));
        s2.addView(seek("Skala kartu", 60, 115, store.iconScale(), v -> store.setIconScale(v), "%"));
        s2.addView(label("Kolom (tampilan Klasik)"), lpm(WC, WC, 0, 14, 0, 8));
        s2.addView(segmented(new String[]{"3", "4", "5"}, store.cols() - 3, i -> {
            store.setCols(i + 3);
            showTab(3);
        }));
        s2.addView(label("Bentuk ikon"), lpm(WC, WC, 0, 14, 0, 8));
        s2.addView(segmented(new String[]{"Bulat", "Membulat", "Kotak"}, store.shape(), i -> {
            store.setShape(i);
            showTab(3);
        }));
        s2.addView(label("Pratinjau"), lpm(WC, WC, 0, 16, 0, 8));
        LinearLayout prev = hbox();
        int n = Math.min(4, data.games.size());
        for (int i = 0; i < n; i++) {
            prev.addView(vCard(data.games.get(i), dp(64), dp(90)), lpm(dp(64), dp(90), 0, 0, 10, 0));
        }
        if (data.games.isEmpty()) {
            prev.addView(tv("Tambahkan game ke rak untuk melihat pratinjau.", 12, muted, false));
        }
        HorizontalScrollView ph = new HorizontalScrollView(this);
        ph.setHorizontalScrollBarEnabled(false);
        ph.addView(prev);
        s2.addView(ph);
        TextView tip = tv("Ganti nama dan sampul tiap game dengan menekan lama kartunya di Rak.", 12, muted, false);
        tip.setPadding(0, dp(12), 0, 0);
        s2.addView(tip);
        custSection(col, contents, chevs, "▤", "Tampilan menu game", uiNames[curIdx] + "  ·  kartu " + store.iconScale() + "%", s2);

        // ---- 3. teks dan bar
        LinearLayout s3 = vbox();
        s3.addView(fontPicker());
        s3.addView(label("Ukuran teks"), lpm(WC, WC, 0, 14, 0, 8));
        s3.addView(segmented(new String[]{"Kecil", "Normal", "Besar"}, store.textScale(), i -> {
            store.setTextScale(i);
            rebuildTheme();
        }));
        TextView sample = tv("AQXO  ·  Contoh teks 123", 14, text, true);
        sample.setPadding(0, dp(10), 0, 0);
        sample.setTypeface(fLabel());
        s3.addView(sample);
        s3.addView(label("Bar atas (tab kategori)"), lpm(WC, WC, 0, 14, 0, 8));
        s3.addView(pillRow(new String[]{"Pil", "Minimal", "Garis bawah", "Nama + titik", "Sembunyi"}, store.topbar(), i -> {
            store.setTopbar(i);
            refreshCustom();
        }));
        custSection(col, contents, chevs, "Aa", "Teks dan bar atas", FONT_NAMES[Math.max(0, Math.min(FONT_NAMES.length - 1, store.font()))], s3);

        // ---- 4. jam dan tombol
        LinearLayout s4 = vbox();
        s4.addView(label("Model jam"), lpm(WC, WC, 0, 2, 0, 8));
        s4.addView(pillRow(new String[]{"Digital", "Digital + tanggal", "Analog", "Besar + detik", "Minimal", "Sembunyi"}, store.clockStyle(), i -> {
            store.setClockStyle(i);
            refreshCustom();
        }));
        custSection(col, contents, chevs, "\u25D4", "Model jam", "Digital, analog, besar", s4);

        LinearLayout sb = vbox();
        sb.addView(label("Model bar"), lpm(WC, WC, 0, 2, 0, 8));
        sb.addView(pillRow(new String[]{"Transparan", "Panel", "Kaca", "Garis atas"}, store.barStyle(), i -> {
            store.setBarStyle(i);
            refreshCustom();
        }));
        sb.addView(label("Model tombol"), lpm(WC, WC, 0, 14, 0, 8));
        sb.addView(pillRow(new String[]{"Pil", "Kaca", "Garis", "Solid", "Ikon saja", "Kotak"}, store.btnStyle(), i -> {
            store.setBtnStyle(i);
            refreshCustom();
        }));
        sb.addView(label("Warna ikon tombol"), lpm(WC, WC, 0, 14, 0, 8));
        sb.addView(segmented(new String[]{"Warna asli", "Seragam"}, store.barGlyph(), i -> {
            store.setBarGlyph(i);
            refreshCustom();
        }));
        sb.addView(swatchRow("Warna bar (logo, garis, tombol)", store.barColor(), c -> store.setBarColor(c)));
        sb.addView(label("Logo AQXO"), lpm(WC, WC, 0, 14, 0, 8));
        sb.addView(segmented(new String[]{"Tampil", "Sembunyi"}, store.barLogo() ? 0 : 1, i -> {
            store.setBarLogo(i == 0);
            refreshCustom();
        }));
        String[] barNames = {"Transparan", "Panel", "Kaca", "Garis atas"};
        custSection(col, contents, chevs, "\u25AC", "Bar bawah", barNames[Math.max(0, Math.min(3, store.barStyle()))]
                + "  \u00B7  " + (store.barColor() == 0 ? "warna aksen" : "warna sendiri"), sb);

        // ---- 5. intro dan suara
        LinearLayout s5 = vbox();
        s5.addView(label("Intro pembuka"), lpm(WC, WC, 0, 2, 0, 8));
        s5.addView(pillRow(new String[]{"Hidup", "Mati"}, store.introOpen() == 2 ? 1 : 0, i -> {
            store.setIntroOpen(i == 0 ? 0 : 2);
            refreshCustom();
            int r = introRaw(true);
            if (r != 0) previewIntro(r);
        }));
        s5.addView(tv("Intro yang sama juga diputar saat game dimulai. Ketuk layar untuk melewati.", 12, muted, false), lpm(WC, WC, 0, 8, 0, 0));
        s5.addView(label("Suara"), lpm(WC, WC, 0, 14, 0, 8));
        s5.addView(segmented(new String[]{"Suara hidup", "Suara mati"}, store.sound() ? 0 : 1, i -> {
            store.setSound(i == 0);
            if (i == 0) sfx.play("ok");
            showTab(3);
        }));
        s5.addView(label("Latar layar loading"), lpm(WC, WC, 0, 14, 0, 8));
        s5.addView(segmented(new String[]{"Polos", "Pola kotak"}, store.getb("bootGrid", false) ? 1 : 0, i -> {
            store.putb("bootGrid", i == 1);
            refreshCustom();
        }));
        custSection(col, contents, chevs, "▶", "Intro dan suara", (store.introOpen() == 2 ? "tanpa intro" : "intro hidup")
                + "  ·  " + (store.sound() ? "suara hidup" : "suara mati"), s5);

        // ---- 7. layar utama
        LinearLayout s7 = vbox();
        TextView hd = tv("Pilih AQXO sebagai aplikasi layar utama supaya langsung terbuka saat menekan tombol Home.", 12, muted, false);
        hd.setPadding(0, dp(2), 0, dp(12));
        s7.addView(hd);
        TextView hb = pill("Buka pengaturan", true);
        hb.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            } catch (Exception e) {
                toast("Buka Pengaturan > Aplikasi > Aplikasi default > Aplikasi layar utama.");
            }
        });
        s7.addView(hb, lp(WC, WC));
        custSection(col, contents, chevs, "⌂", "Layar utama", "Jadikan AQXO launcher", s7);
        return sv;
    }

    // ------------------------------------------------------------ tab Jelajah (beranda berkartu)

    private LinearLayout xcard() {
        LinearLayout c = vbox();
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        int fill = store.glass() ? ((panel & 0xFFFFFF) | 0x99000000) : panel;
        GradientDrawable g = rr(fill, 16);
        g.setStroke(dp(1), store.glass() ? 0x33FFFFFF : 0x26FFFFFF);
        c.setBackground(g);
        return c;
    }

    private void xin(View v, int order) {
        v.setAlpha(0f);
        v.setTranslationY(dp(14));
        v.animate().alpha(1f).translationY(0f).setStartDelay(60L * order).setDuration(320)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private View shortcut(String glyph, String name, Runnable r) {
        LinearLayout b = vbox();
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(6), dp(10), dp(6), dp(10));
        b.setBackground(rr((accent & 0xFFFFFF) | 0x1F000000, 12));
        b.addView(tv(glyph, 20, accent, true));
        TextView n = tv(name, 11, text, true);
        n.setGravity(Gravity.CENTER);
        b.addView(n);
        b.setOnClickListener(v -> {
            sfx.play("tick");
            r.run();
        });
        return press(b);
    }

    private View buildExplore() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = vbox();
        col.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(col);
        col.addView(heading("Jelajah"), lpm(MP, WC, 0, 0, 0, 12));
        int order = 0;

        // terakhir dimainkan
        GameInfo last = null;
        long lt = 0;
        for (GameInfo g : data.games) {
            long t = store.lastPlayed(g.pkg);
            if (t > lt) {
                lt = t;
                last = g;
            }
        }
        final GameInfo lg = last;
        LinearLayout hero = xcard();
        hero.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout hr = hbox();
        hr.setGravity(Gravity.CENTER_VERTICAL);
        if (lg != null) {
            hr.addView(iconView(lg, dp(72)), lpm(dp(72), dp(72), 0, 0, 14, 0));
            LinearLayout tx = vbox();
            tx.addView(label("Lanjut bermain"));
            TextView nm = tv(lg.label, 20, text, true);
            nm.setTypeface(fTitle());
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            tx.addView(nm);
            tx.addView(tv("Terakhir " + Fmt.ago(lt) + "  \u00B7  dibuka " + store.launchCount(lg.pkg) + "x", 12, muted, false));
            hr.addView(tx, lp(0, WC, 1f));
            TextView go = pill("Main", true);
            go.setOnClickListener(v -> launch(lg));
            hr.addView(go);
        } else {
            LinearLayout tx = vbox();
            tx.addView(label("Lanjut bermain"));
            tx.addView(tv(data.games.isEmpty() ? "Rak masih kosong. Tambahkan game dari tab Rak." : "Belum ada game yang dimainkan dari sini.", 14, text, true));
            hr.addView(tx, lp(0, WC, 1f));
            TextView go = pill("Buka Rak", true);
            go.setOnClickListener(v -> showTab(0));
            hr.addView(go);
        }
        hero.addView(hr);
        col.addView(hero, lpm(MP, WC, 0, 0, 0, 12));
        xin(hero, order++);

        // jam + perangkat
        LinearLayout two = hbox();
        LinearLayout clk = xcard();
        clk.addView(label("Waktu"));
        android.widget.TextClock tc = new android.widget.TextClock(this);
        tc.setFormat24Hour("HH:mm");
        tc.setFormat12Hour("HH:mm");
        tc.setTextSize(34 * scale());
        tc.setTextColor(text);
        tc.setTypeface(fTitle());
        clk.addView(tc);
        android.widget.TextClock dc = new android.widget.TextClock(this);
        dc.setFormat24Hour("EEEE, d MMM");
        dc.setFormat12Hour("EEEE, d MMM");
        dc.setTextSize(12 * scale());
        dc.setTextColor(muted);
        clk.addView(dc);
        two.addView(clk, lpm(0, MP, 0, 0, 6, 0));
        ((LinearLayout.LayoutParams) clk.getLayoutParams()).weight = 1f;

        LinearLayout dev = xcard();
        dev.addView(label("Perangkat"));
        Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int pct = -1;
        boolean chg = false;
        if (bi != null) {
            int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (lv >= 0 && sc > 0) pct = lv * 100 / sc;
            int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
        }
        dev.addView(tv("Baterai  " + (pct < 0 ? "-" : pct + "%") + (chg ? "  \u26A1" : ""), 15, text, true), lpm(WC, WC, 0, 6, 0, 0));
        try {
            android.os.StatFs sf = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            long free = sf.getAvailableBytes();
            long tot = sf.getTotalBytes();
            dev.addView(tv("Ruang kosong  " + String.format(Locale.US, "%.1f", free / 1073741824.0) + " GB", 13, text, false), lpm(WC, WC, 0, 4, 0, 6));
            ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(1000);
            pb.setProgress((int) (1000L * (tot - free) / Math.max(1, tot)));
            pb.getProgressDrawable().setColorFilter(accent, android.graphics.PorterDuff.Mode.SRC_IN);
            dev.addView(pb, lp(MP, dp(8)));
        } catch (Exception ignored) {
        }
        two.addView(dev, lpm(0, MP, 6, 0, 0, 0));
        ((LinearLayout.LayoutParams) dev.getLayoutParams()).weight = 1f;
        col.addView(two, lpm(MP, WC, 0, 0, 0, 12));
        xin(two, order++);

        // koleksi
        LinearLayout kol = xcard();
        kol.addView(label("Koleksi"));
        long tl = 0;
        for (GameInfo g : data.games) tl += store.launchCount(g.pkg);
        kol.addView(tv(data.games.size() + " game di rak  \u00B7  " + tl + "x dibuka", 14, text, true), lpm(WC, WC, 0, 6, 0, 8));
        List<GameInfo> rec = new ArrayList<>(data.games);
        java.util.Collections.sort(rec, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        LinearLayout strip = hbox();
        int n = Math.min(8, rec.size());
        for (int i = 0; i < n; i++) {
            final GameInfo g = rec.get(i);
            View c = vCard(g, dp(64), dp(90));
            c.setOnClickListener(v -> launch(g));
            strip.addView(c, lpm(dp(64), dp(90), 0, 0, 10, 0));
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(strip);
        if (n > 0) kol.addView(hs);
        col.addView(kol, lpm(MP, WC, 0, 0, 0, 12));
        xin(kol, order++);

        // pintasan
        LinearLayout sc = xcard();
        sc.addView(label("Pintasan"));
        LinearLayout sr = hbox();
        sr.addView(shortcut("\u25A3", "Rak", () -> showTab(0)), lpm(0, WC, 0, 8, 6, 0));
        sr.addView(shortcut("\u25B2", "Statistik", () -> showTab(1)), lpm(0, WC, 0, 8, 6, 0));
        sr.addView(shortcut("\u25CE", "Fokus", () -> showTab(2)), lpm(0, WC, 0, 8, 6, 0));
        sr.addView(shortcut("\u2726", "Kustom", () -> showTab(3)), lpm(0, WC, 0, 8, 6, 0));
        sr.addView(shortcut("\u2630", "Menu cepat", this::showQuickMenu), lpm(0, WC, 0, 8, 6, 0));
        sr.addView(shortcut("\u2699", "Pengaturan", this::showSettings), lpm(0, WC, 0, 8, 0, 0));
        for (int i = 0; i < sr.getChildCount(); i++) ((LinearLayout.LayoutParams) sr.getChildAt(i).getLayoutParams()).weight = 1f;
        sc.addView(sr);
        col.addView(sc, lpm(MP, WC, 0, 0, 0, 0));
        xin(sc, order++);
        return sv;
    }

    /** foto profil: dipotong persegi dari tengah, 256 px */
    private void saveAvatar(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int sm = 1;
            while (o.outWidth / sm > 1024 || o.outHeight / sm > 1024) sm *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sm;
            in = getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (b == null) throw new IOException("decode");
            int side = Math.min(b.getWidth(), b.getHeight());
            Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - side) / 2, (b.getHeight() - side) / 2, side, side);
            sq = Bitmap.createScaledBitmap(sq, 256, 256, true);
            FileOutputStream out = new FileOutputStream(store.img("avatar.png"));
            sq.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.close();
            if (v2 != null) v2.reload();
            toast("Foto profil disimpan.");
        } catch (Exception e) {
            toast("Gambar tidak bisa dibaca.");
        }
    }

    private void pickImage(int kind) {
        if (kind == 5) {
            Intent a = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            a.addCategory(Intent.CATEGORY_OPENABLE);
            a.setType("image/*");
            startActivityForResult(a, REQ_AVATAR);
            return;
        }
        if (kind == 0) {
            pickWallPhoto();
            return;
        }
        if (kind == 3) {
            Intent v = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            v.addCategory(Intent.CATEGORY_OPENABLE);
            v.setType("video/*");
            startActivityForResult(v, REQ_WALLV);
            return;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        startActivityForResult(i, kind == 1 ? REQ_BANNER_G : REQ_CHAR);
    }

    private void removeImg(int kind) {
        if (kind == 5) {
            store.img("avatar.png").delete();
            if (v2 != null) v2.reload();
            return;
        }
        if (kind == 3) {
            store.img("wallv.mp4").delete();
            store.puti("v2wall", 0);
        } else if (kind == 0) {
            store.img("wall.jpg").delete();
            store.setWall("none");
            store.puti("v2wall", 0);
        } else if (kind == 1) {
            store.img("banner_g.jpg").delete();
            store.puti("bnMode", 1);
        } else {
            store.img("char.png").delete();
        }
    }

    /** simpan gambar pilihan (banner atau karakter) dengan ukuran dibatasi */
    private void saveGlobalImage(Uri uri, String name, int max, boolean png) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int sm = 1;
            while (o.outWidth / sm > max * 2 || o.outHeight / sm > max * 2) sm *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sm;
            in = getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            if (in != null) in.close();
            if (b == null) throw new IOException("decode");
            int big = Math.max(b.getWidth(), b.getHeight());
            if (big > max) {
                float k = (float) max / big;
                b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
            }
            FileOutputStream out = new FileOutputStream(store.img(name));
            if (png) b.compress(Bitmap.CompressFormat.PNG, 100, out);
            else b.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.close();
            if (png) {
                store.puti("charKind", 4);
                store.puts("charName", "Teman");
            } else {
                store.puti("bnMode", 2);
            }
            if (v2 != null) v2.look();
            toast(png ? "Karakter disimpan." : "Banner disimpan.");
        } catch (Exception e) {
            toast("Gambar tidak bisa dibaca.");
        }
    }

    private void pickWallPhoto() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        startActivityForResult(i, REQ_WALL);
    }
}
