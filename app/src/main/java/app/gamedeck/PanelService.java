package app.gamedeck;

import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Panel melayang saat bermain. Tidak butuh root: hanya izin "tampil di atas aplikasi lain".
 * Dinyalakan saat game dibuka dari Y4X dan dimatikan saat kembali ke Y4X.
 */
public class PanelService extends Service {
    private WindowManager wm;
    private FrameLayout holder;
    private WindowManager.LayoutParams lp;
    private Store store;
    private Ui u;
    private long t0;
    private boolean open = false;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        if (holder != null) return START_NOT_STICKY;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        store = new Store(this);
        u = new Ui(this, store.accent(), 0xFF0B0C12, 0xFF14161F, 0xFFF2F3F8, 0xFF9AA0B4);
        t0 = SystemClock.elapsedRealtime();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        holder = new FrameLayout(this);
        lp = new WindowManager.LayoutParams(-2, -2,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        place();
        render();
        try {
            wm.addView(holder, lp);
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private int style() { return store.panelStyle(); }

    private void place() {
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        if (style() == 0) { lp.x = 0; lp.y = h / 3; }
        else if (style() == 1) { lp.x = w - u.dp(70); lp.y = h / 4; }
        else { lp.x = w / 2 - u.dp(40); lp.y = h - u.dp(34); }
    }

    private void render() {
        holder.removeAllViews();
        if (!open) {
            TextView b;
            if (style() == 0) {
                b = u.tv("›", 20, 0xFF05060A, true);
                b.setGravity(Gravity.CENTER);
                b.setBackground(u.rr(u.accent, 10));
                holder.addView(b, new FrameLayout.LayoutParams(u.dp(22), u.dp(64)));
            } else if (style() == 1) {
                b = u.tv("Y4X", 11, 0xFF05060A, true);
                b.setGravity(Gravity.CENTER);
                b.setBackground(u.rr(u.accent, 24));
                holder.addView(b, new FrameLayout.LayoutParams(u.dp(46), u.dp(46)));
            } else {
                b = u.tv("⌃", 14, 0xFF05060A, true);
                b.setGravity(Gravity.CENTER);
                b.setBackground(u.rr(u.accent, 12));
                holder.addView(b, new FrameLayout.LayoutParams(u.dp(80), u.dp(24)));
            }
            b.setAlpha(0.8f);
            drag(b, true);
            return;
        }
        LinearLayout p = u.vbox();
        p.setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12));
        p.setBackground(u.rr(0xF2101218, 16));
        p.addView(u.tv("Y4X  ·  panel", 11, u.accent, true));
        final TextView info = u.tv("", 13, u.text, true);
        p.addView(info, u.lpm(-2, -2, 0, 4, 0, 8));
        final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!open || holder == null) return;
                long s = (SystemClock.elapsedRealtime() - t0) / 1000;
                info.setText(String.format(Locale.US, "Main %d:%02d:%02d   %s", s / 3600, (s / 60) % 60, s % 60, battery()));
                holder.postDelayed(this, 1000);
            }
        };
        tick.run();
        TextView back = u.button("Kembali ke Y4X", true);
        back.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8));
        back.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
            stopSelf();
        });
        p.addView(back, u.lpm(u.dp(190), -2, 0, 0, 0, 6));
        final NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm.isNotificationPolicyAccessGranted()) {
            final boolean on = nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
            TextView d = u.button(on ? "Jangan ganggu: HIDUP" : "Jangan ganggu: MATI", false);
            d.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8));
            d.setOnClickListener(v -> {
                nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_ALL
                        : NotificationManager.INTERRUPTION_FILTER_NONE);
                render();
            });
            p.addView(d, u.lpm(u.dp(190), -2, 0, 0, 0, 6));
        }
        TextView close = u.button("Ciutkan", false);
        close.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(8));
        close.setOnClickListener(v -> { open = false; place(); update(); render(); });
        p.addView(close, u.lpm(u.dp(190), -2, 0, 0, 0, 0));
        holder.addView(p);
        p.setAlpha(0f);
        p.setScaleX(0.85f);
        p.setScaleY(0.85f);
        p.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
    }

    private String battery() {
        Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi == null) return "";
        int lv = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return lv < 0 ? "" : (lv * 100 / Math.max(1, sc)) + "%";
    }

    private void update() {
        try { wm.updateViewLayout(holder, lp); } catch (Exception ignored) { }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void drag(View v, final boolean toggle) {
        final float[] st = new float[4];
        final boolean[] moved = {false};
        v.setOnTouchListener((x, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX(); st[1] = e.getRawY(); st[2] = lp.x; st[3] = lp.y;
                    moved[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - st[0], dy = e.getRawY() - st[1];
                    if (Math.abs(dx) > u.dp(6) || Math.abs(dy) > u.dp(6)) moved[0] = true;
                    if (moved[0] && style() != 0) { lp.x = (int) (st[2] + dx); lp.y = (int) (st[3] + dy); update(); }
                    else if (moved[0]) { lp.y = (int) (st[3] + dy); update(); }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved[0] && toggle) {
                        open = true;
                        if (style() == 0) lp.x = 0;
                        update();
                        render();
                    }
                    return true;
                default:
                    return true;
            }
        });
    }

    @Override
    public void onDestroy() {
        if (holder != null) {
            try { wm.removeView(holder); } catch (Exception ignored) { }
            holder = null;
        }
        super.onDestroy();
    }
}
