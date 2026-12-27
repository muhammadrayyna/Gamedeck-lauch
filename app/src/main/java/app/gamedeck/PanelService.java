package app.gamedeck;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.Random;

/**
 * Smart Panel: lapisan kecil di atas game yang sedang dimainkan. Isinya crosshair (tidak menghalangi sentuhan)
 * dan panel geser dari tepi layar: jam, baterai, suhu, lama sesi, volume, timer, tips karakter.
 * Semua berjalan di perangkat. Butuh izin "tampil di atas aplikasi lain".
 * Smart Panel: a small overlay above the running game. Crosshair (touch-through) and an edge panel with
 * clock, battery, temperature, session time, volume, timer and a character tip. Runs fully on the device.
 */
public class PanelService extends Service {
    static final String ACT_STOP = "app.gamedeck.panel.STOP";
    static final String EXTRA_GAME = "game";
    static final String EXTRA_PREVIEW = "preview";
    private static final String CHANNEL = "aqxo_panel";
    private static final int NOTIF = 4711;

    private static PanelService inst;

    private WindowManager wm;
    private Store store;
    private Handler hd;
    private CrossView cross;
    private TextView handle;
    private LinearLayout panel;
    private TextView tvInfo, tvSess, tvVol, tvTimer, tvTip, btnCross;
    private CountDownTimer timer;
    private boolean panelOpen, preview;
    private long t0;
    private String game = "";
    private final Random rnd = new Random();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateInfo();
            hd.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------------ pintu masuk dari luar

    static boolean canDraw(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    static boolean running() { return inst != null; }

    static void start(Context c, String game, boolean preview) {
        if (!canDraw(c)) return;
        Intent i = new Intent(c, PanelService.class);
        i.putExtra(EXTRA_GAME, game == null ? "" : game);
        i.putExtra(EXTRA_PREVIEW, preview);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) { }
    }

    static void stop(Context c) {
        try {
            c.stopService(new Intent(c, PanelService.class));
        } catch (Throwable ignored) { }
    }

    /** dipanggil saat pengaturan crosshair berubah supaya terlihat langsung */
    static void refresh() {
        PanelService p = inst;
        if (p != null && p.cross != null) p.applyCross();
    }

    // ------------------------------------------------------------------ siklus hidup

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACT_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startFg();
        if (!canDraw(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (inst == null || cross == null) {
            inst = this;
            store = new Store(this);
            wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            hd = new Handler(Looper.getMainLooper());
            t0 = System.currentTimeMillis();
            preview = intent != null && intent.getBooleanExtra(EXTRA_PREVIEW, false);
            game = intent == null ? "" : intent.getStringExtra(EXTRA_GAME);
            if (game == null) game = "";
            try {
                buildCross();
                if (!preview) {
                    buildHandle();
                    hd.post(tick);
                }
            } catch (Throwable t) {
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (timer != null) timer.cancel();
        if (hd != null) hd.removeCallbacksAndMessages(null);
        removeView(cross);
        removeView(handle);
        removeView(panel);
        cross = null; handle = null; panel = null;
        inst = null;
        super.onDestroy();
    }

    private void removeView(View v) {
        try { if (v != null && wm != null) wm.removeView(v); } catch (Throwable ignored) { }
    }

    private void startFg() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Smart Panel", NotificationManager.IMPORTANCE_MIN));
        }
        Intent back = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent pi = back == null ? null : PendingIntent.getActivity(this, 0, back, PendingIntent.FLAG_IMMUTABLE);
        Intent st = new Intent(this, PanelService.class).setAction(ACT_STOP);
        PendingIntent ps = PendingIntent.getService(this, 1, st, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("AQXO Smart Panel")
                .setContentText(t("Aktif di atas game. Ketuk untuk kembali ke AQXO.", "Active over your game. Tap to return to AQXO."))
                .setOngoing(true);
        if (pi != null) b.setContentIntent(pi);
        b.addAction(new Notification.Action.Builder(null, t("Matikan", "Turn off"), ps).build());
        Notification n = b.build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(NOTIF, n);
        } catch (Throwable ignored) { }
    }

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private WindowManager.LayoutParams lp(int w, int h, int flags) {
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        return new WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT);
    }

