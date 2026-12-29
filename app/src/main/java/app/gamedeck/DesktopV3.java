package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.BatteryManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Mode Desktop PC dengan lima gaya: Windows, Mac, Ubuntu, Chromebook, dan Klasik.
 * Tata letak dan cara kerjanya meniru gaya masing-masing (bilah tugas, dock, panel atas, rak, menu Start,
 * Launchpad, Aktivitas, jendela, tombol jendela). Semua ikon, logo, dan latar buatan sendiri.
 */
final class DesktopV3 extends FrameLayout implements Shell {
    static final int WIN = 0, MAC = 1, UBU = 2, CHR = 3, CLS = 4;
    static final String[] STYLES = {"Windows", "Mac", "Ubuntu", "Chromebook", "Klasik"};
    /** hanya Windows dan Mac yang ditawarkan; gaya lain disimpan di kode tetapi tidak bisa dipilih */
    static boolean styleAllowed(int i) { return i == 0 || i == 1; }
    private static final String[] TITLES = {"Desktop", "Pustaka", "Statistik", "Fokus", "Studio", "Album", "Pengaturan", "Miru", "Browser", "Berkas", "Konsol"};
    private static final String[] GLYPH = {"⌂", "▦", "▲", "◎", "✦", "▣", "⚙", "♥", "◍", "▤", "◈"};
    private static final int[][] STYLE_WALL = {
            {0xFF04101F, 0xFF0A3558, 0xFF0F6B8A},
            {0xFF140F3A, 0xFF5B2A86, 0xFFE0788A},
            {0xFF2A0A28, 0xFF6B1F63, 0xFFD9541E},
            {0xFFE4ECF8, 0xFFC3D3EE, 0xFF9DB6E3},
            {0xFF008080, 0xFF008080, 0xFF008080}};
    /** jendela yang terbuka dipulihkan setelah tema dibangun ulang */
    private static final List<Integer> KEEP = new ArrayList<>();
    private static int KEEP_FOCUS = -1;
    private static boolean BOOTED = false;
    private static boolean READY = false;
    private static DesktopV3 CUR;

    private final Ui u;
    private final Store store;
    private final DeskHost.Host host;
    private final int style;
    private final FrameLayout wallBox;
    private final FrameLayout area;
    private final FrameLayout desk;
    private final FrameLayout winLayer;
    private final FrameLayout overlay;
    private final List<Win> wins = new ArrayList<>();
    private final List<View> chrome = new ArrayList<>();
    private LinearLayout tasks;      // deretan tombol tugas (Windows, Klasik)
    private LinearLayout dockRow;    // deretan ikon dock (Mac, Ubuntu, Chromebook)
    private LinearLayout topBarV;    // bilah atas (Mac, Ubuntu)
    private Win focused;
    private String selPkg = "";
    private int insL, insT, insR, insB;
    private int topH, leftW, botH;
    private boolean startOpen;
    private boolean animateDesk = true;
    private long deskDelay = 0;
    private Runnable pendingBoot;
    private FrameLayout bootLayer;
    private FrameLayout charBox;
    private Avatar chv;
    private TextView bubble;
    private final android.os.Handler hd = new android.os.Handler();
    private final java.util.Random rnd = new java.util.Random();
    private int deskRows = 1, deskTotal = 0, selIdx = -1;
    private static final int[] SYSORD = {1, 2, 3, 5, 4, 8, 9, 6, 7, 10};
    private static final int[] WINORD = {1, 9, 8, 6};
    /** Mac: ikon desktop hanya yang tidak ada di dock (Pustaka, Statistik, Fokus, Album ada di dock; Studio ada di Pengaturan) */
    private static final int[] MACORD = {8, 9, 6, 7, 10};
    private int[] sysOrd() { return style == WIN ? WINORD : style == MAC ? MACORD : SYSORD; }
    private static android.graphics.Bitmap FACE;

    private final class Win {
        int page;
        WinFrame frame;
        FrameLayout body;
        View titleBar;
        TextView grip;
        boolean min, max;
        int x, y, w, h;
        float gx, gy;
    }

