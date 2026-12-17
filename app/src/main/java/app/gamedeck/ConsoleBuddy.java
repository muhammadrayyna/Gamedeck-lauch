package app.gamedeck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Karakter pendamping khusus mode Konsol. Berjalan pelan di dasar layar rak game, bereaksi pada game yang
 * disorot, pindah tab, Pustaka, tombol Main, diketuk, ditahan, dibiarkan diam, baterai, dan waktu.
 * Reaksinya berbeda dari Miru di Desktop (yang membahas jendela dan desktop).
 */
final class ConsoleBuddy extends FrameLayout {
    private final Store store;
    private final Supplier<String> userName;
    private final Avatar av;
    private final FrameLayout holder;
    private final FrameLayout box;
    private final TextView bubble;
    private final Handler hd = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final float d;
    private final int aw, ah, roomTop;
    private final int accent;

    private boolean shown, hiddenForUi = true, walking, sleeping, busy, firstShow = true;
    private float x;           // posisi kiri kotak (px)
    private int facing = 1;
    private ValueAnimator walkAn;
    private long lastInput = System.currentTimeMillis(), lastSay, stageShownAt;
    private int pokes;
    private long pokeAt;
    private String lastSel = "";
    private int selCount;

    ConsoleBuddy(Context c, Store store, int accent, Supplier<String> userName) {
        super(c);
        this.store = store;
        this.accent = accent;
        this.userName = userName;
        d = c.getResources().getDisplayMetrics().density;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int sh = Math.min(dm.widthPixels, dm.heightPixels);
        int s = store.geti("con_buddysz", 1);
        float frac = s == 0 ? 0.26f : s == 2 ? 0.42f : 0.34f;
        av = AvatarFactory.make(c, store, accent);
        if (av instanceof PngAvatar) ((PngAvatar) av).autoMood(false);
        int[] sz = av.size((int) (sh * frac / 1.45f));
        aw = sz[0];
        ah = sz[1];
        roomTop = (int) (62 * d);
        setClipChildren(false);

        box = new FrameLayout(c);
        box.setClipChildren(false);
        holder = new FrameLayout(c);
        holder.setClipChildren(false);
        holder.addView(av.view(), new LayoutParams(aw, ah));
        LayoutParams hlp = new LayoutParams(aw, ah, Gravity.BOTTOM | Gravity.START);
        hlp.bottomMargin = -(int) (ah * 0.10f);
        box.addView(holder, hlp);

        bubble = new TextView(c);
        bubble.setTextColor(0xFF22232B);
        bubble.setTextSize(12f);
        bubble.setMaxWidth((int) (200 * d));
        bubble.setPadding((int) (11 * d), (int) (7 * d), (int) (11 * d), (int) (8 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF7FFFFFF);
        bg.setCornerRadius(14 * d);
        bg.setStroke(Math.max(1, (int) d), 0x26000000);
        bubble.setBackground(bg);
        bubble.setAlpha(0f);
        bubble.setVisibility(GONE);
        box.addView(bubble, new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        LayoutParams blp = new LayoutParams(aw, ah + roomTop, Gravity.BOTTOM | Gravity.START);
        addView(box, blp);
        box.setAlpha(0f);

        av.setOnTapListener(this::onTap);
        av.setOnLongListener(this::onLong);
    }

    // ------------------------------------------------------------ siklus
    private int layerW() { return getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels; }
    private float minX() { return layerW() * 0.36f; }
    private float maxX() { return Math.max(minX() + 1, layerW() * 0.72f - aw * 0.55f); }

    /** 0 layar pengguna, 1 rak, 2 Pustaka, 3 pengaturan/menu terbuka */
    void setStage(int st) {
        boolean want = st == 1 && store.getb("con_buddy", true);
        if (want == !hiddenForUi && shown) return;
        if (!want) {
            hiddenForUi = true;
            hd.removeCallbacks(brain);
            stopWalk();
            box.animate().cancel();
            box.animate().alpha(0f).setDuration(200).start();
            bubbleOff();
            return;
        }
        hiddenForUi = false;
        stageShownAt = System.currentTimeMillis();
        if (!shown || box.getAlpha() < 0.01f) {
            shown = true;
            post(this::enter);
        }
        hd.removeCallbacks(brain);
        hd.postDelayed(brain, 3500);
        hd.removeCallbacks(sleepCheck);
        hd.postDelayed(sleepCheck, 15000);
    }

    private void enter() {
        if (hiddenForUi) return;
        // masuk berjalan dari tepi kanan layar
        x = layerW();
        box.setTranslationX(x);
        box.setAlpha(1f);
        facing = -1;
        holder.setScaleX(-1f);
        float to = minX() + rnd.nextFloat() * (maxX() - minX());
        walkTo(to, () -> {
            av.emote("senang");
            if (firstShow) { firstShow = false; say(greet()); }
        });
    }

    void destroy() {
        hd.removeCallbacksAndMessages(null);
        stopWalk();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        destroy();
    }

    // ------------------------------------------------------------ gerak
    private void stopWalk() {
        if (walkAn != null) { walkAn.cancel(); walkAn = null; }
        walking = false;
        holder.setTranslationY(0f);
        holder.setRotation(0f);
    }

    private void face(int dir) {
        if (dir == facing) return;
        facing = dir;
        holder.animate().cancel();
        holder.animate().scaleX(dir).setDuration(160).start();
    }

    /** berjalan ke posisi x dengan ayunan naik turun, lalu memanggil selesai */
    private void walkTo(final float to, final Runnable done) {
        stopWalk();
        float dist = Math.abs(to - x);
        if (dist < 8 * d) { if (done != null) done.run(); return; }
        face(to > x ? 1 : -1);
        walking = true;
        final float from = x;
        long dur = (long) (dist / (78f * d) * 1000f);
        walkAn = ValueAnimator.ofFloat(0f, 1f);
        walkAn.setDuration(Math.max(300, dur));
        walkAn.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        walkAn.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            x = from + (to - from) * f;
            box.setTranslationX(x);
            double ph = a.getCurrentPlayTime() / 1000.0 * Math.PI * 2 / 0.46;
            float amp = (float) Math.sin(Math.PI * Math.min(1f, f * 6f)) * (float) Math.sin(Math.PI * Math.min(1f, (1f - f) * 6f + 0.0001f));
            holder.setTranslationY(-Math.abs((float) Math.sin(ph)) * 5f * d * Math.min(1f, Math.max(0.3f, amp)));
            holder.setRotation((float) Math.sin(ph) * 2.6f * facing);
        });
        walkAn.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (cancelled) return;
                walking = false;
                holder.setTranslationY(0f);
                holder.setRotation(0f);
                if (done != null) done.run();
            }
        });
        walkAn.start();
    }

    private void hop() {
        holder.animate().cancel();
        holder.animate().translationY(-14 * d).setDuration(150).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> holder.animate().translationY(0f).setDuration(190).setInterpolator(new OvershootInterpolator(2f)).start()).start();
    }

    private void dance() {
        if (walking) return;
        av.emote("senang");
        final ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(1500);
        an.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            holder.setRotation((float) Math.sin(f * Math.PI * 6) * 6f * (1f - f));
            holder.setTranslationY(-Math.abs((float) Math.sin(f * Math.PI * 3)) * 9f * d);
        });
        an.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { holder.setRotation(0f); holder.setTranslationY(0f); }
        });
        an.start();
    }

    private void lookAround() {
        if (walking) return;
        face(-facing);
        hd.postDelayed(() -> { if (!walking) face(rnd.nextBoolean() ? 1 : -1); }, 900);
    }

    private void wanderOff() {
        if (walking) return;
        final float back = minX() + rnd.nextFloat() * (maxX() - minX());
        say(pick("Aku jalan-jalan sebentar ya.", "Mau cari angin dulu.", "Sebentar, ya!"));
        hd.postDelayed(() -> walkTo(layerW() + 10 * d, () -> hd.postDelayed(() -> {
            if (hiddenForUi) return;
            face(-1);
            walkTo(back, () -> { av.emote("senang"); say(pick("Aku balik!", "Sudah puas jalan-jalan.", "Ada yang seru selama aku pergi?")); });
        }, 5000 + rnd.nextInt(4000))), 1300);
    }

    // ------------------------------------------------------------ bubble
    private void bubbleOff() {
        hd.removeCallbacks(hideBubble);
        bubble.animate().cancel();
        bubble.animate().alpha(0f).setDuration(160).withEndAction(() -> bubble.setVisibility(GONE)).start();
        av.setTalking(false);
    }

    private final Runnable hideBubble = this::bubbleOff;

    private void say(String t) {
        if (t == null || t.isEmpty() || hiddenForUi || !store.getb("con_buddytalk", true)) return;
        lastSay = System.currentTimeMillis();
        hd.removeCallbacks(hideBubble);
        bubble.setText(t);
        bubble.setVisibility(VISIBLE);
        bubble.setTranslationY(0f);
        // jaga bubble tetap di dalam layar
        bubble.measure(MeasureSpec.makeMeasureSpec((int) (200 * d), MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
        float bw = bubble.getMeasuredWidth();
        float center = x + aw / 2f;
        float left = center - bw / 2f, margin = 10 * d;
        float shift = 0;
        if (left < margin) shift = margin - left;
        else if (left + bw > layerW() - margin) shift = layerW() - margin - (left + bw);
        bubble.setTranslationX(shift);
        bubble.setAlpha(0f);
        bubble.animate().cancel();
        bubble.animate().alpha(1f).setDuration(160).start();
        av.setTalking(true);
        hd.postDelayed(() -> av.setTalking(false), Math.min(2200, 500 + t.length() * 38L));
        hd.postDelayed(hideBubble, 2600 + t.length() * 55L);
    }

    private String pick(String... l) { return l[rnd.nextInt(l.length)]; }
    private boolean quiet() { return System.currentTimeMillis() - lastSay < 5000; }

    // ------------------------------------------------------------ otak
    private int actMs(boolean lo) {
        int a = store.geti("con_buddyact", 1);
        int[][] r = {{9000, 18000}, {4500, 10000}, {2500, 5500}};
        return rnd.nextInt(r[a][1] - r[a][0]) + r[a][0];
    }

    private final Runnable brain = new Runnable() {
        @Override public void run() {
            if (hiddenForUi) return;
            try { think(); } catch (Exception ignored) { }
            hd.postDelayed(this, actMs(false));
        }
    };

    private final Runnable sleepCheck = new Runnable() {
        @Override public void run() {
            if (hiddenForUi) return;
            long idle = System.currentTimeMillis() - lastInput;
            if (!sleeping && idle > 75000 && !walking) {
                sleeping = true;
                av.pose("mengantuk");
                say("Zzz\u2026");
            } else if (!sleeping && idle > 40000 && !walking) {
                av.emote("mengantuk");
                say(pick("Hoaam\u2026 sepi ya.", "Kamu masih di sana?", "Aku mulai ngantuk\u2026"));
            }
            hd.postDelayed(this, 12000);
        }
    };

    private void wake(boolean surprised) {
        lastInput = System.currentTimeMillis();
        if (sleeping) {
            sleeping = false;
            av.pose("kaget");
            hop();
            say(pick("Eh! Aku nggak tidur kok.", "Hah? Sudah mau main?", "Aku bangun, aku bangun!"));
            hd.postDelayed(() -> { if (!sleeping) av.pose("idle"); }, 1800);
        }
    }

    private void think() {
        if (sleeping || busy) return;
        int r = rnd.nextInt(100);
        if (walking) return;
        if (r < 40) {
            float to = minX() + rnd.nextFloat() * (maxX() - minX());
            walkTo(to, () -> { if (rnd.nextInt(3) == 0) lookAround(); });
        } else if (r < 62) {
            if (!quiet()) { chatter(); }
        } else if (r < 72) {
            hop();
            if (rnd.nextBoolean()) av.emote("senang");
        } else if (r < 80) {
            lookAround();
            av.emote("berpikir");
        } else if (r < 87) {
            dance();
            if (!quiet() && rnd.nextBoolean()) say(pick("Lagi semangat nih!", "Ayo main sesuatu!", "Hup hup hup!"));
        } else if (r < 92) {
            av.emote("mengantuk");
            say(pick("Hoaam\u2026", "Rak ini nyaman buat bersantai.", "Santai dulu sebentar."));
        } else if (r < 96) {
            int b = battery();
            if (b >= 0 && b <= 20) { av.emote("lelah"); say("Baterai tinggal " + b + "%. Colok dulu yuk."); }
            else if (b >= 95) say("Baterai penuh, siap main lama.");
            else chatter();
        } else {
            wanderOff();
        }
    }

    private void chatter() {
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        String[] g = {
                "Mau main apa hari ini?", "Geser pelan-pelan saja, tidak usah buru-buru.",
                "Tekan ikon kaca pembesar buat buka Pustaka.", "Ketuk judul game untuk lihat detailnya.",
                "Kamu bisa ganti banner tiap game, lho.", "Coba tab Favorit kalau bingung milih.",
                "Aku jagain rak game ya.", "Raknya rapi banget hari ini.",
                "Ada game yang sudah lama tidak dibuka?", "Jangan lupa minum air putih.",
                "Mau aku pilihkan game secara acak? Coba tab Terakhir.", "Dari rak ini semua game kelihatan, enak ya."
        };
        String[] morning = {"Pagi! Sarapan dulu sebelum main.", "Pagi-pagi sudah main, semangat sekali."};
        String[] noon = {"Sudah makan siang belum?", "Siang-siang enaknya main santai."};
        String[] eve = {"Sore begini cocok buat satu ronde.", "Sudah sore, jangan lupa istirahat."};
        String[] night = {"Sudah malam, jangan begadang ya.", "Mataku mulai berat, tapi aku temani."};
        String t;
        if (rnd.nextInt(3) == 0) {
            t = h < 11 ? pick(morning) : h < 15 ? pick(noon) : h < 19 ? pick(eve) : pick(night);
            if (h >= 0 && h < 4) t = "Sudah lewat tengah malam\u2026 tidur yuk.";
        } else t = pick(g);
        av.emote(rnd.nextInt(3) == 0 ? "berpikir" : "senang");
        say(t);
    }

    private String greet() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String n = userName.get();
        String w = h < 4 ? "Masih terjaga, " : h < 11 ? "Selamat pagi, " : h < 15 ? "Selamat siang, " : h < 19 ? "Selamat sore, " : "Selamat malam, ";
        return w + n + "! Raknya sudah kusiapkan.";
    }

    private int battery() {
        try {
            Intent i = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return -1;
            int l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            return l < 0 ? -1 : l * 100 / Math.max(1, s);
        } catch (Exception e) { return -1; }
    }

    // ------------------------------------------------------------ kejadian dari Konsol
    /** game di rak disorot */
    void onSelect(String pkg, String label, boolean played) {
        lastInput = System.currentTimeMillis();
        if (sleeping) { wake(true); return; }
        if (hiddenForUi || pkg == null || pkg.equals(lastSel)) { lastSel = pkg == null ? "" : pkg; return; }
        lastSel = pkg;
        if (System.currentTimeMillis() - stageShownAt < 1200) return;
        selCount++;
        // tidak bereaksi pada setiap geseran, supaya tidak berisik
        if (quiet() || rnd.nextInt(4) != 0) return;
        if (selCount > 12 && rnd.nextBoolean()) {
            selCount = 0;
            av.emote("lelah");
            say(pick("Banyak sekali pilihannya ya.", "Kamu muter-muter terus, nih.", "Sudah ketemu yang mau dimainkan?"));
            return;
        }
        if (played) {
            av.emote(rnd.nextBoolean() ? "senang" : "berpikir");
            say(pick("Main " + label + " lagi?", label + ", ya. Pilihan favoritmu!", "Wah, " + label + ". Aku ikut nonton.", "Pasti seru. Ayo!"));
        } else {
            av.emote(rnd.nextBoolean() ? "kaget" : "berpikir");
            say(pick(label + " belum pernah kamu mainkan lho.", "Coba " + label + ", siapa tahu cocok.", "Ooh, " + label + ". Penasaran juga aku.", "Game baru? Aku dukung!"));
        }
    }

    void onLaunch(String label) {
        lastInput = System.currentTimeMillis();
        wake(false);
        av.emote("senang");
        hop();
        say(pick("Selamat bermain " + label + "!", "Semangat! Aku tunggu di sini.", "Gas! Jangan lupa istirahat."));
    }

    void onTab(String name) {
        lastInput = System.currentTimeMillis();
        if (sleeping) { wake(true); return; }
        if (System.currentTimeMillis() - stageShownAt < 1200 || quiet()) return;
        if (rnd.nextInt(3) != 0) return;
        lookAround();
        say("Tab " + name + (name.equals("Favorit") ? ": isinya yang paling kamu suka." : name.equals("Terakhir") ? ": yang baru kamu mainkan." : "."));
    }

    /** dibuka kembali dari game atau aplikasi lain */
    void onWelcomeBack(String lastGame) {
        if (hiddenForUi) return;
        av.emote("senang");
        hop();
        say(lastGame == null || lastGame.isEmpty() ? "Selamat datang kembali!" : "Selamat datang kembali! Seru main " + lastGame + "?");
    }

    void onLibraryClosed() {
        // kembali ke rak: masuk lagi dari kanan (ditangani setStage), pesan singkat
        hd.postDelayed(() -> { if (!hiddenForUi) say(pick("Sudah ketemu di Pustaka?", "Balik ke rak lagi.", "Pustaka lengkap ya isinya.")); }, 1900);
    }

    void onSettingsClosed() {
        hd.postDelayed(() -> { if (!hiddenForUi) { av.emote("senang"); say("Pengaturan sudah disimpan."); } }, 600);
    }

    // ------------------------------------------------------------ sentuhan
    private void onTap() {
        wake(true);
        long now = System.currentTimeMillis();
        pokes = now - pokeAt < 2500 ? pokes + 1 : 1;
        pokeAt = now;
        stopWalk();
        switch (pokes) {
            case 1: av.emote("senang"); hop(); say(pick("Halo!", "Ya?", "Hai, " + userName.get() + "!")); break;
            case 2: av.emote("kaget"); say(pick("Eh, geli!", "Kaget aku!", "Hei!")); break;
            case 3: av.emote("malu"); say(pick("J-jangan dipencet terus\u2026", "Malu tahu\u2026", "Ih, kamu ini.")); break;
            case 4: av.emote("marah"); say("Sudah dong, nanti aku ngambek!"); break;
            case 5: av.emote("sedih"); say("Hmph. Aku diabaikan\u2026"); break;
            default:
                av.emote("lelah");
                say(pick("Capek\u2026 aku mau duduk.", "Ampun, ampun!", "Oke oke, aku nyerah."));
                pokes = 0;
        }
    }

    private void onLong() {
        wake(true);
        stopWalk();
        dance();
        say(pick("Lihat, aku bisa menari!", "Tadaa! Kejutan kecil.", "Aku latihan tiap malam, lho."));
    }
}
