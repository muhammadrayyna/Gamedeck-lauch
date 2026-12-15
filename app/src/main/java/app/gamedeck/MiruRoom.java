package app.gamedeck;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Ruang obrolan Miru: karakter AI online di tengah layar. Terpisah dari asisten offline (perintah lokal).
 * Latar interaktif sesuai jam HP belum dibuat; sementara latarnya gradasi polos.
 */
final class MiruRoom extends FrameLayout {
    static final List<String[]> HIST = new ArrayList<>();
    private final Ui u;
    private final Store store;
    private final Runnable tick;
    private final LinearLayout log;
    private final ScrollView logScroll;
    private final Avatar chv;
    private final EditText input;
    private final android.os.Handler hd = new android.os.Handler();
    private final List<String[]> hist = HIST;
    private TextView thinking;
    private android.widget.HorizontalScrollView chipsH;
    private LinearLayout inputRow;
    private int sideMax = 0;

    MiruRoom(Context c, Ui ui, Store store, Runnable tick) {
        super(c);
        this.u = ui;
        this.store = store;
        this.tick = tick;
        setClickable(true);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0B0D18, 0xFF1A1230, 0xFF2A1638}));

        // latar kamar mengikuti jam HP
        addView(new RoomBg(c), new LayoutParams(-1, -1));

        // karakter di tengah, setinggi layar (dasar klip menempel di tepi bawah)
        chv = AvatarFactory.make(c, store, ui.accent);
        chv.setOnTapListener(() -> tick.run());
        addView(chv.view(), new LayoutParams(ui.dp(154), ui.dp(274), Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM));

        // riwayat obrolan seluruh lebar: pesan Miru di kiri, pesan kita di kanan
        logScroll = new ScrollView(c);
        logScroll.setVerticalScrollBarEnabled(false);
        log = ui.vbox();
        log.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        logScroll.addView(log);
        LayoutParams llp = new LayoutParams(-1, -1);
        llp.leftMargin = ui.dp(14);
        llp.rightMargin = ui.dp(14);
        llp.topMargin = ui.dp(44);
        llp.bottomMargin = ui.dp(96);
        addView(logScroll, llp);

        // pesan cepat: baris kecil di kiri bawah
        chipsH = new android.widget.HorizontalScrollView(c);
        chipsH.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = ui.hbox();
        String[] cs = {"Halo Miru!", "Aku capek", "Semangati aku"};
        for (final String s : cs) {
            TextView t = ui.tv(s, 11, ui.text, false);
            t.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
            t.setBackground(ui.rr(0x88000000, 14));
            t.setOnClickListener(v -> send(s));
            ui.press(t);
            chips.addView(t, ui.lpm(-2, -2, 0, 0, 6, 0));
        }
        chipsH.addView(chips);
        LayoutParams clp = new LayoutParams(ui.dp(220), -2, Gravity.START | Gravity.BOTTOM);
        clp.leftMargin = ui.dp(14);
        clp.bottomMargin = ui.dp(54);
        addView(chipsH, clp);

        // atas: kembali dan atur AI
        TextView back = ui.tv("\u2039  Miru", 14, ui.text, true);
        back.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(6));
        back.setOnClickListener(v -> dismiss());
        addView(back, new LayoutParams(-2, -2, Gravity.START | Gravity.TOP));
        TextView cfg = ui.tv("\u2699  Atur AI", 11, ui.text, true);
        cfg.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        cfg.setBackground(ui.rr(0x44000000, 12));
        cfg.setOnClickListener(v -> { tick.run(); aiSetup(); });
        ui.press(cfg);
        LayoutParams cfl = new LayoutParams(-2, -2, Gravity.END | Gravity.TOP);
        cfl.topMargin = ui.dp(8);
        cfl.rightMargin = ui.dp(14);
        addView(cfg, cfl);

        // bawah: kolom ketik
        LinearLayout row = ui.hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(c);
        input.setHint("Ngobrol dengan Miru\u2026");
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
        LayoutParams rlp = new LayoutParams(-1, -2, Gravity.BOTTOM);
        rlp.leftMargin = ui.dp(14);
        rlp.rightMargin = ui.dp(14);
        rlp.bottomMargin = ui.dp(8);
        inputRow = row;
        addView(row, rlp);

        // riwayat sebelumnya, atau sapaan awal
        if (hist.isEmpty()) {
            bubble(greeting(), false);
            chv.emote(EmotionEngine.fromText(greeting()) == null ? "senang" : EmotionEngine.fromText(greeting()));
        } else {
            for (String[] m : hist) bubble(m[1], m[0].equals("user"));
        }
        setAlpha(0f);
        animate().alpha(1f).setDuration(200).start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (h <= 0 || w <= 0) return;
        boolean clip = chv instanceof EmotionView;
        int bodyW = clip ? Math.round(h * EmotionView.BODY) : Math.min(h, w / 2);
        int cw = bodyW;
        int chh = clip ? h : cw;
        LayoutParams lp = (LayoutParams) chv.view().getLayoutParams();
        lp.width = cw;
        lp.height = chh;
        chv.view().setLayoutParams(lp);
        // gelembung tidak boleh menutupi karakter di tengah
        sideMax = Math.max(u.dp(120), (w - bodyW) / 2 - u.dp(30));
        for (int i = 0; i < log.getChildCount(); i++) {
            View v = log.getChildAt(i);
            if (v instanceof TextView) ((TextView) v).setMaxWidth(sideMax);
        }
        // kolom ketik hanya di sisi kiri supaya badan karakter tidak tertutup
        LayoutParams rl = (LayoutParams) inputRow.getLayoutParams();
        rl.width = Math.max(u.dp(240), (w - bodyW) / 2 - u.dp(6));
        inputRow.setLayoutParams(rl);
        LayoutParams cl = (LayoutParams) chipsH.getLayoutParams();
        cl.width = sideMax;
        chipsH.setLayoutParams(cl);
    }

    private String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String g = h < 4 ? "Kok belum tidur? Aku Miru, temani kamu ya." : h < 11 ? "Selamat pagi! Aku Miru." : h < 15 ? "Selamat siang! Aku Miru." : h < 18 ? "Selamat sore! Aku Miru." : "Selamat malam! Aku Miru.";
        return g + " Ngobrol apa kita hari ini?";
    }

    void dismiss() {
        hd.removeCallbacksAndMessages(null);
        animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        }).start();
    }

    private void bubble(String s, boolean me) {
        TextView t = u.tv(s, 12, me ? 0xFF05060A : u.text, false);
        t.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        t.setMaxWidth(sideMax > 0 ? sideMax : u.dp(200));
        t.setBackground(u.rr(me ? u.accent : 0x55000000, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = me ? Gravity.END : Gravity.START;
        lp.bottomMargin = u.dp(6);
        log.addView(t, lp);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void bot(String s) {
        bubble(s, false);
        chv.setTalking(true);
        chv.bounce();
        hd.removeCallbacksAndMessages(null);
        hd.postDelayed(() -> chv.setTalking(false), Math.min(4000, 800 + s.length() * 25L));
    }

    private void send(String q) {
        q = q.trim();
        if (q.isEmpty()) return;
        input.setText("");
        tick.run();
        bubble(q, true);
        String eu = EmotionEngine.fromText(q);
        if (eu != null) chv.emote(eu);
        askAi(q);
    }

    // ---------------------------------------------------------------- AI online (kunci API milik pengguna, disimpan di perangkat)

    private String sysPrompt() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        String jam = String.format(java.util.Locale.US, "%02d.%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE));
        String bat = "";
        android.content.Intent bi = getContext().registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
        if (bi != null) {
            int lv = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            float tp = bi.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            if (lv >= 0) bat = " Baterai HP " + (lv * 100 / Math.max(1, sc)) + "%, suhu " + Math.round(tp) + " derajat.";
        }
        return "Kamu Miru, teman virtual berkarakter anime (peri bertanduk berambut merah muda dan bermata biru) di launcher game bernama QXO. "
                + "Bicaralah dalam bahasa Indonesia yang santai, hangat, sedikit manja tapi sopan, singkat (1-3 kalimat). "
                + "Sekarang jam " + jam + "." + bat + " Sesuaikan sapaan dan suasana dengan waktu dan kondisi HP bila relevan. "
                + "Kamu tidak bisa mengendalikan HP atau membuka aplikasi; kalau diminta, katakan itu tugas asisten offline (tekan lama karakter). "
                + "Awali SETIAP jawaban dengan satu label emosi dalam kurung siku sesuai perasaanmu, salah satu dari: "
                + "[netral] [senang] [sedih] [marah] [kaget] [malu] [lelah] [kepanasan] [mengantuk] [berpikir]. Contoh: [senang] Wah, asik banget!";
    }

    private void askAi(final String q) {
        final String key = store.gets("aiKey", "").trim();
        if (key.isEmpty()) {
            bot("Aku belum tersambung. Ketuk \"Atur AI\" di pojok kanan atas dan tempel kunci API-mu ya.");
            return;
        }
        final String prov = store.gets("aiProv", "gemini");
        final String model = store.gets("aiModel", prov.equals("claude") ? "claude-haiku-5-5" : "gemini-flash-latest");
        hist.add(new String[]{"user", q});
        while (hist.size() > 10) hist.remove(0);
        final List<String[]> snap = new ArrayList<>(hist);
        thinking = u.tv("\u2026", 12, u.muted, false);
        thinking.setPadding(u.dp(12), u.dp(8), u.dp(12), u.dp(8));
        thinking.setBackground(u.rr(0x26FFFFFF, 14));
        log.addView(thinking, u.lpm(-2, -2, 0, 0, 0, 6));
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        chv.setTalking(true);
        new Thread(() -> {
            String out;
            try {
                out = prov.equals("claude") ? callClaude(key, model, snap) : callGemini(key, model, snap);
            } catch (Exception e) {
                out = "Gagal menghubungi AI: " + e.getMessage();
            }
            String tg = null;
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile("^\\s*\\[(\\p{L}+)\\]\\s*").matcher(out);
            if (mt.find()) { tg = mt.group(1).toLowerCase(java.util.Locale.ROOT); out = out.substring(mt.end()); }
            final String res = out;
            final String tag = tg;
            post(() -> {
                if (thinking != null && thinking.getParent() == log) log.removeView(thinking);
                thinking = null;
                if (!res.startsWith("Gagal")) hist.add(new String[]{"assistant", res});
                bot(res);
                if (tag != null) chv.emote(tag);
                else { String er = EmotionEngine.fromText(res); if (er != null) chv.emote(er); }
            });
        }).start();
    }

    private String http(String url, String[][] headers, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(30000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        for (String[] h : headers) c.setRequestProperty(h[0], h[1]);
        try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        if (is != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        }
        String txt = bo.toString("UTF-8");
        if (code >= 400) {
            String m = txt;
            try {
                JSONObject j = new JSONObject(txt);
                Object er = j.opt("error");
                if (er instanceof JSONObject) m = ((JSONObject) er).optString("message", txt);
            } catch (Exception ignored) { }
            if (m.length() > 160) m = m.substring(0, 160);
            throw new Exception("HTTP " + code + " " + m);
        }
        return txt;
    }

    private String callGemini(String key, String model, List<String[]> h) throws Exception {
        JSONObject body = new JSONObject();
        body.put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", sysPrompt()))));
        JSONArray cs = new JSONArray();
        for (String[] m : h) {
            cs.put(new JSONObject().put("role", m[0].equals("user") ? "user" : "model")
                    .put("parts", new JSONArray().put(new JSONObject().put("text", m[1]))));
        }
        body.put("contents", cs);
        body.put("generationConfig", new JSONObject().put("maxOutputTokens", 1024));
        String r = http("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent",
                new String[][]{{"x-goog-api-key", key}}, body.toString());
        JSONObject j = new JSONObject(r);
        JSONArray cands = j.optJSONArray("candidates");
        if (cands == null || cands.length() == 0) {
            String why = j.optJSONObject("promptFeedback") != null ? j.optJSONObject("promptFeedback").optString("blockReason", "") : "";
            return "Gagal: tidak ada jawaban" + (why.isEmpty() ? "." : " (diblokir: " + why + ").");
        }
        JSONObject cont = cands.getJSONObject(0).optJSONObject("content");
        JSONArray parts = cont == null ? null : cont.optJSONArray("parts");
        if (parts == null) return "Gagal: jawaban kosong (" + cands.getJSONObject(0).optString("finishReason", "?") + ").";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text"));
        String t = sb.toString().trim();
        return t.isEmpty() ? "Gagal: jawaban kosong." : t;
    }

    private String callClaude(String key, String model, List<String[]> h) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 400);
        body.put("system", sysPrompt());
        JSONArray ms = new JSONArray();
        for (String[] m : h) ms.put(new JSONObject().put("role", m[0]).put("content", m[1]));
        body.put("messages", ms);
        String r = http("https://api.anthropic.com/v1/messages",
                new String[][]{{"x-api-key", key}, {"anthropic-version", "2023-06-01"}}, body.toString());
        JSONArray c = new JSONObject(r).getJSONArray("content");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < c.length(); i++) sb.append(c.getJSONObject(i).optString("text"));
        String t = sb.toString().trim();
        return t.isEmpty() ? "Gagal: jawaban kosong." : t;
    }

    private void aiSetup() {
        final FrameLayout dim = new FrameLayout(getContext());
        dim.setBackgroundColor(0xCC000000);
        dim.setClickable(true);
        dim.setOnClickListener(v -> removeView(dim));
        LinearLayout card = u.vbox();
        card.setPadding(u.dp(18), u.dp(14), u.dp(18), u.dp(14));
        card.setBackground(u.rr(0xFF14161E, 18));
        card.setClickable(true);
        card.addView(u.tv("Atur AI online", 14, u.text, true));
        card.addView(u.tv("Kunci API disimpan hanya di perangkat ini. Jangan bagikan kunci ke orang lain.", 11, u.muted, false), u.lpm(-2, -2, 0, 2, 0, 8));
        final String[] prov = {store.gets("aiProv", "gemini")};
        final LinearLayout pr = u.hbox();
        final EditText model = new EditText(getContext());
        final Runnable[] paint = new Runnable[1];
        final Runnable[] refresh = new Runnable[1];
        paint[0] = () -> {
            pr.removeAllViews();
            String[][] ps = {{"gemini", "Google Gemini"}, {"claude", "Claude (Anthropic)"}};
            for (final String[] p : ps) {
                boolean on = prov[0].equals(p[0]);
                TextView t = u.tv(p[1], 12, on ? 0xFF05060A : u.text, true);
                t.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
                t.setBackground(u.rr(on ? u.accent : 0x22FFFFFF, 14));
                t.setOnClickListener(v -> {
                    prov[0] = p[0];
                    model.setText(p[0].equals("claude") ? "claude-haiku-5-5" : "gemini-flash-latest");
                    paint[0].run();
                    if (refresh[0] != null) refresh[0].run();
                });
                pr.addView(t, u.lpm(-2, -2, 0, 0, 6, 0));
            }
        };
        paint[0].run();
        card.addView(pr, u.lpm(-2, -2, 0, 0, 0, 8));
        final EditText key = new EditText(getContext());
        key.setHint("Tempel kunci API");
        key.setHintTextColor(u.muted);
        key.setTextColor(u.text);
        key.setTextSize(12);
        key.setSingleLine(true);
        key.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(store.gets("aiKey", ""));
        key.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
        key.setBackground(u.rr(0x22FFFFFF, 12));
        card.addView(key, u.lpm(-1, -2, 0, 0, 0, 6));
        model.setText(store.gets("aiModel", prov[0].equals("claude") ? "claude-haiku-5-5" : "gemini-flash-latest"));
        model.setHint("Nama model");
        model.setHintTextColor(u.muted);
        model.setTextColor(u.text);
        model.setTextSize(12);
        model.setSingleLine(true);
        model.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
        model.setBackground(u.rr(0x22FFFFFF, 12));
        card.addView(model, u.lpm(-1, -2, 0, 0, 0, 6));

        // pilihan model: daftar bawaan atau diambil langsung dari akun
        final android.widget.HorizontalScrollView mh = new android.widget.HorizontalScrollView(getContext());
        mh.setHorizontalScrollBarEnabled(false);
        final LinearLayout mrow = u.hbox();
        mh.addView(mrow);
        final List<String> fetched = new ArrayList<>();
        refresh[0] = () -> {
            mrow.removeAllViews();
            String[] base = prov[0].equals("claude")
                    ? new String[]{"claude-haiku-5-5", "claude-sonnet-5-5", "claude-opus-5-5"}
                    : new String[]{"gemini-flash-latest", "gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.6-flash", "gemini-3.5-flash",
                    "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-2.5-flash", "gemini-2.5-flash-lite"};
            List<String> all = new ArrayList<>();
            if (prov[0].equals("gemini")) all.addAll(fetched);
            for (String b : base) if (!all.contains(b)) all.add(b);
            for (final String m : all) {
                TextView t = u.tv(m, 11, u.text, false);
                t.setPadding(u.dp(10), u.dp(5), u.dp(10), u.dp(5));
                t.setBackground(u.rr(m.equals(model.getText().toString().trim()) ? 0x55FFFFFF : 0x22FFFFFF, 12));
                t.setOnClickListener(v -> { model.setText(m); refresh[0].run(); });
                mrow.addView(t, u.lpm(-2, -2, 0, 0, 6, 0));
            }
        };
        refresh[0].run();
        card.addView(mh, u.lpm(-1, -2, 0, 0, 0, 6));
        final TextView fetchBtn = u.tv("Ambil daftar model dari akun Gemini", 11, u.text, true);
        fetchBtn.setPadding(u.dp(12), u.dp(6), u.dp(12), u.dp(6));
        fetchBtn.setBackground(u.rr(0x22FFFFFF, 12));
        fetchBtn.setOnClickListener(v -> {
            final String k = key.getText().toString().trim();
            if (!prov[0].equals("gemini")) { fetchBtn.setText("Fitur ini hanya untuk Gemini"); return; }
            if (k.isEmpty()) { fetchBtn.setText("Isi kunci API dulu"); return; }
            fetchBtn.setText("Mengambil daftar\u2026");
            new Thread(() -> {
                String msg;
                List<String> got = new ArrayList<>();
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200").openConnection();
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(20000);
                    c.setRequestProperty("x-goog-api-key", k);
                    int code = c.getResponseCode();
                    InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while (is != null && (n = is.read(buf)) > 0) bo.write(buf, 0, n);
                    String txt = bo.toString("UTF-8");
                    if (code >= 400) {
                        String m = txt;
                        try { m = new JSONObject(txt).getJSONObject("error").optString("message", txt); } catch (Exception ignored) { }
                        msg = "Gagal (" + code + "): " + (m.length() > 90 ? m.substring(0, 90) : m);
                    } else {
                        JSONArray ms = new JSONObject(txt).optJSONArray("models");
                        for (int i = 0; ms != null && i < ms.length(); i++) {
                            JSONObject o = ms.getJSONObject(i);
                            String nm = o.optString("name").replace("models/", "");
                            String low = nm.toLowerCase(java.util.Locale.ROOT);
                            JSONArray me = o.optJSONArray("supportedGenerationMethods");
                            boolean gen = false;
                            for (int j = 0; me != null && j < me.length(); j++) if ("generateContent".equals(me.getString(j))) gen = true;
                            if (gen && low.startsWith("gemini") && !low.contains("tts") && !low.contains("live") && !low.contains("image")
                                    && !low.contains("embed") && !low.contains("audio") && !low.contains("omni") && !low.contains("robotics")
                                    && !low.contains("computer") && !low.contains("thinking-exp") && !low.contains("vision")) got.add(nm);
                        }
                        java.util.Collections.sort(got, java.util.Collections.reverseOrder());
                        msg = got.isEmpty() ? "Tidak ada model yang cocok." : "Ditemukan " + got.size() + " model. Pilih salah satu di atas.";
                    }
                } catch (Exception e) {
                    msg = "Gagal: " + e.getMessage();
                }
                final String fm = msg;
                final List<String> fg = got;
                post(() -> {
                    fetched.clear();
                    fetched.addAll(fg);
                    fetchBtn.setText(fm);
                    refresh[0].run();
                });
            }).start();
        });
        u.press(fetchBtn);
        card.addView(fetchBtn, u.lpm(-2, -2, 0, 0, 0, 10));
        LinearLayout btn = u.hbox();
        TextView save = u.tv("Simpan", 12, 0xFF05060A, true);
        save.setPadding(u.dp(16), u.dp(7), u.dp(16), u.dp(7));
        save.setBackground(u.rr(u.accent, 14));
        save.setOnClickListener(v -> {
            store.puts("aiProv", prov[0]);
            store.puts("aiKey", key.getText().toString().trim());
            store.puts("aiModel", model.getText().toString().trim().replace("models/", ""));
            removeView(dim);
            bot(key.getText().toString().trim().isEmpty() ? "Kunci AI dihapus. Aku tidak bisa ngobrol sebelum kunci diisi." : "Siap! Sekarang kita bisa ngobrol.");
        });
        u.press(save);
        btn.addView(save, u.lpm(-2, -2, 0, 0, 8, 0));
        TextView cancel = u.tv("Batal", 12, u.text, true);
        cancel.setPadding(u.dp(16), u.dp(7), u.dp(16), u.dp(7));
        cancel.setBackground(u.rr(0x22FFFFFF, 14));
        cancel.setOnClickListener(v -> removeView(dim));
        u.press(cancel);
        btn.addView(cancel);
        card.addView(btn);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(u.dp(360), -2, Gravity.CENTER);
        dim.addView(card, lp);
        addView(dim, new LayoutParams(-1, -1));
    }

}
