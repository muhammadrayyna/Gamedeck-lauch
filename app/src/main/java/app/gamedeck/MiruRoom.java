package app.gamedeck;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Ruang obrolan Miru: bot chat offline yang mengatur pengaturan app lewat perintah teks.
 * Latar kamar mengikuti jam HP, karakter berdiri di tengah.
 */
final class MiruRoom extends FrameLayout {
    static final List<String[]> HIST = new ArrayList<>();
    private TextView bondPill;
    private MiniGameView game;
    private final Bot.Host host;
    private final Ui u;
    private final Store store;
    private final Runnable tick;
    private final Bot bot;
    private LinearLayout log;
    private ScrollView logScroll;
    private Avatar chv;
    private EditText input;
    private final android.os.Handler hd = new android.os.Handler();
    private HorizontalScrollView chipsH;
    private LinearLayout chipRow;
    private LinearLayout inputRow;
    private int sideMax = 0;

    private final boolean mac;
    private FrameLayout avatarBox;
    private TextView macName;
    private FrameLayout winView;
    private boolean macBig;
    private final List<View> accentViews = new ArrayList<>();

    /** warna aksen terkini (berubah saat tema diganti lewat obrolan) */
    private int acc() { return store.accent(); }

    private static int onColor(int c) {
        double lum = 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255);
        return lum > 150 ? 0xFF05060A : 0xFFFFFFFF;
    }

    private void tint(View v, int radiusDp) {
        v.setTag(radiusDp);
        accentViews.add(v);
        applyAccent();
    }

    /** memasang ulang warna aksen pada gelembung, tombol kirim, dan lencana */
    private void applyAccent() {
        int a = acc();
        for (View v : accentViews) {
            Object r = v.getTag();
            v.setBackground(u.rr(a, r instanceof Integer ? (Integer) r : 14));
            if (v instanceof TextView) ((TextView) v).setTextColor(onColor(a));
            else if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).invalidate();
            }
        }
    }

    /** panah kirim yang digambar sendiri (huruf panah tidak ada di semua font) */
    private final class UpArrow extends View {
        private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        UpArrow(Context c) {
            super(c);
            pt.setStyle(android.graphics.Paint.Style.STROKE);
            pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            pt.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            pt.setStrokeWidth(u.dp(2));
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            pt.setColor(onColor(acc()));
            float w = getWidth(), h = getHeight(), cx = w / 2f;
            cv.drawLine(cx, h * 0.72f, cx, h * 0.30f, pt);
            android.graphics.Path p = new android.graphics.Path();
            p.moveTo(cx - w * 0.17f, h * 0.46f);
            p.lineTo(cx, h * 0.29f);
            p.lineTo(cx + w * 0.17f, h * 0.46f);
            cv.drawPath(p, pt);
        }
    }

    MiruRoom(Context c, Ui ui, Store store, Bot.Host host, Runnable tick) { this(c, ui, store, host, tick, false); }

    /** mac=true: obrolan bergaya jendela Pesan (bilah samping karakter, gelembung biru dan abu); logika sama */
    MiruRoom(Context c, Ui ui, Store store, Bot.Host host, Runnable tick, boolean mac) {
        super(c);
        this.mac = mac;
        this.u = ui;
        this.store = store;
        this.tick = tick;
        this.host = host;
        this.bot = new Bot(c, store, host, after -> { dismiss(); after.run(); });
        setClickable(true);
        if (mac) {
            buildMac(c, ui, tick);
            startTail();
            return;
        }
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0B0D18, 0xFF1A1230, 0xFF2A1638}));

        // latar kamar mengikuti jam HP
        addView(new RoomBg(c), new LayoutParams(-1, -1));

        // karakter di tengah, dasar menempel di tepi bawah (ukuran dihitung di onMeasure)
        chv = AvatarFactory.make(c, store, ui.accent);
        chv.setOnTapListener(() -> tick.run());
        addView(chv.view(), new LayoutParams(ui.dp(154), ui.dp(274), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));

        // riwayat obrolan: pesan Miru di kiri, pesan kita di kanan
        logScroll = new ScrollView(c);
        logScroll.setVerticalScrollBarEnabled(false);
        logScroll.setVerticalFadingEdgeEnabled(true);
        logScroll.setFadingEdgeLength(ui.dp(28));
        log = ui.vbox();
        log.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        logScroll.addView(log);
        LayoutParams llp = new LayoutParams(-1, -1);
        llp.leftMargin = ui.dp(14);
        llp.rightMargin = ui.dp(14);
        llp.topMargin = ui.dp(48);
        llp.bottomMargin = ui.dp(96);
        addView(logScroll, llp);

        // perintah cepat: baris kecil di kiri bawah
        chipsH = new HorizontalScrollView(c);
        chipsH.setHorizontalScrollBarEnabled(false);
        chipRow = ui.hbox();
        fillChips();
        chipsH.addView(chipRow);
        LayoutParams clp = new LayoutParams(ui.dp(220), -2, Gravity.START | Gravity.BOTTOM);
        clp.leftMargin = ui.dp(14);
        clp.bottomMargin = ui.dp(54);
        addView(chipsH, clp);

        // atas: kembali
        LinearLayout topRow = ui.hbox();
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = ui.tv("‹  " + Persona.name(store), 14, ui.text, true);
        back.setPadding(ui.dp(14), ui.dp(10), ui.dp(8), ui.dp(6));
        back.setOnClickListener(v -> dismiss());
        topRow.addView(back);
        bondPill = ui.tv(Bond.badge(store), 10, ui.accent, true);
        bondPill.setPadding(ui.dp(8), ui.dp(3), ui.dp(8), ui.dp(3));
        bondPill.setBackground(ui.rr(0x33FFFFFF, 10));
        bondPill.setOnClickListener(v -> send(I18n.isEn() ? "closeness" : "kedekatan"));
        topRow.addView(bondPill, ui.lpm(-2, -2, 0, 3, 0, 0));
        addView(topRow, new LayoutParams(-2, -2, Gravity.START | Gravity.TOP));

        // bawah: kolom ketik
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        input = new I18nEditText(c);
        input.setHint(I18n.t("Ketik perintah…"));
        input.setHintTextColor(ui.muted);
        input.setTextColor(ui.text);
        input.setTextSize(13);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
        input.setBackground(ui.rr(0x88141420, 20));
        input.setOnEditorActionListener((v, a, e) -> { send(input.getText().toString()); return true; });
        row.addView(input, ui.lp(0, -2, 1f));
        TextView go = ui.tv("Kirim", 12, 0xFF05060A, true);
        go.setGravity(Gravity.CENTER);
        go.setPadding(ui.dp(16), ui.dp(9), ui.dp(16), ui.dp(9));
        go.setBackground(ui.rr(ui.accent, 20));
        go.setOnClickListener(v -> send(input.getText().toString()));
        ui.press(go);
        row.addView(go, ui.lpm(-2, -2, 6, 0, 0, 0));
        LayoutParams rlp = new LayoutParams(ui.dp(300), -2, Gravity.BOTTOM);
        rlp.leftMargin = ui.dp(14);
        rlp.bottomMargin = ui.dp(8);
        inputRow = row;
        addView(row, rlp);

        startTail();
    }

    /** riwayat sebelumnya atau sapaan awal, lalu pesan tertunda (dipakai kedua tata letak) */
    private void startTail() {
        if (HIST.isEmpty()) {
            String g = greeting();
            bubble(g, false);
            HIST.add(new String[]{"bot", g});
            chv.emote("senang");
        } else {
            for (String[] m : HIST) bubble(m[1], m[0].equals("user"));
        }
        setAlpha(0f);
        animate().alpha(1f).setDuration(200).start();
        // pesan tertunda (mis. dari tawaran tur di bubble Miru)
        String pend = store.gets("miruPending", "");
        long pat = 0;
        try { pat = Long.parseLong(store.gets("miruPendingAt", "0")); } catch (Exception ignored) { }
        if (!pend.isEmpty()) {
            store.puts("miruPending", "");
            if (System.currentTimeMillis() - pat < 90000) hd.postDelayed(() -> send(pend), 500);
        }
    }

    /** semua ukuran dihitung di sini supaya selalu cocok dengan ukuran layar saat ini (termasuk saat keyboard muncul) */
    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        int h = MeasureSpec.getSize(hs);
        if (w > 0 && h > 0) { if (mac) fitMac(w, h); else fit(w, h); }
        super.onMeasure(ws, hs);
    }

    private void fit(int w, int h) {
        LayoutParams lp = (LayoutParams) chv.view().getLayoutParams();
        int bodyW;
        if (chv instanceof PngAvatar) {
            int[] sz = chv.size(Math.round(h / 1.45f));
            bodyW = Math.min(sz[0], w / 2);
            lp.width = bodyW;
            lp.height = Math.round(bodyW * (float) sz[1] / Math.max(1, sz[0]));
        } else {
            bodyW = Math.min(h, w / 2);
            lp.width = bodyW;
            lp.height = bodyW;
        }
        // gelembung tidak boleh menutupi karakter di tengah
        int nsm = Math.max(u.dp(120), (w - bodyW) / 2 - u.dp(30));
        if (nsm != sideMax) {
            sideMax = nsm;
            for (int i = 0; i < log.getChildCount(); i++) {
                View v = log.getChildAt(i);
                if (v instanceof TextView) ((TextView) v).setMaxWidth(sideMax);
            }
        }
        // kolom ketik hanya di sisi kiri supaya badan karakter tidak tertutup
        LayoutParams rl = (LayoutParams) inputRow.getLayoutParams();
        rl.width = Math.max(u.dp(240), (w - bodyW) / 2 - u.dp(6));
        LayoutParams cl = (LayoutParams) chipsH.getLayoutParams();
        cl.width = sideMax;
    }

    private void buildMac(Context c, Ui ui, final Runnable tick) {
        setBackgroundColor(0xCC05060C);
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        final FrameLayout win = new FrameLayout(c);
        GradientDrawable wg = ui.rr(0xF51B1D24, 16);
        wg.setStroke(ui.dp(1), 0x33FFFFFF);
        win.setBackground(wg);
        win.setClipToOutline(true);
        win.setElevation(ui.dp(24));
        win.setClickable(true);
        winView = win;
        LayoutParams wlp = new LayoutParams(Math.min(dm.widthPixels - ui.dp(48), ui.dp(880)), -1, Gravity.CENTER_HORIZONTAL);
        wlp.topMargin = ui.dp(12);
        wlp.bottomMargin = ui.dp(12);
        addView(win, wlp);
        LinearLayout colv = ui.vbox();
        win.addView(colv, new LayoutParams(-1, -1));

        // bilah judul dengan tombol lalu lintas
        FrameLayout bar = new FrameLayout(c);
        bar.setBackgroundColor(0x33000000);
        LinearLayout dots = ui.hbox();
        dots.setGravity(Gravity.CENTER_VERTICAL);
        int[] dc = {0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            FrameLayout cell = new FrameLayout(c);
            View d = new View(c);
            d.setBackground(ui.rr(dc[i], 7));
            cell.addView(d, new LayoutParams(ui.dp(13), ui.dp(13), Gravity.CENTER));
            cell.setOnClickListener(v -> { tick.run(); if (k == 2) toggleMacSize(); else dismiss(); });
            ui.press(cell);
            dots.addView(cell, new LinearLayout.LayoutParams(ui.dp(26), -1));
        }
        dots.setPadding(ui.dp(6), 0, 0, 0);
        bar.addView(dots, new LayoutParams(-2, -1, Gravity.START));
        TextView ttl = ui.tv(Persona.name(store), 13, ui.text, true);
        bar.addView(ttl, new LayoutParams(-2, -2, Gravity.CENTER));
        colv.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(32)));

        LinearLayout body = ui.hbox();
        colv.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        // bilah samping: karakter, nama, kedekatan
        LinearLayout side = ui.vbox();
        side.setGravity(Gravity.CENTER_HORIZONTAL);
        side.setBackgroundColor(0x22000000);
        side.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        avatarBox = new FrameLayout(c);
        chv = AvatarFactory.make(c, store, ui.accent);
        chv.setOnTapListener(() -> tick.run());
        avatarBox.addView(chv.view(), new LayoutParams(ui.dp(120), ui.dp(120), Gravity.CENTER));
        side.addView(avatarBox, new LinearLayout.LayoutParams(-1, 0, 1f));
        macName = ui.tv(Persona.name(store), 14, ui.text, true);
        side.addView(macName, ui.lpm(-2, -2, 0, 4, 0, 4));
        bondPill = ui.tv(Bond.badge(store), 10, 0xFFFFFFFF, true);
        bondPill.setPadding(ui.dp(10), ui.dp(3), ui.dp(10), ui.dp(3));
        bondPill.setOnClickListener(v -> send(I18n.isEn() ? "closeness" : "kedekatan"));
        tint(bondPill, 10);
        side.addView(bondPill);
        body.addView(side, new LinearLayout.LayoutParams(ui.dp(168), -1));

        // obrolan
        LinearLayout chat = ui.vbox();
        body.addView(chat, new LinearLayout.LayoutParams(0, -1, 1f));
        logScroll = new ScrollView(c);
        logScroll.setVerticalScrollBarEnabled(false);
        log = ui.vbox();
        log.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(6));
        logScroll.addView(log);
        chat.addView(logScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        chipsH = new HorizontalScrollView(c);
        chipsH.setHorizontalScrollBarEnabled(false);
        chipRow = ui.hbox();
        fillChips();
        chipsH.addView(chipRow);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.leftMargin = ui.dp(12);
        cp.bottomMargin = ui.dp(6);
        chat.addView(chipsH, cp);
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(10));
        input = new I18nEditText(c);
        input.setHint(I18n.t("Ketik perintah…"));
        input.setHintTextColor(ui.muted);
        input.setTextColor(ui.text);
        input.setTextSize(13);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(ui.dp(14), ui.dp(7), ui.dp(14), ui.dp(7));
        input.setBackground(ui.rr(0x26FFFFFF, 18));
        input.setOnEditorActionListener((v, a, e) -> { send(input.getText().toString()); return true; });
        row.addView(input, ui.lp(0, -2, 1f));
        FrameLayout go = new FrameLayout(c);
        go.addView(new UpArrow(c), new LayoutParams(-1, -1));
        go.setOnClickListener(v -> send(input.getText().toString()));
        ui.press(go);
        tint(go, 16);
        row.addView(go, ui.lpm(ui.dp(32), ui.dp(32), 8, 0, 0, 0));
        inputRow = row;
        chat.addView(row, new LinearLayout.LayoutParams(-1, -2));
        sideMax = ui.dp(300);
    }

    /** tombol hijau: jendela memenuhi layar atau kembali ke ukuran biasa */
    private void toggleMacSize() {
        if (winView == null) return;
        macBig = !macBig;
        LayoutParams lp = (LayoutParams) winView.getLayoutParams();
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        lp.width = macBig ? -1 : Math.min(dm.widthPixels - u.dp(48), u.dp(880));
        lp.topMargin = lp.bottomMargin = macBig ? 0 : u.dp(12);
        winView.setLayoutParams(lp);
        requestLayout();
    }

    /** ukuran karakter dan lebar gelembung mengikuti ukuran layar */
    private void fitMac(int w, int h) {
        if (chv == null || avatarBox == null) return;
        int availH = h - u.dp(24) - u.dp(32) - u.dp(60);
        int aw, ah;
        if (chv instanceof PngAvatar) {
            int[] sz = chv.size(Math.max(availH, u.dp(80)));
            aw = Math.min(sz[0], u.dp(140));
            ah = Math.round(aw * (float) sz[1] / Math.max(1, sz[0]));
            if (ah > availH) { ah = Math.max(u.dp(80), availH); aw = Math.round(ah * (float) sz[0] / Math.max(1, sz[1])); }
        } else {
            aw = ah = Math.max(u.dp(80), Math.min(availH, u.dp(140)));
        }
        LayoutParams lp = (LayoutParams) chv.view().getLayoutParams();
        lp.width = aw;
        lp.height = ah;
        int winW = macBig ? w : Math.min(w - u.dp(48), u.dp(880));
        int nsm = Math.max(u.dp(160), Math.round((winW - u.dp(168) - u.dp(28)) * 0.72f));
        if (nsm != sideMax) {
            sideMax = nsm;
            for (int i = 0; i < log.getChildCount(); i++) {
                View v = log.getChildAt(i);
                if (v instanceof TextView) ((TextView) v).setMaxWidth(sideMax);
            }
        }
    }

    private void fillChips() {
        chipRow.removeAllViews();
        for (final String s : bot.chips()) {
            TextView t = u.tv(s, 11, u.text, false);
            t.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
            t.setBackground(u.rr(mac ? 0x26FFFFFF : 0x88000000, 14));
            t.setOnClickListener(v -> send(I18n.tr(s)));
            u.press(t);
            chipRow.addView(t, u.lpm(-2, -2, 0, 0, 6, 0));
        }
        chipsH.scrollTo(0, 0);
    }

    private String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String un = NameGate.get(store);
        String c = un.isEmpty() ? "" : ", " + un;
        if (Persona.nova(store)) {
            String ng = h < 4 ? "K-kok belum tidur" + c + "… " : h < 11 ? "S-selamat pagi" + c + ". " : h < 15 ? "S-selamat siang" + c + ". " : h < 18 ? "S-selamat sore" + c + ". " : "S-selamat malam" + c + ". ";
            return ng + "A-aku Nova. Aku bisa membukakan game, mengganti tema, mengingatkanmu, dan menjelaskan fitur serta pembaruan terbaru AQXO. Ketik \"yang baru\" atau \"bantuan\", ya.";
        }
        String g = h < 4 ? "Kok belum tidur" + c + "? " : h < 11 ? "Selamat pagi" + c + "! " : h < 15 ? "Selamat siang" + c + "! " : h < 18 ? "Selamat sore" + c + "! " : "Selamat malam" + c + "! ";
        if (store.geti("startMode", 0) == 1)
            return g + "Aku " + store.gets("charName", "Miru") + ", pendamping Konsolmu. Aku bisa membuka game, mengacak pilihan, membuka Pustaka dan Pencapaian, serta mengatur tampilan Konsol. Ketik \"bantuan\" untuk daftar perintah.";
        return g + "Aku " + store.gets("charName", "Miru") + ". Aku bisa membuka game, mengganti tema, mengingatkanmu, bercanda, dan mengatur tampilan app. Ketik \"bantuan\" untuk daftar perintah, atau ketuk salah satu tombol di bawah.";
    }

    void dismiss() {
        if (game != null) { game.close(); return; }
        hd.removeCallbacksAndMessages(null);
        animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    private void bubble(String s, boolean me) {
        TextView t = u.tv(s, 13, mac ? 0xFFFFFFFF : me ? 0xFF05060A : u.text, false);
        if (me && t instanceof I18nTextView) ((I18nTextView) t).setRaw(s);
        t.setLineSpacing(0f, 1.18f);
        t.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        t.setMaxWidth(sideMax > 0 ? sideMax : u.dp(200));
        t.setBackground(mac ? u.rr(me ? acc() : 0xFF3A3C44, 16) : u.rr(me ? u.accent : 0x66000000, 14));
        if (mac && me) tint(t, 16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = me ? Gravity.END : Gravity.START;
        lp.bottomMargin = u.dp(6);
        log.addView(t, lp);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void openGame(int kind) {
        if (game != null) return;
        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
        game = new MiniGameView(getContext(), u, store, host.games(), tick, () -> {
            game = null;
            if (winView != null) winView.setVisibility(VISIBLE);
            fillChips();
            if (bondPill != null) bondPill.setText(Bond.badge(store));
        }, kind);
        // tata letak Mac: jendela obrolan disembunyikan selama game berjalan supaya tidak menutupi game
        if (winView != null) winView.setVisibility(INVISIBLE);
        addView(game, new LayoutParams(-1, -1));
    }

    private void botSay(String s) {
        if (mac) applyAccent();
        bubble(s, false);
        HIST.add(new String[]{"bot", s});
        chv.setTalking(true);
        chv.bounce();
        hd.postDelayed(() -> chv.setTalking(false), Math.min(4000, 800 + s.length() * 25L));
    }

    private void send(String q) {
        q = q.trim();
        if (q.isEmpty()) return;
        input.setText("");
        tick.run();
        bubble(q, true);
        HIST.add(new String[]{"user", q});
        String eu = EmotionEngine.fromText(q);
        if (eu != null) chv.emote(eu);
        String r = bot.reply(q);
        if (r == null) {
            r = Persona.nova(store) ? NovaVoice.UNKNOWN : "Aku belum paham itu. Ketik \"bantuan\" untuk melihat perintah yang bisa kulakukan.";
        } else {
            String er = EmotionEngine.fromText(r);
            if (er != null && eu == null) chv.emote(er);
        }
        if (r.startsWith(Minigames.GAME)) {
            int e = r.indexOf('\u0002', Minigames.GAME.length());
            if (e > 0) {
                String kd = r.substring(Minigames.GAME.length(), e);
                r = r.substring(e + 1);
                final int gk = kd.equals("rps") ? MiniGameView.RPS : kd.equals("icon") ? MiniGameView.ICON : kd.equals("quiz") ? MiniGameView.QUIZ : MiniGameView.MENU;
                hd.postDelayed(() -> openGame(gk), 800);
            }
        }
        final String out = r;
        hd.postDelayed(() -> { botSay(out); fillChips(); if (bondPill != null) bondPill.setText(I18n.t(Bond.badge(store))); }, 350);
    }
}
