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
    private final LinearLayout log;
    private final ScrollView logScroll;
    private final Avatar chv;
    private final EditText input;
    private final android.os.Handler hd = new android.os.Handler();
    private final Flow chipsH;
    private Flow chipRow;
    private final LinearLayout inputRow;
    private int sideMax = 0;

    MiruRoom(Context c, Ui ui, Store store, Bot.Host host, Runnable tick) {
        super(c);
        this.u = ui;
        this.store = store;
        this.tick = tick;
        this.host = host;
        this.bot = new Bot(c, store, host, after -> { dismiss(); after.run(); });
        setClickable(true);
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
        // di sisi kanan bawah, turun baris bila tidak muat
        chipsH = new Flow(c, ui.dp(6));
        chipRow = chipsH;
        fillChips();
        LayoutParams clp = new LayoutParams(ui.dp(220), -2, Gravity.END | Gravity.BOTTOM);
        clp.rightMargin = ui.dp(14);
        clp.bottomMargin = ui.dp(10);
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

        // riwayat sebelumnya, atau sapaan awal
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
        if (w > 0 && h > 0) fit(w, h);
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

    private void fillChips() {
        chipRow.removeAllViews();
        for (final String s : bot.chips()) {
            TextView t = u.tv(s, 11, u.text, false);
            t.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
            t.setBackground(u.rr(0x88000000, 14));
            t.setOnClickListener(v -> send(I18n.tr(s)));
            u.press(t);
            chipRow.addView(t, new LayoutParams(-2, -2));
        }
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
        TextView t = u.tv(s, 13, me ? 0xFF05060A : u.text, false);
        if (me && t instanceof I18nTextView) ((I18nTextView) t).setRaw(s);
        t.setLineSpacing(0f, 1.18f);
        t.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        t.setMaxWidth(sideMax > 0 ? sideMax : u.dp(200));
        t.setBackground(u.rr(me ? u.accent : 0x66000000, 14));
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
        game = new MiniGameView(getContext(), u, store, host.games(), tick, () -> { game = null; fillChips(); if (bondPill != null) bondPill.setText(Bond.badge(store)); }, kind);
        addView(game, new LayoutParams(-1, -1));
    }

    private void botSay(String s) {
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

    /** baris yang membungkus ke bawah dan rata kanan */
    static final class Flow extends android.view.ViewGroup {
        private final int gap;
        Flow(android.content.Context c, int gap) { super(c); this.gap = gap; }

        void removeAllChips() { removeAllViews(); }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int maxW = MeasureSpec.getSize(wSpec);
            int x = 0, rowH = 0, h = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                v.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
                int cw = v.getMeasuredWidth(), ch = v.getMeasuredHeight();
                if (x > 0 && x + cw > maxW) { h += rowH + gap; x = 0; rowH = 0; }
                x += cw + gap;
                rowH = Math.max(rowH, ch);
            }
            h += rowH;
            setMeasuredDimension(maxW, h);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int maxW = r - l;
            java.util.List<int[]> rows = new java.util.ArrayList<>(); // {firstIndex, count, width, height}
            int x = 0, rowH = 0, first = 0, cnt = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                int cw = v.getMeasuredWidth(), ch = v.getMeasuredHeight();
                if (cnt > 0 && x + cw > maxW) {
                    rows.add(new int[]{first, cnt, x - gap, rowH});
                    first = i; cnt = 0; x = 0; rowH = 0;
                }
                x += cw + gap; rowH = Math.max(rowH, ch); cnt++;
            }
            if (cnt > 0) rows.add(new int[]{first, cnt, x - gap, rowH});
            int y = 0;
            for (int[] row : rows) {
                int px = maxW - row[2];
                for (int i = row[0]; i < row[0] + row[1]; i++) {
                    View v = getChildAt(i);
                    v.layout(px, y, px + v.getMeasuredWidth(), y + v.getMeasuredHeight());
                    px += v.getMeasuredWidth() + gap;
                }
                y += row[3] + gap;
            }
        }
    }
}