    // ------------------------------------------------------------------ crosshair

    private static final class CrossView extends View {
        int style, color, alpha;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), o = new Paint(Paint.ANTI_ALIAS_FLAG);
        CrossView(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            o.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            o.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f - 3f;
            float st = Math.max(2f, r / 9f);
            int a = Math.round(255 * alpha / 100f);
            o.setColor(Color.argb(Math.round(a * 0.6f), 0, 0, 0));
            p.setColor((color & 0x00FFFFFF) | (a << 24));
            for (int pass = 0; pass < 2; pass++) {
                Paint q = pass == 0 ? o : p;
                q.setStrokeWidth(pass == 0 ? st + 3f : st);
                q.setStyle(Paint.Style.STROKE);
                float gap = r * 0.28f;
                switch (style) {
                    case 0: // titik
                        q.setStyle(Paint.Style.FILL);
                        cv.drawCircle(cx, cy, pass == 0 ? st * 1.6f + 1.5f : st * 1.6f, q);
                        break;
                    case 1: // silang dengan celah
                        cv.drawLine(cx - r, cy, cx - gap, cy, q);
                        cv.drawLine(cx + gap, cy, cx + r, cy, q);
                        cv.drawLine(cx, cy - r, cx, cy - gap, q);
                        cv.drawLine(cx, cy + gap, cx, cy + r, q);
                        break;
                    case 2: // lingkaran
                        cv.drawCircle(cx, cy, r * 0.8f, q);
                        break;
                    case 3: // lingkaran dan titik
                        cv.drawCircle(cx, cy, r * 0.8f, q);
                        q.setStyle(Paint.Style.FILL);
                        cv.drawCircle(cx, cy, pass == 0 ? st * 1.3f + 1.5f : st * 1.3f, q);
                        break;
                    default: // plus penuh dan titik
                        cv.drawLine(cx - r, cy, cx + r, cy, q);
                        cv.drawLine(cx, cy - r, cx, cy + r, q);
                        q.setStyle(Paint.Style.FILL);
                        cv.drawCircle(cx, cy, pass == 0 ? st * 1.3f + 1.5f : st * 1.3f, q);
                        break;
                }
            }
        }
    }

    private void buildCross() {
        cross = new CrossView(this);
        WindowManager.LayoutParams l = lp(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        l.gravity = Gravity.CENTER;
        wm.addView(cross, l);
        applyCross();
    }

    private void applyCross() {
        if (cross == null) return;
        boolean on = store.getb("sp_cross", true);
        cross.style = store.geti("sp_style", 1);
        cross.color = store.geti("sp_color", 0xFF00FF66);
        cross.alpha = store.geti("sp_alpha", 90);
        int size = dp(Math.max(12, store.geti("sp_size", 44)));
        WindowManager.LayoutParams l = (WindowManager.LayoutParams) cross.getLayoutParams();
        l.width = size;
        l.height = size;
        l.x = dp(store.geti("sp_ox", 0));
        l.y = dp(store.geti("sp_oy", 0));
        cross.setVisibility(on || preview ? View.VISIBLE : View.GONE);
        try { wm.updateViewLayout(cross, l); } catch (Throwable ignored) { }
        cross.invalidate();
        if (btnCross != null) btnCross.setText(t("Crosshair: ", "Crosshair: ") + (on ? t("NYALA", "ON") : t("MATI", "OFF")));
    }

    // ------------------------------------------------------------------ pegangan dan panel

    private void buildHandle() {
        handle = new TextView(this);
        handle.setText("\u2039");
        handle.setTextColor(0xFFFFFFFF);
        handle.setTextSize(20);
        handle.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x66000000);
        g.setCornerRadii(new float[]{dp(14), dp(14), 0, 0, 0, 0, dp(14), dp(14)});
        handle.setBackground(g);
        handle.setOnClickListener(v -> openPanel());
        WindowManager.LayoutParams l = lp(dp(22), dp(72), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        l.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        wm.addView(handle, l);
    }

    private TextView btn(String tx, int fill) {
        TextView b = new TextView(this);
        b.setText(tx);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(10));
        b.setBackground(g);
        return b;
    }

    private TextView label(String tx, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(tx);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private LinearLayout.LayoutParams row(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        return p;
    }

    private void openPanel() {
        if (panel != null) return;
        int accent = store.accent();
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEE10131C);
        bg.setCornerRadii(new float[]{dp(18), dp(18), 0, 0, 0, 0, dp(18), dp(18)});
        bg.setStroke(dp(1), 0x44FFFFFF);
        panel.setBackground(bg);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("Smart Panel", 14, 0xFFFFFFFF, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView x = label("\u2715", 16, 0xFFFFFFFF, true);
        x.setPadding(dp(10), dp(2), dp(4), dp(2));
        x.setOnClickListener(v -> closePanel());
        head.addView(x);
        panel.addView(head);

        tvInfo = label("", 12, 0xFFFFFFFF, false);
        panel.addView(tvInfo, row(6));
        tvSess = label("", 11, 0xAAFFFFFF, false);
        panel.addView(tvSess, row(2));

        btnCross = btn("", accent & 0x00FFFFFF | 0xCC000000);
        btnCross.setOnClickListener(v -> {
            store.putb("sp_cross", !store.getb("sp_cross", true));
            applyCross();
        });
        TextView style = btn(t("Gaya", "Style") + " \u25B8", 0xFF2A3042);
        style.setOnClickListener(v -> {
            store.puti("sp_style", (store.geti("sp_style", 1) + 1) % 5);
            applyCross();
        });
        LinearLayout cr = new LinearLayout(this);
        cr.addView(btnCross, new LinearLayout.LayoutParams(0, -2, 1.6f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
        sl.leftMargin = dp(6);
        cr.addView(style, sl);
        panel.addView(cr, row(10));
        applyCross();

        LinearLayout vr = new LinearLayout(this);
        vr.setGravity(Gravity.CENTER_VERTICAL);
        TextView vm = btn("\u2212", 0xFF2A3042);
        vm.setOnClickListener(v -> vol(-1));
        tvVol = label("", 12, 0xFFFFFFFF, true);
        tvVol.setGravity(Gravity.CENTER);
        TextView vp = btn("+", 0xFF2A3042);
        vp.setOnClickListener(v -> vol(1));
        vr.addView(vm, new LinearLayout.LayoutParams(dp(44), -2));
        vr.addView(tvVol, new LinearLayout.LayoutParams(0, -2, 1f));
        vr.addView(vp, new LinearLayout.LayoutParams(dp(44), -2));
        panel.addView(vr, row(8));
        vol(0);

        tvTimer = label(t("Timer", "Timer"), 11, 0xAAFFFFFF, false);
        panel.addView(tvTimer, row(10));
        LinearLayout tr = new LinearLayout(this);
        int[] mins = {5, 10, 15, 30};
        for (final int mn : mins) {
            TextView b = btn(mn + "m", 0xFF2A3042);
            b.setOnClickListener(v -> startTimer(mn));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.leftMargin = dp(3);
            p.rightMargin = dp(3);
            tr.addView(b, p);
        }
        panel.addView(tr, row(4));

        tvTip = label(tip(), 11, 0xCCFFFFFF, false);
        tvTip.setPadding(dp(2), dp(2), dp(2), dp(2));
        panel.addView(tvTip, row(10));

        LinearLayout bt = new LinearLayout(this);
        TextView home = btn(t("Ke AQXO", "To AQXO"), accent & 0x00FFFFFF | 0xCC000000);
        home.setOnClickListener(v -> {
            Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
        });
        TextView off = btn(t("Matikan", "Turn off"), 0xFF5A2430);
        off.setOnClickListener(v -> stopSelf());
        bt.addView(home, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(0, -2, 1f);
        ol.leftMargin = dp(6);
        bt.addView(off, ol);
        panel.addView(bt, row(10));

        WindowManager.LayoutParams l = lp(dp(236), -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        l.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        wm.addView(panel, l);
        if (handle != null) handle.setVisibility(View.GONE);
        panelOpen = true;
        updateInfo();
    }

    private void closePanel() {
        removeView(panel);
        panel = null;
        tvInfo = null; tvSess = null; tvVol = null; tvTimer = null; tvTip = null; btnCross = null;
        panelOpen = false;
        if (handle != null) handle.setVisibility(View.VISIBLE);
    }

    private void vol(int d) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null || tvVol == null) return;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (d != 0) {
            cur = Math.max(0, Math.min(max, cur + d));
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, cur, 0); } catch (Throwable ignored) { }
        }
        tvVol.setText(t("Volume ", "Volume ") + (max == 0 ? 0 : cur * 100 / max) + "%");
    }

    private void startTimer(int minutes) {
        if (timer != null) timer.cancel();
        timer = new CountDownTimer(minutes * 60000L, 1000) {
            @Override public void onTick(long ms) {
                if (tvTimer != null) tvTimer.setText(t("Timer: ", "Timer: ") + fmt(ms / 1000) + t("  (ketuk untuk batal)", "  (tap to cancel)"));
            }
            @Override public void onFinish() {
                if (tvTimer != null) tvTimer.setText(t("Waktu habis!", "Time's up!"));
                try {
                    Vibrator vb = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                    if (vb != null) vb.vibrate(new long[]{0, 300, 150, 300, 150, 500}, -1);
                } catch (Throwable ignored) { }
                if (!panelOpen) openPanel();
            }
        }.start();
        if (tvTimer != null) tvTimer.setOnClickListener(v -> {
            if (timer != null) timer.cancel();
            tvTimer.setText(t("Timer dibatalkan", "Timer cancelled"));
        });
    }

    private static String fmt(long s) {
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    private void updateInfo() {
        if (tvInfo == null) return;
        java.util.Calendar c = java.util.Calendar.getInstance();
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        String bat = "";
        if (b != null) {
            int lv = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int tp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            boolean chg = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            bat = "   " + (chg ? "\u26A1" : "\uD83D\uDD0B") + (lv * 100 / Math.max(1, sc)) + "%   " + String.format(Locale.US, "%.1f\u00B0C", tp / 10f);
        }
        tvInfo.setText(String.format(Locale.US, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE)) + bat);
        long sec = (System.currentTimeMillis() - t0) / 1000;
        tvSess.setText((game.isEmpty() ? t("Sesi: ", "Session: ") : game + " \u00B7 ") + fmt(sec));
    }

    private String tip() {
        String[] id = {
                "Istirahatkan mata tiap 30 menit: lihat jauh selama 20 detik.",
                "Minum air dulu sebelum ronde berikutnya.",
                "HP terasa panas? Turunkan kecerahan atau lepas casing sebentar.",
                "Atur timer supaya tidak lupa waktu.",
                "Regangkan jari dan pergelangan tangan sebentar.",
                "Duduk tegak, bahu rileks. Mainnya jadi lebih enak.",
                "Baterai tipis? Kurangi kecerahan sebelum lanjut.",
                "Selesaikan satu ronde lagi, lalu istirahat sebentar ya."};
        String[] en = {
                "Rest your eyes every 30 minutes: look far away for 20 seconds.",
                "Have some water before the next round.",
                "Phone feeling hot? Lower the brightness or take the case off for a bit.",
                "Set a timer so you don't lose track of time.",
                "Stretch your fingers and wrists for a moment.",
                "Sit up straight and relax your shoulders. It feels better.",
                "Battery low? Lower the brightness before you continue.",
                "One more round, then a short break, okay?"};
        int i = rnd.nextInt(id.length);
        return (Persona.nova(store) ? "Nova: " : Persona.miruName(store) + ": ") + (I18n.isEn() ? en[i] : id[i]);
    }
}
