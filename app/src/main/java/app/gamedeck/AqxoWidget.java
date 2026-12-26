package app.gamedeck;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.RemoteViews;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Widget layar utama: kartu kecil berisi karakter utama (ekspresinya berganti), jam dan tanggal, satu kalimat
 * dari karakter, dan rak mini berisi empat game yang paling sering dibuka. Ketuk kartu untuk membuka AQXO,
 * ketuk ikon game untuk langsung memainkannya. Semuanya digambar di HP ini; tidak ada data keluar.
 */
public class AqxoWidget extends AppWidgetProvider {
    private static final int[] GID = {R.id.wg1, R.id.wg2, R.id.wg3, R.id.wg4};

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, m, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        update(c, m, id);
    }

    /** dipanggil dari aplikasi (mis. saat jeda) supaya rak dan kalimatnya segar */
    static void refreshAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, AqxoWidget.class));
            if (ids != null && ids.length > 0) new AqxoWidget().onUpdate(c, m, ids);
        } catch (Throwable ignored) {
        }
    }

    private static void update(Context c, AppWidgetManager m, int id) {
        RemoteViews v;
        try {
            v = build(c, id);
        } catch (Throwable e) {
            v = new RemoteViews(c.getPackageName(), R.layout.widget_aqxo);
            v.setOnClickPendingIntent(R.id.wroot, openApp(c, 0));
        }
        try {
            m.updateAppWidget(id, v);
        } catch (Throwable ignored) {
        }
    }

    private static PendingIntent openApp(Context c, int rc) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, rc, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String t(String id, String en) { return I18n.isEn() ? en : id; }

    private static RemoteViews build(Context c, int wid) {
        Store s = new Store(c);
        boolean nova = Persona.nova(s);
        Persona.novaMain = nova;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_aqxo);

        v.setImageViewBitmap(R.id.wbg, card(s.accent()));
        v.setOnClickPendingIntent(R.id.wroot, openApp(c, 0));
        v.setTextColor(R.id.wbadge, s.accent());
        v.setTextViewText(R.id.wbadge, Persona.name(s) + " \u00B7 " + Bond.badge(s));

        // kalimat dan ekspresi
        String[] say = pick(s, nova);
        v.setTextViewText(R.id.wline, say[0]);
        Bitmap ch = character(c, s, nova, say[1]);
        if (ch != null) v.setImageViewBitmap(R.id.wchar, ch);

        // rak mini
        List<GameInfo> top = topGames(c, s);
        PackageManager pm = c.getPackageManager();
        for (int i = 0; i < GID.length; i++) {
            if (i >= top.size()) {
                v.setViewVisibility(GID[i], android.view.View.GONE);
                continue;
            }
            GameInfo g = top.get(i);
            Intent li = IsoLib.isIso(g.pkg) ? IsoLib.intent(c, g.pkg) : pm.getLaunchIntentForPackage(g.pkg);
            if (li == null && IsoLib.isIso(g.pkg)) li = pm.getLaunchIntentForPackage(c.getPackageName());
            v.setViewVisibility(GID[i], android.view.View.VISIBLE);
            if (g.icon != null) v.setImageViewBitmap(GID[i], icon(g.icon, 84));
            if (li != null) {
                li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                v.setOnClickPendingIntent(GID[i], PendingIntent.getActivity(c, 100 + i, li,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            }
        }
        if (top.isEmpty()) v.setTextViewText(R.id.wline, t("Belum ada game di rak. Buka AQXO untuk menambah.", "No games on the shelf yet. Open AQXO to add some."));
        return v;
    }

    /** {kalimat, ekspresi} */
    private static String[] pick(Store s, boolean nova) {
        Random r = new Random();
        List<String[]> pool = new ArrayList<>();
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 23 || h < 4) pool.add(new String[]{nova ? t("Sudah larut\u2026 istirahat ya.", "It's late\u2026 get some rest.") : t("Sudah larut, istirahat ya!", "It's late, get some rest!"), "mengantuk"});
        else if (h < 10) pool.add(new String[]{nova ? t("Selamat pagi\u2026 semoga lancar.", "Good morning\u2026 I hope it goes well.") : t("Pagi! Semangat hari ini!", "Morning! Do your best today!"), "senang"});
        else if (h < 15) pool.add(new String[]{nova ? t("Jangan lupa makan siang.", "Don't forget lunch.") : t("Sudah makan siang belum?", "Had lunch yet?"), "berpikir"});
        else pool.add(new String[]{nova ? t("Sore\u2026 waktunya rehat sebentar.", "Evening\u2026 time for a short break.") : t("Sore! Rehat sebentar yuk.", "Afternoon! Let's take a short break."), "idle"});
        try {
            for (List<MiruCue.Line> l : Memory.ambient(s, r)) pool.add(new String[]{l.get(l.size() > 1 ? 1 : 0).t, "senang"});
            for (List<MiruCue.Line> l : Bond.ambient(s, r)) pool.add(new String[]{l.get(0).t, l.get(0).e});
        } catch (Throwable ignored) {
        }
        String[][] idle = nova ? Lines.NOVA_IDLE : Lines.MIRU_IDLE;
        for (int i = 0; i < 3; i++) {
            String[] x = idle[r.nextInt(idle.length)];
            pool.add(new String[]{I18n.t(x[0]), x[1]});
        }
        List<String[]> shortOnes = new ArrayList<>();
        for (String[] x : pool) if (x[0] != null && x[0].length() <= 62) shortOnes.add(x);
        if (!shortOnes.isEmpty()) pool = shortOnes;
        return pool.get(r.nextInt(pool.size()));
    }

    private static List<GameInfo> topGames(Context c, final Store s) {
        List<GameInfo> out = new ArrayList<>();
        try {
            GameRepo.Result res = GameRepo.load(c, s);
            List<GameInfo> all = new ArrayList<>(res.games);
            Collections.sort(all, new Comparator<GameInfo>() {
                @Override public int compare(GameInfo a, GameInfo b) {
                    long x = s.launchCount(a.pkg), y = s.launchCount(b.pkg);
                    return x == y ? Long.compare(s.lastPlayed(b.pkg), s.lastPlayed(a.pkg)) : Long.compare(y, x);
                }
            });
            for (GameInfo g : all) { if (out.size() >= 4) break; out.add(g); }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static Bitmap icon(Drawable d, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, px, px);
        d.draw(cv);
        return b;
    }

    /** kartu gelap membulat dengan semburat warna aksen */
    private static Bitmap card(int accent) {
        int w = 400, h = 200;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF r = new RectF(0, 0, w, h);
        p.setShader(new LinearGradient(0, 0, w, h, 0xF2151622, 0xF20B0C14, Shader.TileMode.CLAMP));
        cv.drawRoundRect(r, 30, 30, p);
        p.setShader(new LinearGradient(0, 0, w * 0.7f, h, (accent & 0x00FFFFFF) | 0x44000000, 0x00000000, Shader.TileMode.CLAMP));
        cv.drawRoundRect(r, 30, 30, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(0x22FFFFFF);
        cv.drawRoundRect(new RectF(1, 1, w - 1, h - 1), 29, 29, p);
        return b;
    }

    private static Bitmap character(Context c, Store s, boolean nova, String emo) {
        String dir = nova ? Persona.NOVA_DIR : Skins.miruDir(c, s);
        Bitmap b = load(c, dir, emo);
        if (b == null) b = load(c, dir, "idle");
        return b;
    }

    private static Bitmap load(Context c, String dir, String name) {
        try (InputStream in = c.getAssets().open(dir + "/" + name + ".png")) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            byte[] data = readAll(in);
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            while (o.outHeight / sample > 480) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap raw = BitmapFactory.decodeByteArray(data, 0, data.length, o2);
            if (raw == null) return null;
            int maxH = 300;
            if (raw.getHeight() <= maxH) return raw;
            int nw = Math.max(1, Math.round(raw.getWidth() * (maxH / (float) raw.getHeight())));
            return Bitmap.createScaledBitmap(raw, nw, maxH, true);
        } catch (Throwable e) {
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }
}