    /** bingkai jendela: menaikkan jendela ke depan saat disentuh di mana saja */
    private final class WinFrame extends FrameLayout {
        Win win;
        float rad;
        WinFrame(Context c) { super(c); }
        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && win != null && win != focused) focus(win);
            return false;
        }
        /** sentuhan di area kosong jendela tidak boleh menembus ke ikon di belakangnya */
        @Override
        public boolean onTouchEvent(MotionEvent e) { return true; }
    }

    /** ikon garis buatan sendiri (digambar dengan kanvas, tanpa font) */
    static final class GIcon extends View {
        private final int type, color;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        GIcon(Context c, int type, int color) { super(c); this.type = type; this.color = color; }
        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h), cx = w / 2f, cy = h / 2f, r = s * 0.34f;
            p.setColor(color);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            p.setStrokeWidth(Math.max(1.5f, s * 0.09f));
            android.graphics.RectF o = new android.graphics.RectF(cx - r, cy - r, cx + r, cy + r);
            switch (type) {
                case 0:
                    cv.drawArc(o, -50, 280, false, p);
                    cv.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.05f, p);
                    break;
                case 1:
                case 9: {
                    cv.drawArc(o, -60, 300, false, p);
                    double a = Math.toRadians(240);
                    float ex = cx + r * (float) Math.cos(a), ey = cy + r * (float) Math.sin(a);
                    float tx = (float) -Math.sin(a), ty = (float) Math.cos(a), nx = (float) Math.cos(a), ny = (float) Math.sin(a), k = s * 0.17f;
                    android.graphics.Path pa = new android.graphics.Path();
                    pa.moveTo(ex + tx * k, ey + ty * k);
                    pa.lineTo(ex - tx * k * 0.3f + nx * k * 0.8f, ey - ty * k * 0.3f + ny * k * 0.8f);
                    pa.lineTo(ex - tx * k * 0.3f - nx * k * 0.8f, ey - ty * k * 0.3f - ny * k * 0.8f);
                    pa.close();
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawPath(pa, p);
                    break;
                }
                case 2:
                    cv.drawCircle(cx, cy, r, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawArc(o, -90, 180, true, p);
                    break;
                case 3: {
                    android.graphics.RectF m = new android.graphics.RectF(cx - s * 0.36f, cy - s * 0.30f, cx + s * 0.36f, cy + s * 0.12f);
                    cv.drawRoundRect(m, s * 0.06f, s * 0.06f, p);
                    cv.drawLine(cx, cy + s * 0.12f, cx, cy + s * 0.28f, p);
                    cv.drawLine(cx - s * 0.16f, cy + s * 0.30f, cx + s * 0.16f, cy + s * 0.30f, p);
                    break;
                }
                case 4: {
                    android.graphics.RectF m = new android.graphics.RectF(cx - s * 0.40f, cy - s * 0.22f, cx + s * 0.40f, cy + s * 0.22f);
                    cv.drawRoundRect(m, s * 0.2f, s * 0.2f, p);
                    cv.drawLine(cx - s * 0.24f, cy, cx - s * 0.08f, cy, p);
                    cv.drawLine(cx - s * 0.16f, cy - s * 0.08f, cx - s * 0.16f, cy + s * 0.08f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(cx + s * 0.12f, cy + s * 0.04f, s * 0.045f, p);
                    cv.drawCircle(cx + s * 0.24f, cy - s * 0.04f, s * 0.045f, p);
                    break;
                }
                case 5:
                    cv.drawCircle(cx, cy, r * 1.05f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(cx - r * 0.4f, cy - r * 0.1f, s * 0.045f, p);
                    cv.drawCircle(cx, cy - r * 0.5f, s * 0.045f, p);
                    cv.drawCircle(cx + r * 0.4f, cy - r * 0.1f, s * 0.045f, p);
                    break;
                case 6: {
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    float q = s * 0.2f, gap = s * 0.07f;
                    for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                        float l = cx - gap / 2f - q + i * (q + gap), t = cy - gap / 2f - q + j * (q + gap);
                        cv.drawRoundRect(new android.graphics.RectF(l, t, l + q, t + q), s * 0.04f, s * 0.04f, p);
                    }
                    break;
                }
                case 7:
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(cx, cy - s * 0.14f, s * 0.15f, p);
                    cv.drawArc(new android.graphics.RectF(cx - s * 0.32f, cy + s * 0.04f, cx + s * 0.32f, cy + s * 0.64f), 180, 180, true, p);
                    break;
                case 10: {
                    android.graphics.Path sp = new android.graphics.Path();
                    sp.moveTo(cx - s * 0.30f, cy - s * 0.10f);
                    sp.lineTo(cx - s * 0.14f, cy - s * 0.10f);
                    sp.lineTo(cx + s * 0.02f, cy - s * 0.24f);
                    sp.lineTo(cx + s * 0.02f, cy + s * 0.24f);
                    sp.lineTo(cx - s * 0.14f, cy + s * 0.10f);
                    sp.lineTo(cx - s * 0.30f, cy + s * 0.10f);
                    sp.close();
                    cv.drawPath(sp, p);
                    cv.drawArc(new android.graphics.RectF(cx - s * 0.12f, cy - s * 0.16f, cx + s * 0.20f, cy + s * 0.16f), -50, 100, false, p);
                    cv.drawArc(new android.graphics.RectF(cx - s * 0.12f, cy - s * 0.28f, cx + s * 0.32f, cy + s * 0.28f), -50, 100, false, p);
                    break;
                }
                case 11: {
                    float[] ys = {-0.2f, 0f, 0.2f}, ks = {-0.1f, 0.12f, -0.02f};
                    for (int i = 0; i < 3; i++) {
                        p.setStyle(android.graphics.Paint.Style.STROKE);
                        cv.drawLine(cx - s * 0.32f, cy + s * ys[i], cx + s * 0.32f, cy + s * ys[i], p);
                        p.setStyle(android.graphics.Paint.Style.FILL);
                        cv.drawCircle(cx + s * ks[i], cy + s * ys[i], s * 0.07f, p);
                    }
                    break;
                }
                case 12: {
                    cv.drawCircle(cx, cy, r * 1.05f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    p.setTextAlign(android.graphics.Paint.Align.CENTER);
                    p.setTextSize(s * 0.46f);
                    p.setFakeBoldText(true);
                    cv.drawText("?", cx, cy + s * 0.16f, p);
                    p.setFakeBoldText(false);
                    break;
                }
                case 13:
                    cv.drawCircle(cx, cy, r * 1.05f, p);
                    cv.drawLine(cx, cy - s * 0.02f, cx, cy + s * 0.17f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(cx, cy - s * 0.14f, s * 0.05f, p);
                    break;
                case 14: {
                    android.graphics.Path hp = new android.graphics.Path();
                    hp.moveTo(cx - s * 0.32f, cy - s * 0.02f);
                    hp.lineTo(cx, cy - s * 0.32f);
                    hp.lineTo(cx + s * 0.32f, cy - s * 0.02f);
                    hp.moveTo(cx - s * 0.22f, cy - s * 0.08f);
                    hp.lineTo(cx - s * 0.22f, cy + s * 0.30f);
                    hp.lineTo(cx + s * 0.22f, cy + s * 0.30f);
                    hp.lineTo(cx + s * 0.22f, cy - s * 0.08f);
                    cv.drawPath(hp, p);
                    break;
                }
                case 16: {
                    android.graphics.Path tp = new android.graphics.Path();
                    tp.moveTo(cx - s * 0.18f, cy - s * 0.28f);
                    tp.lineTo(cx + s * 0.30f, cy);
                    tp.lineTo(cx - s * 0.18f, cy + s * 0.28f);
                    tp.close();
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawPath(tp, p);
                    break;
                }
                case 17:
                    for (int i = -1; i <= 1; i++) cv.drawLine(cx - s * 0.3f, cy + i * s * 0.2f, cx + s * 0.3f, cy + i * s * 0.2f, p);
                    break;
                case 20:
                    cv.drawLine(cx - s * 0.25f, cy + s * 0.3f, cx - s * 0.25f, cy, p);
                    cv.drawLine(cx, cy + s * 0.3f, cx, cy - s * 0.3f, p);
                    cv.drawLine(cx + s * 0.25f, cy + s * 0.3f, cx + s * 0.25f, cy - s * 0.15f, p);
                    break;
                case 26:
                    cv.drawLine(cx, cy + r * 0.9f, cx, cy - r * 0.9f, p);
                    cv.drawLine(cx - r * 0.7f, cy - r * 0.2f, cx, cy - r * 0.9f, p);
                    cv.drawLine(cx + r * 0.7f, cy - r * 0.2f, cx, cy - r * 0.9f, p);
                    break;
                case 27:
                    cv.drawLine(cx + r * 0.4f, cy - r * 0.95f, cx - r * 0.5f, cy, p);
                    cv.drawLine(cx - r * 0.5f, cy, cx + r * 0.4f, cy + r * 0.95f, p);
                    break;
                case 28:
                    cv.drawLine(cx - r * 0.4f, cy - r * 0.95f, cx + r * 0.5f, cy, p);
                    cv.drawLine(cx + r * 0.5f, cy, cx - r * 0.4f, cy + r * 0.95f, p);
                    break;
                case 29:
                    cv.drawLine(cx, cy - r * 0.9f, cx, cy + r * 0.45f, p);
                    cv.drawLine(cx - r * 0.65f, cy - r * 0.2f, cx, cy + r * 0.45f, p);
                    cv.drawLine(cx + r * 0.65f, cy - r * 0.2f, cx, cy + r * 0.45f, p);
                    cv.drawLine(cx - r * 0.9f, cy + r * 0.95f, cx + r * 0.9f, cy + r * 0.95f, p);
                    break;
                case 31: {
                    android.graphics.RectF ir = new android.graphics.RectF(cx - r * 1.0f, cy - r * 0.8f, cx + r * 1.0f, cy + r * 0.8f);
                    cv.drawRoundRect(ir, s * 0.08f, s * 0.08f, p);
                    cv.drawLine(cx - r * 0.9f, cy + r * 0.6f, cx - r * 0.2f, cy - r * 0.1f, p);
                    cv.drawLine(cx - r * 0.2f, cy - r * 0.1f, cx + r * 0.9f, cy + r * 0.7f, p);
                    cv.drawCircle(cx + r * 0.45f, cy - r * 0.35f, s * 0.05f, p);
                    break;
                }
                case 32:
                    cv.drawLine(cx + r * 0.45f, cy - r * 0.9f, cx + r * 0.45f, cy + r * 0.55f, p);
                    cv.drawLine(cx + r * 0.45f, cy - r * 0.9f, cx - r * 0.5f, cy - r * 0.6f, p);
                    cv.drawLine(cx - r * 0.5f, cy - r * 0.6f, cx - r * 0.5f, cy + r * 0.75f, p);
                    cv.drawCircle(cx + r * 0.2f, cy + r * 0.6f, r * 0.3f, p);
                    cv.drawCircle(cx - r * 0.75f, cy + r * 0.8f, r * 0.3f, p);
                    break;
                case 33: {
                    android.graphics.RectF dr = new android.graphics.RectF(cx - r * 1.1f, cy - r * 0.55f, cx + r * 1.1f, cy + r * 0.55f);
                    cv.drawRoundRect(dr, s * 0.1f, s * 0.1f, p);
                    cv.drawLine(cx - r * 0.8f, cy + r * 0.2f, cx + r * 0.3f, cy + r * 0.2f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(cx + r * 0.7f, cy + r * 0.2f, s * 0.05f, p);
                    break;
                }
                case 21:
                    cv.drawLine(cx - r * 0.95f, cy + r * 0.4f, cx, cy - r * 0.5f, p);
                    cv.drawLine(cx, cy - r * 0.5f, cx + r * 0.95f, cy + r * 0.4f, p);
                    break;
                case 22: {
                    android.graphics.Path a1 = new android.graphics.Path(), a2 = new android.graphics.Path();
                    a1.addCircle(cx, cy, r * 1.1f, android.graphics.Path.Direction.CW);
                    a2.addCircle(cx + r * 0.6f, cy - r * 0.4f, r * 0.9f, android.graphics.Path.Direction.CW);
                    a1.op(a2, android.graphics.Path.Op.DIFFERENCE);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawPath(a1, p);
                    break;
                }
                case 23: {
                    float bw = s * 0.82f, bh = s * 0.42f;
                    android.graphics.RectF br = new android.graphics.RectF(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f - s * 0.06f, cy + bh / 2f);
                    cv.drawRoundRect(br, s * 0.09f, s * 0.09f, p);
                    cv.drawLine(cx + bw / 2f + s * 0.01f, cy - bh * 0.18f, cx + bw / 2f + s * 0.01f, cy + bh * 0.18f, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawRoundRect(new android.graphics.RectF(br.left + s * 0.07f, br.top + s * 0.07f, br.left + (br.width() - s * 0.07f) * 0.8f, br.bottom - s * 0.07f), s * 0.03f, s * 0.03f, p);
                    break;
                }
                case 24: {
                    android.graphics.Path b = new android.graphics.Path();
                    android.graphics.RectF top = new android.graphics.RectF(cx - r * 0.8f, cy - r * 1.0f, cx + r * 0.8f, cy + r * 0.6f);
                    b.moveTo(cx - r * 0.9f, cy + r * 0.55f);
                    b.lineTo(cx - r * 0.8f, cy - r * 0.2f);
                    b.arcTo(top, 180, 180);
                    b.lineTo(cx + r * 0.9f, cy + r * 0.55f);
                    b.close();
                    cv.drawPath(b, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(cx, cy + r * 0.95f, s * 0.06f, p);
                    break;
                }
                case 25: {
                    cv.drawCircle(cx, cy, r * 0.55f, p);
                    for (int i = 0; i < 8; i++) {
                        double an = Math.PI / 4 * i;
                        cv.drawLine(cx + (float) Math.cos(an) * r * 0.85f, cy + (float) Math.sin(an) * r * 0.85f,
                                cx + (float) Math.cos(an) * r * 1.15f, cy + (float) Math.sin(an) * r * 1.15f, p);
                    }
                    break;
                }
                case 40: { // folder (isi)
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    float fw = s * 0.86f, fh = s * 0.60f, fx = cx - fw / 2f, fy = cy - fh / 2f + s * 0.04f;
                    android.graphics.Path fp = new android.graphics.Path();
                    fp.addRoundRect(new android.graphics.RectF(fx, fy - s * 0.09f, fx + fw * 0.42f, fy + s * 0.2f), s * 0.05f, s * 0.05f, android.graphics.Path.Direction.CW);
                    cv.drawPath(fp, p);
                    cv.drawRoundRect(new android.graphics.RectF(fx, fy, fx + fw, fy + fh), s * 0.07f, s * 0.07f, p);
                    p.setColor(0x33FFFFFF);
                    cv.drawRoundRect(new android.graphics.RectF(fx, fy, fx + fw, fy + fh * 0.30f), s * 0.07f, s * 0.07f, p);
                    break;
                }
                case 41: case 42: case 43: case 44: case 45: case 46: { // berkas: umum, gambar, musik, video, arsip, aplikasi
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    float pw = s * 0.60f, ph = s * 0.78f, px = cx - pw / 2f, py = cy - ph / 2f;
                    cv.drawRoundRect(new android.graphics.RectF(px, py, px + pw, py + ph), s * 0.07f, s * 0.07f, p);
                    p.setColor(0xFFFFFFFF);
                    float gx = cx, gy = cy + s * 0.04f, k = s * 0.14f;
                    if (type == 42) {
                        android.graphics.Path mt = new android.graphics.Path();
                        mt.moveTo(gx - k * 1.3f, gy + k); mt.lineTo(gx - k * 0.3f, gy - k * 0.6f); mt.lineTo(gx + k * 0.3f, gy + k * 0.2f);
                        mt.lineTo(gx + k * 0.8f, gy - k * 0.2f); mt.lineTo(gx + k * 1.3f, gy + k); mt.close();
                        cv.drawPath(mt, p);
                        cv.drawCircle(gx + k * 0.6f, gy - k * 0.9f, k * 0.32f, p);
                    } else if (type == 43) {
                        cv.drawCircle(gx - k * 0.5f, gy + k * 0.7f, k * 0.5f, p);
                        cv.drawRect(gx - k * 0.05f, gy - k * 1.1f, gx + k * 0.2f, gy + k * 0.7f, p);
                        cv.drawRect(gx - k * 0.05f, gy - k * 1.1f, gx + k * 1.1f, gy - k * 0.7f, p);
                    } else if (type == 44) {
                        android.graphics.Path tr = new android.graphics.Path();
                        tr.moveTo(gx - k * 0.6f, gy - k * 0.9f); tr.lineTo(gx + k * 0.9f, gy); tr.lineTo(gx - k * 0.6f, gy + k * 0.9f); tr.close();
                        cv.drawPath(tr, p);
                    } else if (type == 45) {
                        for (int i = 0; i < 4; i++) cv.drawRect(gx - k * 0.2f, gy - k * 1.2f + i * k * 0.6f, gx + k * 0.2f, gy - k * 0.9f + i * k * 0.6f, p);
                    } else if (type == 46) {
                        cv.drawRoundRect(new android.graphics.RectF(gx - k * 0.9f, gy - k * 0.2f, gx + k * 0.9f, gy + k * 0.9f), k * 0.3f, k * 0.3f, p);
                        cv.drawArc(new android.graphics.RectF(gx - k * 0.9f, gy - k * 1.0f, gx + k * 0.9f, gy + k * 0.8f), 180, 180, true, p);
                    } else {
                        for (int i = 0; i < 3; i++) cv.drawRect(px + pw * 0.2f, py + ph * (0.34f + i * 0.17f), px + pw * 0.8f, py + ph * (0.34f + i * 0.17f) + s * 0.035f, p);
                    }
                    break;
                }
                case 47: { // Launchpad: kisi titik 3x3
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    float gp = s * 0.24f;
                    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) cv.drawCircle(cx + i * gp, cy + j * gp, s * 0.07f, p);
                    break;
                }
                case 48: { // Mission Control: tiga jendela
                    float mw = s * 0.74f, mh = s * 0.20f;
                    cv.drawRoundRect(new android.graphics.RectF(cx - mw / 2f, cy - s * 0.34f, cx + mw / 2f, cy - s * 0.34f + mh), s * 0.04f, s * 0.04f, p);
                    float w2 = s * 0.34f, h2 = s * 0.24f;
                    cv.drawRoundRect(new android.graphics.RectF(cx - mw / 2f, cy - s * 0.02f, cx - mw / 2f + w2, cy - s * 0.02f + h2), s * 0.04f, s * 0.04f, p);
                    cv.drawRoundRect(new android.graphics.RectF(cx + mw / 2f - w2, cy - s * 0.02f, cx + mw / 2f, cy - s * 0.02f + h2), s * 0.04f, s * 0.04f, p);
                    break;
                }
                default:
                    cv.drawCircle(cx, cy, r * 1.05f, p);
                    cv.drawLine(cx, cy, cx, cy - r * 0.6f, p);
                    cv.drawLine(cx, cy, cx + r * 0.45f, cy + r * 0.2f, p);
                    break;
            }
        }
    }

    /** dock dengan efek membesar mengikuti jari (gaya Mac) */
    private final class MagDock extends LinearLayout {
        float downX, downY;
        TextView tip;
        MagDock(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setClipChildren(false);
            setClipToPadding(false);
        }
        private void tipFor(View hit, float x) {
            String name = hit == null || hit.getTag() == null ? null : String.valueOf(hit.getTag());
            if (name == null) { hideTip(); return; }
            if (tip == null) {
                tip = u.tv("", 11, 0xFF11131A, true);
                tip.setPadding(u.dp(9), u.dp(4), u.dp(9), u.dp(4));
                tip.setBackground(u.rr(0xEEE6ECF7, 9));
                tip.setElevation(u.dp(12));
                tip.setIncludeFontPadding(false);
            }
            if (tip.getParent() == null) DesktopV3.this.addView(tip, new FrameLayout.LayoutParams(-2, -2));
            if (!name.contentEquals(tip.getText())) tip.setText(I18n.t(name));
            tip.bringToFront();
            int[] a = new int[2];
            hit.getLocationInWindow(a);
            int[] b = new int[2];
            DesktopV3.this.getLocationInWindow(b);
            tip.measure(0, 0);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = Math.max(u.dp(4), a[0] - b[0] + (int) (hit.getWidth() * hit.getScaleX() / 2f) - tip.getMeasuredWidth() / 2);
            lp.topMargin = a[1] - b[1] - u.dp(8) - tip.getMeasuredHeight() - (int) (hit.getHeight() * (hit.getScaleY() - 1f));
            tip.setLayoutParams(lp);
            tip.setVisibility(VISIBLE);
        }
        void hideTip() { if (tip != null) tip.setVisibility(GONE); }
        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); }
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                float x = e.getX();
                View hit = null;
                float best = 1e9f;
                for (int i = 0; i < getChildCount(); i++) {
                    View c = getChildAt(i);
                    float cx = c.getLeft() + c.getWidth() / 2f;
                    float dd = Math.abs(x - cx);
                    if (dd < best) { best = dd; hit = c; }
                    float d = Math.min(1f, dd / u.dp(70));
                    float k = (float) (0.5 + 0.5 * Math.cos(Math.PI * d));
                    float s = 1f + 0.7f * k;
                    c.setPivotX(c.getWidth() / 2f);
                    c.setPivotY(c.getHeight());
                    c.setScaleX(s);
                    c.setScaleY(s);
                }
                if (best > u.dp(40)) hit = null;
                tipFor(hit, x);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                hideTip();
                for (int i = 0; i < getChildCount(); i++) {
                    getChildAt(i).animate().scaleX(1f).scaleY(1f).setDuration(280)
                            .setInterpolator(new OvershootInterpolator(2.2f)).start();
                }
                if (a == MotionEvent.ACTION_UP && downY - e.getY() > u.dp(55)
                        && Math.abs(e.getX() - downX) < u.dp(70)) {
                    post(DesktopV3.this::missionControl);
                    return true;
                }
            }
            return super.dispatchTouchEvent(e);
        }
    }

    /** lompat saat aplikasi dibuka dari dock (seperti Mac) */
    private void bounce(final View v) {
        if (true) return; // animasi getar/pantul dihapus atas permintaan pengguna
        // animator terpisah supaya tidak membatalkan animasi skala dock
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(v, View.TRANSLATION_Y, 0f, -u.dp(16), 0f, -u.dp(6), 0f);
        a.setDuration(620);
        a.start();
    }

    DesktopV3(Context c, Ui ui, Store store, DeskHost.Host host) {
        super(c);
        this.u = ui;
        this.store = store;
        this.host = host;
        int st0 = Math.max(0, Math.min(STYLES.length - 1, store.geti("osStyle", 0)));
        if (!styleAllowed(st0)) { st0 = 0; store.puti("osStyle", 0); }
        this.style = st0;
        setBackgroundColor(ui.bg);
        setClipChildren(false);

        wallBox = new FrameLayout(c);
        addView(wallBox, new LayoutParams(-1, -1));
        View shade = new View(c);
        shade.setBackgroundColor(style == CLS ? 0x00000000 : 0x26000000);
        addView(shade, new LayoutParams(-1, -1));

        area = new FrameLayout(c);
        area.setClipToPadding(false);
        area.setClipChildren(false);
        addView(area, new LayoutParams(-1, -1));
        desk = new FrameLayout(c);
        area.addView(desk, new LayoutParams(-1, -1));
        charBox = new FrameLayout(c);
        charBox.setClipChildren(false);
        area.addView(charBox, new LayoutParams(-1, -1));
        winLayer = new FrameLayout(c);
        winLayer.setClipChildren(false);
        area.addView(winLayer, new LayoutParams(-1, -1));
        getViewTreeObserver().addOnGlobalLayoutListener(this::refitMax);

        switch (style) {
            case MAC: topH = ui.dp(22); botH = ui.dp(dockSz() + 20); break;
            case UBU: topH = ui.dp(22); leftW = ui.dp(42); break;
            case CHR: botH = ui.dp(42); break;
            case CLS: botH = ui.dp(30); break;
            default: botH = ui.dp(36); break;
        }

        overlay = new FrameLayout(c);
        overlay.setVisibility(GONE);
        applyWall();
        buildChrome();
        applyLayout();
        addView(overlay, new LayoutParams(-1, -1));
        buildChar();

        if (!BOOTED) {
            BOOTED = true;
            // mode Konsol saat dibuka: tidak perlu layar pemuatan desktop, Konsol langsung tampil setelah intro
            if (store.geti("startMode", 0) == 1 && store.setupDone() && !NameGate.get(store).isEmpty()) {
                desk.post(this::buildDesktop);
            } else {
                boot();
            }
        } else {
            desk.post(this::buildDesktop);
        }
        post(() -> {
            List<Integer> keep = new ArrayList<>(KEEP);
            int kf = KEEP_FOCUS;
            KEEP.clear();
            for (int pg : keep) open(pg);
            if (kf > 0) open(kf);
        });
    }

    // ---------------------------------------------------------------- tata letak

    @Override
    public void setInsets(int l, int t, int r, int b) {
        insL = l; insT = t; insR = r; insB = b;
        applyLayout();
    }

    private void applyLayout() {
        int m = style == CLS || style == UBU || style == MAC ? 0 : style == WIN ? u.dp(2) : u.dp(10);
        area.setPadding(insL + m, insT, insR + m, insB);
        setMargins(desk, leftW, topH + u.dp(6), 0, botH + u.dp(4));
        setMargins(charBox, leftW, topH + u.dp(6), 0, botH + u.dp(4));
        layoutWinLayer();
        // bilah penuh lebar ditempel di tepi aman
        for (View v : chrome) {
            LayoutParams lp = (LayoutParams) v.getLayoutParams();
            if (v == topBarV) {
                lp.topMargin = insT;
                lp.leftMargin = insL;
                lp.rightMargin = insR;
            } else if (style == UBU && v.getTag() != null) {
                lp.leftMargin = insL;
                lp.topMargin = insT + topH;
                lp.bottomMargin = insB;
            } else if (style == CLS) {
                lp.leftMargin = insL;
                lp.rightMargin = insR;
                lp.bottomMargin = insB;
            } else if (style == WIN) {
                lp.bottomMargin = insB;
            } else {
                lp.bottomMargin = insB + u.dp(6);
            }
            v.setLayoutParams(lp);
        }
    }

    private static void setMargins(View v, int l, int t, int r, int b) {
        LayoutParams lp = (LayoutParams) v.getLayoutParams();
        lp.leftMargin = l;
        lp.topMargin = t;
        lp.rightMargin = r;
        lp.bottomMargin = b;
        v.setLayoutParams(lp);
    }

    // ---------------------------------------------------------------- latar

    private void applyWall() {
        wallBox.removeAllViews();
        int m = store.geti("v2wall", 5);
        File wf = store.img("wall.jpg");
        if (m == 0 || m == 1) {
            int[] cols = m == 0 ? STYLE_WALL[style]
                    : DeskHost.WALLS[Math.max(0, Math.min(DeskHost.WALLS.length - 1, store.geti("wallPreset", 0)))];
            View v = new View(getContext());
            v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, cols));
            wallBox.addView(v, new LayoutParams(-1, -1));
            if (m == 0) {
                View glow = new AuroraView(getContext(), 0, u.accent, 0xFF3A7BFF);
                glow.setAlpha(0.5f);
                wallBox.addView(glow, new LayoutParams(-1, -1));
            }
        } else if (m == 5) {
            ImageView iv = new ImageView(getContext());
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try (java.io.InputStream is = getContext().getAssets().open("wallpapers/aqxo" + (store.geti("aqxoWall", 0) == 1 ? 2 : 1) + ".jpg")) {
                iv.setImageBitmap(BitmapFactory.decodeStream(is));
            } catch (Exception ignored) { }
            wallBox.addView(iv, new LayoutParams(-1, -1));
        } else if (m == 2) {
            wallBox.addView(new AuroraView(getContext(), u.bg, u.accent, 0xFF3A7BFF), new LayoutParams(-1, -1));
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

    // ---------------------------------------------------------------- Shell

    @Override public void look() { applyWall(); }

    @Override
    public void reload() {
        buildDesktop();
        buildChar();
        buildChromeContent();
        for (Win w : new ArrayList<>(wins)) if (w.page == 1 || w.page == 2 || w.page == 3 || w.page == 5) fill(w);
    }

    @Override
    public void show(int p) {
        if (p == 0) { minimizeAll(); return; }
        open(p);
    }

    @Override
    public boolean key(int code) {
        if (bootLayer != null && bootLayer.getParent() == this) return false;
        boolean open = overlay.getVisibility() == VISIBLE;
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_B) return back();
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_START) { host.tick(); if (open) closeOverlay(); else showApps(); return true; }
        if (open) return false;
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_Y) { host.random(); return true; }
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_X) { host.quick(); return true; }
        if ((code == android.view.KeyEvent.KEYCODE_BUTTON_R1 || code == android.view.KeyEvent.KEYCODE_BUTTON_L1) && !wins.isEmpty()) {
            int i = wins.indexOf(focused);
            int d = code == android.view.KeyEvent.KEYCODE_BUTTON_R1 ? 1 : -1;
            Win n = wins.get(((i < 0 ? 0 : i) + d + wins.size()) % wins.size());
            host.tick();
            if (n.min) restore(n); else focus(n);
            return true;
        }
        if (focused != null && !focused.min) return false;
        boolean mac = style == MAC;
        int step = 0;
        switch (code) {
            case android.view.KeyEvent.KEYCODE_DPAD_DOWN: step = 1; break;
            case android.view.KeyEvent.KEYCODE_DPAD_UP: step = -1; break;
            case android.view.KeyEvent.KEYCODE_DPAD_RIGHT: step = mac ? -deskRows : deskRows; break;
            case android.view.KeyEvent.KEYCODE_DPAD_LEFT: step = mac ? deskRows : -deskRows; break;
            case android.view.KeyEvent.KEYCODE_BUTTON_A:
            case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
            case android.view.KeyEvent.KEYCODE_ENTER:
                if (selIdx < 0 || selIdx >= deskTotal) { selectIdx(0); return true; }
                host.tick();
                if (selIdx < sysOrd().length) { int pg = sysOrd()[selIdx]; if (pg == 6) openSettings(); else if (pg == 7) host.miru(); else if (pg == 10) host.console(); else open(pg); }
                else { List<GameInfo> g = deskGames(); int k = selIdx - sysOrd().length; if (k < g.size()) host.launch(g.get(k)); }
                return true;
            default: return false;
        }
        if (selIdx < 0) { selectIdx(0); return true; }
        if (Math.abs(step) == 1) {
            int r = selIdx % deskRows;
            if ((step == 1 && r == deskRows - 1) || (step == -1 && r == 0)) return true;
        }
        int n = selIdx + step;
        if (n >= 0 && n < deskTotal) selectIdx(n);
        return true;
    }

    private void selectIdx(int i) {
        selIdx = i;
        if (i < sysOrd().length) selPkg = "sys" + sysOrd()[i];
        else {
            List<GameInfo> g = deskGames();
            int k = i - sysOrd().length;
            selPkg = k < g.size() ? g.get(k).pkg : "";
        }
        host.tick();
        buildDesktop();
    }

    // ---- karakter pendamping (skrip dialog, tanpa AI online)
    private final Runnable autoTalk = new Runnable() {
        @Override public void run() {
            int t = store.geti("charTalk", 1);
            if (chv != null && chv.view().isAttachedToWindow() && t > 0) say(null);
            hd.postDelayed(this, t == 2 ? 12000 + rnd.nextInt(8000) : 28000 + rnd.nextInt(20000));
        }
    };
    private final Runnable hideBubble = () -> {
        if (bubble != null) bubble.animate().alpha(0f).setDuration(220).withEndAction(() -> bubble.setVisibility(GONE)).start();
        if (chv != null) chv.setTalking(false);
    };

    private void buildChar() {
        hd.removeCallbacks(autoTalk);
        charBox.removeAllViews();
        chv = null;
        bubble = null;
        if (true) return; // ikon bulat Miru dihapus: Miru muncul sebagai bubble
        // di Desktop hanya ikon Miru kecil: ketuk atau tekan lama membuka obrolan Miru
        ImageView ic = new ImageView(getContext());
        boolean hasIcon = true;
        try (java.io.InputStream is = getContext().getAssets().open("emo/icon.png")) {
            ic.setImageBitmap(BitmapFactory.decodeStream(is));
        } catch (Exception ignored) { hasIcon = false; ic.setBackgroundColor(u.accent); }
        ic.setScaleType(ImageView.ScaleType.CENTER_CROP);
        roundClip(ic, 22);
        GradientDrawable ring = u.rr(0x00000000, 22);
        ring.setStroke(u.dp(2), u.accent);
        FrameLayout box = new FrameLayout(getContext());
        box.addView(ic, new LayoutParams(-1, -1));
        if (!hasIcon) {
            TextView heart = u.tv("\u2665", 20, 0xFF05060A, true);
            heart.setGravity(Gravity.CENTER);
            box.addView(heart, new LayoutParams(-1, -1));
        }
        View rv = new View(getContext());
        rv.setBackground(ring);
        box.addView(rv, new LayoutParams(-1, -1));
        box.setElevation(u.dp(6));
        box.setOnClickListener(v -> { host.tick(); host.miru(); });
        box.setOnLongClickListener(v -> { host.tick(); host.assistant(); return true; });
        u.press(box);
        boolean right = store.geti("charSide", 1) != 0;
        if (style == MAC) right = !right;
        LayoutParams lp = new LayoutParams(u.dp(44), u.dp(44));
        lp.gravity = Gravity.BOTTOM | (right ? Gravity.END : Gravity.START);
        lp.leftMargin = u.dp(8);
        lp.rightMargin = u.dp(8);
        lp.bottomMargin = u.dp(4);
        charBox.addView(box, lp);
    }

    private void say(String msg) {
        if (bubble == null || chv == null) return;
        String s = msg != null ? msg : phrase();
        bubble.setText(s);
        String em = EmotionEngine.fromText(s);
        if (em != null) chv.emote(em);
        bubble.setVisibility(VISIBLE);
        bubble.setAlpha(0f);
        bubble.animate().alpha(1f).setDuration(200).start();
        chv.setTalking(true);
        hd.removeCallbacks(hideBubble);
        hd.postDelayed(hideBubble, 4500);
    }

    private String phrase() {
        List<String> m = new ArrayList<>();
        String nm = Persona.name(store);
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi != null) {
            int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            int pct = lv * 100 / Math.max(1, sc);
            if (lv >= 0 && pct <= 20 && !chg) m.add("Baterai tinggal " + pct + "%. Colok dulu ya.");
            if (chg) m.add("Lagi mengisi daya. Santai dulu.");
        }
        List<GameInfo> g = new ArrayList<>(host.games());
        if (!g.isEmpty()) {
            Collections.sort(g, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
            if (store.lastPlayed(g.get(0).pkg) > 0) m.add("Lanjut main " + g.get(0).label + "?");
            m.add("Ada " + g.size() + " game di desktopmu.");
        }
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (h >= 23 || h < 4) m.add("Sudah larut. Jangan lupa istirahat.");
        m.add("Tarik pojok kanan bawah jendela untuk mengubah ukuran.");
        m.add("Ketuk dua kali bilah judul untuk memaksimalkan jendela.");
        m.add("Tekan lama desktop untuk ganti gaya OS.");
        m.add("Halo! Aku " + nm + ".");
        return m.get(rnd.nextInt(m.size()));
    }

    @Override
    public void focusRandom(GameInfo g) {
        selPkg = g.pkg;
        buildDesktop();
        I18n.makeText(getContext(), g.label, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean back() {
        if (overlay.getVisibility() == VISIBLE) { closeOverlay(); return true; }
        for (int i = wins.size() - 1; i >= 0; i--) {
            Win w = wins.get(i);
            if (!w.min) { close(w); return true; }
        }
        return false;
    }

    @Override
    protected void onDetachedFromWindow() {
        tempLoop = false;
        hd.removeCallbacksAndMessages(null);
        KEEP.clear();
        for (Win w : wins) KEEP.add(w.page);
        KEEP_FOCUS = focused != null ? focused.page : -1;
        super.onDetachedFromWindow();
    }

    // ---------------------------------------------------------------- desktop

    // ---- Windows: ikon desktop dan bilah bisa diatur sendiri (hapus, tambah, geser dengan jari)
    private static final String DEF_DESK = "p1,p9,p8,p6";
    private static final String DEF_BAR = "p9,p6,p1,p8";
    private LinearLayout deskCols;

    private boolean custom() { return style == WIN || style == MAC; }
    private String deskKey() { return style == MAC ? "macDeskList" : "winDeskList"; }
    private String barKey() { return style == MAC ? "macDockList" : "winTaskList"; }

    /** bawaan Mac: desktop = Browser, Berkas, Pengaturan, Miru, Konsol + semua game; dock = Pustaka, Statistik, Fokus, Album + 3 game terbaru */
    private String defDesk() {
        if (style != MAC) return DEF_DESK;
        StringBuilder b = new StringBuilder("p8,p9,p6,p7,p10");
        for (GameInfo g : deskGames()) b.append(",g:").append(g.pkg);
        return b.toString();
    }

    private String defBar() {
        if (style != MAC) return DEF_BAR;
        StringBuilder b = new StringBuilder("p1,p2,p3,p5");
        List<GameInfo> g = new ArrayList<>(host.games());
        Collections.sort(g, (a, c) -> Long.compare(store.lastPlayed(c.pkg), store.lastPlayed(a.pkg)));
        for (int i = 0; i < Math.min(3, g.size()); i++) b.append(",g:").append(g.get(i).pkg);
        return b.toString();
    }

    private Object resolveTok(String t) {
        try {
            if (t.startsWith("p")) return Integer.parseInt(t.substring(1));
            if (t.startsWith("g:")) {
                String pk = t.substring(2);
                for (GameInfo g : host.games()) if (g.pkg.equals(pk)) return g;
                for (GameInfo g : host.others()) if (g.pkg.equals(pk)) return g;
            }
        } catch (Exception ignored) { }
        return null;
    }

    private String tokOf(Object o) { return o instanceof Integer ? "p" + o : "g:" + ((GameInfo) o).pkg; }

    private List<String> tokList(String key, String def) {
        String s = store.gets(key, def);
        List<String> l = new ArrayList<>();
        if (!s.isEmpty()) for (String t : s.split(",")) if (!t.isEmpty() && !l.contains(t)) l.add(t);
        return l;
    }

    private void saveToks(String key, List<String> l) {
        store.puts(key, TextUtils.join(",", l));
    }

    private void relistWin(boolean desktop) {
        if (desktop) buildDesktop(); else if (style == MAC) macDockContent(); else winTasks();
    }

    private String labelOf(Object o) {
        if (o instanceof Integer) { int p = (Integer) o; return p == 6 ? "Pengaturan" : p == 7 ? "Miru" : p == 10 ? "Konsol" : TITLES[p]; }
        return ((GameInfo) o).label;
    }

    /** daftar semua yang bisa ditaruh di desktop atau bilah; centang untuk menampilkan */
    private void winPicker(final boolean desktop) {
        final String key = desktop ? deskKey() : barKey();
        final String defS = desktop ? defDesk() : defBar();
        final List<String> cur = tokList(key, defS);
        final List<String> toks = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        for (int p : style == MAC ? new int[]{1, 2, 3, 5, 4, 9, 8, 6, 7, 10} : new int[]{1, 2, 3, 5, 9, 8, 6, 7, 10}) { toks.add("p" + p); names.add(labelOf(p)); }
        for (GameInfo g : host.games()) { toks.add("g:" + g.pkg); names.add(g.label); }
        for (GameInfo g : host.others()) { String t = "g:" + g.pkg; if (!toks.contains(t)) { toks.add(t); names.add(g.label); } }
        final boolean[] chk = new boolean[toks.size()];
        for (int i = 0; i < chk.length; i++) chk[i] = cur.contains(toks.get(i));
        String[] nm = new String[names.size()];
        for (int i = 0; i < nm.length; i++) nm[i] = I18n.t(names.get(i));
        new android.app.AlertDialog.Builder(getContext(), R.style.GameDialog)
                .setTitle(I18n.t(desktop ? "Ikon di desktop" : style == MAC ? "Ikon di dock" : "Ikon di bilah tugas"))
                .setMultiChoiceItems(nm, chk, (d, i, c) -> chk[i] = c)
                .setPositiveButton(I18n.t("Simpan"), (d, w) -> {
                    List<String> out = new ArrayList<>();
                    for (String t : cur) { int i = toks.indexOf(t); if (i < 0 || chk[i]) out.add(t); }
                    for (int i = 0; i < chk.length; i++) if (chk[i] && !out.contains(toks.get(i))) out.add(toks.get(i));
                    saveToks(key, out);
                    relistWin(desktop);
                })
                .setNeutralButton(I18n.t("Atur ulang"), (d, w) -> { store.puts(key, defS); relistWin(desktop); })
                .setNegativeButton(I18n.t("Batal"), null).show();
    }

    private void winMenuAt(float rawX, float rawY, String[] labels, Runnable[] acts, boolean above) {
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        int mw = u.dp(200), mh = labels.length * u.dp(38) + u.dp(12);
        int x = (int) Math.max(u.dp(4), Math.min(getWidth() - mw - u.dp(4), rawX - loc[0]));
        int y = (int) (rawY - loc[1]) - (above ? mh + u.dp(6) : 0);
        y = Math.max(u.dp(4), Math.min(getHeight() - mh - botH - u.dp(4), y));
        ctxMenu(x, y, labels, acts);
    }

    /** satu pegangan sentuh: ketuk = buka, tahan = menu, tahan lalu geser = pindahkan */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void winTouch(final View cell, final Object it, final boolean bar, final Runnable click) {
        final float[] st = new float[2];
        final boolean[] armed = {false}, drag = {false};
        final Runnable arm = () -> {
            armed[0] = true;
            cell.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            cell.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).start();
        };
        cell.setOnClickListener(null);
        cell.setOnLongClickListener(null);
        cell.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX(); st[1] = e.getRawY();
                    armed[0] = false; drag[0] = false;
                    v.setAlpha(0.8f);
                    v.postDelayed(arm, 380);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - st[0], dy = e.getRawY() - st[1];
                    float d = (float) Math.hypot(dx, dy);
                    if (!armed[0] && d > u.dp(8)) { v.removeCallbacks(arm); v.setAlpha(1f); return true; }
                    if (armed[0] && (drag[0] || d > u.dp(8))) {
                        if (!drag[0]) {
                            drag[0] = true;
                            for (android.view.ViewParent p = v.getParent(); p instanceof ViewGroup; p = p.getParent()) {
                                ((ViewGroup) p).setClipChildren(false);
                                ((ViewGroup) p).setClipToPadding(false);
                                p.requestDisallowInterceptTouchEvent(true);
                            }
                            v.setElevation(u.dp(12));
                        }
                        v.setTranslationX(bar ? dx : dx);
                        v.setTranslationY(bar ? 0 : dy);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    v.removeCallbacks(arm);
                    v.setAlpha(1f);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    if (drag[0]) { winDrop(it, bar, e.getRawX(), e.getRawY()); v.setTranslationX(0); v.setTranslationY(0); v.setElevation(0); return true; }
                    if (armed[0]) { winItemMenu(it, bar, e.getRawX(), e.getRawY()); return true; }
                    if (Math.hypot(e.getRawX() - st[0], e.getRawY() - st[1]) < u.dp(10)) click.run();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.removeCallbacks(arm);
                    v.setAlpha(1f);
                    v.setTranslationX(0); v.setTranslationY(0);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    return true;
                default: return true;
            }
        });
    }

    private void winItemMenu(final Object it, final boolean bar, float rx, float ry) {
        final String key = bar ? barKey() : deskKey();
        final String def = bar ? defBar() : defDesk();
        List<String> labels = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        labels.add(bar ? "Lepas dari bilah" : "Hapus dari desktop");
        acts.add(() -> { List<String> l = tokList(key, def); l.remove(tokOf(it)); saveToks(key, l); relistWin(!bar); });
        if (style == MAC) { labels.set(0, bar ? "Lepas dari dock" : "Hapus dari desktop"); }
        if (it instanceof GameInfo) { labels.add("Menu game"); acts.add(() -> host.gameMenu((GameInfo) it)); }
        labels.add(bar ? "Tambah ke bilah…" : "Tambah ikon…");
        acts.add(() -> winPicker(!bar));
        winMenuAt(rx, ry, labels.toArray(new String[0]), acts.toArray(new Runnable[0]), bar);
    }

    private void winDrop(Object it, boolean bar, float rx, float ry) {
        final String key = bar ? barKey() : deskKey();
        List<String> l = tokList(key, bar ? defBar() : defDesk());
        String t = tokOf(it);
        int from = l.indexOf(t);
        if (from < 0) return;
        int to = from;
        if (bar) {
            ViewGroup bar0 = style == MAC ? dockRow : tasks;
            int off = style == MAC ? 1 : 0;
            int best = Integer.MAX_VALUE, n = Math.min(l.size(), Math.max(0, bar0.getChildCount() - off));
            int[] loc = new int[2];
            for (int i = 0; i < n; i++) {
                View c = bar0.getChildAt(i + off);
                c.getLocationOnScreen(loc);
                int cx = loc[0] + c.getWidth() / 2;
                int dd = (int) Math.abs(rx - cx);
                if (dd < best) { best = dd; to = i; }
            }
        } else if (deskCols != null && deskCols.getChildCount() > 0) {
            int[] loc = new int[2];
            deskCols.getLocationOnScreen(loc);
            int colW = u.dp(colWdp()), cellH = u.dp(cellHdp());
            int cc = deskCols.getChildCount();
            int col = Math.max(0, Math.min(cc - 1, (int) ((rx - loc[0]) / colW)));
            if (iconsRight()) col = cc - 1 - col;
            int row = Math.max(0, Math.min(deskRows - 1, (int) ((ry - loc[1]) / cellH)));
            to = Math.max(0, Math.min(l.size() - 1, col * deskRows + row));
        }
        if (to == from) { relistWin(!bar); return; }
        l.remove(from);
        l.add(Math.min(to, l.size()), t);
        saveToks(key, l);
        relistWin(!bar);
    }

    /** Windows: desktop rapi, hanya favorit atau game terbaru sebanyak satu kolom */
    private List<GameInfo> winDeskGames(int rows) {
        List<GameInfo> all = new ArrayList<>(host.games());
        java.util.Set<String> fv = host.favs();
        final List<GameInfo> out = new ArrayList<>();
        for (GameInfo g : all) if (fv != null && fv.contains(g.pkg)) out.add(g);
        Collections.sort(all, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        for (GameInfo g : all) if (!out.contains(g)) out.add(g);
        final List<GameInfo> fav = new ArrayList<>();
        for (GameInfo g : out) if (fv != null && fv.contains(g.pkg) && fav.size() < 4) fav.add(g);
        return fav;
    }

    private List<GameInfo> deskGames() {
        List<GameInfo> l = new ArrayList<>(host.games());
        Collections.sort(l, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return l;
    }

    private List<GameInfo> allApps() {
        List<GameInfo> l = new ArrayList<>(deskGames());
        List<GameInfo> o = new ArrayList<>(host.others());
        Collections.sort(o, (a, b) -> a.label.compareToIgnoreCase(b.label));
        l.addAll(o);
        return l;
    }

    private void buildDesktop() {
        if (style == WIN && !store.getb("konsolMoved", false)) {
            store.putb("konsolMoved", true);
            List<String> kl = tokList("winDeskList", DEF_DESK);
            if (kl.remove("p10")) saveToks("winDeskList", kl);
        }
        desk.removeAllViews();
        int h = desk.getHeight();
        if (h <= 0) { desk.post(this::buildDesktop); return; }
        int cellH = u.dp(cellHdp());
        int rows = Math.max(1, h / cellH);
        deskRows = rows;
        LinearLayout cols = u.hbox();
        LinearLayout colL = null;
        int n = 0;
        int[] sys = sysOrd();
        final List<Object> witems = new ArrayList<>();
        if (custom()) for (String tk : tokList(deskKey(), defDesk())) { Object ro = resolveTok(tk); if (ro != null) witems.add(ro); }
        List<GameInfo> games = custom() ? new ArrayList<GameInfo>() : deskGames();
        int total = custom() ? witems.size() : sys.length + Math.min(60, games.size());
        deskTotal = total;
        for (int i = 0; i < total; i++) {
            if (n % rows == 0) {
                colL = u.vbox();
                // rata kanan: kolom bertambah dari kanan ke kiri
                if (iconsRight()) cols.addView(colL, 0, new LinearLayout.LayoutParams(u.dp(colWdp()), -1));
                else cols.addView(colL, new LinearLayout.LayoutParams(u.dp(colWdp()), -1));
            }
            View cell;
            if (custom()) {
                final Object wo = witems.get(i);
                cell = wo instanceof Integer ? sysIcon((Integer) wo) : gameIcon((GameInfo) wo);
                winTouch(cell, wo, false, () -> { host.tick(); if (wo instanceof Integer && (Integer) wo == 7) host.miru(); else activate(wo); });
            } else {
                cell = i < sys.length ? sysIcon(sys[i]) : gameIcon(games.get(i - sys.length));
            }
            colL.addView(cell, new LinearLayout.LayoutParams(-1, cellH));
            cell.setAlpha(0f);
            cell.setScaleX(0.85f);
            cell.setScaleY(0.85f);
            if (animateDesk) {
                cell.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(Math.min(500, 14L * n) + deskDelay).setDuration(260)
                        .setInterpolator(new OvershootInterpolator(1.8f)).start();
            } else {
                cell.setAlpha(1f);
                cell.setScaleX(1f);
                cell.setScaleY(1f);
            }
            n++;
        }
        deskCols = cols;
        LayoutParams lp = new LayoutParams(-2, -1);
        if (iconsRight()) lp.gravity = Gravity.END;
        desk.addView(cols, lp);
        addWidget(cols.getChildCount());
        animateDesk = false;
        desk.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) { deskRx = ev.getRawX(); deskRy = ev.getRawY(); }
            return false;
        });
        desk.setOnLongClickListener(v -> {
            int[] dl = new int[2];
            getLocationOnScreen(dl);
            int mx = (int) Math.max(u.dp(4), Math.min(getWidth() - u.dp(210), deskRx - dl[0]));
            int my = (int) Math.max(u.dp(4), Math.min(getHeight() - botH - u.dp(250), deskRy - dl[1]));
            if (custom()) { winDeskMenu(mx, my); return true; }
            ctxMenu(mx, my, new String[]{"Tambah aplikasi…", "Browser", "Berkas", "Segarkan", "Ganti latar (Studio)", "Ganti gaya desktop…"},
                    new Runnable[]{host::addApps, () -> open(8), () -> open(9), this::reload, () -> open(4), this::styleMenu});
            return true;
        });
    }

    /** widget jam, tanggal, sapaan, dan baterai di area kosong desktop */
    private void addWidget(int colCount) {
        if (!store.getb("deskWidget", true) || (style == WIN && !store.getb("deskWidgetWin", false))) return;
        if (style == MAC && store.geti("deskWidgetModel", 0) == 0) { macWidgets(colCount); return; }
        float dpw = desk.getWidth() / u.dp(1);
        if (colCount * colWdp() + 200 > dpw) return;
        int sz = store.geti("deskWidgetSize", 1);
        float k = sz == 0 ? 0.75f : sz == 2 ? 1.25f : 1f;
        boolean left = store.geti("deskWidgetPos", style == MAC ? 1 : 0) == 1;
        int model = store.geti("deskWidgetModel", 0);
        boolean boxed = model <= 2 || model == 5;
        LinearLayout w = u.vbox();
        if (model == 0 || model == 5) w.setMinimumWidth(u.dp(170 * k));
        if (boxed) {
            w.setPadding(u.dp(14), u.dp(10), u.dp(14), u.dp(12));
            GradientDrawable g = u.rr(0x55101218, 18);
            g.setStroke(u.dp(1), 0x22FFFFFF);
            w.setBackground(g);
        } else {
            w.setPadding(u.dp(8), u.dp(4), u.dp(8), u.dp(4));
        }
        float den = getResources().getDisplayMetrics().density;
        if (model == 0) {
            w.addView(clock("HH:mm", 34 * k, 0xFFFFFFFF, true));
            w.addView(clock("EEEE, d MMMM", 12 * k, 0xFFC9CEDC, false));
            w.addView(u.tv("Halo, " + who() + "!", 13 * k, u.accent, true), u.lpm(-2, -2, 0, 6, 0, 0));
            w.addView(u.tv(batteryText(), 11 * k, 0xFFC9CEDC, false), u.lpm(-2, -2, 0, 2, 0, 0));
        } else if (model == 1 || model == 2) {
            ClockView cv = new ClockView(getContext());
            cv.setup(model, u.accent, 0xFFFFFFFF, 0xFFC9CEDC, k, android.graphics.Typeface.DEFAULT_BOLD, den, false);
            if (model == 2) {
                w.setGravity(Gravity.CENTER_HORIZONTAL);
                w.addView(cv);
            } else {
                cv.setLeft(true);
                w.addView(cv, new LinearLayout.LayoutParams(u.dp(150 * k), -2));
            }
            w.addView(u.tv("Halo, " + who() + "!", 13 * k, u.accent, true), u.lpm(-2, -2, 0, 6, 0, 0));
            w.addView(u.tv(batteryText(), 11 * k, 0xFFC9CEDC, false), u.lpm(-2, -2, 0, 2, 0, 0));
        } else if (model == 3) {
            ClockView cv = new ClockView(getContext());
            cv.setup(3, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFC9CEDC, k, android.graphics.Typeface.DEFAULT_BOLD, den, false);
            cv.setLeft(true);
            w.addView(cv, new LinearLayout.LayoutParams(u.dp(200 * k), -2));
            TextClock dt = clock("EEEE, d MMMM", 12 * k, 0xFFFFFFFF, false);
            dt.setShadowLayer(u.dp(2), 0, u.dp(1), 0xCC000000);
            w.addView(dt);
        } else if (model == 4) {
            ClockView cv = new ClockView(getContext());
            cv.setup(4, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFC9CEDC, k, android.graphics.Typeface.DEFAULT_BOLD, den, false);
            cv.setLeft(true);
            w.addView(cv, new LinearLayout.LayoutParams(u.dp(120 * k), -2));
        } else {
            w.addView(u.tv("Halo, " + who() + "!", 18 * k, 0xFFFFFFFF, true));
            w.addView(clock("EEEE, d MMMM", 12 * k, 0xFFC9CEDC, false), u.lpm(-2, -2, 0, 4, 0, 0));
            w.addView(u.tv("Baterai " + batteryText(), 12 * k, u.accent, true), u.lpm(-2, -2, 0, 8, 0, 0));
        }
        w.setOnClickListener(v -> { host.tick(); host.quick(); });
        u.press(w);
        LayoutParams lp = new LayoutParams(-2, -2, Gravity.TOP | (left ? Gravity.START : Gravity.END));
        lp.setMargins(u.dp(8), u.dp(4), u.dp(8), 0);
        w.setAlpha(0f);
        w.setTranslationY(-u.dp(10));
        desk.addView(w, lp);
        w.animate().alpha(1f).translationY(0).setStartDelay(500).setDuration(500).start();
    }

    /** Mac: dua kartu kaca di kiri atas (kalender dan jam), gaya widget macOS */
    private static final String[] MAC_CLK = {"Kartu", "Digital + tanggal", "Analog", "Digital + detik", "Minimal", "Pil"};

    private void macWidgets(int colCount) {
        float dpw = desk.getWidth() / u.dp(1);
        if (colCount * colWdp() + 160 > dpw) return;
        int model = Math.max(0, Math.min(5, store.geti("macClkModel", 0)));
        int sz = store.geti("macClkSize", 1);
        float k = sz == 0 ? 0.8f : sz == 2 ? 1.35f : 1f;
        float den = getResources().getDisplayMetrics().density;
        LinearLayout ck = u.vbox();
        ck.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0x88436BFF, 0x882B3A8F});
        cg.setStroke(u.dp(1), 0x44FFFFFF);
        int wdp = -2;
        switch (model) {
            case 0: {
                cg.setCornerRadius(u.dp(14));
                ck.setPadding(u.dp(12 * k), u.dp(6 * k), u.dp(12 * k), u.dp(6 * k));
                TextClock big = clock("HH:mm", 26 * k, 0xFFFFFFFF, true);
                big.setIncludeFontPadding(false);
                ck.addView(big);
                LinearLayout bt = u.hbox();
                bt.setGravity(Gravity.CENTER_VERTICAL);
                bt.addView(clock("EEEE, d MMM", 10 * k, 0xFFE3E8FF, false), u.lp(0, -2, 1f));
                bt.addView(u.tv(batteryText(), 10 * k, 0xFFE3E8FF, false), u.lpm(-2, -2, 10, 0, 0, 0));
                ck.addView(bt, u.lpm(-1, -2, 0, 2, 0, 0));
                wdp = u.dp(150 * k);
                break;
            }
            case 5: {
                cg.setCornerRadius(u.dp(40));
                ck.setPadding(u.dp(14 * k), u.dp(5 * k), u.dp(14 * k), u.dp(5 * k));
                LinearLayout r = u.hbox();
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(clock("HH:mm", 16 * k, 0xFFFFFFFF, true));
                r.addView(clock("EEE, d MMM", 11 * k, 0xFFE3E8FF, false), u.lpm(-2, -2, 8, 0, 0, 0));
                ck.addView(r);
                break;
            }
            default: {
                cg = new GradientDrawable();
                cg.setColor(0x33000000);
                cg.setCornerRadius(u.dp(16));
                ck.setPadding(u.dp(10 * k), u.dp(6 * k), u.dp(10 * k), u.dp(6 * k));
                ClockView cv = new ClockView(getContext());
                cv.setup(model == 1 ? 1 : model == 2 ? 2 : model == 3 ? 3 : 4, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFC9CEDC, k, android.graphics.Typeface.DEFAULT_BOLD, den, false);
                cv.setLeft(true);
                ck.addView(cv);
                break;
            }
        }
        ck.setBackground(cg);
        ck.setOnClickListener(v -> { host.tick(); host.quick(); });
        ck.setOnLongClickListener(v -> {
            int[] a = new int[2];
            v.getLocationOnScreen(a);
            int[] b = new int[2];
            getLocationOnScreen(b);
            ctxMenu(a[0] - b[0], a[1] - b[1] + v.getHeight() + u.dp(4), new String[]{"Model widget jam…", "Ukuran widget jam…"}, new Runnable[]{this::macClockModelDialog, this::macClockSizeDialog});
            return true;
        });
        boolean left = iconsRight();
        LayoutParams lp = new LayoutParams(wdp, -2, Gravity.TOP | (left ? Gravity.START : Gravity.END));
        lp.setMargins(u.dp(8), u.dp(6), u.dp(8), 0);
        ck.setAlpha(0f);
        ck.setTranslationY(-u.dp(10));
        desk.addView(ck, lp);
        ck.animate().alpha(1f).translationY(0).setStartDelay(400).setDuration(450).start();
    }

    private void macClockModelDialog() {
        String[] nm = new String[MAC_CLK.length];
        for (int i = 0; i < nm.length; i++) nm[i] = I18n.t(MAC_CLK[i]);
        new android.app.AlertDialog.Builder(getContext(), R.style.GameDialog).setTitle(I18n.t("Model widget jam"))
                .setSingleChoiceItems(nm, store.geti("macClkModel", 0), (d, i) -> { store.puti("macClkModel", i); d.dismiss(); buildDesktop(); })
                .setNegativeButton(I18n.t("Batal"), null).show();
    }

    private void macClockSizeDialog() {
        String[] nm = {I18n.t("Kecil"), I18n.t("Sedang"), I18n.t("Besar")};
        new android.app.AlertDialog.Builder(getContext(), R.style.GameDialog).setTitle(I18n.t("Ukuran widget jam"))
                .setSingleChoiceItems(nm, store.geti("macClkSize", 1), (d, i) -> { store.puti("macClkSize", i); d.dismiss(); buildDesktop(); })
                .setNegativeButton(I18n.t("Batal"), null).show();
    }

    private LinearLayout cell(Drawable ic, String label, boolean sel) {
        LinearLayout c = u.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(u.dp(3), u.dp(5), u.dp(3), u.dp(3));
        if (sel) {
            GradientDrawable g = u.rr((u.accent & 0xFFFFFF) | 0x44000000, 8);
            g.setStroke(u.dp(1), (u.accent & 0xFFFFFF) | 0x99000000);
            c.setBackground(g);
        }
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(ic);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF0B0C12, 10));
        roundClip(iv, 10);
        c.addView(iv, new LinearLayout.LayoutParams(u.dp(iconSz()), u.dp(iconSz())));
        if (!labels()) return c;
        TextView t = u.tv(label, lblSp(), 0xFFFFFFFF, false);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(u.dp(2), 0, u.dp(1), 0xCC000000);
        c.addView(t, u.lpm(-1, -2, 0, 3, 0, 0));
        return c;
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

    /** ubin ikon sistem: kotak berwarna dengan simbol */
    private static final String[] ART = {null, "game", "statistik", "fokus", "studio", "album", "pengaturan", "miru", "browser", "berkas", "konsol"};
    private static final android.graphics.Bitmap[] ARTBMP = new android.graphics.Bitmap[11];

    /** ikon gambar bawaan untuk aplikasi sistem; null bila belum ada gambarnya */
    private ImageView artIcon(int page) {
        if (page < 0 || page >= ART.length || ART[page] == null) return null;
        if (ARTBMP[page] == null) {
            try (java.io.InputStream is = getContext().getAssets().open("ico/" + ART[page] + ".png")) {
                ARTBMP[page] = android.graphics.BitmapFactory.decodeStream(is);
            } catch (Exception ignored) { }
        }
        if (ARTBMP[page] == null) return null;
        ImageView iv = new ImageView(getContext());
        iv.setImageBitmap(ARTBMP[page]);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return iv;
    }

    private static android.graphics.Bitmap BRAND;

    /** logo AQXO untuk layar pemuatan; cadangan berupa lencana berlian */
    private View brandLogo() {
        if (BRAND == null) {
            try (java.io.InputStream is = getContext().getAssets().open("brand/logo.png")) {
                BRAND = android.graphics.BitmapFactory.decodeStream(is);
            } catch (Exception ignored) { }
        }
        if (BRAND != null) {
            ImageView iv = new ImageView(getContext());
            iv.setImageBitmap(BRAND);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            return iv;
        }
        TextView t = u.tv("\u25C6", 32, 0xFF05060A, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(u.rr(u.accent, 20));
        return t;
    }

    private View sysTile(int page, float sp) {
        ImageView art = artIcon(page);
        if (art != null) return art;
        TextView g = u.tv(GLYPH[page], sp, 0xFF05060A, true);
        g.setGravity(Gravity.CENTER);
        g.setBackground(u.rr(page == 6 ? 0xFFB0B6C8 : page == 8 ? 0xFF38BDF8 : page == 9 ? 0xFFFB923C : page == 10 ? 0xFF7C5CFF : DeskHost.BADGE[page - 1], 10));
        return g;
    }

    /** ikon kecil Miru: emo/icon.png bila ada; cadangan berupa tile hati */
    private View miruFace() {
        if (FACE == null) {
            try (java.io.InputStream is = getContext().getAssets().open("emo/icon.png")) {
                FACE = android.graphics.BitmapFactory.decodeStream(is);
            } catch (Exception ignored) { }
        }
        if (FACE == null) {
            TextView t = u.tv("\u2665", 20, 0xFF05060A, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(u.rr(0xFFFF7BAC, 10));
            return t;
        }
        ImageView iv = new ImageView(getContext());
        iv.setImageBitmap(FACE);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF2A1638, 10));
        roundClip(iv, 10);
        return iv;
    }

    private View sysIcon(final int page) {
        View g = sysTile(page, 16);
        final String name = page == 6 ? "Pengaturan" : page == 7 ? "Miru" : page == 10 ? "Konsol" : TITLES[page];
        LinearLayout c = u.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(u.dp(3), u.dp(5), u.dp(3), u.dp(3));
        if (selPkg.equals("sys" + page)) {
            GradientDrawable bg = u.rr((u.accent & 0xFFFFFF) | 0x44000000, 8);
            bg.setStroke(u.dp(1), (u.accent & 0xFFFFFF) | 0x99000000);
            c.setBackground(bg);
        }
        c.addView(g, new LinearLayout.LayoutParams(u.dp(iconSz()), u.dp(iconSz())));
        if (labels()) {
        TextView t = u.tv(name, lblSp(), 0xFFFFFFFF, false);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(u.dp(2), 0, u.dp(1), 0xCC000000);
        c.addView(t, u.lpm(-1, -2, 0, 3, 0, 0));
        }
        c.setOnClickListener(v -> { host.tick(); if (page == 6) openSettings(); else if (page == 7) host.miru(); else if (page == 10) host.console(); else open(page); });
        u.press(c);
        return c;
    }

    private View gameIcon(final GameInfo g) {
        LinearLayout c = cell(host.cover(g), g.label, selPkg.equals(g.pkg));
        c.setOnClickListener(v -> { host.tick(); host.launch(g); });
        c.setOnLongClickListener(v -> { selPkg = g.pkg; host.gameMenu(g); return true; });
        u.press(c);
        return c;
    }

    private void setStyle(int s) {
        store.puti("osStyle", s);
        host.rebuild();
    }

    private void styleMenu() {
        String[] names = {(style == 0 ? "✓  " : "     ") + "Gaya " + STYLES[0], (style == 1 ? "✓  " : "     ") + "Gaya " + STYLES[1]};
        Runnable[] acts = {() -> setStyle(0), () -> setStyle(1)};
        ctxMenu(u.dp(60) + leftW, u.dp(30) + topH, names, acts);
    }

    // ---------------------------------------------------------------- menu klik kanan

    private void ctxMenu(int x, int y, String[] labels, final Runnable[] acts) {
        stopQsRx();
        overlay.removeAllViews();
        overlay.setVisibility(VISIBLE);
        startOpen = false;
        View scrim = new View(getContext());
        scrim.setOnClickListener(v -> closeOverlay());
        overlay.addView(scrim, new LayoutParams(-1, -1));
        LinearLayout m = u.vbox();
        m.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
        GradientDrawable g = u.rr(style == CLS ? 0xFFC0C0C0 : style == CHR ? 0xF21F222B : 0xF2101218, style == CLS ? 0 : 12);
        g.setStroke(u.dp(1), style == CLS ? 0xFF000000 : 0x33FFFFFF);
        m.setBackground(g);
        m.setElevation(u.dp(10));
        int tc = style == CLS ? 0xFF000000 : u.text;
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            TextView t = u.tv(labels[i], 13, tc, false);
            t.setPadding(u.dp(14), u.dp(9), u.dp(24), u.dp(9));
            t.setOnClickListener(v -> { closeOverlay(); host.tick(); acts[k].run(); });
            u.press(t);
            m.addView(t);
        }
        LayoutParams lp = new LayoutParams(-2, -2);
        lp.leftMargin = x;
        lp.topMargin = y;
        overlay.addView(m, lp);
        m.setAlpha(0f);
        m.setScaleX(0.94f);
        m.setScaleY(0.94f);
        m.setPivotX(0);
        m.setPivotY(0);
        m.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(EASE).withLayer().start();
    }

    private void menuAt(View anchor, String[] labels, Runnable[] acts) {
        int[] a = new int[2];
        anchor.getLocationInWindow(a);
        int[] b = new int[2];
        overlay.getLocationInWindow(b);
        ctxMenu(a[0] - b[0], a[1] - b[1] + anchor.getHeight() + u.dp(2), labels, acts);
    }

    private void closeOverlay() {
        stopQsRx();
        overlay.removeAllViews();
        overlay.setVisibility(GONE);
        startOpen = false;
    }

    // ---------------------------------------------------------------- layar boot

    private static boolean BOOTING;
    private static long bootStart;

    /** true selama layar pemuatan desktop tampil (dipakai agar Miru tidak muncul di tengah loading) */
    static boolean isBooting() {
        return BOOTING && System.currentTimeMillis() - bootStart < 25000;
    }

    /** dipanggil Activity saat video intro selesai (atau tidak ada), agar boot mulai sesudahnya */
    static void bootReady() {
        READY = true;
        if (CUR != null && CUR.pendingBoot != null) {
            Runnable r = CUR.pendingBoot;
            CUR.pendingBoot = null;
            r.run();
        }
    }

    /** foto profil bila ada, kalau tidak huruf awal nama; ketuk membuka pengaturan akun */
    private View avatar(int dp, float sp, boolean tapOpens) {
        FrameLayout f = new FrameLayout(getContext());
        java.io.File af = store.img("avatar.png");
        android.graphics.Bitmap bm = null;
        if (af.exists()) { try { bm = BitmapFactory.decodeFile(af.getPath()); } catch (Exception ignored) { } }
        if (bm != null) {
            ImageView iv = new ImageView(getContext());
            iv.setImageBitmap(bm);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            roundClip(iv, dp / 2f);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            int ac = u.accent;
            double lum = (0.299 * ((ac >> 16) & 255) + 0.587 * ((ac >> 8) & 255) + 0.114 * (ac & 255)) / 255.0;
            String nm = who();
            TextView t = u.tv(new String(Character.toChars(nm.codePointAt(0))).toUpperCase(), sp, lum > 0.6 ? 0xFF05060A : 0xFFFFFFFF, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(u.rr(ac, dp / 2f));
            f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        }
        if (tapOpens) {
            f.setOnClickListener(v -> { host.tick(); closeOverlay(); wsCat = 4; openSettings(); });
            u.press(f);
        }
        return f;
    }

    private String who() {
        String n = NameGate.get(store);
        return n.isEmpty() ? "Pemain" : n;
    }

    /** bilah dan dock disembunyikan selama loading, lalu meluncur masuk setelah selesai */
    private void hideChrome() {
        for (View v : chrome) { v.setVisibility(INVISIBLE); v.setAlpha(0f); }
    }

    private void revealChrome() {
        int i = 0;
        for (final View v : chrome) {
            v.setVisibility(VISIBLE);
            boolean top = v == topBarV;
            boolean side = style == UBU && "side".equals(v.getTag());
            v.setTranslationY(side ? 0 : (top ? -1 : 1) * Math.max(v.getHeight(), u.dp(40)));
            v.setTranslationX(side ? -Math.max(v.getWidth(), u.dp(40)) : 0);
            v.animate().alpha(1f).translationX(0).translationY(0).setStartDelay(120L * i).setDuration(520)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
            i++;
        }
    }

    private void boot() {
        BOOTING = true;
        bootStart = System.currentTimeMillis();
        closeOverlay();
        if (bootLayer != null && bootLayer.getParent() != null) removeView(bootLayer);
        hideChrome();
        bootLayer = new FrameLayout(getContext());
        final boolean light = style == CHR;
        bootLayer.setBackgroundColor(light ? 0xFFF4F6FA : 0xFF05060C);
        bootLayer.setClickable(true);
        final FrameLayout bl = bootLayer;
        final int fg = light ? 0xFF202124 : 0xFFFFFFFF;
        if (!light) {
            View au = new AuroraView(getContext(), 0xFF05060C, u.accent, 0xFF3A7BFF);
            au.setAlpha(0.75f);
            bl.addView(au, new LayoutParams(-1, -1));
            try {
                ParticleView pv = new ParticleView(getContext());
                pv.setColor(u.accent);
                if (store.getb("bootGrid", false)) try (java.io.InputStream ti = getContext().getAssets().open("tex/dots.png")) {
                    pv.setTexture(BitmapFactory.decodeStream(ti));
                } catch (Exception ignored) { }
                bl.addView(pv, new LayoutParams(-1, -1));
            } catch (Exception ignored) { }
        }
        final LinearLayout col = u.vbox();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout logoBox = new FrameLayout(getContext());
        final View ring = new View(getContext());
        GradientDrawable rg = new GradientDrawable();
        rg.setShape(GradientDrawable.OVAL);
        rg.setColor(0x00000000);
        rg.setStroke(u.dp(2), u.accent);
        ring.setBackground(rg);
        logoBox.addView(ring, new FrameLayout.LayoutParams(u.dp(88), u.dp(88), Gravity.CENTER));
        final View logo = brandLogo();
        logo.setElevation(u.dp(10));
        logoBox.addView(logo, new FrameLayout.LayoutParams(u.dp(60), u.dp(60), Gravity.CENTER));
        col.addView(logoBox, new LinearLayout.LayoutParams(u.dp(130), u.dp(130)));
        final TextView name = u.tv("AQXO", 22, fg, true);
        name.setLetterSpacing(0.9f);
        col.addView(name, u.lpm(-2, -2, 0, 2, 0, 16));
        final FrameLayout track = new FrameLayout(getContext());
        track.setBackground(u.rr(light ? 0x22000000 : 0x26FFFFFF, 3));
        final View fill = new View(getContext());
        fill.setBackground(u.rr(u.accent, 3));
        fill.setPivotX(0f);
        fill.setScaleX(0f);
        track.addView(fill, new FrameLayout.LayoutParams(-1, -1));
        col.addView(track, new LinearLayout.LayoutParams(u.dp(190), u.dp(5)));
        final TextView msg = u.tv("Memuat sistem\u2026", 11, light ? 0xFF5F6368 : 0xFF9AA3B8, false);
        col.addView(msg, u.lpm(-2, -2, 0, 12, 0, 0));
        TextView credit = u.tv("AQXO by RYN23", 10, light ? 0xFF9AA0A6 : 0xFF6B7385, false);
        credit.setLetterSpacing(0.2f);
        bootLayer.addView(credit, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        ((FrameLayout.LayoutParams) credit.getLayoutParams()).bottomMargin = u.dp(14);
        final TextView hello = u.tv("Selamat datang,", 13, light ? 0xFF5F6368 : 0xFF9AA3B8, false);
        hello.setAlpha(0f);
        final TextView who = u.tv("", 26, fg, true);
        who.setLetterSpacing(0.04f);
        LinearLayout greet = u.vbox();
        greet.setGravity(Gravity.CENTER_HORIZONTAL);
        hello.setGravity(Gravity.CENTER);
        who.setGravity(Gravity.CENTER);
        greet.addView(hello, new LinearLayout.LayoutParams(-1, -2));
        greet.addView(who, u.lpm(-1, -2, 0, 2, 0, 0));
        bl.addView(col, new LayoutParams(-2, -2, Gravity.CENTER));
        bl.addView(greet, new LayoutParams(u.dp(320), -2, Gravity.CENTER));
        addView(bl, new LayoutParams(-1, -1));
        col.setAlpha(0f);
        CUR = this;
        Runnable go = () -> {
            final android.os.Handler h = new android.os.Handler();
            col.animate().alpha(1f).setDuration(450).start();
            logo.setScaleX(0.5f);
            logo.setScaleY(0.5f);
            logo.animate().scaleX(1f).scaleY(1f).setDuration(650).setInterpolator(new OvershootInterpolator(2.2f)).start();
            android.animation.ValueAnimator lt = android.animation.ValueAnimator.ofFloat(0.9f, 0.35f);
            lt.setDuration(1400);
            lt.setInterpolator(new android.view.animation.DecelerateInterpolator());
            lt.addUpdateListener(a -> name.setLetterSpacing((float) a.getAnimatedValue()));
            lt.start();
            android.animation.ValueAnimator pulse = android.animation.ValueAnimator.ofFloat(0f, 1f);
            pulse.setDuration(1300);
            pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulse.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                ring.setScaleX(0.85f + 0.55f * f);
                ring.setScaleY(0.85f + 0.55f * f);
                ring.setAlpha(0.9f * (1f - f));
            });
            pulse.start();
            final String[] steps = {"Memuat sistem\u2026", "Memindai game\u2026", "Menyiapkan desktop\u2026"};
            android.animation.ValueAnimator pr = android.animation.ValueAnimator.ofFloat(0f, 1f);
            pr.setDuration(2500);
            pr.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            final int[] last = {-1};
            pr.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                fill.setScaleX(f);
                int k = f < 0.35f ? 0 : f < 0.7f ? 1 : 2;
                if (k != last[0]) { last[0] = k; msg.setText(steps[k]); }
            });
            pr.start();
            h.postDelayed(() -> {
                track.animate().alpha(0f).setDuration(220).start();
                msg.animate().alpha(0f).setDuration(220).start();
                hello.animate().alpha(1f).setDuration(350).start();
                final String nm = who();
                for (int i = 1; i <= nm.length(); i++) {
                    final int k = i;
                    h.postDelayed(() -> who.setText(nm.substring(0, k)), 60L * i);
                }
                // nama menggantikan tulisan AQXO di bawah logo
                name.animate().alpha(0f).setDuration(250).start();
                col.animate().translationY(-u.dp(46)).setDuration(450).start();
                greet.setTranslationY(u.dp(62));
            }, 2700);
            h.postDelayed(() -> {
                animateDesk = true;
                deskDelay = 250;
                buildDesktop();
                pulse.cancel();
                bl.animate().alpha(0f).setDuration(520).withEndAction(() -> removeView(bl)).start();
                revealChrome();
                h.postDelayed(() -> BOOTING = false, 900);
            }, 3900);
        };
        if (READY) go.run();
        else pendingBoot = go;
    }

    // ---------------------------------------------------------------- bilah, dock, panel (per gaya)

    private void addChrome(View v, LayoutParams lp) {
        chrome.add(v);
        addView(v, lp);
        applyBarAlpha();
    }

    private LayoutParams gp(int w, int h, int gravity) {
        LayoutParams lp = new LayoutParams(w, h);
        lp.gravity = gravity;
        return lp;
    }

    private void buildChrome() {
        switch (style) {
            case MAC: macTop(); macDock(); break;
            case UBU: ubuTop(); ubuSide(); break;
            case CHR: chrShelf(); break;
            case CLS: clsBar(); break;
            default: winBar(); break;
        }
        buildChromeContent();
    }

    private void buildChromeContent() {
        switch (style) {
            case MAC: macTopContent(); macDockContent(); break;
            case UBU: ubuTopContent(); ubuSideContent(); break;
            case CHR: chrContent(); break;
            case CLS: clsTasks(); break;
            default: winTasks(); break;
        }
    }

    private void refreshTasks() {
        buildChromeContent();
        for (Win w : wins) {
            if (style == CLS || w.frame == null) continue;
            android.graphics.drawable.Drawable bg = w.frame.getBackground();
            boolean on = w == focused && !w.min;
            if (bg instanceof GradientDrawable) {
                if (style == WIN) ((GradientDrawable) bg).setStroke(0, 0);
                else if (style == MAC) ((GradientDrawable) bg).setStroke(u.dp(1), on ? 0x66FFFFFF : 0x33FFFFFF);
                else ((GradientDrawable) bg).setStroke(u.dp(on ? 2 : 1), on ? u.accent : 0x44FFFFFF);
            }
            w.frame.setElevation(u.dp(on ? (style == MAC ? 28 : 16) : 6));
        }
        updateBar();
    }

    private void chromeFront() {
        for (View v : chrome) v.bringToFront();
        overlay.bringToFront();
        if (bootLayer != null && bootLayer.getParent() == this) bootLayer.bringToFront();
        if (ptr != null) ptr.bringToFront();
    }

    private String batteryText() {
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi == null) return "";
        int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
        return lv < 0 ? "" : (lv * 100 / Math.max(1, sc)) + "%" + (chg ? " ⚡" : "");
    }

    private TextClock clock(String fmt, float sp, int color, boolean bold) {
        TextClock tc = new TextClock(getContext());
        tc.setFormat24Hour(fmt);
        tc.setFormat12Hour(fmt);
        tc.setTextSize(sp);
        tc.setSingleLine(true);
        tc.setTextColor(color);
        if (bold) tc.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return tc;
    }

    /** item yang disematkan di dock: halaman sistem lalu beberapa game terbaru */
    private List<Object> pinned(int games) {
        List<Object> l = new ArrayList<>();
        for (int p : style == MAC ? new int[]{1, 2, 3, 5} : new int[]{1, 2, 3, 5, 4}) l.add(p);
        List<GameInfo> g = new ArrayList<>(host.games());
        Collections.sort(g, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        for (int i = 0; i < Math.min(games, g.size()); i++) l.add(g.get(i));
        return l;
    }

    private boolean running(Object it) {
        return it instanceof Integer && find((Integer) it) != null;
    }

    private View dockIcon(Object it, int sizeDp) {
        View v;
        if (it instanceof Integer) {
            v = sysTile((Integer) it, sizeDp * 0.45f);
        } else {
            ImageView iv = new ImageView(getContext());
            iv.setImageDrawable(host.cover((GameInfo) it));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(u.rr(0xFF0B0C12, 10));
            roundClip(iv, style == CLS ? 0 : 10);
            v = iv;
        }
        return v;
    }

    private void activate(Object it) {
        host.tick();
        if (it instanceof Integer) {
            Win w = find((Integer) it);
            if (w != null && !w.min && w == focused) minimize(w);
            else open((Integer) it);
        } else {
            host.launch((GameInfo) it);
        }
    }

    // ---- Windows (gaya terbaru): bilah tugas penuh, ikon di tengah, menu Start melayang di tengah
    private void winBar() {
        ensureTempLoop();
        FrameLayout bar = new FrameLayout(getContext());
        bar.setBackgroundColor(0xF0131620);
        View line = new View(getContext());
        line.setBackgroundColor(0x24FFFFFF);
        bar.addView(line, new FrameLayout.LayoutParams(-1, 1, Gravity.TOP));

        FrameLayout left = new FrameLayout(getContext());
        left.addView(new GIcon(getContext(), 6, u.accent), new FrameLayout.LayoutParams(u.dp(22), u.dp(22), Gravity.CENTER));
        left.setOnClickListener(v -> { host.tick(); winWidgets(); });
        u.press(left);
        bar.addView(left, new FrameLayout.LayoutParams(u.dp(40), -1, Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout mid = u.hbox();
        mid.setGravity(Gravity.CENTER);
        ImageView start = new ImageView(getContext());
        start.setScaleType(ImageView.ScaleType.FIT_CENTER);
        start.setPadding(u.dp(5), u.dp(4), u.dp(5), u.dp(4));
        try (java.io.InputStream is = getContext().getAssets().open("aqxo_start.png")) {
            start.setImageBitmap(android.graphics.BitmapFactory.decodeStream(is));
        } catch (Exception e) { start.setImageDrawable(null); }
        start.setOnClickListener(v -> { host.tick(); if (startOpen) closeOverlay(); else winStart(); });
        u.press(start);
        mid.addView(start, u.lpm(u.dp(38), u.dp(32), 0, 0, 4, 0));
        FrameLayout search = new FrameLayout(getContext());
        search.setBackground(u.rr(0x22FFFFFF, 16));
        TextView st = u.tv("\u2315   Cari", 12, u.muted, false);
        st.setGravity(Gravity.CENTER_VERTICAL);
        search.addView(st, new FrameLayout.LayoutParams(-2, -1, Gravity.START | Gravity.CENTER_VERTICAL));
        search.addView(new GIcon(getContext(), 25, 0xFFFFB02E), new FrameLayout.LayoutParams(u.dp(18), u.dp(18), Gravity.END | Gravity.CENTER_VERTICAL));
        search.setPadding(u.dp(12), 0, u.dp(10), 0);
        search.setOnClickListener(v -> { host.tick(); toggleStart(); });
        u.press(search);
        mid.addView(search, u.lpm(u.dp(132), u.dp(28), 0, 0, 6, 0));
        tasks = u.hbox();
        tasks.setGravity(Gravity.CENTER_VERTICAL);
        mid.addView(tasks);
        bar.addView(mid, new FrameLayout.LayoutParams(-2, -1, Gravity.CENTER));

        LinearLayout right = u.hbox();
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.addView(trayGi(21, 16, 16, this::winHidden), new LinearLayout.LayoutParams(u.dp(28), -1));
        LinearLayout sys = u.hbox();
        sys.setGravity(Gravity.CENTER_VERTICAL);
        sys.setPadding(u.dp(6), 0, u.dp(6), 0);
        sys.addView(new GIcon(getContext(), 22, u.text), u.lpm(u.dp(14), u.dp(14), 0, 0, 8, 0));
        sys.addView(new GIcon(getContext(), 10, u.text), u.lpm(u.dp(16), u.dp(16), 0, 0, 8, 0));
        sys.addView(new GIcon(getContext(), 23, u.text), u.lpm(u.dp(22), u.dp(16), 0, 0, 0, 0));
        sys.setOnClickListener(v -> { host.tick(); winQuick(); });
        u.press(sys);
        right.addView(sys, u.lpm(-2, -1, 0, 0, 2, 0));
        LinearLayout clk = u.vbox();
        clk.setGravity(Gravity.END);
        clk.setPadding(u.dp(8), 0, u.dp(6), 0);
        clk.setMinimumWidth(u.dp(76));
        clk.addView(clock("HH:mm", 11, u.text, false));
        clk.addView(clock("dd-MM-yyyy", 10, u.text, false));
        clk.setOnClickListener(v -> { host.tick(); winCalendar(); });
        u.press(clk);
        right.addView(clk, new LinearLayout.LayoutParams(-2, -1));
        right.addView(trayGi(24, 16, 16, this::winCalendar), new LinearLayout.LayoutParams(u.dp(32), -1));
        View sd = new View(getContext());
        sd.setBackgroundColor(0x22FFFFFF);
        sd.setOnClickListener(v -> { host.tick(); minimizeAll(); });
        right.addView(sd, new LinearLayout.LayoutParams(u.dp(6), -1));
        bar.addView(right, new FrameLayout.LayoutParams(-2, -1, Gravity.END | Gravity.CENTER_VERTICAL));
        bar.setOnLongClickListener(v -> {
            int[] bl = new int[2]; v.getLocationOnScreen(bl);
            winMenuAt(bl[0] + u.dp(180), bl[1], new String[]{"Tambah ke bilah…", "Atur ulang bilah"}, new Runnable[]{() -> winPicker(false), () -> { store.puts("winTaskList", DEF_BAR); winTasks(); }}, true);
            return true;
        });
        winBarView = bar;
        addChrome(bar, gp(-1, u.dp(36), Gravity.BOTTOM));
        buildBarHandle();
    }

    // ---- bilah tugas turun saat ada jendela layar penuh; tarik/ketuk pegangan di bawah untuk memunculkannya
    private View winBarView, barHandle;
    private boolean barPeek, barDown;
    private final Runnable peekOff = () -> { barPeek = false; updateBar(); };

    /** jendela layar penuh harus berada di dalam batas winLayer agar sentuhannya sampai; saat penuh, winLayer memenuhi area */
    private void layoutWinLayer() {
        if (anyMaxVisible()) setMargins(winLayer, 0, 0, 0, 0);
        else setMargins(winLayer, leftW + u.dp(4), topH + u.dp(4), u.dp(4), botH + u.dp(4));
    }

    private boolean anyMaxVisible() {
        if (style != WIN && style != MAC) return false;
        for (Win w : wins) if (w.max && !w.min) return true;
        return false;
    }

    private void buildBarHandle() {
        FrameLayout hit = new FrameLayout(getContext());
        View pill = new View(getContext());
        pill.setBackground(u.rr(0x99FFFFFF, 3));
        hit.addView(pill, new FrameLayout.LayoutParams(u.dp(64), u.dp(4), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));
        ((FrameLayout.LayoutParams) pill.getLayoutParams()).bottomMargin = u.dp(4);
        final float[] y0 = {0};
        final boolean[] fired = {false};
        hit.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: y0[0] = e.getRawY(); fired[0] = false; return true;
                case MotionEvent.ACTION_MOVE:
                    if (!fired[0] && y0[0] - e.getRawY() > u.dp(8)) { fired[0] = true; peekBar(); }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!fired[0] && Math.abs(y0[0] - e.getRawY()) < u.dp(8)) peekBar();
                    return true;
                default: return true;
            }
        });
        hit.setVisibility(GONE);
        barHandle = hit;
        LayoutParams lp = new LayoutParams(u.dp(180), u.dp(22), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = insB;
        addView(hit, lp);
    }

    /** Mac: layar penuh menyembunyikan menu bar dan dock; ketuk pegangan di bawah untuk memunculkannya sebentar */
    private void macBars() {
        if (dockRow == null || topBarV == null) return;
        boolean fs = anyMaxVisible();
        if (!fs) { barPeek = false; removeCallbacks(peekOff); }
        boolean hide = fs && !barPeek;
        topBarV.animate().translationY(hide ? -(topH + insT + u.dp(6)) : 0f).setDuration(220).setInterpolator(EASE).start();
        dockRow.animate().translationY(hide ? u.dp(90) + insB : 0f).setDuration(220).setInterpolator(EASE).start();
        if (barHandle == null) buildBarHandle();
        barHandle.setVisibility(hide ? VISIBLE : GONE);
        LayoutParams hl = (LayoutParams) barHandle.getLayoutParams();
        if (hl.bottomMargin != insB) { hl.bottomMargin = insB; barHandle.setLayoutParams(hl); }
        barHandle.bringToFront();
        refitMax();
    }

    private void peekBar() {
        host.tick();
        barPeek = true;
        removeCallbacks(peekOff);
        postDelayed(peekOff, 6000);
        updateBar();
    }

    // ---- penunjuk mouse dan tanda klik (opsional, diatur di Pengaturan)
    private final class PointerLayer extends View {
        float cx, cy;
        boolean show;
        View hotView;
        final android.graphics.RectF hot = new android.graphics.RectF();
        boolean hotOn;
        final java.util.ArrayList<long[]> rip = new java.util.ArrayList<>();
        final android.graphics.Paint pa = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        PointerLayer(Context c) { super(c); setWillNotDraw(false); }
        @Override public boolean onTouchEvent(MotionEvent e) { return false; }
        @Override public boolean dispatchTouchEvent(MotionEvent e) { return false; }
        void ripple(float x, float y) {
            rip.add(new long[]{(long) x, (long) y, android.os.SystemClock.uptimeMillis()});
            postInvalidateOnAnimation();
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            long now = android.os.SystemClock.uptimeMillis();
            boolean booting = bootLayer != null && bootLayer.getParent() == DesktopV3.this;
            hotOn = false;
            if (!booting && show && hotView != null && hotView.isAttachedToWindow() && hotView.isShown()) {
                int[] a = new int[2], b = new int[2];
                hotView.getLocationInWindow(a);
                getLocationInWindow(b);
                float l = a[0] - b[0], t = a[1] - b[1];
                android.graphics.Rect vis = new android.graphics.Rect();
                hotView.getGlobalVisibleRect(vis);
                int[] sc = new int[2];
                getLocationOnScreen(sc);
                hot.set(vis.left - sc[0], vis.top - sc[1], vis.right - sc[0], vis.bottom - sc[1]);
                hotOn = vis.width() > 0 && vis.height() > 0 && hot.contains(cx, cy);
                updateHot();
                postInvalidateOnAnimation();
            }
            for (int i = rip.size() - 1; i >= 0; i--) {
                long[] r = rip.get(i);
                float t = (now - r[2]) / 480f;
                if (t >= 1f) { rip.remove(i); continue; }
                float rad = u.dp(8) + u.dp(26) * t;
                int a = (int) (200 * (1f - t));
                pa.setStyle(android.graphics.Paint.Style.FILL);
                pa.setColor((a / 3 << 24) | (u.accent & 0xFFFFFF));
                cv.drawCircle((float) r[0], (float) r[1], rad, pa);
                pa.setStyle(android.graphics.Paint.Style.STROKE);
                pa.setStrokeWidth(u.dp(2));
                pa.setColor((a << 24) | (u.accent & 0xFFFFFF));
                cv.drawCircle((float) r[0], (float) r[1], rad, pa);
            }
            if (!rip.isEmpty()) postInvalidateOnAnimation();
            if (hotOn && store.getb("ptrCursor", false)) {
                pa.setStyle(android.graphics.Paint.Style.FILL);
                pa.setColor(0x26FFFFFF);
                cv.drawRoundRect(hot, u.dp(8), u.dp(8), pa);
                pa.setStyle(android.graphics.Paint.Style.STROKE);
                pa.setStrokeWidth(u.dp(2));
                pa.setColor(0xDDFFFFFF);
                cv.drawRoundRect(hot, u.dp(8), u.dp(8), pa);
            }
            if (show && !booting && store.getb("ptrCursor", false)) {
                float k = u.dp(1);
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(cx, cy);
                p.lineTo(cx, cy + 18 * k);
                p.lineTo(cx + 4.6f * k, cy + 14 * k);
                p.lineTo(cx + 7.6f * k, cy + 21 * k);
                p.lineTo(cx + 10.2f * k, cy + 19.8f * k);
                p.lineTo(cx + 7.2f * k, cy + 13 * k);
                p.lineTo(cx + 13 * k, cy + 13 * k);
                p.close();
                pa.setStyle(android.graphics.Paint.Style.FILL);
                pa.setColor(0xFFFFFFFF);
                cv.drawPath(p, pa);
                pa.setStyle(android.graphics.Paint.Style.STROKE);
                pa.setStrokeWidth(Math.max(1.5f, 1.3f * k));
                pa.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                pa.setColor(0xFF000000);
                cv.drawPath(p, pa);
            }
        }
    }

    private PointerLayer ptr;
    private float deskRx, deskRy;

    private PointerLayer ptr() {
        if (ptr == null) { ptr = new PointerLayer(getContext()); addView(ptr, new LayoutParams(-1, -1)); }
        else if (indexOfChild(ptr) != getChildCount() - 1) ptr.bringToFront();
        return ptr;
    }

    private void ptrMove(MotionEvent e, boolean hide) {
        boolean on = store.getb("ptrCursor", false);
        setPointerIcon(on ? android.view.PointerIcon.getSystemIcon(getContext(), android.view.PointerIcon.TYPE_NULL) : null);
        if (!on) { if (ptr != null && ptr.show) { ptr.show = false; ptr.invalidate(); } return; }
        PointerLayer p = ptr();
        p.show = true;
        vx = e.getX(); vy = e.getY();
        p.cx = vx; p.cy = vy;
        updateHot();
        p.invalidate();
    }

    // ---- sorot item yang ditunjuk kursor
    private boolean hotBlocked;
    private long hotT;

    private void updateHot() {
        if (ptr == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - hotT < 40) return;
        hotT = now;
        hotBlocked = false;
        ptr.hotView = hotHit(this, ptr.cx, ptr.cy);
        ptr.invalidate();
    }

    /** cari tombol di bawah kursor memakai posisi layar yang sebenarnya (sudah termasuk skala, geser, dan potongan induk) */
    private View hotHit(ViewGroup g, float x, float y) {
        int[] sc = new int[2];
        getLocationOnScreen(sc);
        return hotHitS(g, Math.round(x + sc[0]), Math.round(y + sc[1]), new android.graphics.Rect(), false);
    }

    private View hotHitS(ViewGroup g, int sx, int sy, android.graphics.Rect r, boolean clk) {
        for (int i = g.getChildCount() - 1; i >= 0; i--) {
            View c = g.getChildAt(i);
            if (c == ptr || c.getVisibility() != VISIBLE || c.getAlpha() < 0.05f) continue;
            if (!c.getGlobalVisibleRect(r) || !r.contains(sx, sy)) continue;
            if (c instanceof ViewGroup) {
                View h = hotHitS((ViewGroup) c, sx, sy, r, clk || c.isClickable() || c.isLongClickable());
                if (h != null || hotBlocked) return h;
                c.getGlobalVisibleRect(r);
                // jendela (atau panel berlatar) yang menutupi titik ini: isi di bawahnya tidak boleh disorot
                if (!clk && !(c.isClickable() || c.isLongClickable()) && (c instanceof WinFrame || c.getBackground() != null)) { hotBlocked = true; return null; }
            }
            if (c.isClickable() || c.isLongClickable()) {
                boolean big = r.width() > getWidth() * 0.6f || r.height() > getHeight() * 0.6f
                        || (long) r.width() * r.height() > (long) getWidth() * getHeight() * 0.3f;
                if (big || c instanceof EditText) { hotBlocked = true; return null; }
                return c;
            }
        }
        return null;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (e.isFromSource(android.view.InputDevice.SOURCE_MOUSE)) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_HOVER_MOVE || a == MotionEvent.ACTION_HOVER_ENTER) ptrMove(e, false);
            else if (a == MotionEvent.ACTION_HOVER_EXIT) ptrMove(e, true);
        }
        return super.dispatchGenericMotionEvent(e);
    }

    // ---- mode kursor: layar sentuh jadi touchpad (geser = gerakkan kursor, ketuk = klik, tahan lalu geser = seret)
    private float vx = -1, vy = -1, vlx, vly, vTrav, sx, sy;
    private long vDownT, sDown;
    private boolean vHold;
    private Runnable holdRun;
    private final Runnable ptrPoll = new Runnable() {
        @Override public void run() {
            if (!isAttachedToWindow()) return;
            boolean on = store.getb("ptrCursor", false);
            if (on) {
                if (vx < 0 && getWidth() > 0) { vx = getWidth() / 2f; vy = getHeight() / 2f; }
                PointerLayer p = ptr();
                if (!p.show) { p.cx = vx; p.cy = vy; p.show = true; p.invalidate(); }
                if (getPointerIcon() == null) setPointerIcon(android.view.PointerIcon.getSystemIcon(getContext(), android.view.PointerIcon.TYPE_NULL));
            } else if (ptr != null && ptr.show) {
                ptr.show = false; ptr.invalidate();
                setPointerIcon(null);
            }
            postDelayed(this, 600);
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(ptrPoll);
        post(ptrPoll);
    }

    private void synth(int action) { synth(action, vx, vy); }

    private void synth(int action, float x, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) sDown = t;
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        MotionEvent m = MotionEvent.obtain(sDown, t, action, x + loc[0], y + loc[1], 0);
        m.setLocation(x, y);
        m.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        dispatchPlain(m);
        m.recycle();
    }

    /** klik kanan = tahan lama di titik kursor, supaya menu muncul di situ */
    private void rightClick(final float x, final float y) {
        vx = x; vy = y;
        synth(MotionEvent.ACTION_DOWN, x, y);
        postDelayed(() -> synth(MotionEvent.ACTION_UP, x, y), 750);
        if (store.getb("ptrClick", false)) ptr().ripple(x, y);
    }

    private boolean vTwo, vScrollOn, vIgnore, vRightMouse;
    private long vTwoT;
    private float ax0, ay0, avx, avy;

    private void avg(MotionEvent e) {
        float sx0 = 0, sy0 = 0;
        int n = e.getPointerCount();
        for (int i = 0; i < n; i++) { sx0 += e.getX(i); sy0 += e.getY(i); }
        avx = sx0 / n; avy = sy0 / n;
    }

    private boolean virtualTouch(MotionEvent e) {
        int a = e.getActionMasked();
        PointerLayer p = ptr();
        p.show = true;
        if (vx < 0) { vx = getWidth() / 2f; vy = getHeight() / 2f; }
        switch (a) {
            case MotionEvent.ACTION_DOWN:
                vlx = e.getX(); vly = e.getY(); vTrav = 0; vHold = false; vDownT = e.getEventTime();
                vTwo = false; vScrollOn = false; vIgnore = false;
                removeCallbacks(holdRun);
                holdRun = () -> { if (vTrav < u.dp(8) && !vTwo) { vHold = true; synth(MotionEvent.ACTION_DOWN); } };
                postDelayed(holdRun, 450);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2 && !vTwo) {
                    removeCallbacks(holdRun);
                    if (vHold) { synth(MotionEvent.ACTION_UP); vHold = false; }
                    vTwo = true; vScrollOn = false; vIgnore = true; vTwoT = e.getEventTime();
                    avg(e);
                    ax0 = avx; ay0 = avy;
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                if (vTwo) {
                    avg(e);
                    float dx = avx - ax0, dy = avy - ay0;
                    if (!vScrollOn && Math.abs(dx) + Math.abs(dy) > u.dp(10)) { vScrollOn = true; synth(MotionEvent.ACTION_DOWN, vx, vy); }
                    if (vScrollOn) synth(MotionEvent.ACTION_MOVE, vx + dx, vy + dy);
                    break;
                }
                if (vIgnore) break;
                float dx = (e.getX() - vlx) * 1.8f, dy = (e.getY() - vly) * 1.8f;
                vTrav += Math.abs(e.getX() - vlx) + Math.abs(e.getY() - vly);
                vlx = e.getX(); vly = e.getY();
                vx = Math.max(0, Math.min(getWidth() - 1, vx + dx));
                vy = Math.max(0, Math.min(getHeight() - 1, vy + dy));
                p.cx = vx; p.cy = vy; updateHot(); p.invalidate();
                if (vHold) synth(MotionEvent.ACTION_MOVE);
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (vTwo) {
                    if (vScrollOn) synth(MotionEvent.ACTION_UP, vx + (avx - ax0), vy + (avy - ay0));
                    else if (e.getEventTime() - vTwoT < 350) rightClick(vx, vy);
                    vTwo = false; vScrollOn = false;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(holdRun);
                if (vTwo) {
                    if (vScrollOn) synth(MotionEvent.ACTION_UP, vx + (avx - ax0), vy + (avy - ay0));
                    vTwo = false; vScrollOn = false;
                } else if (vHold) synth(MotionEvent.ACTION_UP);
                else if (!vIgnore && a == MotionEvent.ACTION_UP && vTrav < u.dp(8) && e.getEventTime() - vDownT < 450) {
                    synth(MotionEvent.ACTION_DOWN);
                    synth(MotionEvent.ACTION_UP);
                    if (store.getb("ptrClick", false)) p.ripple(vx, vy);
                }
                vHold = false;
                break;
            default:
                break;
        }
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (store.getb("ptrCursor", false) && e.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)
                && e.getToolType(0) != MotionEvent.TOOL_TYPE_MOUSE) return virtualTouch(e);
        if (e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) {
            ptrMove(e, false);
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && (e.getButtonState() & MotionEvent.BUTTON_SECONDARY) != 0) {
                vRightMouse = true;
                rightClick(e.getX(), e.getY());
                return true;
            }
            if (vRightMouse) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) vRightMouse = false;
                return true;
            }
        }
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && store.getb("ptrClick", false)) ptr().ripple(e.getX(), e.getY());
        return dispatchPlain(e);
    }

    private boolean dispatchPlain(MotionEvent e) {
        if (barPeek && e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            removeCallbacks(peekOff);
            postDelayed(peekOff, 6000);
        }
        return super.dispatchTouchEvent(e);
    }

    private void updateBar() {
        layoutWinLayer();
        if (style == MAC) { macBars(); return; }
        if (winBarView == null) return;
        boolean fs = anyMaxVisible();
        if (!fs) { barPeek = false; removeCallbacks(peekOff); }
        boolean hide = fs && !barPeek;
        if (hide != barDown || fs) {
            barDown = hide;
            winBarView.animate().translationY(hide ? u.dp(40) + insB : 0f).setDuration(220)
                    .setInterpolator(EASE).start();
        }
        if (barHandle != null) {
            barHandle.setVisibility(hide ? VISIBLE : GONE);
            LayoutParams hl = (LayoutParams) barHandle.getLayoutParams();
            if (hl.bottomMargin != insB) { hl.bottomMargin = insB; barHandle.setLayoutParams(hl); }
            barHandle.bringToFront();
        }
        refitMax();
    }

    private void winTasks() {
        if (tasks == null) return;
        tasks.removeAllViews();
        List<Object> items = new ArrayList<>();
        for (String tk : tokList("winTaskList", DEF_BAR)) { Object ro = resolveTok(tk); if (ro != null) items.add(ro); }
        final int pinned = items.size();
        for (Win w : wins) {
            boolean has = false;
            for (Object o : items) if (o instanceof Integer && (Integer) o == w.page) has = true;
            if (!has) items.add(w.page);
        }
        for (final Object it : items) {
            Win w = it instanceof Integer ? find((Integer) it) : null;
            boolean run = w != null;
            boolean on = run && w == focused && !w.min;
            FrameLayout cell = new FrameLayout(getContext());
            if (on) cell.setBackground(u.rr(0x26FFFFFF, 8));
            else if (run) cell.setBackground(u.rr(0x12FFFFFF, 8));
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(u.dp(24), u.dp(24), Gravity.CENTER);
            ip.bottomMargin = u.dp(2);
            cell.addView(dockIcon(it, 24), ip);
            if (run) {
                View pill = new View(getContext());
                pill.setBackground(u.rr(on ? u.accent : 0x88FFFFFF, 2));
                FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(u.dp(on ? 14 : 5), u.dp(3), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                pl.bottomMargin = u.dp(2);
                cell.addView(pill, pl);
            }
            if (items.indexOf(it) < pinned) winTouch(cell, it, true, () -> activate(it));
            else { cell.setOnClickListener(v -> activate(it)); u.press(cell); }
            tasks.addView(cell, u.lpm(u.dp(36), u.dp(32), 0, 0, 2, 0));
        }
    }

    // ---- Windows: panel melayang (kalender, pengaturan cepat, widget, ikon tersembunyi)
    private int calY, calM;
    private int[] calSel = new int[]{0, 0, 0};
    private static final android.view.animation.Interpolator EASE = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
    private boolean flyQuiet;
    private boolean sliding;
    private final Runnable qsRefresh = () -> { if (this.qsOpen && !this.sliding) winQuick(); };
    private android.content.BroadcastReceiver qsRx;
    private boolean qsOpen;

    private void stopQsRx() {
        qsOpen = false;
        if (qsRx != null) { try { getContext().unregisterReceiver(qsRx); } catch (Exception ignored) { } qsRx = null; }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus && qsOpen && !sliding) winQuick();
    }

    private GradientDrawable flyBg() {
        GradientDrawable g = u.rr(0xF21A1D27, 14);
        g.setStroke(u.dp(1), 0x2EFFFFFF);
        return g;
    }

    private void winFly(View panel, int wdp, boolean end, int bottomExtraDp) {
        openOverlay(0x00000000);
        int w = Math.min(u.dp(wdp), Math.max(u.dp(200), getWidth() - insL - insR - u.dp(16)));
        LayoutParams lp = new LayoutParams(w, -2);
        lp.gravity = Gravity.BOTTOM | (end ? Gravity.END : Gravity.START);
        lp.bottomMargin = insB + botH + u.dp(3 + bottomExtraDp);
        if (end) lp.rightMargin = u.dp(6); else lp.leftMargin = insL + u.dp(6);
        panel.setBackground(flyBg());
        panel.setElevation(u.dp(14));
        overlay.addView(panel, lp);
        if (flyQuiet) return;
        panel.setPivotX(end ? w : 0);
        panel.setPivotY(u.dp(400));
        panel.setAlpha(0f);
        panel.setScaleX(0.96f);
        panel.setScaleY(0.96f);
        panel.setTranslationY(u.dp(26));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(280).setInterpolator(EASE).withLayer().start();
    }

    private TextView flyBtn(String g, final Runnable r) {
        TextView t = u.tv(g, 16, u.text, true);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        u.press(t);
        return t;
    }

    /** kalender + notifikasi (jam/tanggal dan lonceng di bilah tugas) */
    private void winCalendar() {
        java.util.Calendar now = java.util.Calendar.getInstance();
        calY = now.get(java.util.Calendar.YEAR);
        calM = now.get(java.util.Calendar.MONTH);
        LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(6));
        calSel = new int[]{calY, calM, now.get(java.util.Calendar.DAY_OF_MONTH)};
        String d = new java.text.SimpleDateFormat("EEEE, d MMMM", I18n.locale()).format(now.getTime());
        LinearLayout top = u.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(u.tv(d, 11, u.text, false), u.lp(0, -2, 1f));
        final TextView note = u.tv("Tidak ada notifikasi baru", 9, u.muted, false);
        note.setVisibility(GONE);
        top.addView(flyBtn("\u2304", () -> note.setVisibility(note.getVisibility() == VISIBLE ? GONE : VISIBLE)), new LinearLayout.LayoutParams(u.dp(26), u.dp(22)));
        panel.addView(top);
        panel.addView(note, u.lpm(-2, -2, 0, 1, 0, 2));
        LinearLayout body = u.vbox();
        panel.addView(body, u.lpm(-1, -2, 0, 2, 0, 0));
        fillCal(body);
        final float[] dx0 = new float[2];
        panel.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: dx0[0] = e.getX(); dx0[1] = e.getY(); return true;
                case MotionEvent.ACTION_UP: {
                    float dx = e.getX() - dx0[0], dy = e.getY() - dx0[1];
                    if (Math.abs(dx) > u.dp(40) && Math.abs(dx) > Math.abs(dy) * 1.3f) swipeMonth(body, dx < 0 ? 1 : -1);
                    return true;
                }
                default: return true;
            }
        });
        winFly(panel, 236, true, 0);
    }

    /** tombol Start: pintasan aplikasi dan menu daya */
    private void winPower(View anchor) {
        final LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(4));
        LinearLayout head = u.hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        View av = avatar(22, 10, true);
        head.addView(av, new LinearLayout.LayoutParams(u.dp(22), u.dp(22)));
        head.addView(u.tv(who(), 12, u.text, true), u.lpm(-2, -2, 8, 0, 0, 0));
        panel.addView(head, u.lpm(-1, -2, 4, 0, 0, 3));
        View sep0 = new View(getContext());
        sep0.setBackgroundColor(0x22FFFFFF);
        panel.addView(sep0, u.lpm(-1, 1, 4, 2, 4, 4));
        final LinearLayout power = u.vbox();
        power.addView(powerRow("\u21BB", "Mulai ulang desktop", () -> { closeOverlay(); boot(); }));
        power.addView(powerRow("\u25D0", "Ganti gaya desktop", () -> { closeOverlay(); styleMenu(); }));
        power.addView(powerRow("\u25C9", "Matikan AQXO", () -> {
            closeOverlay();
            if (getContext() instanceof android.app.Activity) ((android.app.Activity) getContext()).finishAffinity();
        }));
        panel.addView(power);
        winFly(panel, 160, false, 0);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        LayoutParams lp = (LayoutParams) panel.getLayoutParams();
        lp.leftMargin = Math.max(u.dp(6), loc[0] - u.dp(6));
        panel.setLayoutParams(lp);
        panel.setPivotX(u.dp(10));
    }

    private View powerRow(String g, String label, final Runnable r) {
        LinearLayout h = u.hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(u.dp(8), u.dp(5), u.dp(8), u.dp(5));
        int ty = g.equals("\u21BB") ? 1 : g.equals("\u25C9") ? 0 : g.equals("\u25A3") ? 4 : 2;
        h.addView(new GIcon(getContext(), ty, u.accent), u.lpm(u.dp(18), u.dp(18), 0, 0, 10, 0));
        h.addView(u.tv(label, 12.5f, u.text, false));
        if (r != null) h.setOnClickListener(v -> { host.tick(); r.run(); });
        u.press(h);
        return h;
    }

    private void swipeMonth(final LinearLayout body, final int dir) {
        final float off = u.dp(60) * dir;
        body.animate().cancel();
        body.animate().translationX(-off).alpha(0f).setDuration(110).setInterpolator(new android.view.animation.AccelerateInterpolator()).withEndAction(() -> {
            calM += dir;
            if (calM < 0) { calM = 11; calY--; }
            if (calM > 11) { calM = 0; calY++; }
            fillCal(body);
            body.setTranslationX(off);
            body.animate().translationX(0f).alpha(1f).setDuration(190).setInterpolator(EASE).start();
        }).start();
    }

    private void fillCal(final LinearLayout body) {
        body.removeAllViews();
        java.util.Calendar c = java.util.Calendar.getInstance();
        int ty = c.get(java.util.Calendar.YEAR), tm = c.get(java.util.Calendar.MONTH), td = c.get(java.util.Calendar.DAY_OF_MONTH);
        c.clear();
        c.set(calY, calM, 1);
        String title = new java.text.SimpleDateFormat("MMMM yyyy", I18n.locale()).format(c.getTime());
        title = title.substring(0, 1).toUpperCase() + title.substring(1);
        LinearLayout head = u.hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = flyBtn("\u2039", () -> swipeMonth(body, -1));
        TextView next = flyBtn("\u203A", () -> swipeMonth(body, 1));
        head.addView(u.tv(title, 11, u.text, true), u.lp(0, -2, 1f));
        head.addView(prev, new LinearLayout.LayoutParams(u.dp(28), u.dp(24)));
        head.addView(next, new LinearLayout.LayoutParams(u.dp(28), u.dp(24)));
        body.addView(head, u.lpm(-1, -2, 4, 0, 0, 4));
        String[] wd = I18n.isEn() ? new String[]{"S", "M", "T", "W", "T", "F", "S"} : new String[]{"M", "S", "S", "R", "K", "J", "S"};
        LinearLayout hr = u.hbox();
        for (String s : wd) {
            TextView t = u.tv(s, 10, u.muted, true);
            t.setGravity(Gravity.CENTER);
            hr.addView(t, u.lp(0, u.dp(18), 1f));
        }
        body.addView(hr);
        int first = c.get(java.util.Calendar.DAY_OF_WEEK) - 1;
        int days = c.getActualMaximum(java.util.Calendar.DAY_OF_MONTH);
        int n = 0;
        for (int r = 0; r < 6; r++) {
            if (r * 7 - first >= days) break;
            LinearLayout row = u.hbox();
            for (int k = 0; k < 7; k++) {
                int day = r * 7 + k - first + 1;
                TextView t = u.tv(day >= 1 && day <= days ? String.valueOf(day) : "", 10, u.text, false);
                t.setGravity(Gravity.CENTER);
                boolean isSel = day >= 1 && day == calSel[2] && calM == calSel[1] && calY == calSel[0];
                boolean isToday = day == td && calM == tm && calY == ty;
                if (isSel) {
                    t.setTextColor(0xFF05060A);
                    t.setBackground(u.rr(u.accent, 12));
                } else if (isToday) {
                    t.setBackground(u.rr(0x44FFFFFF, 12));
                }
                if (day >= 1 && day <= days) {
                    final int dd = day;
                    t.setOnClickListener(v -> { host.tick(); calSel = new int[]{calY, calM, dd}; fillCal(body); });
                }
                row.addView(t, u.lp(0, u.dp(22), 1f));
            }
            body.addView(row);
        }
    }

    private View qsTile(String glyph, String label, boolean on, final Runnable r) {
        LinearLayout t = u.vbox();
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, u.dp(6), 0, u.dp(5));
        t.setBackground(u.rr(on ? u.accent : 0x1FFFFFFF, 8));
        t.addView(u.tv(glyph, 14, on ? 0xFF05060A : u.text, true));
        TextView l = u.tv(label, 8.5f, on ? 0xFF05060A : u.text, false);
        l.setSingleLine(true);
        l.setGravity(Gravity.CENTER);
        t.addView(l, u.lpm(-2, -2, 0, 3, 0, 0));
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        u.press(t);
        return t;
    }

    private boolean netPermOk() {
        Context c = getContext();
        boolean ok = c.checkSelfPermission("android.permission.ACCESS_WIFI_STATE") == 0
                && c.checkSelfPermission("android.permission.ACCESS_NETWORK_STATE") == 0;
        if (android.os.Build.VERSION.SDK_INT >= 31) ok &= c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == 0;
        return ok;
    }

    private void askNetPerm() {
        closeOverlay();
        if (!(getContext() instanceof android.app.Activity)) return;
        String[] p = android.os.Build.VERSION.SDK_INT >= 31
                ? new String[]{"android.permission.BLUETOOTH_CONNECT"} : new String[]{};
        if (p.length > 0) ((android.app.Activity) getContext()).requestPermissions(p, 78);
        else toast("Izin sudah diberikan");
    }

    /** coba ubah langsung; kalau Android menolak, buka panel sistem yang melayang di atas AQXO (tidak keluar dari aplikasi) */
    private void netAct(int kind, boolean btOn) {
        if (!netPermOk() && android.os.Build.VERSION.SDK_INT >= 31) { askNetPerm(); return; }
        try {
            if (kind == 0) {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                boolean ok = false;
                try { ok = wm.setWifiEnabled(!wm.isWifiEnabled()); } catch (Throwable ignored) { }
                if (!ok) { toast("Ketuk saklar Wi-Fi di panel yang muncul"); sysPanel(android.os.Build.VERSION.SDK_INT >= 29 ? android.provider.Settings.Panel.ACTION_WIFI : android.provider.Settings.ACTION_WIFI_SETTINGS); }
            } else if (kind == 1) {
                sysPanel(android.os.Build.VERSION.SDK_INT >= 29 ? android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY : android.provider.Settings.ACTION_WIRELESS_SETTINGS);
            } else {
                android.bluetooth.BluetoothAdapter ba = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
                boolean ok = false;
                try { ok = btOn ? ba.disable() : ba.enable(); } catch (Throwable ignored) { }
                if (!ok) {
                    if (btOn) { toast("Android tidak mengizinkan aplikasi mematikan Bluetooth, matikan dari panel notifikasi"); sysPanel(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS); }
                    else sysPanel(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE);
                }
            }
        } catch (Exception e) { toast("Tidak bisa membuka panel itu"); }
        removeCallbacks(qsRefresh);
        postDelayed(qsRefresh, 700);
    }

    /** slider volume halus: 1000 langkah dipetakan ke tingkat volume, sistem hanya diubah saat tingkatnya berganti */
    private android.widget.SeekBar volumeBar() {
        final android.media.AudioManager am = (android.media.AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        final int mx = Math.max(1, am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));
        android.widget.SeekBar sb = new android.widget.SeekBar(getContext());
        sb.setMax(1000);
        sb.setProgress(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) * 1000 / mx);
        GradientDrawable trackBg = u.rr(0x33FFFFFF, 3);
        trackBg.setSize(1, u.dp(5));
        GradientDrawable trackFg = u.rr(u.accent, 3);
        trackFg.setSize(1, u.dp(5));
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new Drawable[]{trackBg, new android.graphics.drawable.ClipDrawable(trackFg, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL)});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        for (int li = 0; li < 2; li++) { ld.setLayerGravity(li, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL); ld.setLayerHeight(li, u.dp(4)); }
        sb.setProgressDrawable(ld);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(0xFFFFFFFF);
        thumb.setStroke(u.dp(3), u.accent);
        thumb.setSize(u.dp(18), u.dp(18));
        sb.setThumb(thumb);
        sb.setThumbOffset(0);
        sb.setSplitTrack(false);
        sb.setMinimumHeight(u.dp(44));
        sb.setPadding(u.dp(12), u.dp(14), u.dp(12), u.dp(14));
        final int[] last = {-1};
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                int v = Math.round(p * mx / 1000f);
                if (v != last[0]) { last[0] = v; try { am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, v, 0); } catch (Exception ignored) { } }
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) { if (s.getParent() != null) s.getParent().requestDisallowInterceptTouchEvent(true); }
            public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        return sb;
    }

    /** slider volume vertikal: sentuh di mana saja pada kolom lebar, halus dan responsif */
    private final class VSlider extends View {
        float frac;
        String icon = "";
        final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final android.graphics.RectF rc = new android.graphics.RectF();
        java.util.function.Consumer<Float> cb;
        VSlider(Context c) { super(c); setMinimumHeight(u.dp(90)); setClickable(true); }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight();
            float bw = Math.min(w, u.dp(34)), x0 = (w - bw) / 2f, r = bw / 2f;
            rc.set(x0, 0, x0 + bw, h);
            pt.setStyle(android.graphics.Paint.Style.FILL);
            pt.setColor(0x26FFFFFF);
            cv.drawRoundRect(rc, r, r, pt);
            float fh = h * frac;
            if (fh > 0) {
                cv.save();
                android.graphics.Path clip = new android.graphics.Path();
                clip.addRoundRect(rc, r, r, android.graphics.Path.Direction.CW);
                cv.clipPath(clip);
                pt.setShader(new android.graphics.LinearGradient(0, h, 0, h - fh, u.accent, (u.accent & 0xFFFFFF) | 0xCC000000, android.graphics.Shader.TileMode.CLAMP));
                cv.drawRect(x0, h - fh, x0 + bw, h, pt);
                pt.setShader(null);
                cv.restore();
            }
            pt.setTextAlign(android.graphics.Paint.Align.CENTER);
            pt.setTextSize(u.dp(14));
            pt.setColor(frac > 0.12f ? 0xFF0B0D13 : 0xFFFFFFFF);
            cv.drawText(icon, w / 2f, h - u.dp(10), pt);
            pt.setTextSize(u.dp(9));
            pt.setFakeBoldText(true);
            pt.setColor(frac > 0.8f ? 0xFF0B0D13 : 0xCCFFFFFF);
            cv.drawText(Math.round(frac * 100) + "", w / 2f, u.dp(16), pt);
            pt.setFakeBoldText(false);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                sliding = true;
                for (android.view.ViewParent p = getParent(); p != null; p = p.getParent()) p.requestDisallowInterceptTouchEvent(true);
            }
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) { sliding = false; return true; }
            float h = getHeight();
            frac = Math.max(0f, Math.min(1f, 1f - e.getY() / Math.max(1f, h)));
            invalidate();
            if (cb != null) cb.accept(frac);
            return true;
        }
    }

    private View volumeV() {
        final android.media.AudioManager am = (android.media.AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        final int mx = Math.max(1, am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));
        final VSlider vs = new VSlider(getContext());
        vs.frac = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / (float) mx;
        vs.icon = vs.frac == 0 ? "\uD83D\uDD07" : "\uD83D\uDD0A";
        final int[] last = {-1};
        vs.cb = f -> {
            int v = Math.round(f * mx);
            vs.icon = v == 0 ? "\uD83D\uDD07" : "\uD83D\uDD0A";
            if (v != last[0]) { last[0] = v; try { am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, v, 0); } catch (Exception ignored) { } }
        };
        return vs;
    }

    private boolean tempLoop;
    private final Runnable tempTick = new Runnable() {
        @Override public void run() {
            addTempSample();
            hd.postDelayed(this, 30000);
        }
    };

    private float battTemp() {
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return bi == null ? -1f : bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10f;
    }

    private void addTempSample() {
        float t = battTemp();
        if (t < 0) return;
        String cur = store.gets("tempHist", "");
        String[] parts = cur.isEmpty() ? new String[0] : cur.split(";");
        int from = Math.max(0, parts.length - 239);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < parts.length; i++) sb.append(parts[i]).append(';');
        sb.append(System.currentTimeMillis()).append(':').append(String.format(java.util.Locale.US, "%.1f", t));
        store.puts("tempHist", sb.toString());
    }

    private void ensureTempLoop() {
        if (tempLoop) return;
        tempLoop = true;
        hd.post(tempTick);
    }

    /** grafik garis suhu baterai dari riwayat yang dicatat tiap 30 detik */
    private final class TempGraph extends View {
        final List<float[]> pts = new ArrayList<>();
        final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        TempGraph(Context c) {
            super(c);
            String cur = store.gets("tempHist", "");
            if (!cur.isEmpty()) for (String p : cur.split(";")) {
                try { String[] kv = p.split(":"); pts.add(new float[]{Long.parseLong(kv[0]) % 1000000000L, Float.parseFloat(kv[1])}); } catch (Exception ignored) { }
            }
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight();
            float padL = u.dp(2), padR = u.dp(24), padT = u.dp(8), padB = u.dp(6);
            if (pts.size() < 2) {
                pt.setColor(u.muted);
                pt.setTextSize(u.dp(10));
                cv.drawText(I18n.t("Mengumpulkan data\u2026"), padL, h / 2f, pt);
                return;
            }
            // ratakan ke maksimal 40 titik agar kurva halus
            List<float[]> d = new ArrayList<>();
            int n = pts.size(), step = Math.max(1, n / 40);
            for (int i = 0; i < n; i += step) {
                float st = 0, tt = 0; int k = 0;
                for (int j = i; j < Math.min(n, i + step); j++) { tt += pts.get(j)[0]; st += pts.get(j)[1]; k++; }
                d.add(new float[]{tt / k, st / k});
            }
            if (d.size() < 2) return;
            float mn = 999, mx = -999;
            for (float[] q : d) { mn = Math.min(mn, q[1]); mx = Math.max(mx, q[1]); }
            if (mx - mn < 3f) { float m = (mx + mn) / 2f; mn = m - 1.5f; mx = m + 1.5f; }
            float t0 = d.get(0)[0], t1 = d.get(d.size() - 1)[0];
            float span = Math.max(1f, t1 - t0);
            float gw = w - padL - padR, gh = h - padT - padB;
            float[] xs = new float[d.size()], ys = new float[d.size()];
            for (int i = 0; i < d.size(); i++) {
                xs[i] = padL + gw * (d.get(i)[0] - t0) / span;
                ys[i] = padT + gh * (1f - (d.get(i)[1] - mn) / (mx - mn));
            }
            android.graphics.Path line = new android.graphics.Path();
            line.moveTo(xs[0], ys[0]);
            for (int i = 1; i < xs.length; i++) {
                float cx = (xs[i - 1] + xs[i]) / 2f;
                line.cubicTo(cx, ys[i - 1], cx, ys[i], xs[i], ys[i]);
            }
            android.graphics.Path fill = new android.graphics.Path(line);
            fill.lineTo(xs[xs.length - 1], padT + gh);
            fill.lineTo(xs[0], padT + gh);
            fill.close();
            pt.setStyle(android.graphics.Paint.Style.FILL);
            pt.setShader(new android.graphics.LinearGradient(0, padT, 0, padT + gh, (u.accent & 0xFFFFFF) | 0x77000000, (u.accent & 0xFFFFFF), android.graphics.Shader.TileMode.CLAMP));
            cv.drawPath(fill, pt);
            pt.setShader(null);
            pt.setStyle(android.graphics.Paint.Style.STROKE);
            pt.setStrokeWidth(u.dp(2.5f));
            pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            pt.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            pt.setColor(u.accent);
            cv.drawPath(line, pt);
            float lx = xs[xs.length - 1], ly = ys[ys.length - 1];
            pt.setStyle(android.graphics.Paint.Style.FILL);
            pt.setColor((u.accent & 0xFFFFFF) | 0x44000000);
            cv.drawCircle(lx, ly, u.dp(7), pt);
            pt.setColor(0xFFFFFFFF);
            cv.drawCircle(lx, ly, u.dp(3.5f), pt);
            pt.setColor(u.muted);
            pt.setTextSize(u.dp(9));
            cv.drawText(String.format(java.util.Locale.US, "%.0f\u00B0", mx), w - padR + u.dp(6), padT + u.dp(6), pt);
            cv.drawText(String.format(java.util.Locale.US, "%.0f\u00B0", mn), w - padR + u.dp(6), padT + gh, pt);
        }
    }

    private View tempCard() {
        addTempSample();
        float t = battTemp();
        Intent bi = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int lv = bi == null ? -1 : bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int st = bi == null ? -1 : bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
        LinearLayout c = u.vbox();
        c.setPadding(u.dp(8), u.dp(6), u.dp(8), u.dp(6));
        GradientDrawable cbg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0x2AFFFFFF, 0x12FFFFFF});
        cbg.setCornerRadius(u.dp(18));
        c.setBackground(cbg);
        LinearLayout top = u.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        int col = t >= 42 ? 0xFFEF4444 : t >= 37 ? 0xFFFFB02E : u.text;
        top.addView(u.tv(t < 0 ? "--" : String.format(java.util.Locale.US, "%.1f\u00B0C", t), 17, col, true));
        LinearLayout lab = u.vbox();
        lab.addView(u.tv("Suhu HP", 8, u.muted, true));
        lab.addView(u.tv(t >= 42 ? "Panas" : t >= 37 ? "Hangat" : "Normal", 9, u.muted, false));
        top.addView(lab, u.lpm(-2, -2, 5, 0, 0, 0));
        c.addView(top);
        c.addView(new TempGraph(getContext()), u.lp(-1, 0, 1f));
        c.addView(u.tv("Baterai " + (lv < 0 ? "--" : lv + "%") + (chg ? " \u26A1" : ""), 10, u.text, true), u.lpm(-2, -2, 0, 1, 0, 0));
        return c;
    }

    private View brightV() {
        final android.app.Activity act = getContext() instanceof android.app.Activity ? (android.app.Activity) getContext() : null;
        float cur = -1f;
        if (act != null) cur = act.getWindow().getAttributes().screenBrightness;
        if (cur < 0) {
            try { cur = android.provider.Settings.System.getInt(getContext().getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f; } catch (Exception e) { cur = 0.6f; }
        }
        final VSlider vs = new VSlider(getContext());
        vs.icon = "\u2600";
        vs.frac = Math.max(0f, Math.min(1f, cur));
        final long[] lastT = {0};
        final float[] lastF = {-1f};
        vs.cb = f -> {
            if (act == null) return;
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastT[0] < 40 && Math.abs(f - lastF[0]) < 0.08f) return;
            lastT[0] = now;
            lastF[0] = f;
            android.view.WindowManager.LayoutParams wp = act.getWindow().getAttributes();
            wp.screenBrightness = Math.max(0.03f, f);
            act.getWindow().setAttributes(wp);
        };
        return vs;
    }

    private void startQsRx() {
        if (qsRx != null) return;
        qsRx = new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (!qsOpen) return;
                removeCallbacks(qsRefresh);
                postDelayed(qsRefresh, 350);
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        try { getContext().registerReceiver(qsRx, f); } catch (Exception e) { qsRx = null; }
    }

    private void sysPanel(String action) {
        try {
            Intent i = new Intent(action);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        } catch (Exception e) {
            toast("Tidak bisa membuka pengaturan itu");
        }
    }

    /** pengaturan cepat (ikon Wi-Fi/suara/baterai di bilah tugas) */
    private void winQuick() {
        flyQuiet = qsOpen;
        ensureTempLoop();
        final LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(6), u.dp(8), u.dp(8), u.dp(8));
        final boolean dnd = host.dnd();
        LinearLayout r1 = u.hbox();
        final boolean pOk = netPermOk();
        boolean wOn = false, iOn = false, bOn = false;
        if (pOk) {
            try {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                wOn = wm != null && wm.isWifiEnabled();
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
                android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
                iOn = nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
                android.bluetooth.BluetoothAdapter ba = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
                bOn = ba != null && ba.isEnabled();
            } catch (Exception e) { }
        }
        final boolean btOn = bOn;
        View[] t1 = {
                qsTile("\u25D4", "Wi-Fi", wOn, () -> netAct(0, false)),
                qsTile("\u21C5", "Internet", iOn, () -> netAct(1, false)),
                qsTile("\u2735", "Bluetooth", bOn, () -> netAct(2, btOn))};
        View[] t2 = {
                qsTile("\u263E", "Jangan ganggu", dnd, () -> {
                    if (!host.policyOk()) { toast("Beri izin Jangan Ganggu dulu di Pengaturan"); openSettings(); }
                    else { host.setDnd(!dnd); winQuick(); }
                }),
                qsTile("\u25D0", "Tema", false, () -> { int n = host.themeNames().length; host.setTheme((host.themeIndex() + 1) % Math.max(1, n)); }),
                qsTile("\u2699", "Aksesibilitas", false, () -> sysPanel(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))};
        LinearLayout r2 = u.hbox();
        for (View v : t1) r1.addView(v, u.lpm(0, -2, 0, 0, 5, 5));
        for (View v : t2) r2.addView(v, u.lpm(0, -2, 0, 0, 5, 0));
        for (int i = 0; i < 3; i++) {
            ((LinearLayout.LayoutParams) r1.getChildAt(i).getLayoutParams()).weight = 1f;
            ((LinearLayout.LayoutParams) r2.getChildAt(i).getLayoutParams()).weight = 1f;
        }
        LinearLayout row = u.hbox();
        row.addView(volumeV(), u.lpm(u.dp(44), -1, 0, 0, 4, 0));
        row.addView(brightV(), new LinearLayout.LayoutParams(u.dp(44), -1));
        row.addView(tempCard(), u.lpm(0, -1, 6, 0, 0, 0));
        ((LinearLayout.LayoutParams) row.getChildAt(2).getLayoutParams()).weight = 1f;
        panel.addView(row, new LinearLayout.LayoutParams(-1, u.dp(128)));
        winFly(panel, 250, true, 0);
        flyQuiet = false;
        qsOpen = true;
        startQsRx();
    }

    /** ikon tersembunyi (panah ^ di bilah tugas) */
    private void winHidden() {
        LinearLayout panel = u.hbox();
        panel.setPadding(u.dp(8), u.dp(6), u.dp(8), u.dp(6));
        View kc = dockIcon(10, 26);
        kc.setOnClickListener(v -> { closeOverlay(); host.tick(); host.console(); });
        panel.addView(kc, u.lpm(u.dp(30), u.dp(30), 0, 0, 0, 0));
        View mi = dockIcon(7, 26);
        mi.setOnClickListener(v -> { closeOverlay(); host.tick(); host.miru(); });
        panel.addView(mi, u.lpm(u.dp(30), u.dp(30), 6, 0, 0, 0));
        View ch = dockIcon(4, 26);
        ch.setOnClickListener(v -> { closeOverlay(); host.tick(); open(4); });
        panel.addView(ch, u.lpm(u.dp(30), u.dp(30), 6, 0, 0, 0));
        winFly(panel, 160, true, 0);
        LayoutParams lp = (LayoutParams) panel.getLayoutParams();
        lp.width = -2;
        lp.rightMargin = insR + u.dp(70);
        panel.setLayoutParams(lp);
    }

    /** widget (tile kiri bilah tugas) */
    private void winWidgets() {
        LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(16), u.dp(14), u.dp(16), u.dp(14));
        panel.addView(u.tv("Hai, " + who(), 15, u.text, true));
        TextClock tc = clock("HH:mm", 34, u.text, true);
        panel.addView(tc, u.lpm(-2, -2, 0, 6, 0, 0));
        TextClock dt = clock("EEEE, d MMMM", 12, u.muted, false);
        dt.setTextLocale(I18n.locale());
        panel.addView(dt);
        String bt = batteryText();
        if (!bt.isEmpty()) panel.addView(u.tv("\u25AD  Baterai " + bt, 12, u.text, false), u.lpm(-2, -2, 0, 10, 0, 0));
        List<GameInfo> gl = new ArrayList<>(host.games());
        Collections.sort(gl, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
        panel.addView(u.tv("Terakhir dimainkan", 11, u.muted, true), u.lpm(-2, -2, 0, 12, 0, 6));
        LinearLayout row = u.hbox();
        int shown = 0;
        for (final GameInfo g : gl) {
            if (store.lastPlayed(g.pkg) <= 0 || shown >= 4) continue;
            shown++;
            View ic = dockIcon(g, 40);
            ic.setOnClickListener(v -> { closeOverlay(); host.tick(); host.launch(g); });
            row.addView(ic, u.lpm(u.dp(40), u.dp(40), 0, 0, 10, 0));
        }
        if (shown == 0) panel.addView(u.tv("Belum ada riwayat game.", 11, u.muted, false));
        else panel.addView(row);
        winFly(panel, 280, false, 0);
    }

    private View gi(int type, int color, int wdp, int hdp) {
        return new GIcon(getContext(), type, color);
    }

    private View trayGi(int type, int wdp, int hdp, Runnable r) {
        FrameLayout f = new FrameLayout(getContext());
        f.addView(new GIcon(getContext(), type, u.text), new FrameLayout.LayoutParams(u.dp(wdp), u.dp(hdp), Gravity.CENTER));
        f.setOnClickListener(v -> { host.tick(); r.run(); });
        u.press(f);
        return f;
    }

    private TextView trayIcon(String g, Runnable r) {
        TextView t = u.tv(g, 12, u.text, false);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        return t;
    }

    private void winDeskMenu(int x, int y) {
        final int fx = x, fy = y;
        ctxMenu(x, y, new String[]{"Tambah ikon…", "Atur ulang ikon", "Segarkan", "Jendela mengambang ›", "Gaya dan pengaturan ›"},
                new Runnable[]{() -> winPicker(true), () -> { store.puts(deskKey(), defDesk()); buildDesktop(); }, this::reload,
                        () -> floatMenu(fx, fy),
                        () -> ctxMenu(fx, fy, new String[]{"Ganti gaya desktop…", "Pengaturan tampilan", "Personalisasi", "Mode adem ›"},
                                new Runnable[]{this::styleMenu, this::openSettings, this::openPersonal, () -> coolMenu(fx, fy)})});
    }

    // ---- Jendela Pengaturan gaya Windows
    private boolean winAllApps;
    private int wsCat = 0;
    private static final String[] WS_CAT = {"Sistem", "Perangkat", "Personalisasi", "Aplikasi", "Akun", "Waktu & bahasa", "Panduan", "Profil", "Tentang & pembaruan"};
    private static final String[] WS_GLY = {"\u25A3", "\u2735", "\u270E", "\u2637", "\u263A", "\u25F7", "\u21BB", "\u2605", "\u2605"};

    private String wsQuery = "";
    private Runnable wsRefresh;
    private EditText wsSearchEt;
    private static final int[] WS_ICO = {3, 4, 5, 6, 7, 8, 12, 11, 13};
    private static final int[] WS_COL = {0xFF4FC3F7, 0xFF8C9CFF, 0xFFFFA14E, 0xFF6EA8FF, 0xFF3DD6B0, 0xFF59B7FF, 0xFFFF8A65, 0xFFE6B34E, 0xFF8BE28B};
    private static final String[] WS_KEY = {
            "Suara, efek suara, tampilan, baterai, penyimpanan, layar utama, intro",
            "Bluetooth, Wi-Fi, pencetak, gamepad",
            "Tema, warna, wallpaper, ikon, bilah tugas, gaya desktop, mode",
            "Aplikasi, game, rak, folder, browser, berkas",
            "Username, bahasa AQXO, Miru, profil",
            "Waktu, tanggal, zona, bahasa",
            "Tur Miru dan panduan Desktop",
            "Profil Malam, Fokus, Hemat, Santai, otomatis, jam, baterai, charger",
            "Versi, pembaruan, fitur, privasi, pengembang"};

    private void wsClearSearch() {
        wsQuery = "";
        if (wsSearchEt != null) wsSearchEt.setText("");
    }

    /** Mac: Pengaturan bergaya System Settings (sidebar kaca, ikon kotak berwarna). Isi panel memakai logika yang sama, tata letaknya terpisah. */
    private View macSettings() {
        final LinearLayout root = u.hbox();
        LinearLayout side = u.vbox();
        side.setBackgroundColor(0x40000000);
        side.setPadding(u.dp(10), u.dp(10), u.dp(8), u.dp(6));
        // pencarian
        LinearLayout sb = u.hbox();
        sb.setGravity(Gravity.CENTER_VERTICAL);
        sb.setBackground(u.rr(0x26FFFFFF, 9));
        sb.setPadding(u.dp(8), 0, u.dp(6), 0);
        sb.addView(u.tv("\u2315", 12, u.muted, false));
        final EditText et = searchBox("Cari", 0x00000000, u.text, 0);
        et.setBackground(null);
        et.setTextSize(12);
        et.setPadding(u.dp(6), 0, u.dp(4), 0);
        sb.addView(et, u.lp(0, -1, 1f));
        side.addView(sb, u.lpm(-1, u.dp(26), 0, 0, 0, 8));
        wsQuery = "";
        wsSearchEt = et;
        // profil
        LinearLayout prof = u.hbox();
        prof.setGravity(Gravity.CENTER_VERTICAL);
        prof.setPadding(u.dp(4), u.dp(4), u.dp(4), u.dp(4));
        prof.addView(avatar(36, 18, false), new LinearLayout.LayoutParams(u.dp(36), u.dp(36)));
        LinearLayout pn = u.vbox();
        pn.addView(u.tv(who(), 13, u.text, true));
        pn.addView(u.tv("Akun Lokal", 10.5f, u.muted, false));
        prof.addView(pn, u.lpm(-2, -2, 10, 0, 0, 0));
        side.addView(prof, u.lpm(-1, -2, 0, 0, 0, 8));
        final LinearLayout cats = u.vbox();
        ScrollView ss = new ScrollView(getContext());
        ss.setVerticalScrollBarEnabled(false);
        ss.addView(cats);
        side.addView(ss, u.lp(-1, 0, 1f));
        root.addView(side, new LinearLayout.LayoutParams(u.dp(168), -1));
        final LinearLayout pane = u.vbox();
        ScrollView ps = new ScrollView(getContext());
        ps.setVerticalScrollBarEnabled(false);
        ps.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8));
        ps.addView(pane);
        root.addView(ps, u.lp(0, -1, 1f));
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            cats.removeAllViews();
            for (int i = 0; i < WS_CAT.length; i++) {
                final int k = i;
                boolean on = k == wsCat && wsQuery.isEmpty();
                LinearLayout row = u.hbox();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(u.dp(6), u.dp(5), u.dp(6), u.dp(5));
                if (on) row.setBackground(u.rr(0xFF2F6BFF, 8));
                FrameLayout tile = new FrameLayout(getContext());
                tile.setBackground(u.rr(WS_COL[i] & 0xFFE0E0E0 | 0xFF000000, 6));
                tile.setPadding(u.dp(4), u.dp(4), u.dp(4), u.dp(4));
                tile.addView(new GIcon(getContext(), WS_ICO[i], 0xFFFFFFFF), new FrameLayout.LayoutParams(-1, -1));
                row.addView(tile, u.lpm(u.dp(22), u.dp(22), 0, 0, 9, 0));
                TextView t = u.tv(WS_CAT[i], 12.5f, on ? 0xFFFFFFFF : u.text, on);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(t);
                row.setOnClickListener(v -> { host.tick(); wsCat = k; wsClearSearch(); refresh[0].run(); });
                u.press(row);
                cats.addView(row, u.lpm(-1, -2, 0, 0, 0, 2));
            }
            LinearLayout st = u.hbox();
            st.setGravity(Gravity.CENTER_VERTICAL);
            st.setPadding(u.dp(6), u.dp(5), u.dp(6), u.dp(5));
            FrameLayout stTile = new FrameLayout(getContext());
            stTile.setBackground(u.rr(0xFFB16CFF, 6));
            stTile.setPadding(u.dp(4), u.dp(4), u.dp(4), u.dp(4));
            stTile.addView(new GIcon(getContext(), 25, 0xFFFFFFFF), new FrameLayout.LayoutParams(-1, -1));
            st.addView(stTile, u.lpm(u.dp(22), u.dp(22), 0, 0, 9, 0));
            st.addView(u.tv("Studio", 12.5f, u.text, false));
            st.setOnClickListener(v -> { host.tick(); open(4); });
            u.press(st);
            cats.addView(st, u.lpm(-1, -2, 0, 6, 0, 2));
            wsPane(pane, refresh[0]);
        };
        wsRefresh = refresh[0];
        onType(et, () -> {
            wsQuery = et.getText().toString().trim();
            if (wsRefresh != null) wsRefresh.run();
        });
        refresh[0].run();
        return root;
    }

    private View winSettings() {
        final LinearLayout root = u.hbox();
        LinearLayout side = u.vbox();
        side.setPadding(u.dp(12), u.dp(4), u.dp(8), u.dp(6));
        LinearLayout prof = u.hbox();
        prof.setGravity(Gravity.CENTER_VERTICAL);
        View av = avatar(44, 16, false);
        prof.addView(av, new LinearLayout.LayoutParams(u.dp(44), u.dp(44)));
        LinearLayout pn = u.vbox();
        pn.addView(u.tv(who(), 14, u.text, false));
        pn.addView(u.tv("Akun Lokal", 11, u.muted, false));
        prof.addView(pn, u.lpm(-2, -2, 12, 0, 0, 0));
        side.addView(prof, u.lpm(-1, -2, 0, 4, 0, 12));
        final LinearLayout cats = u.vbox();
        ScrollView ss = new ScrollView(getContext());
        ss.setVerticalScrollBarEnabled(false);
        ss.addView(cats);
        side.addView(ss, u.lp(-1, 0, 1f));
        root.addView(side, new LinearLayout.LayoutParams(u.dp(176), -1));
        final LinearLayout pane = u.vbox();
        ScrollView ps = new ScrollView(getContext());
        ps.setVerticalScrollBarEnabled(false);
        ps.setPadding(u.dp(8), 0, u.dp(16), 0);
        ps.addView(pane);
        root.addView(ps, u.lp(0, -1, 1f));
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            cats.removeAllViews();
            for (int i = 0; i < WS_CAT.length; i++) {
                final int k = i;
                boolean on = k == wsCat && wsQuery.isEmpty();
                LinearLayout row = u.hbox();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(u.dp(6), u.dp(9), u.dp(8), u.dp(9));
                if (on) row.setBackground(u.rr(0x22FFFFFF, 6));
                View bar = new View(getContext());
                bar.setBackground(u.rr(u.accent, 2));
                bar.setVisibility(on ? VISIBLE : INVISIBLE);
                row.addView(bar, new LinearLayout.LayoutParams(u.dp(3), u.dp(16)));
                row.addView(new GIcon(getContext(), WS_ICO[i], WS_COL[i]), u.lpm(u.dp(20), u.dp(20), 8, 0, 12, 0));
                TextView t = u.tv(WS_CAT[i], 13, u.text, false);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(t);
                row.setOnClickListener(v -> { host.tick(); wsCat = k; wsClearSearch(); refresh[0].run(); });
                u.press(row);
                cats.addView(row, u.lpm(-1, -2, 0, 0, 0, 3));
            }
            wsPane(pane, refresh[0]);
        };
        wsRefresh = refresh[0];
        refresh[0].run();
        return root;
    }

    private void settingsTitle(LinearLayout t, final Win w) {
        t.setBackgroundColor(0x00000000);
        t.setPadding(u.dp(12), 0, 0, 0);
        LinearLayout lft = u.hbox();
        lft.setGravity(Gravity.CENTER_VERTICAL);
        lft.addView(sysTile(6, 9), new LinearLayout.LayoutParams(u.dp(20), u.dp(20)));
        lft.addView(u.tv("Pengaturan", 12, u.text, false), u.lpm(-2, -2, 10, 0, 0, 0));
        t.addView(lft, new LinearLayout.LayoutParams(u.dp(164), -1));
        LinearLayout sb = u.hbox();
        sb.setGravity(Gravity.CENTER_VERTICAL);
        sb.setBackground(u.rr(0x26FFFFFF, 14));
        sb.setPadding(u.dp(10), 0, u.dp(6), 0);
        sb.addView(u.tv("\u2315", 13, u.muted, false));
        final EditText et = searchBox("Cari pengaturan", 0x00000000, u.text, 0);
        et.setBackground(null);
        et.setTextSize(12);
        et.setPadding(u.dp(6), 0, u.dp(4), 0);
        sb.addView(et, u.lp(0, -1, 1f));
        wsQuery = "";
        wsSearchEt = et;
        onType(et, () -> {
            wsQuery = et.getText().toString().trim();
            if (wsRefresh != null) wsRefresh.run();
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, u.dp(24), 1f);
        sl.leftMargin = u.dp(8);
        sl.rightMargin = u.dp(16);
        t.addView(sb, sl);
        t.addView(winBtn("\u2014", () -> minimize(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
        t.addView(winBtn("\u25A2", () -> toggleMax(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
        t.addView(winBtn("\u2715", () -> close(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
    }

    private View wsRow(String title, String sub, View right, final Runnable click) {
        LinearLayout r = u.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(u.dp(14), u.dp(11), u.dp(14), u.dp(11));
        r.setBackground(u.rr(0x16FFFFFF, 8));
        LinearLayout tx = u.vbox();
        tx.addView(u.tv(title, 13, u.text, false));
        if (sub != null) tx.addView(u.tv(sub, 11, u.muted, false));
        r.addView(tx, u.lp(0, -2, 1f));
        if (right != null) r.addView(right);
        else if (click != null) r.addView(u.tv("\u203A", 20, u.muted, false));
        if (click != null) { r.setOnClickListener(v -> { host.tick(); click.run(); }); u.press(r); }
        LinearLayout w = u.vbox();
        w.addView(r);
        w.setPadding(0, 0, 0, u.dp(4));
        return w;
    }

    private View wsChips(String[] names, int sel, final java.util.function.IntConsumer on) {
        LinearLayout h = u.hbox();
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            TextView t = u.tv(names[i], 10, i == sel ? 0xFF05060A : u.text, true);
            t.setPadding(u.dp(9), u.dp(5), u.dp(9), u.dp(5));
            t.setBackground(u.rr(i == sel ? u.accent : 0x22FFFFFF, 8));
            t.setOnClickListener(v -> { host.tick(); on.accept(k); });
            h.addView(t, u.lpm(-2, -2, 0, 0, 4, 0));
        }
        return h;
    }

    private TextView wsBtn(String s) {
        TextView t = u.tv(s, 10, 0xFF05060A, true);
        t.setPadding(u.dp(10), u.dp(5), u.dp(10), u.dp(5));
        t.setBackground(u.rr(u.accent, 8));
        return t;
    }

    private void wsPane(LinearLayout pane, final Runnable refresh) {
        pane.removeAllViews();
        if (!wsQuery.isEmpty()) {
            pane.addView(u.tv("Hasil", 24, u.text, true), u.lpm(-2, -2, 4, 0, 0, 10));
            String q = wsQuery.toLowerCase();
            int n = 0;
            for (int k = 0; k < WS_CAT.length; k++) {
                if (!(WS_CAT[k] + " " + WS_KEY[k]).toLowerCase().contains(q)) continue;
                final int kk = k;
                n++;
                pane.addView(wsRow(WS_CAT[k], WS_KEY[k], null, () -> { wsCat = kk; wsClearSearch(); refresh.run(); }));
            }
            if (n == 0) pane.addView(u.tv("Tidak ditemukan.", 12, u.muted, false), u.lpm(-2, -2, 4, 6, 0, 0));
            return;
        }
        pane.addView(u.tv(WS_CAT[wsCat], 24, u.text, true), u.lpm(-2, -2, 4, 0, 0, 10));
        Context c = getContext();
        switch (wsCat) {
            case 0: {
                LinearLayout dc = u.hbox();
                dc.setGravity(Gravity.CENTER_VERTICAL);
                View thumb = new View(c);
                GradientDrawable tg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0A3558, u.accent, 0xFF0F6B8A});
                tg.setCornerRadius(u.dp(10));
                thumb.setBackground(tg);
                dc.addView(thumb, new LinearLayout.LayoutParams(u.dp(112), u.dp(68)));
                LinearLayout dt = u.vbox();
                dt.addView(u.tv("Perangkat ini", 18, u.text, true));
                dt.addView(u.tv(android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL, 12, u.text, false), u.lpm(-2, -2, 0, 4, 0, 0));
                dt.addView(u.tv("AQXO \u00B7 Android " + android.os.Build.VERSION.RELEASE, 11, u.muted, false), u.lpm(-2, -2, 0, 2, 0, 0));
                LinearLayout.LayoutParams dtp = new LinearLayout.LayoutParams(0, -2, 1f);
                dtp.leftMargin = u.dp(16);
                dc.addView(dt, dtp);
                pane.addView(dc, u.lpm(-1, -2, 4, 0, 0, 12));
                android.widget.SeekBar sb = volumeBar();
                pane.addView(wsRow("Suara", "Volume media", null, null));
                pane.addView(sb, u.lpm(-1, -2, 8, 0, 8, 6));
                embed(pane, 3);
                pane.addView(wsRow("Tampilan", "Resolusi, kecerahan, orientasi (pengaturan sistem)", wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_DISPLAY_SETTINGS)));
                String bt = batteryText();
                pane.addView(wsRow("Baterai", bt.isEmpty() ? "Tidak diketahui" : bt, null, () -> sysPanel(Intent.ACTION_POWER_USAGE_SUMMARY)));
                try {
                    android.os.StatFs sf = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
                    long tot = sf.getTotalBytes(), fr = sf.getAvailableBytes();
                    pane.addView(wsRow("Penyimpanan", String.format(java.util.Locale.US, "%.1f GB bebas dari %.1f GB", fr / 1e9, tot / 1e9), null, () -> sysPanel(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)));
                } catch (Exception ignored) { }
                pane.addView(wsRow("Tentang", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + " \u00B7 Android " + android.os.Build.VERSION.RELEASE, null, null));
                pane.addView(u.tv("Layar utama dan intro", 14, u.text, true), u.lpm(-2, -2, 4, 14, 0, 6));
                embed(pane, 6);
                break;
            }
            case 1:
                pane.addView(wsRow("Bluetooth", "Sambungkan perangkat", wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));
                pane.addView(wsRow("Wi-Fi", "Jaringan nirkabel", wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_WIFI_SETTINGS)));
                pane.addView(wsRow("Pencetak & pemindai", "Pencetakan sistem", wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_PRINT_SETTINGS)));
                break;
            case 2: {
                pane.addView(wsRow("Tema", host.themeNames()[host.themeIndex()], null, null));
                pane.addView(wsChips(host.themeNames(), host.themeIndex(), i -> { host.setTheme(i); }), u.lpm(-2, -2, 6, 0, 0, 8));
                int[] ac = host.accents();
                LinearLayout dots = u.hbox();
                for (final int col : ac) {
                    View d = new View(c);
                    d.setBackground(u.rr(col, 14));
                    d.setOnClickListener(v -> { host.tick(); host.setAccent(col); });
                    dots.addView(d, u.lpm(u.dp(28), u.dp(28), 0, 0, 8, 0));
                }
                pane.addView(wsRow("Warna aksen", null, null, null));
                pane.addView(dots, u.lpm(-2, -2, 6, 0, 0, 8));
                wsWall(pane, refresh);
                pane.addView(wsRow("Ukuran ikon desktop", null, wsChips(new String[]{"Kecil", "Sedang", "Besar"}, store.geti("deskIconSize", 1), i -> { store.puti("deskIconSize", i); reload(); refresh.run(); }), null));
                pane.addView(wsRow("Label ikon", "Tampilkan nama di bawah ikon", wsChips(new String[]{"Mati", "Hidup"}, store.getb("deskLabels", true) ? 1 : 0, i -> { store.putb("deskLabels", i == 1); reload(); refresh.run(); }), null));
                pane.addView(wsRow("Posisi ikon", null, wsChips(new String[]{"Kiri", "Kanan"}, iconsRight() ? 1 : 0, i -> { store.puti("deskIconSide", i); reload(); refresh.run(); }), null));
                pane.addView(wsRow("Sudut jendela", "Berlaku untuk jendela berikutnya", wsChips(new String[]{"Auto", "Tajam", "Sedang", "Bulat"}, store.geti("winRound", -1) + 1, i -> { store.puti("winRound", i - 1); refresh.run(); }), null));
                pane.addView(wsRow("Transparansi jendela", null, null, null));
                pane.addView(u.slider("", 60, 100, store.geti("winAlpha", 96), "%", v -> store.puti("winAlpha", v)), u.lpm(-1, -2, 8, 0, 8, 4));
                pane.addView(wsRow("Transparansi bilah tugas", null, null, null));
                pane.addView(u.slider("", 30, 100, store.geti("barAlpha", 100), "%", v -> { store.puti("barAlpha", v); applyBarAlpha(); }), u.lpm(-1, -2, 8, 0, 8, 4));
                pane.addView(wsRow("Ikon di desktop", "Tambah, hapus. Geser dengan jari untuk mengatur", wsBtn("Atur"), () -> winPicker(true)));
                pane.addView(wsRow("Ikon di bilah tugas", "Tahan ikon lalu geser untuk memindah", wsBtn("Atur"), () -> winPicker(false)));
                embed(pane, 1);
                break;
            }
            case 3:
                pane.addView(wsRow("Folder game", "Atur folder yang dipindai", wsBtn("Pilih"), host::pickFolder));
                pane.addView(wsRow("Aplikasi terpasang", "Kelola aplikasi di sistem", wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_APPLICATION_SETTINGS)));
                embed(pane, 2);
                break;
            case 4:
                pane.addView(avatar(72, 26, false), u.lpm(u.dp(72), u.dp(72), 4, 4, 0, 10));
                pane.addView(wsRow(who(), "Akun lokal \u00B7 Administrator", wsBtn("Ganti foto"), () -> host.pick(5)));
                if (store.img("avatar.png").exists()) pane.addView(wsRow("Foto profil", "Hapus foto dan pakai huruf awal nama", wsBtn("Hapus"), () -> { host.removeImage(5); reload(); refresh.run(); }));
                embed(pane, 0);
                break;
            case 5:
                pane.addView(wsRow("Tanggal & waktu", new java.text.SimpleDateFormat("EEEE, d MMMM yyyy \u00B7 HH:mm", I18n.locale()).format(new java.util.Date()), wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_DATE_SETTINGS)));
                pane.addView(wsRow("Zona waktu", java.util.TimeZone.getDefault().getID(), null, null));
                pane.addView(wsRow("Bahasa & wilayah", "Bahasa tampilan sistem", wsBtn("Buka"), () -> sysPanel(android.provider.Settings.ACTION_LOCALE_SETTINGS)));
                pane.addView(wsRow("Bahasa AQXO", "Indonesia / English, diatur di Akun", wsBtn("Buka"), () -> { wsCat = 4; refresh.run(); }));
                break;
            case 6:
                embed(pane, 4);
                break;
            case 7:
                pane.addView(ProfilesUi.build(c, u, store, refresh), u.lpm(-1, -2, 4, 0, 4, 12));
                break;
            default: {
                embed(pane, 5);
                pane.addView(wsRow("Unduh versi terbaru", "Buka halaman rilis di browser", wsBtn("Buka"), () -> {
                    try { Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/muhammadrayyna/Gamedeck-lauch/releases")); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); } catch (Exception e) { toast("Tidak bisa membuka browser"); }
                }));
            }
        }
    }

    /** menanam isi kategori dari layar Pengaturan lama ke jendela, tanpa menutup jendela */
    private void embed(LinearLayout pane, int cat) {
        View sp = host.settingsPane(cat, this, null);
        if (sp != null) pane.addView(sp, u.lpm(-1, -2, 4, 0, 4, 12));
    }

    private void wsWall(LinearLayout pane, final Runnable refresh) {
        pane.addView(wsRow("Latar belakang", null, null, null));
        pane.addView(u.chips(new String[]{"Polos", "Warna", "Aurora", "Foto", "Video", "AQXO"}, store.geti("v2wall", 5), i -> {
            store.puti("v2wall", i);
            applyWall();
            if (i == 3 && !studioHost().hasImage(0)) host.pick(0);
            if (i == 4 && !studioHost().hasImage(3)) host.pick(3);
            refresh.run();
        }), u.lpm(-1, -2, 6, 0, 0, 6));
        int m = store.geti("v2wall", 5);
        if (m == 1) {
            pane.addView(u.chips(StudioPage.WALL_NAMES, store.geti("wallPreset", 0), i -> { store.puti("wallPreset", i); applyWall(); }), u.lpm(-1, -2, 6, 0, 0, 8));
        } else if (m == 3 || m == 4) {
            final int k = m == 3 ? 0 : 3;
            LinearLayout r = u.hbox();
            TextView b = wsBtn(studioHost().hasImage(k) ? (m == 3 ? "Ganti foto" : "Ganti video") : (m == 3 ? "Pilih foto" : "Pilih video"));
            b.setOnClickListener(v -> host.pick(k));
            r.addView(b, u.lpm(-2, -2, 0, 0, 8, 0));
            if (studioHost().hasImage(k)) {
                TextView d = u.tv("Hapus", 10, u.text, true);
                d.setPadding(u.dp(10), u.dp(5), u.dp(10), u.dp(5));
                d.setBackground(u.rr(0x22FFFFFF, 8));
                d.setOnClickListener(v -> { host.removeImage(k); applyWall(); refresh.run(); });
                r.addView(d);
            }
            pane.addView(r, u.lpm(-2, -2, 6, 0, 0, 6));
            int d0 = store.dim();
            pane.addView(wsChips(new String[]{"Terang", "Sedang", "Gelap"}, d0 < 20 ? 0 : d0 < 45 ? 1 : 2, i -> { store.setDim(new int[]{10, 30, 55}[i]); applyWall(); refresh.run(); }), u.lpm(-2, -2, 6, 0, 0, 8));
        } else if (m == 5) {
            pane.addView(wsChips(new String[]{"Gelombang", "Pusat"}, store.geti("aqxoWall", 0), i -> { store.puti("aqxoWall", i); applyWall(); }), u.lpm(-2, -2, 6, 0, 0, 8));
        } else if (m == 2) {
            pane.addView(u.tv("Cahaya bergerak pelan, mengikuti warna aksen.", 10, u.muted, false), u.lpm(-2, -2, 8, 0, 0, 8));
        }
    }

    private void openPersonal() { wsCat = 2; openSettings(); }

    private void openSettings() { if (style == WIN || style == MAC) open(6); else host.settings(); }

    boolean openWinSettings() {
        if (style != WIN && style != MAC) return false;
        open(6);
        return true;
    }

    // ---- Klasik: bilah tugas abu-abu bertepi timbul dengan tombol Start
    private Drawable bevel(boolean raised) {
        GradientDrawable outer = new GradientDrawable();
        outer.setColor(0xFF000000);
        GradientDrawable hi = new GradientDrawable();
        hi.setColor(raised ? 0xFFFFFFFF : 0xFF808080);
        GradientDrawable sh = new GradientDrawable();
        sh.setColor(raised ? 0xFF808080 : 0xFFFFFFFF);
        GradientDrawable face = new GradientDrawable();
        face.setColor(0xFFC0C0C0);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{outer, hi, sh, face});
        int p = u.dp(1);
        ld.setLayerInset(1, 0, 0, p, p);
        ld.setLayerInset(2, p, p, 0, 0);
        ld.setLayerInset(3, p, p, p * 2, p * 2);
        return ld;
    }

    private void clsBar() {
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFFC0C0C0);
        bar.setPadding(u.dp(3), u.dp(3), u.dp(3), u.dp(3));
        bar.setElevation(u.dp(6));
        TextView start = u.tv("◆  Start", 13, 0xFF000000, true);
        start.setPadding(u.dp(10), u.dp(3), u.dp(12), u.dp(3));
        start.setBackground(bevel(true));
        start.setOnClickListener(v -> { host.tick(); clsStart(); });
        bar.addView(start, u.lpm(-2, -1, 0, 0, 6, 0));
        tasks = u.hbox();
        tasks.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tasks);
        bar.addView(hs, u.lp(0, -1, 1f));
        LinearLayout tray = u.hbox();
        tray.setGravity(Gravity.CENTER_VERTICAL);
        tray.setPadding(u.dp(8), 0, u.dp(8), 0);
        tray.setBackground(bevel(false));
        tray.addView(u.tv(batteryText(), 11, 0xFF000000, false), u.lpm(-2, -2, 0, 0, 8, 0));
        tray.addView(clock("HH:mm", 12, 0xFF000000, false));
        tray.setOnClickListener(v -> { host.tick(); host.quick(); });
        bar.addView(tray, new LinearLayout.LayoutParams(-2, -1));
        addChrome(bar, gp(-1, u.dp(30), Gravity.BOTTOM));
    }

    private void clsTasks() {
        if (tasks == null) return;
        tasks.removeAllViews();
        for (final Win w : wins) {
            boolean on = w == focused && !w.min;
            TextView b = u.tv(GLYPH[w.page] + " " + TITLES[w.page], 12, 0xFF000000, on);
            b.setPadding(u.dp(10), 0, u.dp(14), 0);
            b.setGravity(Gravity.CENTER_VERTICAL);
            b.setBackground(bevel(!on));
            b.setOnClickListener(v -> {
                host.tick();
                if (w.min) restore(w);
                else if (w == focused) minimize(w);
                else focus(w);
            });
            tasks.addView(b, u.lpm(u.dp(110), -1, 0, 0, 3, 0));
        }
    }

    private void clsStart() {
        if (startOpen) { closeOverlay(); return; }
        overlay.removeAllViews();
        overlay.setVisibility(VISIBLE);
        startOpen = true;
        View scrim = new View(getContext());
        scrim.setOnClickListener(v -> closeOverlay());
        overlay.addView(scrim, new LayoutParams(-1, -1));
        LinearLayout panel = u.hbox();
        panel.setPadding(u.dp(3), u.dp(3), u.dp(3), u.dp(3));
        panel.setBackground(bevel(true));
        panel.setElevation(u.dp(12));
        View strip = new View(getContext());
        strip.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xFF000080, 0xFF1084D0}));
        panel.addView(strip, new LinearLayout.LayoutParams(u.dp(20), -1));
        final LinearLayout list = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list);
        panel.addView(sv, u.lpm(u.dp(190), -1, 4, 0, 0, 0));
        Object[][] items = {{"▦  Pustaka", 1}, {"▲  Statistik", 2}, {"◎  Fokus", 3}, {"▣  Album", 5}, {"✦  Studio", 4}};
        for (final Object[] it : items) {
            list.addView(clsItem((String) it[0], () -> open((Integer) it[1])));
        }
        list.addView(clsSep());
        final LinearLayout gl = u.vbox();
        gl.setVisibility(GONE);
        final TextView gh = clsItem("▶  Game", null);
        gh.setOnClickListener(v -> { gl.setVisibility(gl.getVisibility() == VISIBLE ? GONE : VISIBLE); host.tick(); });
        list.addView(gh);
        for (final GameInfo g : deskGames()) gl.addView(clsItem("      " + g.label, () -> host.launch(g)));
        list.addView(gl);
        list.addView(clsSep());
        list.addView(clsItem("⚙  Pengaturan", host::settings));
        list.addView(clsItem("⚄  Acak game", host::random));
        list.addView(clsItem("▢  Ganti gaya desktop…", this::styleMenu));
        list.addView(clsItem("⏻  Mulai ulang…", this::boot));
        LayoutParams lp = new LayoutParams(u.dp(222), Math.min(Math.max(u.dp(120), getHeight() - insT - insB - botH - u.dp(16)), u.dp(270)));
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.leftMargin = insL + u.dp(2);
        lp.bottomMargin = insB + botH;
        overlay.addView(panel, lp);
    }

    private TextView clsItem(String label, final Runnable r) {
        TextView t = u.tv(label, 13, 0xFF000000, false);
        t.setPadding(u.dp(8), u.dp(7), u.dp(8), u.dp(7));
        if (r != null) t.setOnClickListener(v -> { closeOverlay(); host.tick(); r.run(); });
        return t;
    }

    private View clsSep() {
        View v = new View(getContext());
        v.setBackgroundColor(0xFF808080);
        v.setLayoutParams(u.lpm(-1, 1, 4, 3, 4, 3));
        return v;
    }

    // ---- Mac: bilah menu di atas dan dock yang membesar mengikuti jari
    private void macTop() {
        topBarV = u.hbox();
        topBarV.setGravity(Gravity.CENTER_VERTICAL);
        topBarV.setBackgroundColor(0x6610131C);
        topBarV.setPadding(u.dp(14), 0, u.dp(14), 0);
        addChrome(topBarV, gp(-1, topH, Gravity.TOP));
    }

    private void macTopContent() {
        topBarV.removeAllViews();
        TextView logo = u.tv("◆", 13, u.accent, true);
        logo.setIncludeFontPadding(false);
        logo.setGravity(Gravity.CENTER);
        logo.setOnClickListener(v -> { host.tick(); macPowerPanel(); });
        topBarV.addView(logo, u.lpm(-2, -1, 0, 0, 10, 0));
        final Win fw = focused != null && !focused.min ? focused : null;
        TextView appName = u.tv(fw != null ? TITLES[fw.page] : "AQXO", 12, 0xFFFFFFFF, true);
        appName.setIncludeFontPadding(false);
        appName.setGravity(Gravity.CENTER);
        appName.setOnClickListener(v -> {
            if (fw == null) menuAt(v, new String[]{I18n.t("Tentang AQXO"), I18n.t("Pengaturan…")},
                    new Runnable[]{() -> toast("AQXO by RYN23 \u00A9 2026"), this::openSettings});
            else menuAt(v, new String[]{I18n.t("Tentang") + " " + I18n.t(TITLES[fw.page]), I18n.t("Sembunyikan"), I18n.t("Tutup") + " " + I18n.t(TITLES[fw.page])},
                    new Runnable[]{() -> toast("AQXO by RYN23 \u00A9 2026"), () -> minimize(fw), () -> close(fw)});
        });
        u.press(appName);
        topBarV.addView(appName, u.lpm(-2, -1, 0, 0, 12, 0));
        String[] names = {"Berkas", "Sunting", "Tampilan\u200B", "Jendela", "Bantuan"};
        final Runnable[][] acts = {
                {this::reload, () -> { if (fw != null) close(fw); }},
                {host::random},
                {this::styleMenu,
                        () -> floatMenu(u.dp(300), topH + insT + u.dp(4)),
                        () -> ctxMenu(u.dp(300), topH + insT + u.dp(4), new String[]{"Model widget jam…", "Ukuran widget jam…"}, new Runnable[]{this::macClockModelDialog, this::macClockSizeDialog}),
                        () -> ctxMenu(u.dp(300), topH + insT + u.dp(4), new String[]{"Dock: kecil", "Dock: sedang", "Dock: besar"}, new Runnable[]{() -> setDockSize(0), () -> setDockSize(1), () -> setDockSize(2)}),
                        () -> coolMenu(u.dp(300), topH + insT + u.dp(4))},
                {this::minimizeAll, this::closeAll, this::missionControl},
                {() -> toast("Tekan lama desktop untuk menu. Ketuk ikon untuk membuka.")}};
        final String[][] labs = {
                {"Segarkan desktop", "Tutup jendela"},
                {"Acak game"},
                {"Ganti gaya desktop…", "Jendela mengambang ›", "Widget jam ›", "Ukuran dock ›", "Mode adem ›"},
                {"Perkecil semua", "Tutup semua", "Mission Control"},
                {"Petunjuk"}};
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            TextView t = u.tv(names[i], 12, 0xFFE8E8EE, false);
            t.setIncludeFontPadding(false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(u.dp(9), 0, u.dp(9), 0);
            t.setOnClickListener(v -> menuAt(v, labs[k], acts[k]));
            u.press(t);
            topBarV.addView(t, new LinearLayout.LayoutParams(-2, -1));
        }
        topBarV.addView(new View(getContext()), u.lp(0, 1, 1f));
        topBarV.addView(u.tv(batteryText(), 11, 0xFFFFFFFF, false), u.lpm(-2, -2, 0, 0, 6, 0));
        topBarV.addView(new GIcon(getContext(), 23, 0xFFFFFFFF), u.lpm(u.dp(20), u.dp(13), 0, 0, 10, 0));
        topBarV.addView(new GIcon(getContext(), 22, 0xFFFFFFFF), u.lpm(u.dp(14), u.dp(14), 0, 0, 10, 0));
        TextView sp = u.tv("⌕", 15, 0xFFFFFFFF, true);
        sp.setOnClickListener(v -> { host.tick(); showSpotlight(); });
        u.press(sp);
        topBarV.addView(sp, u.lpm(-2, -2, 0, 0, 10, 0));
        TextView cc = u.tv("◐", 14, 0xFFFFFFFF, true);
        cc.setOnClickListener(v -> { host.tick(); host.quick(); });
        u.press(cc);
        topBarV.addView(cc, u.lpm(-2, -2, 0, 0, 10, 0));
        topBarV.addView(clock("EEE d MMM  HH.mm", 12, 0xFFFFFFFF, false));
    }

    private void macDock() {
        MagDock dock = new MagDock(getContext());
        dockRow = dock;
        dock.setGravity(Gravity.BOTTOM);
        dock.setPadding(u.dp(10), u.dp(5), u.dp(10), u.dp(3));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x66F2F6FF, 0x40C9D6EE});
        g.setCornerRadius(u.dp(20));
        g.setStroke(u.dp(1), 0x88FFFFFF);
        dock.setBackground(g);
        dock.setElevation(u.dp(8));
        addChrome(dock, gp(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
    }

    private LinearLayout dockItem(final Object it, int size, boolean showDot, int dotColor) {
        LinearLayout item = u.vbox();
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        View ic = dockIcon(it, size);
        if (style == MAC) {
            GradientDrawable ol = new GradientDrawable();
            ol.setCornerRadius(u.dp(10));
            ol.setStroke(1, 0x55FFFFFF);
            ic.setForeground(ol);
            ic.setElevation(u.dp(2));
        }
        item.addView(ic, new LinearLayout.LayoutParams(u.dp(size), u.dp(size)));
        View dot = new View(getContext());
        dot.setBackground(u.rr(showDot ? dotColor : 0x00000000, 2));
        item.addView(dot, u.lpm(u.dp(4), u.dp(4), 0, 2, 0, 0));
        item.setTag(dockName(it));
        item.setOnClickListener(v -> {
            if (style == MAC && !(it instanceof Integer && find((Integer) it) != null)) bounce(v);
            activate(it);
        });
        item.setOnLongClickListener(v -> {
            if (it instanceof GameInfo) host.gameMenu((GameInfo) it);
            return true;
        });
        return item;
    }

    /** ukuran ikon dock Mac (dp): kecil 28, sedang 34, besar 40; bisa diganti dari menu Tampilan */
    private int dockSz() { int k = store.geti("macDockSz", 0); return k == 2 ? 40 : k == 1 ? 34 : 28; }

    private void setDockSize(int k) {
        store.puti("macDockSz", k);
        botH = u.dp(dockSz() + 20);
        applyLayout();
        buildChromeContent();
    }

    private String dockName(Object it) {
        if (it instanceof Integer) return TITLES[(Integer) it];
        return ((GameInfo) it).label;
    }

    private void macDockContent() {
        dockRow.removeAllViews();
        FrameLayout lp = new FrameLayout(getContext());
        lp.setBackground(u.rr(0xFFE6E8F0, 10));
        lp.addView(new GIcon(getContext(), 47, 0xFF30343F), new FrameLayout.LayoutParams(-1, -1));
        lp.setPadding(u.dp(dockSz() / 5), u.dp(dockSz() / 5), u.dp(dockSz() / 5), u.dp(dockSz() / 5));
        LinearLayout first = u.vbox();
        first.setGravity(Gravity.CENTER_HORIZONTAL);
        first.addView(lp, new LinearLayout.LayoutParams(u.dp(dockSz()), u.dp(dockSz())));
        first.addView(new View(getContext()), u.lpm(u.dp(4), u.dp(4), 0, 2, 0, 0));
        first.setTag("Launchpad");
        first.setOnClickListener(v -> { host.tick(); bounce(v); showApps(); });
        dockRow.addView(first, u.lpm(-2, -2, 0, 0, 6, 0));
        List<Object> items = new ArrayList<>();
        for (String tk : tokList(barKey(), defBar())) { Object ro = resolveTok(tk); if (ro != null) items.add(ro); }
        final int pinnedN = items.size();
        for (Win w : wins) {
            boolean has = false;
            for (Object o : items) if (o instanceof Integer && (Integer) o == w.page) has = true;
            if (!has) items.add(w.page);
        }
        for (int i = 0; i < items.size(); i++) {
            final Object it = items.get(i);
            LinearLayout di = dockItem(it, dockSz(), running(it), 0xFFFFFFFF);
            if (i < pinnedN) winTouch(di, it, true, () -> activate(it));
            dockRow.addView(di, u.lpm(-2, -2, 0, 0, 6, 0));
        }
        View sep2 = new View(getContext());
        sep2.setBackgroundColor(0x55FFFFFF);
        dockRow.addView(sep2, u.lpm(u.dp(1), u.dp(dockSz() - 6), 0, 2, 6, 0));
        FrameLayout mcT = new FrameLayout(getContext());
        GradientDrawable mg = u.rr(0xCCDDE6F5, 10);
        mg.setStroke(1, 0x55FFFFFF);
        mcT.setBackground(mg);
        mcT.setPadding(u.dp(dockSz() / 5), u.dp(dockSz() / 5), u.dp(dockSz() / 5), u.dp(dockSz() / 5));
        mcT.addView(new GIcon(getContext(), 48, 0xFF30343F), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout mci = u.vbox();
        mci.setGravity(Gravity.CENTER_HORIZONTAL);
        mci.addView(mcT, new LinearLayout.LayoutParams(u.dp(dockSz()), u.dp(dockSz())));
        mci.addView(new View(getContext()), u.lpm(u.dp(4), u.dp(4), 0, 2, 0, 0));
        mci.setTag("Mission Control");
        mci.setOnClickListener(v -> { host.tick(); bounce(v); missionControl(); });
        dockRow.addView(mci, u.lpm(-2, -2, 0, 0, 0, 0));
    }

    private void showSpotlight() {
        overlay.removeAllViews();
        overlay.setVisibility(VISIBLE);
        startOpen = true;
        View scrim = new View(getContext());
        scrim.setBackgroundColor(0x55000000);
        scrim.setOnClickListener(v -> closeOverlay());
        overlay.addView(scrim, new LayoutParams(-1, -1));
        LinearLayout box = u.vbox();
        box.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(8));
        GradientDrawable g = u.rr(0xF2181A22, 18);
        g.setStroke(u.dp(1), 0x44FFFFFF);
        box.setBackground(g);
        box.setElevation(u.dp(14));
        final EditText et = new I18nEditText(getContext());
        et.setHint(I18n.t("⌕  Pencarian"));
        et.setHintTextColor(u.muted);
        et.setTextColor(u.text);
        et.setTextSize(15);
        et.setSingleLine(true);
        et.setBackground(null);
        et.setPadding(u.dp(6), u.dp(4), u.dp(6), u.dp(6));
        box.addView(et);
        final LinearLayout res = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(res);
        box.addView(sv, u.lp(-1, 0, 1f));
        final Runnable fill = () -> {
            res.removeAllViews();
            String q = et.getText().toString().trim().toLowerCase();
            if (q.isEmpty()) return;
            int n = 0;
            for (final GameInfo g2 : allApps()) {
                if (!g2.label.toLowerCase().contains(q)) continue;
                if (n++ >= 8) break;
                LinearLayout row = u.hbox();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(u.dp(6), u.dp(5), u.dp(6), u.dp(5));
                ImageView iv = new ImageView(getContext());
                iv.setImageDrawable(host.cover(g2));
                roundClip(iv, 8);
                row.addView(iv, new LinearLayout.LayoutParams(u.dp(28), u.dp(28)));
                row.addView(u.tv(g2.label, 13, u.text, false), u.lpm(-2, -2, 10, 0, 0, 0));
                row.setOnClickListener(v -> { closeOverlay(); host.launch(g2); });
                u.press(row);
                res.addView(row);
            }
        };
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { fill.run(); }
        });
        LayoutParams lp = new LayoutParams(u.dp(320), Math.min(u.dp(230), Math.max(u.dp(90), getHeight() / 2)));
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = insT + topH + u.dp(10);
        overlay.addView(box, lp);
        box.setAlpha(0f);
        box.setScaleX(0.94f);
        box.setScaleY(0.94f);
        box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start();
        et.requestFocus();
    }

    // ---- Ubuntu: panel atas (Aktivitas, jam di tengah) dan dock vertikal di kiri
    private void ubuTop() {
        topBarV = u.hbox();
        topBarV.setGravity(Gravity.CENTER_VERTICAL);
        topBarV.setBackgroundColor(0xF2000000);
        topBarV.setPadding(u.dp(8), 0, u.dp(10), 0);
        addChrome(topBarV, gp(-1, topH, Gravity.TOP));
    }

    private void ubuTopContent() {
        topBarV.removeAllViews();
        TextView act = u.tv("Aktivitas", 12, 0xFFFFFFFF, true);
        act.setPadding(u.dp(12), u.dp(3), u.dp(12), u.dp(3));
        act.setBackground(u.rr(startOpen ? 0x44FFFFFF : 0x00000000, 12));
        act.setOnClickListener(v -> { host.tick(); showApps(); });
        u.press(act);
        topBarV.addView(act);
        topBarV.addView(new View(getContext()), u.lp(0, 1, 1f));
        TextClock tc = clock("d MMM  HH:mm", 12, 0xFFFFFFFF, true);
        tc.setOnClickListener(v -> { host.tick(); host.quick(); });
        topBarV.addView(tc);
        topBarV.addView(new View(getContext()), u.lp(0, 1, 1f));
        topBarV.addView(u.tv(batteryText(), 11, 0xFFFFFFFF, false), u.lpm(-2, -2, 0, 0, 10, 0));
        TextView pw = u.tv("⏻", 14, 0xFFFFFFFF, true);
        pw.setOnClickListener(v -> menuAt(v, new String[]{"Pengaturan…", "Ganti gaya desktop…", "Mulai ulang"},
                new Runnable[]{this::openSettings, this::styleMenu, this::boot}));
        u.press(pw);
        topBarV.addView(pw);
    }

    private LinearLayout sideBox;
    private LinearLayout sideList;

    private void ubuSide() {
        sideBox = u.vbox();
        sideBox.setTag("side");
        sideBox.setBackgroundColor(0xCC1C1C1F);
        sideBox.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
        sideBox.setElevation(u.dp(6));
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sideList = u.vbox();
        sv.addView(sideList);
        sideBox.addView(sv, u.lp(-1, 0, 1f));
        TextView apps = u.tv("☰", 18, 0xFFFFFFFF, true);
        apps.setGravity(Gravity.CENTER);
        apps.setBackground(u.rr(0x33FFFFFF, 12));
        apps.setOnClickListener(v -> { host.tick(); showApps(); });
        u.press(apps);
        sideBox.addView(apps, u.lpm(-1, u.dp(34), 0, 6, 0, 0));
        LayoutParams lp = new LayoutParams(leftW, -1);
        lp.gravity = Gravity.START;
        lp.topMargin = topH;
        addChrome(sideBox, lp);
    }

    private void ubuSideContent() {
        sideList.removeAllViews();
        for (final Object it : pinned(pins(3))) {
            FrameLayout f = new FrameLayout(getContext());
            boolean run = running(it);
            boolean foc = it instanceof Integer && focused != null && !focused.min && focused.page == (Integer) it;
            if (foc) f.setBackground(u.rr(0x33FFFFFF, 10));
            f.addView(dockIcon(it, 26), new LayoutParams(u.dp(26), u.dp(26), Gravity.CENTER));
            if (run) {
                View bar = new View(getContext());
                bar.setBackground(u.rr(0xFFE95420, 2));
                f.addView(bar, new LayoutParams(u.dp(3), u.dp(14), Gravity.START | Gravity.CENTER_VERTICAL));
            }
            f.setOnClickListener(v -> activate(it));
            f.setOnLongClickListener(v -> { if (it instanceof GameInfo) host.gameMenu((GameInfo) it); return true; });
            u.press(f);
            sideList.addView(f, u.lpm(-1, u.dp(38), 0, 0, 0, 4));
        }
    }

    // ---- Chromebook: rak di bawah (peluncur bulat, ikon, area status)
    private LinearLayout statusPill;

    private void chrShelf() {
        LinearLayout shelf = u.hbox();
        dockRow = shelf;
        shelf.setGravity(Gravity.CENTER_VERTICAL);
        shelf.setPadding(u.dp(8), u.dp(4), u.dp(8), u.dp(4));
        shelf.setBackground(u.rr(0xE61F222B, 26));
        shelf.setElevation(u.dp(8));
        addChrome(shelf, gp(-2, u.dp(38), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
    }

    private void chrContent() {
        dockRow.removeAllViews();
        TextView ln = u.tv("●", 14, 0xFFFFFFFF, true);
        ln.setGravity(Gravity.CENTER);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0x33FFFFFF);
        ring.setStroke(u.dp(2), 0xFFFFFFFF);
        ln.setBackground(ring);
        ln.setOnClickListener(v -> { host.tick(); showApps(); });
        u.press(ln);
        dockRow.addView(ln, u.lpm(u.dp(32), u.dp(32), 0, 0, 8, 0));
        for (final Object it : pinned(pins(2))) {
            LinearLayout item = u.vbox();
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.addView(dockIcon(it, 26), new LinearLayout.LayoutParams(u.dp(26), u.dp(26)));
            View dot = new View(getContext());
            dot.setBackground(u.rr(running(it) ? 0xFFFFFFFF : 0x00000000, 2));
            item.addView(dot, u.lpm(u.dp(running(it) ? 12 : 4), u.dp(3), 0, 1, 0, 0));
            item.setOnClickListener(v -> activate(it));
            item.setOnLongClickListener(v -> { if (it instanceof GameInfo) host.gameMenu((GameInfo) it); return true; });
            u.press(item);
            dockRow.addView(item, u.lpm(-2, -2, 0, 0, 8, 0));
        }
    }

    private void toast(String s) {
        I18n.makeText(getContext(), s, android.widget.Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- peluncur aplikasi per gaya

    private void showApps() {
        switch (style) {
            case MAC: launchpad(); break;
            case UBU: activities(); break;
            case CHR: chrLauncher(); break;
            case CLS: clsStart(); break;
            default: toggleStart(); break;
        }
    }

    private void openOverlay(int scrimColor) {
        gridTab = 0;
        stopQsRx();
        overlay.removeAllViews();
        overlay.setVisibility(VISIBLE);
        startOpen = true;
        View scrim = new View(getContext());
        scrim.setBackgroundColor(scrimColor);
        scrim.setOnClickListener(v -> closeOverlay());
        overlay.addView(scrim, new LayoutParams(-1, -1));
    }

    private EditText searchBox(String hint, int bgColor, int textColor, int radius) {
        EditText et = new I18nEditText(getContext());
        et.setHint(hint);
        et.setHintTextColor(u.muted);
        et.setTextColor(textColor);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setPadding(u.dp(14), u.dp(6), u.dp(14), u.dp(6));
        et.setBackground(u.rr(bgColor, radius));
        return et;
    }

    private void onType(EditText et, final Runnable r) {
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) { r.run(); }
        });
    }

    /** kisi ikon aplikasi untuk peluncur (Launchpad, Aktivitas, Chromebook, menu Start) */
    /** tab Launchpad: 0 semua, 1 game, 2 aplikasi lain */
    private int gridTab;

    private void appGrid(LinearLayout res, String q, int cols, int icon, int textColor, boolean header) {
        res.removeAllViews();
        String s = q.trim().toLowerCase();
        List<GameInfo> src = new ArrayList<>();
        if (gridTab != 2) src.addAll(deskGames());
        if ((!s.isEmpty() || style != WIN || winAllApps) && gridTab != 1) src.addAll(host.others());
        if (header) res.addView(u.tv(s.isEmpty() ? "GAME" : "HASIL", 10, u.muted, true), u.lpm(-2, -2, 2, 0, 0, 4));
        LinearLayout row = null;
        int n = 0;
        for (final GameInfo g : src) {
            if (!s.isEmpty() && !g.label.toLowerCase().contains(s)) continue;
            if (n % cols == 0) {
                row = u.hbox();
                res.addView(row, u.lpm(-1, -2, 0, 0, 0, 4));
            }
            LinearLayout c = u.vbox();
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(u.dp(2), u.dp(4), u.dp(2), u.dp(4));
            ImageView iv = new ImageView(getContext());
            iv.setImageDrawable(host.cover(g));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(u.rr(0xFF0B0C12, 9));
            roundClip(iv, style == CLS ? 0 : 9);
            c.addView(iv, new LinearLayout.LayoutParams(u.dp(icon), u.dp(icon)));
            TextView t = u.tv(g.label, 10, textColor, false);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER);
            c.addView(t, u.lpm(u.dp(icon + 28), -2, 0, 2, 0, 0));
            c.setOnClickListener(v -> { closeOverlay(); host.launch(g); });
            c.setOnLongClickListener(v -> { closeOverlay(); host.gameMenu(g); return true; });
            u.press(c);
            row.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            n++;
        }
        if (n == 0) res.addView(u.tv("Tidak ditemukan.", 12, u.muted, false), u.lpm(-2, -2, 2, 6, 0, 0));
        else while (n % cols != 0 && row != null) {
            row.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1f));
            n++;
        }
    }

    private void fillResults(LinearLayout res, String q) { appGrid(res, q, 3, 36, u.text, true); }

    private void fadeIn(View v) {
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(200).start();
    }

    // Mac: Mission Control — semua jendela terbuka sebagai kartu (geser ke atas di dock untuk membuka)
    private void missionControl() {
        openOverlay(0xDD090B12);
        final LinearLayout box = u.vbox();
        box.setGravity(Gravity.CENTER);
        TextView head = u.tv("Mission Control", 13, 0xCCFFFFFF, true);
        box.addView(head, u.lpm(-2, -2, 0, 0, 0, 10));
        if (wins.isEmpty()) {
            box.addView(u.tv("Belum ada jendela terbuka. Buka aplikasi dari dock.", 12, 0x99FFFFFF, false));
        } else {
            int n = wins.size();
            int per = n <= 3 ? n : (n + 1) / 2;
            int rowsN = (n + per - 1) / per;
            int availH = getHeight() - insT - insB - topH - botH - u.dp(70);
            int ch = Math.min(u.dp(142), availH / rowsN - u.dp(30));
            ch = Math.max(u.dp(50), ch);
            int cw = Math.min(ch * 4 / 3, (getWidth() - insL - insR - u.dp(80)) / Math.max(1, per) - u.dp(12));
            LinearLayout row = null;
            for (int i = 0; i < n; i++) {
                if (i % per == 0) {
                    row = u.hbox();
                    row.setGravity(Gravity.CENTER);
                    box.addView(row, u.lpm(-2, -2, 0, 0, 0, 10));
                }
                final Win w = wins.get(i);
                FrameLayout card = new FrameLayout(getContext());
                GradientDrawable cg = u.rr(0xFF1A1D28, 12);
                cg.setStroke(u.dp(w == focused && !w.min ? 2 : 1), w == focused && !w.min ? u.accent : 0x44FFFFFF);
                card.setBackground(cg);
                boolean shown = false;
                if (!w.min && w.frame != null && w.frame.getWidth() > 0) {
                    try {
                        float sc = (float) cw / w.frame.getWidth();
                        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(cw, Math.max(1, (int) (w.frame.getHeight() * sc)), android.graphics.Bitmap.Config.ARGB_8888);
                        android.graphics.Canvas cv = new android.graphics.Canvas(bm);
                        cv.scale(sc, sc);
                        w.frame.draw(cv);
                        ImageView iv = new ImageView(getContext());
                        iv.setImageBitmap(bm);
                        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        iv.setPadding(u.dp(3), u.dp(3), u.dp(3), u.dp(3));
                        card.addView(iv, new LayoutParams(-1, -1));
                        shown = true;
                    } catch (Throwable ignored) { }
                }
                if (!shown) {
                    TextView gl = u.tv(GLYPH[w.page], 30, u.accent, true);
                    gl.setGravity(Gravity.CENTER);
                    card.addView(gl, new LayoutParams(-1, -1));
                }
                TextView x = u.tv("×", 14, 0xFF05060A, true);
                x.setGravity(Gravity.CENTER);
                GradientDrawable xg = new GradientDrawable();
                xg.setShape(GradientDrawable.OVAL);
                xg.setColor(0xFFFF5F57);
                x.setBackground(xg);
                x.setOnClickListener(v -> { host.tick(); close(w); missionControl(); });
                card.addView(x, new LayoutParams(u.dp(22), u.dp(22), Gravity.TOP | Gravity.START));
                card.setOnClickListener(v -> { closeOverlay(); host.tick(); if (w.min) restore(w); else focus(w); });
                LinearLayout cell = u.vbox();
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.addView(card, new LinearLayout.LayoutParams(cw, ch));
                TextView nm = u.tv(TITLES[w.page] + (w.min ? " · " + I18n.t("diperkecil") : ""), 11, 0xFFFFFFFF, true);
                nm.setGravity(Gravity.CENTER);
                cell.addView(nm, u.lpm(-2, -2, 0, 5, 0, 0));
                row.addView(cell, u.lpm(-2, -2, 6, 0, 6, 0));
            }
        }
        LayoutParams lp = new LayoutParams(-1, -1);
        lp.leftMargin = insL + u.dp(30);
        lp.rightMargin = insR + u.dp(30);
        lp.topMargin = insT + topH + u.dp(6);
        lp.bottomMargin = insB + botH + u.dp(6);
        overlay.addView(box, lp);
        box.setScaleX(1.1f);
        box.setScaleY(1.1f);
        box.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(EASE).start();
        fadeIn(box);
    }

    // Mac: Launchpad layar penuh
    private void launchpad() {
        openOverlay(0x40000000);
        LinearLayout box = u.vbox();
        box.setPadding(u.dp(14), u.dp(10), u.dp(14), u.dp(10));
        GradientDrawable bg = u.rr(0xF0C3CEE4, 22);
        bg.setStroke(u.dp(1), 0x88FFFFFF);
        box.setBackground(bg);
        box.setElevation(u.dp(16));
        TextView head = u.tv("Aplikasi", 15, 0xFF11131A, false);
        box.addView(head, u.lpm(-2, -2, 2, 0, 0, 6));
        final EditText et = searchBox("⌕  Cari", 0x55FFFFFF, 0xFF11131A, 14);
        et.setHintTextColor(0x99333845);
        box.addView(et, u.lpm(-1, -2, 0, 0, 0, 8));
        final LinearLayout res = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(res);
        box.addView(sv, u.lp(-1, 0, 1f));
        final int cols = 5;
        gridTab = 0;
        final Runnable[] redo = new Runnable[1];
        final LinearLayout tabs = u.hbox();
        final String[] tn = {"Semua", "Game", "Lainnya"};
        final TextView[] tv = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int k = i;
            tv[i] = u.tv(tn[i], 11, 0xFF11131A, true);
            tv[i].setPadding(u.dp(12), u.dp(4), u.dp(12), u.dp(4));
            tv[i].setOnClickListener(v -> {
                gridTab = k;
                for (int j = 0; j < 3; j++) tv[j].setBackground(u.rr(j == k ? 0x88FFFFFF : 0x22FFFFFF, 12));
                redo[0].run();
            });
            tabs.addView(tv[i], u.lpm(-2, -2, 0, 0, 6, 0));
        }
        for (int j = 0; j < 3; j++) tv[j].setBackground(u.rr(j == 0 ? 0x88FFFFFF : 0x22FFFFFF, 12));
        box.addView(tabs, 2, u.lpm(-2, -2, 0, 0, 0, 6));
        redo[0] = () -> appGrid(res, et.getText().toString(), cols, 40, 0xFF11131A, false);
        redo[0].run();
        onType(et, redo[0]);
        int availH = Math.max(u.dp(140), getHeight() - insT - insB - topH - botH - u.dp(24));
        LayoutParams lp = new LayoutParams(Math.min(u.dp(400), getWidth() - insL - insR - u.dp(40)), Math.min(availH, u.dp(360)));
        lp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        lp.topMargin = insT + topH + u.dp(12);
        overlay.addView(box, lp);
        box.setScaleX(1.06f);
        box.setScaleY(1.06f);
        box.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
        fadeIn(box);
    }

    // Ubuntu: ikhtisar Aktivitas (cari, jendela terbuka, semua aplikasi)
    private void activities() {
        openOverlay(0xEE1B0F1A);
        LinearLayout box = u.vbox();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        final EditText et = searchBox("⌕  Ketik untuk mencari", 0x33FFFFFF, 0xFFFFFFFF, 20);
        box.addView(et, u.lpm(u.dp(260), -2, 0, 0, 0, 8));
        if (!wins.isEmpty()) {
            LinearLayout cards = u.hbox();
            cards.setGravity(Gravity.CENTER);
            for (final Win w : wins) {
                LinearLayout c = u.vbox();
                c.setGravity(Gravity.CENTER);
                c.setPadding(u.dp(14), u.dp(10), u.dp(14), u.dp(10));
                c.setBackground(u.rr(0x33FFFFFF, 10));
                c.addView(u.tv(GLYPH[w.page], 20, u.accent, true));
                c.addView(u.tv(TITLES[w.page], 11, 0xFFFFFFFF, true));
                c.setOnClickListener(v -> { closeOverlay(); host.tick(); if (w.min) restore(w); else focus(w); });
                u.press(c);
                cards.addView(c, u.lpm(-2, -2, 4, 0, 4, 0));
            }
            box.addView(cards, u.lpm(-2, -2, 0, 0, 0, 8));
        }
        final LinearLayout res = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(res);
        box.addView(sv, u.lp(-1, 0, 1f));
        final int cols = Math.max(4, Math.min(8, (getWidth() - insL - insR - leftW - u.dp(60)) / u.dp(84)));
        appGrid(res, "", cols, 44, 0xFFFFFFFF, false);
        onType(et, () -> appGrid(res, et.getText().toString(), cols, 44, 0xFFFFFFFF, false));
        LayoutParams lp = new LayoutParams(-1, -1);
        lp.leftMargin = insL + leftW + u.dp(20);
        lp.rightMargin = insR + u.dp(20);
        lp.topMargin = insT + topH + u.dp(8);
        lp.bottomMargin = insB + u.dp(8);
        overlay.addView(box, lp);
        fadeIn(box);
    }

    // Chromebook: peluncur gelembung di kiri bawah
    private void chrLauncher() {
        openOverlay(0x33000000);
        LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(8));
        panel.setBackground(u.rr(0xF21F222B, 24));
        panel.setElevation(u.dp(14));
        final EditText et = searchBox("⌕  Cari game dan aplikasi", 0x26FFFFFF, u.text, 22);
        panel.addView(et, u.lpm(-1, -2, 0, 0, 0, 6));
        final LinearLayout res = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(res);
        panel.addView(sv, u.lp(-1, 0, 1f));
        appGrid(res, "", 4, 38, u.text, true);
        onType(et, () -> appGrid(res, et.getText().toString(), 4, 38, u.text, true));
        int availH = Math.max(u.dp(120), getHeight() - insT - insB - botH - u.dp(20));
        LayoutParams lp = new LayoutParams(u.dp(340), Math.min(availH, u.dp(280)));
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.leftMargin = insL + u.dp(10);
        lp.bottomMargin = insB + botH + u.dp(10);
        overlay.addView(panel, lp);
        panel.setPivotX(0);
        panel.setPivotY(lp.height);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.setAlpha(0f);
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
    }

    // ---------------------------------------------------------------- menu Start (Windows)

    private void toggleStart() {
        if (startOpen) { closeOverlay(); return; }
        if (style == WIN) { winSearch(); return; }
        openOverlay(0x00000000);
        int availH = Math.max(u.dp(120), getHeight() - insT - insB - botH - u.dp(20));
        final LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(12), u.dp(10), u.dp(12), u.dp(8));
        GradientDrawable g = u.rr(0xF2101218, 18);
        g.setStroke(u.dp(1), 0x33FFFFFF);
        panel.setBackground(g);
        panel.setElevation(u.dp(14));
        final EditText et = searchBox("Cari aplikasi dan game", 0x22FFFFFF, u.text, 16);
        panel.addView(et, u.lpm(-1, -2, 0, 0, 0, 8));

        LinearLayout row = u.hbox();
        LinearLayout nav = u.vbox();
        Object[][] items = {
                {"▦  Pustaka", 1}, {"▲  Statistik", 2}, {"◎  Fokus", 3}, {"▣  Album", 5}, {"✦  Studio", 4}};
        for (final Object[] it : items) {
            TextView t = u.tv((String) it[0], 12, u.text, true);
            t.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
            t.setOnClickListener(v -> { closeOverlay(); host.tick(); open((Integer) it[1]); });
            u.press(t);
            nav.addView(t, u.lpm(-1, -2, 0, 0, 0, 2));
        }
        TextView rnd = u.tv("⚄  Acak game", 12, u.text, true);
        rnd.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
        rnd.setOnClickListener(v -> { closeOverlay(); host.random(); });
        u.press(rnd);
        nav.addView(rnd, u.lpm(-1, -2, 0, 0, 0, 2));
        TextView miru = u.tv("♥  Miru (AI)", 12, u.text, true);
        miru.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
        miru.setOnClickListener(v -> { closeOverlay(); host.miru(); });
        u.press(miru);
        nav.addView(miru, u.lpm(-1, -2, 0, 0, 0, 2));
        TextView bot = u.tv("⌘  Asisten offline", 12, u.text, true);
        bot.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
        bot.setOnClickListener(v -> { closeOverlay(); host.assistant(); });
        u.press(bot);
        nav.addView(bot, u.lpm(-1, -2, 0, 0, 0, 2));
        TextView set = u.tv("⚙  Pengaturan", 12, u.text, true);
        set.setPadding(u.dp(10), u.dp(7), u.dp(10), u.dp(7));
        set.setOnClickListener(v -> { closeOverlay(); host.settings(); });
        u.press(set);
        nav.addView(set);
        ScrollView ns = new ScrollView(getContext());
        ns.setVerticalScrollBarEnabled(false);
        ns.addView(nav);
        row.addView(ns, u.lpm(u.dp(116), -1, 0, 0, 8, 0));

        final LinearLayout res = u.vbox();
        ScrollView rs = new ScrollView(getContext());
        rs.setVerticalScrollBarEnabled(false);
        rs.addView(res);
        row.addView(rs, u.lp(0, -1, 1f));
        panel.addView(row, u.lp(-1, 0, 1f));

        LinearLayout foot = u.hbox();
        foot.setGravity(Gravity.CENTER_VERTICAL);
        View av = avatar(26, 12, true);
        foot.addView(av, new LinearLayout.LayoutParams(u.dp(26), u.dp(26)));
        foot.addView(u.tv(who(), 12, u.text, true), u.lpm(-2, -2, 8, 0, 0, 0));
        foot.addView(new View(getContext()), u.lp(0, 1, 1f));
        TextView pw = u.tv("⏻", 18, u.muted, true);
        pw.setPadding(u.dp(10), u.dp(2), u.dp(4), u.dp(2));
        pw.setOnClickListener(v -> {
            host.tick();
            int[] loc = new int[2];
            v.getLocationInWindow(loc);
            int[] base = new int[2];
            overlay.getLocationInWindow(base);
            ctxMenu(Math.max(0, loc[0] - base[0] - u.dp(60)), Math.max(0, loc[1] - base[1] - u.dp(170)),
                    new String[]{"Ganti gaya desktop…", "Mulai ulang"},
                    new Runnable[]{this::styleMenu, this::boot});
        });
        u.press(pw);
        foot.addView(pw);
        panel.addView(foot, u.lpm(-1, -2, 0, 6, 0, 0));

        fillResults(res, "");
        onType(et, () -> fillResults(res, et.getText().toString()));
        int h = Math.min(availH, u.dp(280));
        LayoutParams lp = new LayoutParams(u.dp(360), h);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.leftMargin = insL + u.dp(10);
        lp.bottomMargin = insB + botH + u.dp(10);
        overlay.addView(panel, lp);
        panel.setPivotX(0);
        panel.setPivotY(h);
        panel.setAlpha(0f);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.setTranslationY(u.dp(16));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private String appName(Object it) {
        if (it instanceof Integer) {
            int p = (Integer) it;
            return p == 6 ? "Pengaturan" : p == 7 ? "Miru" : p == 10 ? "Konsol" : TITLES[p];
        }
        return ((GameInfo) it).label;
    }

    private View winSearchBar(final EditText et) {
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(u.rr(0x26FFFFFF, 22));
        bar.setPadding(u.dp(14), 0, u.dp(4), 0);
        bar.addView(u.tv("\u2315", 16, u.text, false), u.lpm(-2, -2, 0, 0, 4, 0));
        et.setBackground(null);
        et.setPadding(u.dp(6), u.dp(8), u.dp(6), u.dp(8));
        bar.addView(et, u.lp(0, -2, 1f));
        return bar;
    }

    private void winPlace(View panel, int pw, int h) {
        LayoutParams lp = new LayoutParams(pw, h);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = insB + botH + u.dp(3);
        overlay.addView(panel, lp);
        panel.setPivotX(pw / 2f);
        panel.setPivotY(h);
        panel.setAlpha(0f);
        panel.setScaleX(0.94f);
        panel.setScaleY(0.94f);
        panel.setTranslationY(u.dp(30));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(300)
                .setInterpolator(EASE).withLayer().start();
    }

    private void listRow(LinearLayout into, final Object it, int iconDp) {
        LinearLayout r = u.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(u.dp(8), u.dp(6), u.dp(8), u.dp(6));
        r.addView(dockIcon(it, iconDp), new LinearLayout.LayoutParams(u.dp(iconDp), u.dp(iconDp)));
        TextView t = u.tv(appName(it), 13, u.text, false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t, u.lpm(-2, -2, 12, 0, 0, 0));
        r.setOnClickListener(v -> { closeOverlay(); activate(it); });
        u.press(r);
        into.addView(r);
    }

    private List<Object> allItems() {
        List<Object> items = new ArrayList<>();
        for (int p : new int[]{1, 2, 3, 5, 8, 9, 6, 7, 10}) items.add(p);
        items.addAll(deskGames());
        List<GameInfo> o = new ArrayList<>(host.others());
        Collections.sort(o, (a, b) -> a.label.compareToIgnoreCase(b.label));
        items.addAll(o);
        return items;
    }

    /** Pencarian (pill "Cari"): kolom pencarian di atas, pencarian cepat di kiri, kartu tips di kanan */
    private void winSearch() {
        winAllApps = false;
        openOverlay(0x00000000);
        int availH = Math.max(u.dp(180), getHeight() - insT - insB - botH - u.dp(24));
        int pw = Math.min(u.dp(520), Math.max(u.dp(260), getWidth() - insL - insR - u.dp(24)));
        final boolean wide = pw >= u.dp(420);
        final LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
        GradientDrawable g = u.rr(0xF2181B24, 14);
        g.setStroke(u.dp(1), 0x28FFFFFF);
        panel.setBackground(g);
        panel.setElevation(u.dp(16));

        final EditText et = searchBox("Ketik di sini untuk mencari", 0x00000000, u.text, 22);
        panel.addView(winSearchBar(et), u.lpm(-1, u.dp(44), 0, 0, 0, 10));

        LinearLayout body = u.hbox();
        final LinearLayout content = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content);
        body.addView(sv, u.lp(0, -1, 1f));
        final LinearLayout rc = u.vbox();
        if (wide) {
            rc.setPadding(u.dp(12), 0, 0, 0);
            LinearLayout card = u.vbox();
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(u.dp(14), u.dp(18), u.dp(14), u.dp(12));
            card.setBackground(u.rr(0x1FFFFFFF, 12));
            card.addView(dockIcon(1, 56), new LinearLayout.LayoutParams(u.dp(56), u.dp(56)));
            TextView tt = u.tv("Tips", 17, u.text, false);
            tt.setGravity(Gravity.CENTER);
            card.addView(tt, u.lpm(-2, -2, 0, 12, 0, 0));
            TextView ts = u.tv("Pencarian cepat", 11, u.muted, false);
            ts.setGravity(Gravity.CENTER);
            card.addView(ts, u.lpm(-2, -2, 0, 2, 0, 0));
            View sep = new View(getContext());
            sep.setBackgroundColor(0x22FFFFFF);
            card.addView(sep, u.lpm(-1, 1, 4, 14, 4, 6));
            View r1 = powerRow("\u25D0", "Personalisasi", () -> { closeOverlay(); openPersonal(); });
            View r2 = powerRow("\u25C6", "Ganti gaya desktop", () -> { closeOverlay(); styleMenu(); });
            card.addView(r1, u.lp(-1, -2, 0f));
            card.addView(r2, u.lp(-1, -2, 0f));
            String[] tips = {
                    "Tahan lama di desktop untuk membuka menu: Tambah ikon, Segarkan, Personalisasi.",
                    "Ketuk ikon Wi-Fi di kanan bawah untuk volume, kecerahan, dan suhu HP.",
                    "Tahan ikon lalu geser untuk memindahkannya di desktop atau bilah tugas.",
                    "Ganti gaya desktop kapan saja dari Pengaturan \u203A Personalisasi."};
            TextView tip = u.tv(tips[(int) ((System.currentTimeMillis() / 3600000L) % tips.length)], 10, u.muted, false);
            card.addView(tip, u.lpm(-1, -2, 8, 8, 8, 0));
            rc.addView(card, u.lp(-1, -2, 0f));
            body.addView(rc, new LinearLayout.LayoutParams(u.dp(210), -1));
        }
        panel.addView(body, u.lp(-1, 0, 1f));

        final Runnable redraw = () -> {
            String q = et.getText().toString().trim().toLowerCase();
            content.removeAllViews();
            rc.setVisibility(q.isEmpty() ? VISIBLE : GONE);
            if (q.isEmpty()) {
                content.addView(u.tv("Pencarian cepat", 13, u.text, true), u.lpm(-2, -2, 8, 4, 0, 6));
                for (int p : new int[]{1, 6, 2, 8, 9}) listRow(content, p, 26);
            } else {
                content.addView(u.tv("Hasil", 13, u.text, true), u.lpm(-2, -2, 8, 4, 0, 6));
                int n = 0;
                for (Object it : allItems()) {
                    if (!appName(it).toLowerCase().contains(q)) continue;
                    listRow(content, it, 26);
                    if (++n >= 40) break;
                }
                if (n == 0) content.addView(u.tv("Tidak ditemukan.", 12, u.muted, false), u.lpm(-2, -2, 8, 6, 0, 0));
            }
        };
        onType(et, redraw);
        content.post(redraw);
        winPlace(panel, pw, Math.min(availH, u.dp(400)));
    }

    private boolean startRecent;
    private boolean startDesc;

    /** menu Start (tombol logo): daftar Aplikasi, bilah profil dan tombol daya di bawah */
    private void winStart() {
        winAllApps = false;
        openOverlay(0x00000000);
        int availH = Math.max(u.dp(180), getHeight() - insT - insB - botH - u.dp(24));
        final int pw = Math.min(u.dp(520), Math.max(u.dp(260), getWidth() - insL - insR - u.dp(24)));
        final int cols = pw >= u.dp(440) ? 5 : 4;
        final LinearLayout panel = u.vbox();
        GradientDrawable g = u.rr(0xF2181B24, 14);
        g.setStroke(u.dp(1), 0x28FFFFFF);
        panel.setBackground(g);
        panel.setElevation(u.dp(16));
        roundClip(panel, 14);

        final EditText et = searchBox("Ketik di sini untuk mencari", 0x00000000, u.text, 22);
        LinearLayout top = u.vbox();
        top.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(8));
        top.addView(winSearchBar(et), u.lp(-1, u.dp(44), 0f));
        panel.addView(top);

        LinearLayout mid = u.vbox();
        mid.setPadding(u.dp(22), u.dp(8), u.dp(22), 0);
        LinearLayout hd = u.hbox();
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.addView(u.tv("Aplikasi", 14, u.text, true), u.lp(0, -2, 1f));
        final TextView sortBtn = u.tv("\u21C5", 14, u.text, true);
        sortBtn.setGravity(Gravity.CENTER);
        sortBtn.setBackground(u.rr(0x1FFFFFFF, 8));
        hd.addView(sortBtn, u.lpm(u.dp(34), u.dp(30), 0, 0, 8, 0));
        final TextView modeBtn = u.tv("Nama \u2304", 11, u.text, false);
        modeBtn.setGravity(Gravity.CENTER);
        modeBtn.setPadding(u.dp(12), 0, u.dp(12), 0);
        modeBtn.setBackground(u.rr(0x1FFFFFFF, 8));
        hd.addView(modeBtn, new LinearLayout.LayoutParams(-2, u.dp(30)));
        mid.addView(hd, u.lpm(-1, -2, 0, 0, 0, 6));
        final LinearLayout content = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content);
        mid.addView(sv, u.lp(-1, 0, 1f));
        panel.addView(mid, u.lp(-1, 0, 1f));

        LinearLayout bot = u.hbox();
        bot.setGravity(Gravity.CENTER_VERTICAL);
        bot.setBackgroundColor(0x33000000);
        bot.setPadding(u.dp(22), u.dp(8), u.dp(14), u.dp(8));
        View av = avatar(32, 12, true);
        bot.addView(av, new LinearLayout.LayoutParams(u.dp(32), u.dp(32)));
        bot.addView(u.tv(who(), 12, u.text, false), u.lpm(0, -2, 12, 0, 0, 0));
        ((LinearLayout.LayoutParams) bot.getChildAt(1).getLayoutParams()).weight = 1f;
        final FrameLayout pw2 = new FrameLayout(getContext());
        pw2.addView(new GIcon(getContext(), 0, u.text), new FrameLayout.LayoutParams(u.dp(20), u.dp(20), Gravity.CENTER));
        u.press(pw2);
        bot.addView(pw2, new LinearLayout.LayoutParams(u.dp(40), u.dp(36)));
        panel.addView(bot, new LinearLayout.LayoutParams(-1, -2));

        final Runnable redraw = () -> {
            String q = et.getText().toString().trim().toLowerCase();
            List<Object> items = new ArrayList<>();
            for (Object it : allItems()) if (q.isEmpty() || appName(it).toLowerCase().contains(q)) items.add(it);
            final boolean desc = startDesc;
            if (startRecent) {
                Collections.sort(items, (a, b) -> {
                    long la = a instanceof GameInfo ? store.lastPlayed(((GameInfo) a).pkg) : 0L;
                    long lb = b instanceof GameInfo ? store.lastPlayed(((GameInfo) b).pkg) : 0L;
                    return desc ? Long.compare(la, lb) : Long.compare(lb, la);
                });
            } else {
                Collections.sort(items, (a, b) -> desc ? appName(b).compareToIgnoreCase(appName(a)) : appName(a).compareToIgnoreCase(appName(b)));
            }
            content.removeAllViews();
            if (items.isEmpty()) content.addView(u.tv("Tidak ditemukan.", 12, u.muted, false), u.lpm(-2, -2, 2, 6, 0, 0));
            for (int i = 0; i < items.size(); i += cols) {
                LinearLayout row = u.hbox();
                for (int k = 0; k < cols; k++) {
                    if (i + k >= items.size()) { row.addView(new View(getContext()), u.lp(0, 1, 1f)); continue; }
                    final Object it = items.get(i + k);
                    LinearLayout cell = u.vbox();
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.setPadding(u.dp(2), u.dp(8), u.dp(2), u.dp(6));
                    cell.addView(dockIcon(it, 34), new LinearLayout.LayoutParams(u.dp(34), u.dp(34)));
                    TextView t = u.tv(appName(it), 10, u.text, false);
                    t.setSingleLine(true);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    t.setGravity(Gravity.CENTER);
                    cell.addView(t, u.lpm(-1, -2, 0, 5, 0, 0));
                    cell.setOnClickListener(v -> { closeOverlay(); activate(it); });
                    if (it instanceof GameInfo) cell.setOnLongClickListener(v -> { closeOverlay(); host.gameMenu((GameInfo) it); return true; });
                    u.press(cell);
                    row.addView(cell, u.lp(0, -2, 1f));
                }
                content.addView(row);
            }
        };
        sortBtn.setOnClickListener(v -> { host.tick(); startDesc = !startDesc; redraw.run(); });
        modeBtn.setOnClickListener(v -> {
            host.tick();
            startRecent = !startRecent;
            modeBtn.setText(startRecent ? "Terakhir \u2304" : "Nama \u2304");
            redraw.run();
        });
        modeBtn.setText(startRecent ? "Terakhir \u2304" : "Nama \u2304");
        onType(et, redraw);
        content.post(redraw);

        final View[] pop = {null};
        final int ph = Math.min(availH, u.dp(400));
        pw2.setOnClickListener(v -> {
            host.tick();
            if (pop[0] != null) { overlay.removeView(pop[0]); pop[0] = null; return; }
            LinearLayout m = u.vbox();
            m.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
            GradientDrawable mg = u.rr(0xF42A2D38, 10);
            mg.setStroke(u.dp(1), 0x28FFFFFF);
            m.setBackground(mg);
            m.setElevation(u.dp(20));
            m.addView(powerRow("\u25A3", "Mode Konsol", () -> { closeOverlay(); host.console(); }));
            m.addView(powerRow("\u21BB", "Mulai ulang desktop", () -> { closeOverlay(); boot(); }));
            m.addView(powerRow("\u25D0", "Ganti gaya desktop", () -> { closeOverlay(); styleMenu(); }));
            m.addView(powerRow("\u25C9", "Matikan AQXO", () -> {
                closeOverlay();
                if (getContext() instanceof android.app.Activity) ((android.app.Activity) getContext()).finishAffinity();
            }));
            LayoutParams lp = new LayoutParams(-2, -2);
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            int ow = overlay.getWidth() > 0 ? overlay.getWidth() : getWidth();
            lp.rightMargin = Math.max(u.dp(6), (ow - pw) / 2 + u.dp(10));
            lp.bottomMargin = insB + botH + u.dp(3) + u.dp(52);
            overlay.addView(m, lp);
            pop[0] = m;
            m.setAlpha(0f);
            m.setTranslationY(u.dp(10));
            m.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(EASE).withLayer().start();
        });
        winPlace(panel, pw, ph);
    }

    // ---------------------------------------------------------------- jendela

    private Win find(int page) {
        for (Win w : wins) if (w.page == page) return w;
        return null;
    }

    // ---- kustomisasi desktop (Studio > Desktop)
    private int iconSz() { int s = store.geti("deskIconSize", 1); if (style == WIN) return s == 0 ? 28 : s == 2 ? 38 : 32; return s == 0 ? 26 : s == 2 ? 40 : 32; }
    private int cellHdp() { int s = store.geti("deskIconSize", 1); if (style == WIN) return s == 0 ? 50 : s == 2 ? 64 : 54; return s == 0 ? 52 : s == 2 ? 68 : 58; }
    private int colWdp() { int s = store.geti("deskIconSize", 1); if (style == WIN) return s == 0 ? 52 : s == 2 ? 64 : 56; return s == 0 ? 56 : s == 2 ? 74 : 62; }
    private float lblSp() { int s = store.geti("deskIconSize", 1); return s == 0 ? 8f : s == 2 ? 10f : 9f; }
    private boolean labels() { return store.getb("deskLabels", true); }
    private boolean iconsRight() { return store.geti("deskIconSide", style == MAC ? 1 : 0) == 1; }
    private int pins(int def) { int v = store.geti("deskPins", -1); return v < 0 ? def : v; }

    private int winRadius() {
        int r = store.geti("winRound", -1);
        return r < 0 ? radius() : r == 0 ? 3 : r == 1 ? 12 : 22;
    }

    private int winAlpha(int base) {
        int pct = store.geti("winAlpha", 96);
        int a = Math.round(((base >>> 24) & 0xFF) * pct / 96f);
        return (Math.min(255, a) << 24) | (base & 0xFFFFFF);
    }

    /** transparansi bilah: hanya latar bilah yang berubah, ikon dan teks tetap jelas */
    private void applyBarAlpha() {
        if (style == CLS) return;
        int pct = store.geti("barAlpha", 100);
        for (View v : chrome) {
            Drawable bg = v.getBackground();
            if (bg != null) { bg = bg.mutate(); bg.setAlpha(Math.round(255 * pct / 100f)); }
        }
    }

    private int radius() { return style == CLS ? 0 : style == UBU ? 10 : style == CHR ? 12 : style == MAC ? 16 : 14; }

    private int titleH() { return u.dp(style == CLS ? 24 : 30); }

    private void open(final int page) {
        if (page == 10) { host.console(); return; }
        if (page == 6 && style != WIN && style != MAC) { host.settings(); return; }
        if (!((page >= 1 && page <= 6) || page == 8 || page == 9)) return;
        Win ex = find(page);
        if (ex != null) {
            if (ex.min) restore(ex);
            else focus(ex);
            if (page == 4 || page == 6) fill(ex);
            return;
        }
        final Win w = new Win();
        w.page = page;
        int aw = winLayer.getWidth();
        int ah = winLayer.getHeight();
        if (aw <= 0 || ah <= 0) { winLayer.post(() -> open(page)); return; }
        boolean setWin = page == 6 && (style == WIN || style == MAC);
        boolean lock = style == WIN && !store.getb("winFloat", false);
        boolean compact = ah < u.dp(330) && !lock;
        boolean big = style == MAC && !compact && !store.getb("winFloat", false);
        w.w = compact ? aw : big ? Math.min(aw - u.dp(12), u.dp(820)) : Math.min(aw, u.dp(560));
        w.h = compact ? ah : lock ? Math.min(ah - u.dp(8), u.dp(300)) : big ? ah - u.dp(6) : Math.min(ah, u.dp(300));
        int off = lock ? u.dp(14) : u.dp(14) * wins.size();
        w.x = compact ? 0 : Math.max(0, Math.min(aw - w.w, (aw - w.w) / 2 + off - u.dp(14)));
        w.y = compact ? 0 : Math.max(0, Math.min(ah - w.h, (ah - w.h) / 2 + off - u.dp(14)));
        w.max = compact;
        if (lock) w.max = true;

        final WinFrame f = new WinFrame(getContext());
        f.win = w;
        if (style == CLS) {
            f.setBackground(bevel(true));
        } else {
            GradientDrawable bg = u.rr(winAlpha(style == CHR ? 0xFA14161C : style == MAC ? 0xF51F2024 : 0xF40E1016), (lock && w.max) ? 0 : winRadius());
            if (style != WIN) bg.setStroke(u.dp(1), 0x44FFFFFF);
            f.setBackground(bg);
        }
        f.setElevation(u.dp(12));
        f.rad = u.dp((lock && w.max) ? 0 : winRadius());
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View vw, android.graphics.Outline o) {
                o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), ((WinFrame) vw).rad);
            }
        });
        f.setClipToOutline(true);

        View title = titleBar(w);
        w.titleBar = title;
        int th = titleH();
        int inset = style == CLS ? u.dp(3) : 0;
        LayoutParams tl = new LayoutParams(-1, th);
        tl.leftMargin = inset; tl.topMargin = inset; tl.rightMargin = inset;
        f.addView(title, tl);
        dragTitle(title, w);

        w.body = new FrameLayout(getContext());
        if (setWin) w.body.setPadding(0, 0, 0, 0);
        else w.body.setPadding(u.dp(8), u.dp(4), u.dp(8), u.dp(6));
        if (style == CLS) w.body.setBackgroundColor(0xFF0E1016);
        LayoutParams bl = new LayoutParams(-1, -1);
        bl.topMargin = th + inset;
        bl.leftMargin = inset; bl.rightMargin = inset; bl.bottomMargin = inset;
        f.addView(w.body, bl);
        w.grip = u.tv("\u25E2", 14, u.muted, true);
        w.grip.setGravity(Gravity.END | Gravity.BOTTOM);
        w.grip.setPadding(0, 0, u.dp(2), 0);
        w.grip.setVisibility(w.max ? GONE : VISIBLE);
        f.addView(w.grip, new LayoutParams(u.dp(28), u.dp(28), Gravity.BOTTOM | Gravity.END));
        resizeGrip(w);
        w.frame = f;
        wins.add(w);
        winLayer.addView(f, frameParams(w));
        winMaxLook(w);
        focus(w);
        f.postDelayed(() -> { if (w.frame != null && w.body.getChildCount() == 0) fill(w); }, 110);
        f.setPivotX(w.w / 2f);
        f.setPivotY(style == MAC || style == UBU ? w.h / 2f : w.h);
        f.setAlpha(0f);
        f.setScaleX(0.92f);
        f.setScaleY(0.92f);
        f.setTranslationY(u.dp(18));
        f.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(300).setInterpolator(EASE).withLayer().start();
    }

    /** lampu lalu lintas Mac dengan simbol kecil di dalamnya */
    private View dotG(int color, String glyph, final Runnable r) {
        FrameLayout f = new FrameLayout(getContext());
        TextView d = new TextView(getContext());
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(1, 0x33000000);
        d.setBackground(g);
        d.setText(glyph);
        d.setTextSize(9);
        d.setTextColor(0xB3000000);
        d.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        d.setGravity(Gravity.CENTER);
        d.setIncludeFontPadding(false);
        f.addView(d, new LayoutParams(u.dp(14), u.dp(14), Gravity.CENTER));
        f.setOnClickListener(v -> { host.tick(); r.run(); });
        return f;
    }

    private View dot(int color, final Runnable r) {
        FrameLayout f = new FrameLayout(getContext());
        View d = new View(getContext());
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        d.setBackground(g);
        f.addView(d, new LayoutParams(u.dp(12), u.dp(12), Gravity.CENTER));
        f.setOnClickListener(v -> { host.tick(); r.run(); });
        return f;
    }

    private TextView clsBtn(String g, final Runnable r) {
        TextView t = u.tv(g, 11, 0xFF000000, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(bevel(true));
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        return t;
    }

    private View titleBar(final Win w) {
        LinearLayout t = u.hbox();
        t.setGravity(Gravity.CENTER_VERTICAL);
        String name = TITLES[w.page];
        switch (style) {
            case MAC: {
                t.setBackgroundColor(0x40000000);
                t.setPadding(u.dp(8), 0, 0, 0);
                t.addView(dotG(0xFFFF5F57, "×", () -> close(w)), new LinearLayout.LayoutParams(u.dp(26), -1));
                t.addView(dotG(0xFFFEBC2E, "–", () -> minimize(w)), new LinearLayout.LayoutParams(u.dp(26), -1));
                t.addView(dotG(0xFF28C840, "+", () -> toggleMax(w)), new LinearLayout.LayoutParams(u.dp(26), -1));
                TextView tt = u.tv(name, 12, u.text, true);
                tt.setGravity(Gravity.CENTER);
                t.addView(tt, u.lp(0, -2, 1f));
                t.addView(new View(getContext()), new LinearLayout.LayoutParams(u.dp(66), 1));
                break;
            }
            case UBU: {
                t.setBackgroundColor(0xFF2B2B30);
                t.addView(new View(getContext()), new LinearLayout.LayoutParams(u.dp(36), 1));
                TextView tt = u.tv(name, 12, u.text, true);
                tt.setGravity(Gravity.CENTER);
                t.addView(tt, u.lp(0, -2, 1f));
                t.addView(winBtn("—", () -> minimize(w)), new LinearLayout.LayoutParams(u.dp(30), -1));
                TextView x = winBtn("✕", () -> close(w));
                x.setTextSize(11);
                x.setBackground(u.rr(0xFFE95420, 12));
                t.addView(x, u.lpm(u.dp(22), u.dp(22), 2, 0, 6, 0));
                break;
            }
            case CHR: {
                t.setBackgroundColor(0xFF2A2D36);
                t.setPadding(u.dp(12), 0, 0, 0);
                TextView tt = u.tv(name, 12, u.text, false);
                t.addView(tt, u.lp(0, -2, 1f));
                t.addView(winBtn("—", () -> minimize(w)), new LinearLayout.LayoutParams(u.dp(38), -1));
                t.addView(winBtn("▢", () -> toggleMax(w)), new LinearLayout.LayoutParams(u.dp(38), -1));
                t.addView(winBtn("✕", () -> close(w)), new LinearLayout.LayoutParams(u.dp(38), -1));
                break;
            }
            case CLS: {
                t.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF000080, 0xFF1084D0}));
                t.setPadding(u.dp(5), 0, u.dp(3), 0);
                TextView tt = u.tv(GLYPH[w.page] + "  " + name, 12, 0xFFFFFFFF, true);
                t.addView(tt, u.lp(0, -2, 1f));
                t.addView(clsBtn("_", () -> minimize(w)), u.lpm(u.dp(18), u.dp(16), 0, 0, 2, 0));
                t.addView(clsBtn("□", () -> toggleMax(w)), u.lpm(u.dp(18), u.dp(16), 0, 0, 2, 0));
                t.addView(clsBtn("X", () -> close(w)), u.lpm(u.dp(18), u.dp(16), 0, 0, 0, 0));
                break;
            }
            default: {
                if (style == WIN && w.page == 6) { settingsTitle(t, w); break; }
                t.setBackgroundColor(0x22FFFFFF);
                t.setPadding(u.dp(10), 0, 0, 0);
                t.addView(u.tv(GLYPH[w.page], 14, u.accent, true), u.lpm(-2, -2, 0, 0, 8, 0));
                t.addView(u.tv(name, 12, u.text, true), u.lp(0, -2, 1f));
                t.addView(winBtn("—", () -> minimize(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
                t.addView(winBtn("▢", () -> toggleMax(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
                t.addView(winBtn("✕", () -> close(w)), new LinearLayout.LayoutParams(u.dp(40), -1));
            }
        }
        return t;
    }

    private TextView winBtn(String g, final Runnable r) {
        TextView t = u.tv(g, 13, u.text, true);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> { host.tick(); r.run(); });
        u.press(t);
        return t;
    }

    /** jendela penuh dipasang ulang bila posisi/ukuran area berubah (mis. inset layar) */
    private void refitMax() {
        if ((style != WIN && style != MAC) || winLayer.getHeight() <= 0) return;
        for (Win w : wins) {
            if (!w.max || w.frame == null) continue;
            LayoutParams cur = (LayoutParams) w.frame.getLayoutParams();
            LayoutParams nw = frameParams(w);
            if (cur.width != nw.width || cur.height != nw.height
                    || cur.leftMargin != nw.leftMargin || cur.topMargin != nw.topMargin) {
                w.frame.setLayoutParams(nw);
            }
        }
    }

    private LayoutParams frameParams(Win w) {
        LayoutParams lp;
        if (w.max) {
            lp = new LayoutParams(-1, -1);
        } else {
            lp = new LayoutParams(w.w, w.h);
            lp.leftMargin = w.x;
            lp.topMargin = w.y;
        }
        lp.gravity = Gravity.TOP | Gravity.START;
        return lp;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void dragTitle(View title, final Win w) {
        final float[] st = new float[4];
        final long[] last = {0};
        title.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX(); st[1] = e.getRawY(); st[2] = w.x; st[3] = w.y;
                    focus(w);
                    long now = System.currentTimeMillis();
                    if (now - last[0] < 350) { toggleMax(w); last[0] = 0; return true; }
                    last[0] = now;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (w.max) return true;
                    int aw = winLayer.getWidth(), ah = winLayer.getHeight();
                    w.x = (int) Math.max(0, Math.min(aw - w.w, st[2] + e.getRawX() - st[0]));
                    w.y = (int) Math.max(0, Math.min(ah - u.dp(30), st[3] + e.getRawY() - st[1]));
                    LayoutParams lp = (LayoutParams) w.frame.getLayoutParams();
                    lp.leftMargin = w.x;
                    lp.topMargin = w.y;
                    w.frame.setLayoutParams(lp);
                    return true;
                default:
                    return true;
            }
        });
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void resizeGrip(final Win w) {
        final float[] st = new float[4];
        w.grip.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX(); st[1] = e.getRawY(); st[2] = w.w; st[3] = w.h;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int aw = winLayer.getWidth(), ah = winLayer.getHeight();
                    w.w = (int) Math.max(u.dp(220), Math.min(aw - w.x, st[2] + e.getRawX() - st[0]));
                    w.h = (int) Math.max(u.dp(140), Math.min(ah - w.y, st[3] + e.getRawY() - st[1]));
                    LayoutParams lp = (LayoutParams) w.frame.getLayoutParams();
                    lp.width = w.w;
                    lp.height = w.h;
                    w.frame.setLayoutParams(lp);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    fill(w);
                    return true;
                default:
                    return true;
            }
        });
    }

    private void fill(Win w) {
        // Browser tidak dibuat ulang saat jendela diubah ukurannya, supaya halaman dan video tidak termuat ulang
        if (w.page == 8 && w.body.getChildCount() > 0) return;
        w.body.removeAllViews();
        View v;
        switch (w.page) {
            case 1: v = style == WIN ? library(w) : style == MAC ? macLibrary() : explorer(w); break;
            case 2: v = style == MAC ? host.statsMac() : host.page(1); break;
            case 3: v = host.page(2); break;
            case 4: v = new StudioPage(getContext(), u, store, studioHost(), style == MAC); break;
            case 8: v = new BrowserView(getContext(), u, store); break;
            case 6: v = style == MAC ? macSettings() : winSettings(); break;
            case 9:
                if (style == WIN) v = new WinExplorer(getContext(), u);
                else v = new FilesView(getContext(), u, store, host::pickFolder, style == MAC);
                break;
            default: {
                AlbumPage.Host ah = new AlbumPage.Host() {
                    public boolean granted() { return host.mediaGranted(); }
                    public void ask() { host.askMedia(); }
                };
                v = style == MAC ? new MacAlbumPage(getContext(), u, ah) : new AlbumPage(getContext(), u, ah);
                break;
            }
        }
        w.body.addView(v, new LayoutParams(-1, -1));
    }

    private void focus(Win w) {
        if (w.min) { restore(w); return; }
        focused = w;
        w.frame.bringToFront();
        chromeFront();
        refreshTasks();
    }

    private void minimize(final Win w) {
        w.min = true;
        if (style == MAC && dockRow != null && dockRow.getWidth() > 0) {
            // efek "genie" sederhana: jendela menyusut ke arah dock
            int[] a = new int[2];
            dockRow.getLocationInWindow(a);
            int[] b = new int[2];
            w.frame.getLocationInWindow(b);
            float tx = a[0] + dockRow.getWidth() / 2f - (b[0] + w.frame.getWidth() / 2f);
            float ty = a[1] + dockRow.getHeight() / 2f - (b[1] + w.frame.getHeight() / 2f);
            w.gx = tx;
            w.gy = ty;
            w.frame.setPivotX(w.frame.getWidth() / 2f);
            w.frame.setPivotY(w.frame.getHeight() / 2f);
            w.frame.animate().alpha(0.1f).scaleX(0.08f).scaleY(0.04f).translationX(tx).translationY(ty).setDuration(340)
                    .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                    .withEndAction(() -> w.frame.setVisibility(GONE)).start();
        } else {
            w.frame.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).translationY(u.dp(70)).setDuration(220)
                    .setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f)).withEndAction(() -> w.frame.setVisibility(GONE)).start();
        }
        if (focused == w) {
            focused = null;
            for (int i = wins.size() - 1; i >= 0; i--) if (!wins.get(i).min) { focused = wins.get(i); break; }
        }
        refreshTasks();
    }

    private void restore(Win w) {
        w.min = false;
        w.frame.setVisibility(VISIBLE);
        if (style == MAC && (w.gx != 0f || w.gy != 0f)) {
            w.frame.setAlpha(0.1f);
            w.frame.setScaleX(0.08f);
            w.frame.setScaleY(0.04f);
            w.frame.setTranslationX(w.gx);
            w.frame.setTranslationY(w.gy);
            w.frame.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).setDuration(340)
                    .setInterpolator(new OvershootInterpolator(0.8f)).withLayer().start();
            w.gx = 0f;
            w.gy = 0f;
        } else {
            w.frame.setAlpha(0f);
            w.frame.setScaleX(0.88f);
            w.frame.setScaleY(0.88f);
            w.frame.setTranslationX(0f);
            w.frame.setTranslationY(u.dp(50));
            w.frame.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(280)
                    .setInterpolator(EASE).withLayer().start();
        }
        focused = w;
        w.frame.bringToFront();
        chromeFront();
        refreshTasks();
    }

    private void minimizeAll() {
        for (Win w : wins) if (!w.min) minimize(w);
    }

    /** Mode Adem: pilih Mati, Hemat, Maksimal, atau Otomatis (suhu) */
    private void coolMenu(int x, int y) {
        String[] nm = Cool.NAMES;
        String[] lb = new String[nm.length];
        Runnable[] ac = new Runnable[nm.length];
        for (int i = 0; i < nm.length; i++) {
            final int k = i;
            lb[i] = (Cool.pref() == i ? "\u2713 " : "") + I18n.t("Mode adem: " + nm[i]);
            ac[i] = () -> {
                Cool.set(getContext(), store, k);
                toast(k == 0 ? I18n.t("Mode adem mati") : I18n.t("Mode adem: " + nm[k]) + " \u00B7 " + Cool.info());
            };
        }
        ctxMenu(x, y, lb, ac);
    }

    /** mode jendela: penuh (bawaan) atau mengambang (kecil, bisa digeser dan diubah ukurannya) */
    private void floatMenu(int x, int y) {
        ctxMenu(x, y, new String[]{store.getb("winFloat", false) ? "Jendela baru: penuh" : "Jendela baru: mengambang", "Jadikan semua mengambang"},
                new Runnable[]{this::toggleFloatPref, this::floatAll});
    }

    /** Mac: Tidur — layar hitam dengan jam; ketuk di mana saja untuk bangun */
    private View macRow(int icon, int col, String label, final Runnable r) {
        LinearLayout h = u.hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(u.dp(8), u.dp(6), u.dp(12), u.dp(6));
        h.addView(new GIcon(getContext(), icon, col), u.lpm(u.dp(20), u.dp(20), 0, 0, 12, 0));
        h.addView(u.tv(label, 13, u.text, false));
        h.setOnClickListener(v -> { host.tick(); closeOverlay(); r.run(); });
        u.press(h);
        return h;
    }

    private View macSep() {
        View v = new View(getContext());
        v.setBackgroundColor(0x22FFFFFF);
        v.setLayoutParams(u.lpm(-1, 1, 8, 4, 8, 4));
        return v;
    }

    /** Mac: panel daya dari logo di kiri atas, dengan ikon (seperti menu Start Windows) */
    private void macPowerPanel() {
        openOverlay(0x22000000);
        LinearLayout panel = u.vbox();
        panel.setPadding(u.dp(6), u.dp(6), u.dp(6), u.dp(6));
        GradientDrawable pg = u.rr(0xF2101218, 14);
        pg.setStroke(u.dp(1), 0x33FFFFFF);
        panel.setBackground(pg);
        panel.setElevation(u.dp(14));
        panel.addView(macRow(13, 0xFF8BE28B, "Tentang AQXO", () -> toast("AQXO by RYN23 \u00A9 2026")));
        panel.addView(macRow(25, u.accent, "Pengaturan", this::openSettings));
        panel.addView(macRow(4, 0xFF8C9CFF, "Mode Konsol", host::console));
        panel.addView(macSep());
        panel.addView(macRow(22, 0xFFC9CEDC, "Tidur", this::macSleep));
        panel.addView(macRow(1, 0xFF59B7FF, "Mulai ulang", this::boot));
        panel.addView(macRow(2, 0xFFFFA14E, "Ganti gaya desktop", this::styleMenu));
        panel.addView(macSep());
        panel.addView(macRow(0, 0xFFFF6B6B, "Matikan AQXO", this::macShutdown));
        LayoutParams lp = new LayoutParams(u.dp(210), -2);
        lp.leftMargin = insL + u.dp(8);
        lp.topMargin = insT + topH + u.dp(4);
        overlay.addView(panel, lp);
        panel.setPivotX(0);
        panel.setPivotY(0);
        panel.setAlpha(0f);
        panel.setScaleX(0.94f);
        panel.setScaleY(0.94f);
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
    }

    private void macSleep() {
        closeOverlay();
        final FrameLayout sl = new FrameLayout(getContext());
        sl.setBackgroundColor(0xFF000000);
        sl.setClickable(true);
        sl.setElevation(u.dp(200));
        sl.setTranslationZ(u.dp(200));
        LinearLayout mid = u.vbox();
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        TextClock big = clock("HH:mm", 64, 0x99FFFFFF, false);
        big.setGravity(Gravity.CENTER);
        big.setPadding(u.dp(12), 0, u.dp(12), 0);
        mid.addView(big, u.lpm(-2, -2, 0, 0, 0, 0));
        TextClock dt = clock("EEEE, d MMMM", 15, 0x66FFFFFF, false);
        dt.setGravity(Gravity.CENTER);
        mid.addView(dt, u.lpm(-2, -2, 0, 2, 0, 0));
        sl.addView(mid, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        TextView hint = u.tv(I18n.isEn() ? "Tap anywhere to wake" : "Ketuk di mana saja untuk bangun", 12, 0x44FFFFFF, false);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hp.bottomMargin = u.dp(28);
        sl.addView(hint, hp);
        sl.setAlpha(0f);
        addView(sl, new LayoutParams(-1, -1));
        sl.animate().alpha(1f).setDuration(400).start();
        sl.setOnClickListener(v -> v.animate().alpha(0f).setDuration(250).withEndAction(() -> removeView(sl)).start());
    }

    /** Mac: kartu konfirmasi bergaya kaca (pengganti dialog bawaan Android) */
    private void macConfirm(int icon, int col, String title, String sub, String ok, final Runnable act) {
        openOverlay(0x99000000);
        LinearLayout card = u.vbox();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(u.dp(22), u.dp(20), u.dp(22), u.dp(16));
        GradientDrawable cg = u.rr(0xF2181B24, 18);
        cg.setStroke(u.dp(1), 0x33FFFFFF);
        card.setBackground(cg);
        card.setElevation(u.dp(24));
        card.setClickable(true);
        FrameLayout badge = new FrameLayout(getContext());
        badge.setBackground(u.rr(col, 14));
        badge.addView(new GIcon(getContext(), icon, 0xFFFFFFFF), new FrameLayout.LayoutParams(u.dp(24), u.dp(24), Gravity.CENTER));
        card.addView(badge, u.lpm(u.dp(46), u.dp(46), 0, 0, 0, 10));
        card.addView(u.tv(title, 16, u.text, true));
        TextView st = u.tv(sub, 12, u.muted, false);
        st.setGravity(Gravity.CENTER);
        card.addView(st, u.lpm(-2, -2, 0, 4, 0, 14));
        LinearLayout row = u.hbox();
        TextView no = u.tv(I18n.t("Batal"), 13, u.text, true);
        no.setGravity(Gravity.CENTER);
        no.setBackground(u.rr(0x26FFFFFF, 10));
        no.setOnClickListener(v -> { host.tick(); closeOverlay(); });
        u.press(no);
        TextView yes = u.tv(I18n.t(ok), 13, 0xFFFFFFFF, true);
        yes.setGravity(Gravity.CENTER);
        yes.setBackground(u.rr(0xFFE5484D, 10));
        yes.setOnClickListener(v -> { host.tick(); closeOverlay(); act.run(); });
        u.press(yes);
        row.addView(no, u.lpm(0, u.dp(38), 0, 0, 5, 0));
        ((LinearLayout.LayoutParams) no.getLayoutParams()).weight = 1;
        row.addView(yes, u.lpm(0, u.dp(38), 5, 0, 0, 0));
        ((LinearLayout.LayoutParams) yes.getLayoutParams()).weight = 1;
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        LayoutParams lp = new LayoutParams(u.dp(270), -2);
        lp.gravity = Gravity.CENTER;
        overlay.addView(card, lp);
        card.setAlpha(0f);
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).start();
    }

    private void macShutdown() {
        macConfirm(0, 0xFFE5484D, "Matikan AQXO?", "Semua jendela ditutup dan aplikasi keluar.", "Matikan", () -> {
            if (getContext() instanceof android.app.Activity) ((android.app.Activity) getContext()).finishAffinity();
        });
    }

    private void toggleFloatPref() {
        boolean f = !store.getb("winFloat", false);
        store.putb("winFloat", f);
        toast(f ? "Jendela baru terbuka mengambang" : "Jendela baru terbuka penuh");
    }

    private void floatAll() {
        for (Win w : wins) if (w.max && w.frame != null) {
            w.max = false;
            w.frame.setLayoutParams(frameParams(w));
            if (w.grip != null) w.grip.setVisibility(VISIBLE);
            winMaxLook(w);
            fill(w);
        }
        updateBar();
    }

    private void toggleMax(Win w) {
        w.max = !w.max;
        if (w.grip != null) w.grip.setVisibility(w.max ? GONE : VISIBLE);
        w.frame.setLayoutParams(frameParams(w));
        winMaxLook(w);
        fill(w);
        updateBar();
    }


    /** Windows: jendela penuh menutupi seluruh layar di atas bilah tugas; ukuran kecil bersudut bulat */
    private void winMaxLook(Win w) {
        if ((style != WIN && style != MAC) || w.frame == null) return;
        WinFrame f = (WinFrame) w.frame;
        f.rad = w.max ? 0 : u.dp(winRadius());
        Drawable bg = f.getBackground();
        if (bg instanceof GradientDrawable) ((GradientDrawable) bg).setCornerRadius(f.rad);
        f.invalidateOutline();
    }

    private void close(final Win w) {
        wins.remove(w);
        if (focused == w) {
            focused = null;
            for (int i = wins.size() - 1; i >= 0; i--) if (!wins.get(i).min) { focused = wins.get(i); break; }
        }
        w.frame.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(180)
                .withEndAction(() -> winLayer.removeView(w.frame)).start();
        refreshTasks();
    }

    private void closeAll() {
        for (Win w : new ArrayList<>(wins)) close(w);
    }

    // ---------------------------------------------------------------- isi jendela

    private int expFilter = 0;
    private String expQuery = "";

    /** Pustaka sebagai penjelajah berkas: sidebar kategori, daftar ikon, kolom cari */
    private View explorer(final Win w) {
        LinearLayout root = u.hbox();
        LinearLayout side = u.vbox();
        side.setPadding(0, 0, u.dp(8), 0);
        final String[] fl = {"▦  Game", "★  Favorit", "□  Semua aplikasi"};
        final LinearLayout grid = u.vbox();
        final Runnable[] fill = new Runnable[1];
        final LinearLayout sideList = u.vbox();
        final Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            sideList.removeAllViews();
            for (int i = 0; i < fl.length; i++) {
                final int k = i;
                TextView t = u.tv(fl[i], 12, i == expFilter ? 0xFF05060A : u.text, true);
                t.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(8));
                if (i == expFilter) t.setBackground(u.rr(u.accent, style == CLS ? 0 : 10));
                t.setOnClickListener(v -> { expFilter = k; host.tick(); paint[0].run(); fill[0].run(); });
                u.press(t);
                sideList.addView(t, u.lpm(-1, -2, 0, 0, 0, 3));
            }
        };
        paint[0].run();
        side.addView(sideList);
        root.addView(side, new LinearLayout.LayoutParams(u.dp(130), -1));

        LinearLayout main = u.vbox();
        final EditText et = searchBox("Cari di Pustaka", 0x22FFFFFF, u.text, 14);
        et.setTextSize(12);
        et.setText(expQuery);
        main.addView(et, u.lpm(-1, -2, 0, 0, 0, 6));
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(grid);
        main.addView(sv, u.lp(-1, 0, 1f));
        root.addView(main, u.lp(0, -1, 1f));

        final int avail = (w.max ? winLayer.getWidth() : w.w) - u.dp(180);
        final int cols = Math.max(3, avail / u.dp(84));
        fill[0] = () -> {
            grid.removeAllViews();
            List<GameInfo> src = new ArrayList<>();
            if (expFilter == 2) { src.addAll(deskGames()); src.addAll(host.others()); }
            else if (expFilter == 1) { for (GameInfo g : deskGames()) if (host.favs().contains(g.pkg)) src.add(g); }
            else src.addAll(deskGames());
            String q = expQuery.trim().toLowerCase();
            LinearLayout row = null;
            int n = 0;
            for (final GameInfo g : src) {
                if (!q.isEmpty() && !g.label.toLowerCase().contains(q)) continue;
                if (n % cols == 0) {
                    row = u.hbox();
                    grid.addView(row, u.lpm(-1, -2, 0, 0, 0, 2));
                }
                LinearLayout c = cell(host.cover(g), g.label, false);
                c.setOnClickListener(v -> host.launch(g));
                c.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
                u.press(c);
                row.addView(c, new LinearLayout.LayoutParams(u.dp(80), -2));
                n++;
            }
            if (n == 0) grid.addView(u.tv("Kosong.", 12, u.muted, false), u.lpm(-2, -2, 4, 6, 0, 0));
        };
        onType(et, () -> { expQuery = et.getText().toString(); fill[0].run(); });
        fill[0].run();
        return root;
    }

    // ---------------------------------------------------------------- Pustaka gaya toko (Windows)

    /** sampul buatan sendiri untuk rekomendasi: gradasi, bentuk lembut, dan huruf awal */
    private final class PromoDrawable extends Drawable {
        private final String ini;
        private final int c1, c2;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        PromoDrawable(String name, int c1, int c2) { this.ini = name.substring(0, 1).toUpperCase(); this.c1 = c1; this.c2 = c2; }
        @Override public void draw(android.graphics.Canvas cv) {
            android.graphics.Rect b = getBounds();
            float w = b.width(), h = b.height();
            p.setShader(new android.graphics.LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, android.graphics.Shader.TileMode.CLAMP));
            cv.drawRect(b, p);
            p.setShader(null);
            p.setColor(0x22FFFFFF);
            cv.drawCircle(b.left + w * 0.85f, b.top + h * 0.2f, h * 0.45f, p);
            p.setColor(0x16000000);
            cv.drawCircle(b.left + w * 0.1f, b.top + h * 0.95f, h * 0.5f, p);
            p.setColor(0x44FFFFFF);
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            p.setFakeBoldText(true);
            p.setTextSize(Math.min(w, h) * 0.8f);
            cv.drawText(ini, b.left + w / 2f, b.top + h * 0.5f + p.getTextSize() * 0.34f, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
    }

    private static final String[][] PROMO = {
            {"Mobile Legends: Bang Bang", "MOBA 5v5", "0xFF1E3A8A", "0xFF38BDF8"},
            {"Free Fire", "Battle royale", "0xFFB45309", "0xFFFACC15"},
            {"PUBG MOBILE", "Battle royale", "0xFF334155", "0xFF94A3B8"},
            {"Call of Duty: Mobile", "Tembak-menembak", "0xFF14532D", "0xFF4ADE80"},
            {"Genshin Impact", "RPG dunia terbuka", "0xFF6D28D9", "0xFF67E8F9"},
            {"Honkai: Star Rail", "RPG giliran", "0xFF312E81", "0xFFC084FC"},
            {"Clash of Clans", "Strategi", "0xFF9A3412", "0xFFFDBA74"},
            {"Brawl Stars", "Aksi tim", "0xFF7E22CE", "0xFFF472B6"},
            {"Minecraft", "Sandbox", "0xFF166534", "0xFFA3E635"},
            {"Roblox", "Dunia buatan pemain", "0xFF991B1B", "0xFFFB7185"},
            {"Subway Surfers", "Lari tanpa henti", "0xFF0E7490", "0xFF5EEAD4"},
            {"Stumble Guys", "Pesta balapan", "0xFFC2410C", "0xFFFBBF24"},
            {"Honor of Kings", "MOBA 5v5", "0xFF7F1D1D", "0xFFFCA5A5"},
            {"League of Legends: Wild Rift", "MOBA 5v5", "0xFF0C4A6E", "0xFF7DD3FC"},
            {"Wuthering Waves", "RPG aksi", "0xFF1E1B4B", "0xFF818CF8"},
            {"Pokemon GO", "Petualangan nyata", "0xFF15803D", "0xFF86EFAC"},
            {"Pokemon UNITE", "MOBA 5v5", "0xFF1D4ED8", "0xFFFDE047"},
            {"Candy Crush Saga", "Teka-teki", "0xFFBE185D", "0xFFFDA4AF"},
            {"Among Us", "Permainan sosial", "0xFF9F1239", "0xFF67E8F9"},
            {"Marvel Snap", "Kartu cepat", "0xFF581C87", "0xFFF0ABFC"},
            {"Diablo Immortal", "RPG aksi", "0xFF450A0A", "0xFFF97316"},
            {"EA SPORTS FC Mobile", "Sepak bola", "0xFF064E3B", "0xFF34D399"},
            {"eFootball", "Sepak bola", "0xFF1E3A8A", "0xFF93C5FD"}};

    private static final java.util.Map<String, android.graphics.Bitmap> PROMO_BMP = new java.util.HashMap<>();

    static String promoSlug(String name) {
        return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    /** sampul dari assets/promo/<nama-game>.png atau .jpg bila ada; kalau tidak, gambar gradasi buatan sendiri */
    private Drawable promoArt(String[] pr) {
        String slug = promoSlug(pr[0]);
        if (!PROMO_BMP.containsKey(slug)) {
            android.graphics.Bitmap bm = null;
            for (String ext : new String[]{".png", ".jpg", ".jpeg", ".webp"}) {
                try (java.io.InputStream is = getContext().getAssets().open("promo/" + slug + ext)) {
                    bm = BitmapFactory.decodeStream(is);
                    if (bm != null) break;
                } catch (Exception ignored) { }
            }
            PROMO_BMP.put(slug, bm);
        }
        android.graphics.Bitmap bm = PROMO_BMP.get(slug);
        if (bm != null) return new android.graphics.drawable.BitmapDrawable(getResources(), bm);
        return new PromoDrawable(pr[0], (int) Long.parseLong(pr[2].substring(2), 16), (int) Long.parseLong(pr[3].substring(2), 16));
    }

    private void openPlay(String name) {
        host.tick();
        String q = android.net.Uri.encode(name);
        Context c = getContext();
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=" + q + "&c=apps"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/search?q=" + q + "&c=apps"));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Exception e2) { toast("Tidak bisa membuka Play Store"); }
        }
    }

    private int libTab = 0, libSort = 1;
    private boolean libList = false;
    private String libQuery = "";

    private View libTitle(String t, String tag) {
        LinearLayout h = u.hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(u.tv(t, 13, u.text, true));
        if (tag != null) {
            TextView g = u.tv(tag, 9, u.muted, true);
            g.setPadding(u.dp(6), u.dp(1), u.dp(6), u.dp(1));
            g.setBackground(u.rr(0x22FFFFFF, 6));
            h.addView(g, u.lpm(-2, -2, 8, 0, 0, 0));
        }
        return h;
    }

    private View libBanner(final GameInfo g) {
        FrameLayout f = new FrameLayout(getContext());
        ImageView iv = new ImageView(getContext());
        Drawable bd = host.banner(g);
        iv.setImageDrawable(bd != null ? bd : host.cover(g));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0xFF0B0C12);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        View sc = new View(getContext());
        sc.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xCC000000, 0x00000000}));
        f.addView(sc, new FrameLayout.LayoutParams(-1, u.dp(60), Gravity.BOTTOM));
        TextView t = u.tv(g.label, 12, 0xFFFFFFFF, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        tp.leftMargin = u.dp(10); tp.bottomMargin = u.dp(22); tp.rightMargin = u.dp(70);
        f.addView(t, tp);
        long n = store.launchCount(g.pkg);
        TextView s = u.tv(n > 0 ? "Dibuka " + n + " kali" : "Belum pernah dibuka", 10, 0xFFD0D5E2, false);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        sp.leftMargin = u.dp(10); sp.bottomMargin = u.dp(8);
        f.addView(s, sp);
        TextView b = u.tv("Main", 10, 0xFF05060A, true);
        b.setPadding(u.dp(10), u.dp(3), u.dp(10), u.dp(3));
        b.setBackground(u.rr(u.accent, 6));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        bp.rightMargin = u.dp(10); bp.bottomMargin = u.dp(8);
        f.addView(b, bp);
        roundClip(f, 10);
        f.setOnClickListener(v -> { host.tick(); host.launch(g); });
        f.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        u.press(f);
        return f;
    }

    private View libPromoBanner(final String[] pr) {
        FrameLayout f = new FrameLayout(getContext());
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(promoArt(pr));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        View psc = new View(getContext());
        psc.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xCC000000, 0x00000000}));
        f.addView(psc, new FrameLayout.LayoutParams(-1, u.dp(70), Gravity.BOTTOM));
        TextView t = u.tv(pr[0], 13, 0xFFFFFFFF, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setShadowLayer(u.dp(3), 0, u.dp(1), 0x99000000);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        tp.leftMargin = u.dp(10); tp.bottomMargin = u.dp(24); tp.rightMargin = u.dp(10);
        f.addView(t, tp);
        TextView s = u.tv(pr[1], 10, 0xFFEFF2FA, false);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        sp.leftMargin = u.dp(10); sp.bottomMargin = u.dp(8);
        f.addView(s, sp);
        TextView b = u.tv("Play Store", 10, 0xFF05060A, true);
        b.setPadding(u.dp(10), u.dp(3), u.dp(10), u.dp(3));
        b.setBackground(u.rr(0xFFFFFFFF, 6));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        bp.rightMargin = u.dp(10); bp.bottomMargin = u.dp(8);
        f.addView(b, bp);
        roundClip(f, 10);
        f.setOnClickListener(v -> openPlay(pr[0]));
        u.press(f);
        return f;
    }

    private View libGameCard(final GameInfo g, int wDp) {
        LinearLayout c = u.vbox();
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(host.cover(g));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF0B0C12, 8));
        roundClip(iv, 8);
        c.addView(iv, new LinearLayout.LayoutParams(u.dp(wDp), u.dp(wDp * 5 / 4)));
        TextView t = u.tv(g.label, 10.5f, u.text, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(t, u.lpm(u.dp(wDp), -2, 0, 5, 0, 0));
        long n = store.launchCount(g.pkg);
        c.addView(u.tv(n > 0 ? n + "x dibuka" : "Baru", 9, u.muted, false), u.lpm(u.dp(wDp), -2, 0, 0, 0, 0));
        c.setOnClickListener(v -> { host.tick(); host.launch(g); });
        c.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        u.press(c);
        return c;
    }

    private View libPromoCard(final String[] pr, int wDp) {
        LinearLayout c = u.vbox();
        FrameLayout f = new FrameLayout(getContext());
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(promoArt(pr));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        roundClip(f, 8);
        c.addView(f, new LinearLayout.LayoutParams(u.dp(wDp), u.dp(wDp * 5 / 4)));
        TextView t = u.tv(pr[0], 10.5f, u.text, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(t, u.lpm(u.dp(wDp), -2, 0, 5, 0, 0));
        TextView s = u.tv(pr[1], 9, u.muted, false);
        s.setSingleLine(true);
        c.addView(s, u.lpm(u.dp(wDp), -2, 0, 0, 0, 0));
        c.setOnClickListener(v -> openPlay(pr[0]));
        u.press(c);
        return c;
    }

    private View libRow(List<View> items, int hDp) { return libRow(items, hDp, false); }

    private View libRow(List<View> items, int hDp, boolean auto) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = u.hbox();
        for (View v : items) r.addView(v, u.lpm(-2, hDp > 0 ? u.dp(hDp) : -2, 0, 0, 10, 0));
        hs.addView(r);
        if (auto) autoScroll(hs, u.dp(94), 2600);
        return hs;
    }

    private View libListRow(final GameInfo g) {
        LinearLayout r = u.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(u.dp(8), u.dp(6), u.dp(8), u.dp(6));
        r.setBackground(u.rr(0x14FFFFFF, 8));
        r.addView(dockIcon(g, 34), new LinearLayout.LayoutParams(u.dp(34), u.dp(34)));
        LinearLayout tx = u.vbox();
        tx.addView(u.tv(g.label, 12, u.text, true));
        long n = store.launchCount(g.pkg);
        tx.addView(u.tv(n > 0 ? "Dibuka " + n + " kali" : "Belum pernah dibuka", 10, u.muted, false));
        r.addView(tx, u.lpm(0, -2, 12, 0, 0, 0));
        ((LinearLayout.LayoutParams) tx.getLayoutParams()).weight = 1f;
        r.addView(u.tv("\u203A", 18, u.muted, false));
        r.setOnClickListener(v -> { host.tick(); host.launch(g); });
        r.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        u.press(r);
        return r;
    }

    // ---- Mac: Pustaka bergaya galeri (lanjutkan bermain, baru dimainkan, kisi sampul)
    private int macLibTab = 0;
    private String macLibQ = "";

    private String bi(String id, String en) { return I18n.isEn() ? en : id; }

    private String agoText(long t) {
        if (t <= 0) return bi("Belum pernah dimainkan", "Never played");
        long m = Math.max(1, (System.currentTimeMillis() - t) / 60000);
        if (m < 60) return bi(m + " menit lalu", m + " min ago");
        long h = m / 60;
        if (h < 24) return bi(h + " jam lalu", h + " h ago");
        long d = h / 24;
        return bi(d + " hari lalu", d + " d ago");
    }

    private View macLibrary() {
        final FrameLayout root = new FrameLayout(getContext());
        final LinearLayout col = u.vbox();
        col.setPadding(u.dp(14), u.dp(8), u.dp(14), u.dp(26));
        final ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(col);
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            col.removeAllViews();
            // bilah atas: segmen + pencarian
            LinearLayout top = u.hbox();
            top.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout seg = u.hbox();
            seg.setBackground(u.rr(0x26FFFFFF, 14));
            seg.setPadding(u.dp(3), u.dp(3), u.dp(3), u.dp(3));
            final String[] tn = {bi("Game", "Games"), bi("Favorit", "Favorites"), bi("Semua aplikasi", "All apps")};
            for (int i = 0; i < 3; i++) {
                final int k = i;
                TextView t = u.tv(tn[i], 12, i == macLibTab ? 0xFF11131A : 0xFFE8EAF2, i == macLibTab);
                t.setPadding(u.dp(12), u.dp(5), u.dp(12), u.dp(5));
                if (i == macLibTab) t.setBackground(u.rr(0xFFF2F4FA, 11));
                t.setOnClickListener(v -> { host.tick(); macLibTab = k; draw[0].run(); });
                seg.addView(t);
            }
            top.addView(seg);
            top.addView(new View(getContext()), u.lp(0, 1, 1f));
            final EditText et = searchBox("⌕  " + bi("Cari", "Search"), 0x26FFFFFF, u.text, 14);
            et.setText(macLibQ);
            et.setSelection(macLibQ.length());
            top.addView(et, u.lpm(u.dp(190), u.dp(32), 8, 0, 0, 0));
            onType(et, () -> {
                macLibQ = et.getText().toString().trim();
                macLibList(col, 1);
            });
            col.addView(top, u.lpm(-1, -2, 0, 0, 0, 10));
            macLibList(col, 0);
        };
        draw[0].run();
        return root;
    }

    /** isi bawah bilah atas; from=1 hanya mengganti bagian daftar (saat mengetik) */
    private void macLibList(LinearLayout col, int from) {
        while (col.getChildCount() > 1) col.removeViewAt(1);
        List<GameInfo> src = new ArrayList<>();
        if (macLibTab == 1) { for (GameInfo g : deskGames()) if (host.favs() != null && host.favs().contains(g.pkg)) src.add(g); }
        else if (macLibTab == 2) src.addAll(allApps());
        else src.addAll(deskGames());
        final String q = macLibQ.toLowerCase();
        if (!q.isEmpty()) { List<GameInfo> f = new ArrayList<>(); for (GameInfo g : src) if (g.label.toLowerCase().contains(q)) f.add(g); src = f; }
        if (src.isEmpty()) {
            col.addView(u.tv(bi("Tidak ada yang ditemukan.", "Nothing found."), 12, u.muted, false), u.lpm(-2, -2, 4, 14, 0, 0));
            return;
        }
        if (q.isEmpty() && macLibTab == 0) {
            List<GameInfo> rec = new ArrayList<>();
            for (GameInfo g : src) if (store.lastPlayed(g.pkg) > 0) rec.add(g);
            Collections.sort(rec, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
            if (!rec.isEmpty()) {
                col.addView(macHero(rec.get(0)), u.lpm(-1, -2, 0, 0, 0, 12));
                if (rec.size() > 1) {
                    col.addView(macSection(bi("Baru dimainkan", "Recently played")), u.lpm(-2, -2, 2, 0, 0, 6));
                    android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
                    hs.setHorizontalScrollBarEnabled(false);
                    LinearLayout hr = u.hbox();
                    for (int i = 1; i < Math.min(rec.size(), 9); i++) hr.addView(macLibCard(rec.get(i), 64, true), u.lpm(u.dp(92), -2, 0, 0, 8, 0));
                    hs.addView(hr);
                    col.addView(hs, u.lpm(-1, -2, 0, 0, 0, 12));
                }
            }
        }
        col.addView(macSection(bi(macLibTab == 1 ? "Favorit" : macLibTab == 2 ? "Semua aplikasi" : "Semua game", macLibTab == 1 ? "Favorites" : macLibTab == 2 ? "All apps" : "All games") + "  ·  " + src.size()), u.lpm(-2, -2, 2, 0, 0, 6));
        int cols = Math.max(4, Math.min(8, (int) ((getWidth() - u.dp(40)) / u.dp(98))));
        LinearLayout row = null;
        int n = 0;
        for (GameInfo g : src) {
            if (n % cols == 0) { row = u.hbox(); col.addView(row, u.lpm(-1, -2, 0, 0, 0, 8)); }
            row.addView(macLibCard(g, 56, false), new LinearLayout.LayoutParams(0, -2, 1f));
            n++;
        }
        while (n % cols != 0 && row != null) { row.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1f)); n++; }
    }

    private TextView macSection(String t) { return u.tv(t, 12, 0xFFC9CEDC, true); }

    private View macLibCard(final GameInfo g, int icon, boolean glass) {
        LinearLayout c = u.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(u.dp(4), u.dp(8), u.dp(4), u.dp(6));
        c.setBackground(u.rr(glass ? 0x22FFFFFF : 0x14FFFFFF, 14));
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(host.cover(g));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF0B0C12, 14));
        roundClip(iv, 14);
        iv.setElevation(u.dp(3));
        c.addView(iv, new LinearLayout.LayoutParams(u.dp(icon), u.dp(icon)));
        TextView t = u.tv(g.label, 10.5f, 0xFFFFFFFF, false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        c.addView(t, u.lpm(-1, -2, 0, 5, 0, 0));
        if (host.favs() != null && host.favs().contains(g.pkg)) {
            TextView st = u.tv("★", 9, 0xFFFFC94D, true);
            c.addView(st, u.lpm(-2, -2, 0, 0, 0, 0));
        }
        c.setOnClickListener(v -> { host.tick(); host.launch(g); });
        c.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        u.press(c);
        return c;
    }

    private View macHero(final GameInfo g) {
        FrameLayout f = new FrameLayout(getContext());
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xCC3B5BFF, 0xCC8A3BFF});
        bg.setCornerRadius(u.dp(18));
        bg.setStroke(u.dp(1), 0x55FFFFFF);
        f.setBackground(bg);
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
        ImageView iv = new ImageView(getContext());
        iv.setImageDrawable(host.cover(g));
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(u.rr(0xFF0B0C12, 16));
        roundClip(iv, 16);
        iv.setElevation(u.dp(6));
        row.addView(iv, new LinearLayout.LayoutParams(u.dp(76), u.dp(76)));
        LinearLayout info = u.vbox();
        info.addView(u.tv(bi("LANJUTKAN BERMAIN", "CONTINUE PLAYING"), 9.5f, 0xCCFFFFFF, true));
        TextView nm = u.tv(g.label, 20, 0xFFFFFFFF, true);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(nm, u.lpm(-2, -2, 0, 2, 0, 0));
        info.addView(u.tv(agoText(store.lastPlayed(g.pkg)) + "  ·  " + store.launchCount(g.pkg) + bi("x dimainkan", "x played"), 11, 0xDDFFFFFF, false), u.lpm(-2, -2, 0, 2, 0, 8));
        TextView play = u.tv("▶  " + bi("Main", "Play"), 12.5f, 0xFF11131A, true);
        play.setPadding(u.dp(20), u.dp(8), u.dp(20), u.dp(8));
        play.setGravity(Gravity.CENTER);
        play.setIncludeFontPadding(false);
        play.setBackground(u.rr(0xFFFFFFFF, 16));
        play.setOnClickListener(v -> { host.tick(); host.launch(g); });
        u.press(play);
        info.addView(play, new LinearLayout.LayoutParams(-2, -2));
        row.addView(info, u.lpm(0, -2, 14, 0, 0, 0));
        ((LinearLayout.LayoutParams) info.getLayoutParams()).weight = 1f;
        f.addView(row, new FrameLayout.LayoutParams(-1, -2));
        f.setOnLongClickListener(v -> { host.gameMenu(g); return true; });
        return f;
    }

    private View library(final Win w) {
        final LinearLayout root = u.hbox();
        // rel kiri
        LinearLayout rail = u.vbox();
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(u.dp(6), u.dp(10), u.dp(6), u.dp(10));
        rail.setBackgroundColor(0x26000000);
        int[][] ri = {{14, 0}, {20, 2}, {8, 3}, {5, 5}, {11, 6}};
        for (final int[] it : ri) {
            View ic = new GIcon(getContext(), it[0], u.text);
            FrameLayout cell = new FrameLayout(getContext());
            cell.addView(ic, new FrameLayout.LayoutParams(u.dp(20), u.dp(20), Gravity.CENTER));
            cell.setOnClickListener(v -> { host.tick(); if (it[1] == 0) { libTab = 0; libQuery = ""; fill(w); } else open(it[1]); });
            u.press(cell);
            rail.addView(cell, u.lpm(u.dp(42), u.dp(42), 0, 0, 0, 4));
        }
        root.addView(rail, new LinearLayout.LayoutParams(u.dp(50), -1));

        LinearLayout main = u.vbox();
        main.setPadding(u.dp(14), u.dp(6), u.dp(14), 0);
        // tab atas + cari + profil
        LinearLayout top = u.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        final String[] tabs = {"Game", "Aplikasi", "Favorit", "Jelajah"};
        final LinearLayout tabRow = u.hbox();
        top.addView(tabRow);
        final EditText et = searchBox("Cari di Pustaka", 0x22FFFFFF, u.text, 14);
        et.setTextSize(12);
        et.setText(libQuery);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, u.dp(30), 1f);
        sl.leftMargin = u.dp(16); sl.rightMargin = u.dp(12);
        top.addView(et, sl);
        View av = avatar(28, 11, true);
        top.addView(av, new LinearLayout.LayoutParams(u.dp(28), u.dp(28)));
        top.addView(u.tv(who(), 11, u.text, false), u.lpm(-2, -2, 8, 0, 0, 0));
        main.addView(top, u.lpm(-1, -2, 0, 0, 0, 6));
        // chip urut + tampilan
        LinearLayout opt = u.hbox();
        opt.setGravity(Gravity.CENTER_VERTICAL);
        opt.addView(u.tv("Urut:", 11, u.muted, false), u.lpm(-2, -2, 0, 0, 8, 0));
        final LinearLayout chipHost = u.hbox();
        opt.addView(chipHost, u.lp(0, -2, 1f));
        final LinearLayout viewBtns = u.hbox();
        opt.addView(viewBtns);
        main.addView(opt, u.lpm(-1, -2, 0, 0, 0, 6));

        final LinearLayout content = u.vbox();
        ScrollView sv = new ScrollView(getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content);
        main.addView(sv, u.lp(-1, 0, 1f));

        // bar bawah: game terakhir + tombol main
        List<GameInfo> all = new ArrayList<>(deskGames());
        GameInfo last = null;
        for (GameInfo g : all) if (store.lastPlayed(g.pkg) > 0 && (last == null || store.lastPlayed(g.pkg) > store.lastPlayed(last.pkg))) last = g;
        if (last == null && !all.isEmpty()) last = all.get(0);
        final GameInfo lastG = last;
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0x33000000);
        bar.setPadding(u.dp(14), u.dp(5), u.dp(14), u.dp(14));
        if (lastG != null) {
            bar.addView(dockIcon(lastG, 28), new LinearLayout.LayoutParams(u.dp(28), u.dp(28)));
            LinearLayout bt = u.vbox();
            TextView bn = u.tv(lastG.label, 11, u.text, true);
            bn.setSingleLine(true);
            bn.setEllipsize(TextUtils.TruncateAt.END);
            bt.addView(bn);
            bt.addView(u.tv(store.lastPlayed(lastG.pkg) > 0 ? "Terakhir dimainkan" : "Siap dimainkan", 9, u.muted, false));
            bar.addView(bt, u.lp(0, -2, 1f));
            FrameLayout pb = new FrameLayout(getContext());
            pb.setBackground(circleStroke(u.text));
            pb.addView(new GIcon(getContext(), 16, u.text), new FrameLayout.LayoutParams(u.dp(14), u.dp(14), Gravity.CENTER));
            pb.setOnClickListener(v -> { host.tick(); host.launch(lastG); });
            u.press(pb);
            bar.addView(pb, new LinearLayout.LayoutParams(u.dp(36), u.dp(36)));
            TextView rnd = u.tv("Acak", 10, u.text, true);
            rnd.setPadding(u.dp(14), u.dp(9), u.dp(14), u.dp(9));
            rnd.setBackground(u.rr(0x22FFFFFF, 8));
            rnd.setOnClickListener(v -> { host.tick(); host.random(); });
            u.press(rnd);
            bar.addView(rnd, u.lpm(-2, -2, 12, 0, 0, 0));
            View sp0 = new View(getContext());
            bar.addView(sp0, new LinearLayout.LayoutParams(0, 1, 0f));
        } else {
            bar.addView(u.tv("Belum ada game di rak. Tambahkan lewat Pengaturan \u203A Aplikasi.", 10, u.muted, false));
        }
        LinearLayout colAll = u.vbox();
        colAll.addView(main, u.lp(-1, 0, 1f));
        root.addView(colAll, u.lp(0, -1, 1f));

        final int bannerW = Math.max(180, Math.min(260, ((w.max ? winLayer.getWidth() : w.w) / u.dp(1) - 120) / 3));
        final Runnable[] draw = new Runnable[1];
        final Runnable[] paintTabs = new Runnable[1];
        paintTabs[0] = () -> {
            tabRow.removeAllViews();
            for (int i = 0; i < tabs.length; i++) {
                final int k = i;
                LinearLayout tb = u.vbox();
                tb.setGravity(Gravity.CENTER_HORIZONTAL);
                tb.addView(u.tv(tabs[i], 13, i == libTab ? u.text : u.muted, i == libTab), new LinearLayout.LayoutParams(-2, -2));
                View ul = new View(getContext());
                ul.setBackgroundColor(i == libTab ? u.accent : 0x00000000);
                tb.addView(ul, u.lpm(-1, u.dp(2), 0, 4, 0, 0));
                tb.setPadding(u.dp(10), u.dp(8), u.dp(10), u.dp(2));
                tb.setOnClickListener(v -> { host.tick(); libTab = k; paintTabs[0].run(); draw[0].run(); });
                u.press(tb);
                tabRow.addView(tb, u.lpm(-2, -2, 0, 0, 2, 0));
            }
            chipHost.removeAllViews();
            String[] sn = {"Nama", "Terakhir dimainkan", "Paling sering"};
            for (int i = 0; i < sn.length; i++) {
                final int k = i;
                TextView c = u.tv(sn[i], 10, i == libSort ? 0xFF05060A : u.text, true);
                c.setGravity(Gravity.CENTER);
                c.setPadding(u.dp(14), 0, u.dp(14), 0);
                c.setBackground(u.rr(i == libSort ? u.accent : 0x22FFFFFF, 8));
                c.setOnClickListener(v -> { host.tick(); libSort = k; paintTabs[0].run(); draw[0].run(); });
                u.press(c);
                chipHost.addView(c, u.lpm(-2, u.dp(30), 0, 0, 8, 0));
            }
            viewBtns.removeAllViews();
            for (int i = 0; i < 2; i++) {
                final boolean list = i == 1;
                FrameLayout vb = new FrameLayout(getContext());
                vb.setBackground(u.rr(libList == list ? 0x33FFFFFF : 0x00000000, 6));
                vb.addView(new GIcon(getContext(), list ? 17 : 6, libList == list ? u.text : u.muted), new FrameLayout.LayoutParams(u.dp(16), u.dp(16), Gravity.CENTER));
                vb.setOnClickListener(v -> { host.tick(); libList = list; paintTabs[0].run(); draw[0].run(); });
                viewBtns.addView(vb, u.lpm(u.dp(36), u.dp(30), 0, 0, 4, 0));
            }
        };
        draw[0] = () -> {
            content.removeAllViews();
            final String q = libQuery.trim().toLowerCase();
            List<GameInfo> src = new ArrayList<>();
            if (libTab == 1) src.addAll(host.others());
            else if (libTab == 2) { for (GameInfo g : deskGames()) if (host.favs().contains(g.pkg)) src.add(g); }
            else if (libTab == 0 || !q.isEmpty()) src.addAll(deskGames());
            if (!q.isEmpty()) { src.addAll(libTab == 0 ? host.others() : new ArrayList<GameInfo>()); }
            List<GameInfo> list = new ArrayList<>();
            for (GameInfo g : src) if (q.isEmpty() || g.label.toLowerCase().contains(q)) list.add(g);
            if (libSort == 0) Collections.sort(list, (a, b) -> a.label.compareToIgnoreCase(b.label));
            else if (libSort == 1) Collections.sort(list, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
            else Collections.sort(list, (a, b) -> Long.compare(store.launchCount(b.pkg), store.launchCount(a.pkg)));
            if (libTab == 3 && q.isEmpty()) {
                content.addView(libTitle("Rekomendasi game mobile", null), u.lpm(-1, -2, 0, 0, 0, 6));
                List<View> bn = new ArrayList<>();
                for (int i = 0; i < 8; i++) bn.add(libPromoBanner(PROMO[i]));
                content.addView(libRowW(bn, bannerW, 92, true), u.lpm(-1, -2, 0, 0, 0, 12));
                content.addView(libTitle("Lainnya untuk dicoba", null), u.lpm(-1, -2, 0, 0, 0, 6));
                List<View> pc = new ArrayList<>();
                for (int i = 8; i < PROMO.length; i++) pc.add(libPromoCard(PROMO[i], 84));
                content.addView(libRow(pc, 0, true), u.lpm(-1, -2, 0, 0, 0, 12));
                content.addView(u.tv("Ketuk untuk membuka pencarian di Play Store.", 10, u.muted, false), u.lpm(-2, -2, 0, 0, 0, 10));
                return;
            }
            if (libList || !q.isEmpty()) {
                if (list.isEmpty()) content.addView(u.tv("Tidak ditemukan.", 12, u.muted, false), u.lpm(-2, -2, 2, 6, 0, 0));
                for (GameInfo g : list) content.addView(libListRow(g), u.lpm(-1, -2, 0, 0, 0, 4));
                return;
            }
            if (libTab == 0) {
                List<GameInfo> rec = new ArrayList<>();
                for (GameInfo g : deskGames()) if (store.lastPlayed(g.pkg) > 0) rec.add(g);
                Collections.sort(rec, (a, b) -> Long.compare(store.lastPlayed(b.pkg), store.lastPlayed(a.pkg)));
                if (!rec.isEmpty()) {
                    content.addView(libTitle("Terakhir dimainkan", null), u.lpm(-1, -2, 0, 0, 0, 6));
                    List<View> bn = new ArrayList<>();
                    for (int i = 0; i < Math.min(4, rec.size()); i++) bn.add(libBanner(rec.get(i)));
                    content.addView(libRowW(bn, bannerW, 92), u.lpm(-1, -2, 0, 0, 0, 12));
                }
            }
            content.addView(libTitle(libTab == 1 ? "Aplikasi" : libTab == 2 ? "Favorit" : "Game kamu", list.size() + ""), u.lpm(-1, -2, 0, 0, 0, 6));
            if (list.isEmpty()) {
                content.addView(u.tv(libTab == 2 ? "Belum ada favorit. Tahan sebuah game lalu pilih favorit." : "Kosong.", 11, u.muted, false), u.lpm(-2, -2, 2, 0, 0, 10));
            } else {
                List<View> gc = new ArrayList<>();
                for (GameInfo g : list) gc.add(libGameCard(g, 84));
                content.addView(libGrid(gc, 84, (w.max ? getWidth() : w.w) / u.dp(1) - 50 - 28), u.lpm(-1, -2, 0, 0, 0, 12));
            }
            if (libTab == 0) {
                content.addView(libTitle("Rekomendasi game mobile", null), u.lpm(-1, -2, 0, 0, 0, 6));
                List<View> pc = new ArrayList<>();
                for (int i = 0; i < 10; i++) pc.add(libPromoBanner(PROMO[i]));
                content.addView(libRowW(pc, bannerW, 92, true), u.lpm(-1, -2, 0, 0, 0, 12));
            }
        };
        onType(et, () -> { libQuery = et.getText().toString(); draw[0].run(); });
        paintTabs[0].run();
        draw[0].run();
        return root;
    }

    /** kisi yang membungkus ke bawah, kolom mengikuti lebar jendela */
    private View libGrid(List<View> items, int wDp, int availDp) {
        int cols = Math.max(3, availDp / (wDp + 10));
        LinearLayout col = u.vbox();
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) {
                row = u.hbox();
                col.addView(row, u.lpm(-1, -2, 0, 0, 0, 10));
            }
            row.addView(items.get(i), u.lpm(-2, -2, 0, 0, 10, 0));
        }
        return col;
    }

    private View libRowW(List<View> items, int wDp, int hDp) { return libRowW(items, wDp, hDp, false); }

    private View libRowW(List<View> items, int wDp, int hDp, boolean auto) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(getContext());
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = u.hbox();
        for (View v : items) r.addView(v, u.lpm(u.dp(wDp), u.dp(hDp), 0, 0, 10, 0));
        hs.addView(r);
        if (auto) autoScroll(hs, u.dp(wDp + 10), 3200);
        return hs;
    }

    /** menggeser baris ke samping sendiri; berhenti sebentar bila disentuh, kembali ke awal di ujung */
    private void autoScroll(final android.widget.HorizontalScrollView hs, final int step, final long period) {
        final long[] pause = {0};
        hs.setOnTouchListener((v, e) -> { pause[0] = System.currentTimeMillis() + 7000; return false; });
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (!hs.isAttachedToWindow()) return;
            if (System.currentTimeMillis() >= pause[0] && hs.getChildCount() > 0) {
                int max = hs.getChildAt(0).getWidth() - hs.getWidth();
                if (max > 0) {
                    int x = hs.getScrollX() + step;
                    hs.smoothScrollTo(x > max + step / 2 || hs.getScrollX() >= max ? 0 : Math.min(x, max), 0);
                }
            }
            hs.postDelayed(tick[0], period);
        };
        hs.postDelayed(tick[0], period);
    }

    private GradientDrawable circleStroke(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x00000000);
        g.setStroke(u.dp(1), color);
        return g;
    }

    private StudioPage.Host studioHost() {
        return new StudioPage.Host() {
            public void look() { applyWall(); }
            public void desk() { buildDesktop(); applyBarAlpha(); buildChromeContent(); }
            public void relayout() { }
            public void rebuild() { host.rebuild(); }
            public void packExport() { host.packExport(); }
            public void packImport() { host.packImport(); }
            public void pick(int k) { host.pick(k); }
            public void removeImage(int k) { host.removeImage(k); }
            public boolean hasImage(int k) {
                return store.img(k == 0 ? "wall.jpg" : k == 1 ? "banner_g.jpg" : k == 3 ? "wallv.mp4" : "char.png").exists();
            }
            public View advanced() { return host.advanced(); }
            public void say(String s) { toast(s != null ? s : "Halo!"); }
            public String[] themeNames() { return host.themeNames(); }
            public int[] themeColors() { return host.themeColors(); }
            public int themeIndex() { return host.themeIndex(); }
            public void setTheme(int i) { host.setTheme(i); }
            public int[] accents() { return host.accents(); }
            public void setAccent(int c) { host.setAccent(c); }
            public void charChanged() { }
        };
    }
}
