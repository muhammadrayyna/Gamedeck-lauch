package app.gamedeck;

import android.content.Context;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** browser mini di dalam AQXO: WebView dengan tampilan desktop (bisa dialihkan ke seluler) */
final class BrowserView extends LinearLayout {
    private String desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    /** YouTube dibuka dengan UA asli WebView (versi cocok dengan mesinnya), karena UA desktop palsu membuat pemutar error */
    private boolean ytMode;
    private static final String HOME_BASE = "file:///android_asset/browser/home.html";
    private static String LAST = null;

    private static String home() { return HOME_BASE + (I18n.isEn() ? "?l=en" : ""); }
    private static int CSSW = 1366; // lebar halaman (px CSS) di mode desktop; makin besar makin kecil tampilannya
    private WebView wv;
    private final EditText url;
    private final ProgressBar pb;
    private final TextView modeBtn;
    private int mode; // 0 Desktop, 1 Tablet, 2 Seluler
    private String tabletUa;
    private String mobileUa;
    private android.widget.FrameLayout fsLayer;
    private android.view.View customView;
    private boolean customOnTop;
    private WebChromeClient.CustomViewCallback customCb;
    private static BrowserView fsActive;
    private final Ui ui;
    private final Store st;
    private TextView starBtn;

    BrowserView(Context c, Ui u, Store store) {
        super(c);
        ui = u;
        st = store;
        setOrientation(VERTICAL);
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(u.rr(0x14FFFFFF, 20));
        bar.setPadding(u.dp(6), u.dp(4), u.dp(6), u.dp(4));
        TextView back = chip(u, "‹", () -> { if (wv != null && wv.canGoBack()) wv.goBack(); });
        TextView fwd = chip(u, "›", () -> { if (wv != null && wv.canGoForward()) wv.goForward(); });
        TextView rel = chip(u, "⟳", () -> { if (wv != null) wv.reload(); });
        bar.addView(back, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        bar.addView(fwd, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        bar.addView(rel, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        TextView home = chip(u, "\u2302", () -> { if (wv != null) wv.loadUrl(home()); });
        bar.addView(home, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        TextView yt = chip(u, "\u25B6 YouTube", () -> load("https://www.youtube.com/"));
        yt.setTextSize(11);
        yt.setBackground(u.rr(0x55E53935, 14));
        yt.setPadding(u.dp(10), 0, u.dp(10), 0);
        bar.addView(yt, u.lpm(-2, u.dp(28), 0, 0, 4, 0));
        TextView ytApp = chip(u, "\u25B6 Login", this::openYoutubeTab);
        ytApp.setTextSize(11);
        ytApp.setBackground(u.rr(0x33E53935, 14));
        ytApp.setPadding(u.dp(8), 0, u.dp(8), 0);
        bar.addView(ytApp, u.lpm(-2, u.dp(28), 0, 0, 6, 0));
        url = new I18nEditText(c);
        url.setSingleLine(true);
        url.setTextSize(12);
        url.setTextColor(u.text);
        url.setHintTextColor(u.muted);
        url.setHint(I18n.t("Cari di Google atau ketik alamat"));
        url.setBackground(u.rr(0x26000000, 16));
        url.setPadding(u.dp(12), 0, u.dp(12), 0);
        url.setImeOptions(EditorInfo.IME_ACTION_GO);
        url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setOnEditorActionListener((v, a, e) -> { go(url.getText().toString()); return true; });
        bar.addView(url, u.lp(0, u.dp(30), 1f));
        bar.addView(chip(u, "\u2212", () -> zoom(1.2f)), u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        bar.addView(chip(u, "+", () -> zoom(1 / 1.2f)), u.lpm(u.dp(28), u.dp(28), 4, 0, 0, 0));
        TextView ext = chip(u, "\u2197", () -> { if (wv != null && wv.getUrl() != null && !wv.getUrl().startsWith("file:")) openExternal(wv.getUrl()); });
        bar.addView(ext, u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        bar.addView(chip(u, "\u26F6", () -> toggleFull()), u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        starBtn = chip(u, "\u2606", this::toggleBook);
        bar.addView(starBtn, u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        bar.addView(chip(u, "\u2630", this::showLib), u.lpm(u.dp(28), u.dp(28), 4, 0, 0, 0));
        modeBtn = chip(u, "Desktop", () -> setMode((mode + 1) % 3));
        modeBtn.setPadding(u.dp(10), 0, u.dp(10), 0);
        bar.addView(modeBtn, u.lpm(-2, u.dp(28), 6, 0, 0, 0));
        addView(bar, new LayoutParams(-1, -2));

        pb = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(u.accent));
        pb.setVisibility(GONE);
        addView(pb, new LayoutParams(-1, u.dp(2)));

        try {
            wv = new WebView(c);
            WebSettings s = wv.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setDatabaseEnabled(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            cm.setAcceptCookie(true);
            cm.setAcceptThirdPartyCookies(wv, true);
            wv.setBackgroundColor(0xFF0A0D16);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            s.setSupportZoom(true);
            s.setLoadWithOverviewMode(true);
            s.setUseWideViewPort(true);
            mobileUa = s.getUserAgentString();
            tabletUa = mobileUa.replace(" Mobile", "");
            try {
                java.util.regex.Matcher mm = java.util.regex.Pattern.compile("Chrome/(\\d+)").matcher(mobileUa);
                if (mm.find()) desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + mm.group(1) + ".0.0.0 Safari/537.36";
            } catch (Exception ignored) { }
            wv.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest rq) {
                    String h = rq.getUrl().getHost();
                    if (h != null && (h.equals("accounts.google.com") || h.endsWith(".accounts.google.com"))) {
                        openExternal(rq.getUrl().toString());
                        I18n.makeText(getContext(), "Google memblokir login di browser tersemat, jadi dibuka di Chrome.", android.widget.Toast.LENGTH_LONG).show();
                        return true;
                    }
                    return false;
                }
                @Override public void onPageStarted(WebView v, String u2, android.graphics.Bitmap fav) {
                    try {
                        if (u2 != null && syncUa(android.net.Uri.parse(u2).getHost())) { v.stopLoading(); v.loadUrl(u2); }
                    } catch (Exception ignored) { }
                }
                @Override public void onPageCommitVisible(WebView v, String u2) { fitWidth(); }
                @Override public void onPageFinished(WebView v, String u2) {
                    fitWidth();
                    boolean h = u2 != null && u2.startsWith("file:///android_asset");
                    if (u2 != null && !u2.startsWith("data:")) LAST = h ? home() : u2;
                    url.setText(h ? "" : u2);
                    pb.setVisibility(GONE);
                    if (u2 != null && !u2.startsWith("data:") && !u2.startsWith("file:")) addHist(v.getTitle(), u2);
                    refreshStar();
                }
                @Override public void onReceivedError(WebView v, android.webkit.WebResourceRequest rq, android.webkit.WebResourceError er) {
                    if (!rq.isForMainFrame()) return;
                    String f = rq.getUrl().toString();
                    String html = "<html><body style='font-family:sans-serif;background:#0b0e17;color:#e8eaf2;padding:24px'>"
                            + "<h2>" + I18n.t("Halaman tidak bisa dimuat") + "</h2><p>" + android.text.TextUtils.htmlEncode(f) + "</p>"
                            + "<p style='color:#9aa3b8'>" + android.text.TextUtils.htmlEncode(String.valueOf(er.getDescription())) + "</p>"
                            + "<p>" + I18n.t("Periksa koneksi internet, atau situs ini mungkin diblokir oleh jaringanmu.") + "</p>"
                            + "<p><a style='color:#38bdf8' href=\"" + f + "\">" + I18n.t("Coba lagi") + "</a> &nbsp; "
                            + "<a style='color:#38bdf8' href=\"https://www.google.com/\">" + I18n.t("Buka Google") + "</a> &nbsp; "
                            + "<a style='color:#38bdf8' href=\"" + home() + "\">" + I18n.t("Beranda") + "</a></p></body></html>";
                    v.loadDataWithBaseURL(f, html, "text/html", "utf-8", f);
                }
            });
            wv.setWebChromeClient(new WebChromeClient() {
                @Override public void onShowCustomView(android.view.View view, CustomViewCallback cb) {
                    // video layar penuh dari halaman web
                    if (customView != null) { cb.onCustomViewHidden(); return; }
                    customView = view;
                    customCb = cb;
                    if (fsLayer != null) {
                        // browser sudah layar penuh: video ditumpuk di atasnya, jadi saat video keluar layar penuh browser tetap penuh
                        if (view.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) view.getParent()).removeView(view);
                        fsLayer.addView(view, new android.widget.FrameLayout.LayoutParams(-1, -1));
                        customOnTop = true;
                    } else {
                        customOnTop = false;
                        showFsLayer(view, false);
                    }
                }
                @Override public void onHideCustomView() { hideCustom(); }
                @Override public boolean onJsPrompt(WebView v, String u2, String msg, String def, android.webkit.JsPromptResult res) {
                    final EditText et = new I18nEditText(getContext());
                    new android.app.AlertDialog.Builder(getContext(), R.style.GameDialog).setTitle(msg).setView(et)
                            .setPositiveButton(I18n.t("OK"), (d, w) -> res.confirm(et.getText().toString()))
                            .setNegativeButton(I18n.t("Batal"), (d, w) -> res.cancel()).setOnCancelListener(d -> res.cancel()).show();
                    return true;
                }
                @Override public boolean onJsConfirm(WebView v, String u2, String msg, android.webkit.JsResult res) {
                    new android.app.AlertDialog.Builder(getContext(), R.style.GameDialog).setMessage(msg)
                            .setPositiveButton(I18n.t("OK"), (d, w) -> res.confirm())
                            .setNegativeButton(I18n.t("Batal"), (d, w) -> res.cancel()).setOnCancelListener(d -> res.cancel()).show();
                    return true;
                }
                @Override public void onProgressChanged(WebView v, int p) {
                    pb.setVisibility(p < 100 ? VISIBLE : GONE);
                    pb.setProgress(p);
                }
            });
            wv.setDownloadListener((uu, ua, cd, mime, len) -> {
                try {
                    getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uu)));
                } catch (Exception ignored) { }
            });
            applyMode();
            addView(wv, new LayoutParams(-1, 0, 1f));
            load(LAST == null || LAST.startsWith(HOME_BASE) ? home() : LAST);
        } catch (Exception e) {
            addView(u.tv("WebView tidak tersedia di perangkat ini.", 13, u.muted, false));
        }
    }

    private android.app.Activity activity() {
        Context c = getContext();
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof android.app.Activity) return (android.app.Activity) c;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    /** menampilkan konten (halaman atau video) memenuhi seluruh layar */
    private void showFsLayer(android.view.View content, boolean withExit) {
        android.app.Activity a = activity();
        if (a == null) return;
        ((android.view.ViewGroup) a.getWindow().getDecorView()).removeView(fsLayer);
        fsLayer = new android.widget.FrameLayout(getContext());
        fsLayer.setBackgroundColor(0xFF000000);
        fsLayer.setClickable(true);
        if (content.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) content.getParent()).removeView(content);
        fsLayer.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -1));
        if (withExit) {
            TextView x = ui.tv("\u2715", 14, 0xFFFFFFFF, true);
            x.setGravity(Gravity.CENTER);
            x.setBackground(ui.rr(0x80000000, 18));
            x.setContentDescription(I18n.t("Keluar layar penuh"));
            x.setOnClickListener(v -> exitFull());
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(ui.dp(36), ui.dp(36), Gravity.TOP | Gravity.END);
            lp.setMargins(0, ui.dp(10), ui.dp(10), 0);
            fsLayer.addView(x, lp);
        }
        ((android.view.ViewGroup) a.getWindow().getDecorView()).addView(fsLayer, new android.view.ViewGroup.LayoutParams(-1, -1));
        fsActive = this;
    }

    private void toggleFull() {
        if (wv == null) return;
        if (fsLayer != null) exitFull(); else enterFull();
    }

    private void enterFull() {
        if (wv == null) return;
        removeView(wv);
        showFsLayer(wv, true);
        wv.requestFocus();
    }

    private void leaveLayer() {
        android.app.Activity a = activity();
        if (fsLayer != null) {
            fsLayer.removeAllViews();
            if (a != null) ((android.view.ViewGroup) a.getWindow().getDecorView()).removeView(fsLayer);
            fsLayer = null;
        }
        if (fsActive == this) fsActive = null;
    }

    private void exitFull() {
        if (customView != null) { hideCustom(); return; }
        if (fsLayer == null) return;
        if (wv != null) {
            fsLayer.removeView(wv);
            leaveLayer();
            addView(wv, new LayoutParams(-1, 0, 1f));
            wv.requestFocus();
        } else {
            leaveLayer();
        }
    }

    private void hideCustom() {
        if (customView == null) return;
        android.view.View v = customView;
        customView = null;
        if (customOnTop) {
            // hanya video yang dilepas; halaman browser tetap layar penuh
            customOnTop = false;
            if (fsLayer != null) fsLayer.removeView(v);
            if (wv != null) wv.requestFocus();
        } else {
            if (fsLayer != null) fsLayer.removeView(v);
            leaveLayer();
        }
        try { if (customCb != null) customCb.onCustomViewHidden(); } catch (Exception ignored) { }
        customCb = null;
    }

    /** dipanggil dari tombol kembali: true bila layar penuh browser baru saja ditutup */
    static boolean handleBack() {
        if (fsActive == null) return false;
        fsActive.exitFull();
        return true;
    }

    /**
     * YouTube dengan login: Google menolak login di WebView, jadi dibuka sebagai tab Chrome (Custom Tab) di atas AQXO.
     * Tanpa pustaka tambahan: memakai ekstra intent bawaan Custom Tabs. Tombol kembali menutup tab dan kembali ke AQXO.
     */
    private void openYoutubeTab() {
        String cur = wv == null ? null : wv.getUrl();
        String target = cur != null && (cur.contains("youtube.com") || cur.contains("youtu.be")) ? cur : "https://www.youtube.com/";
        try {
            android.content.Intent in = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target));
            android.os.Bundle b = new android.os.Bundle();
            b.putBinder("android.support.customtabs.extra.SESSION", null);
            in.putExtras(b);
            in.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF0A0D16);
            in.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1);
            in.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(in);
            android.widget.Toast.makeText(getContext(), I18n.t("YouTube dibuka sebagai tab di atas AQXO. Tekan kembali untuk kembali."), android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            openYoutubeApp();
        }
    }

    /** membuka halaman YouTube yang sedang tampil (atau beranda YouTube) di app YouTube HP; bila tidak terpasang, di browser HP */
    private void openYoutubeApp() {
        String cur = wv == null ? null : wv.getUrl();
        String target = cur != null && (cur.contains("youtube.com") || cur.contains("youtu.be")) ? cur : "https://www.youtube.com/";
        android.content.Intent in = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target));
        in.setPackage("com.google.android.youtube");
        in.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(in);
        } catch (Exception e) {
            try {
                android.content.Intent web = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target));
                web.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(web);
                android.widget.Toast.makeText(getContext(), I18n.t("App YouTube tidak ditemukan, dibuka di browser HP."), android.widget.Toast.LENGTH_SHORT).show();
            } catch (Exception ignored) { }
        }
    }

    private void openExternal(String url) {
        try {
            getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception ignored) { }
    }

    private TextView chip(Ui u, String t, Runnable r) {
        TextView v = u.tv(t, 14, u.text, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(u.rr(0x22FFFFFF, 14));
        v.setOnClickListener(x -> r.run());
        v.setPadding(u.dp(4), 0, u.dp(4), 0);
        return v;
    }

    private void applyMode() {
        if (wv == null) return;
        WebSettings s = wv.getSettings();
        int em = mode;
        boolean wide = em == 0;
        s.setUserAgentString(em == 0 ? desktopUa : em == 1 ? tabletUa : mobileUa);
        s.setUseWideViewPort(wide);
        s.setLoadWithOverviewMode(wide);
        modeBtn.setText(mode == 0 ? "Desktop" : mode == 1 ? "Tablet" : "Seluler");
    }

    /** memperlebar viewport halaman supaya tampilan desktop terlihat lebih kecil dan muat di layar */
    private void fitWidth() {
        if (wv == null || mode != 0) return;
        String u = wv.getUrl();
        if (u == null || u.startsWith("file:") || u.startsWith("data:")) return;
        wv.evaluateJavascript("(function(){var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}m.content='width=" + CSSW + "';})()", null);
    }

    private void zoom(float f) {
        CSSW = Math.max(700, Math.min(2400, Math.round(CSSW * f)));
        fitWidth();
    }

    private static boolean isYt(String h) {
        return h != null && (h.equals("youtu.be") || h.equals("youtube.com") || h.endsWith(".youtube.com"));
    }

    /** menyesuaikan UA dengan situs tujuan; true bila berubah (halaman perlu dimuat ulang) */
    private boolean syncUa(String host) {
        return false; // UA kini sama untuk semua situs; hanya ditentukan tombol mode
    }

    private void load(String u) {
        if (wv == null) return;
        try { syncUa(android.net.Uri.parse(u).getHost()); } catch (Exception ignored) { }
        wv.loadUrl(u);
    }

    private void setMode(int m) {
        mode = m;
        applyMode();
        if (wv != null) wv.reload();
    }

    // ---- bookmark dan riwayat (disimpan di HP ini)
    private java.util.List<String[]> readList(String key) {
        java.util.List<String[]> l = new java.util.ArrayList<>();
        for (String line : st.gets(key, "").split("\n")) {
            String[] p = line.split("\t", 2);
            if (p.length == 2 && !p[1].isEmpty()) l.add(p);
        }
        return l;
    }

    private void writeList(String key, java.util.List<String[]> l) {
        StringBuilder sb = new StringBuilder();
        for (String[] e : l) sb.append(e[0]).append('\t').append(e[1]).append('\n');
        st.puts(key, sb.toString());
    }

    private static String clean(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').trim(); }

    private boolean booked(String u2) {
        if (u2 == null) return false;
        for (String[] e : readList("brBook")) if (e[1].equals(u2)) return true;
        return false;
    }

    private void refreshStar() {
        if (starBtn == null || wv == null) return;
        boolean on = booked(wv.getUrl());
        starBtn.setText(on ? "\u2605" : "\u2606");
        starBtn.setTextColor(on ? 0xFFFFC94D : ui.text);
    }

    private void toggleBook() {
        if (wv == null) return;
        String cu = wv.getUrl();
        if (cu == null || cu.startsWith("file:") || cu.startsWith("data:")) return;
        java.util.List<String[]> l = readList("brBook");
        boolean had = false;
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i)[1].equals(cu)) { l.remove(i); had = true; }
        if (!had) l.add(0, new String[]{clean(wv.getTitle()), cu});
        writeList("brBook", l);
        refreshStar();
        android.widget.Toast.makeText(getContext(), I18n.t(had ? "Bookmark dihapus" : "Bookmark disimpan"), android.widget.Toast.LENGTH_SHORT).show();
    }

    private void addHist(String title, String u2) {
        java.util.List<String[]> l = readList("brHist");
        if (!l.isEmpty() && l.get(0)[1].equals(u2)) return;
        l.add(0, new String[]{clean(title), u2});
        while (l.size() > 60) l.remove(l.size() - 1);
        writeList("brHist", l);
    }

    private void showLib() {
        final android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(getContext(), R.style.GameDialog);
        final LinearLayout box = ui.vbox();
        box.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(4));
        final LinearLayout list = ui.vbox();
        final int[] tab = {0};
        final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            list.removeAllViews();
            final String key = tab[0] == 0 ? "brBook" : "brHist";
            final java.util.List<String[]> l = readList(key);
            if (l.isEmpty()) list.addView(ui.tv(I18n.t(tab[0] == 0 ? "Belum ada bookmark. Ketuk \u2606 untuk menyimpan halaman." : "Belum ada riwayat."), 13, ui.muted, false), ui.lpm(-2, -2, 2, 8, 0, 0));
            for (final String[] e : l) {
                LinearLayout r = ui.vbox();
                r.setPadding(ui.dp(10), ui.dp(7), ui.dp(10), ui.dp(7));
                r.setBackground(ui.rr(0x14FFFFFF, 10));
                TextView t1 = ui.tv(e[0].isEmpty() ? e[1] : e[0], 13, ui.text, true);
                t1.setSingleLine(true);
                t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
                TextView t2 = ui.tv(e[1], 10, ui.muted, false);
                t2.setSingleLine(true);
                t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                r.addView(t1);
                r.addView(t2);
                r.setOnClickListener(v -> { if (dlg[0] != null) dlg[0].dismiss(); load(e[1]); });
                r.setOnLongClickListener(v -> {
                    java.util.List<String[]> cur = readList(key);
                    for (int i = cur.size() - 1; i >= 0; i--) if (cur.get(i)[1].equals(e[1])) cur.remove(i);
                    writeList(key, cur);
                    refreshStar();
                    draw[0].run();
                    return true;
                });
                ui.press(r);
                list.addView(r, ui.lpm(-1, -2, 0, 0, 0, 5));
            }
        };
        box.addView(ui.chips(new String[]{I18n.t("Bookmark"), I18n.t("Riwayat")}, 0, i -> { tab[0] = i; draw[0].run(); }));
        ScrollView sv = new ScrollView(getContext());
        sv.addView(list);
        box.addView(sv, new LinearLayout.LayoutParams(-1, ui.dp(150)));
        box.addView(ui.tv(I18n.t("Tekan lama untuk menghapus satu item."), 10, ui.muted, false), ui.lpm(-2, -2, 2, 6, 0, 0));
        draw[0].run();
        b.setView(box).setNegativeButton(I18n.t("Tutup"), null)
                .setNeutralButton(I18n.t("Hapus riwayat"), (d, w) -> st.puts("brHist", ""));
        dlg[0] = b.show();
    }

    private void go(String q) {
        q = q.trim();
        if (q.isEmpty() || wv == null) return;
        String u;
        if (q.startsWith("http://") || q.startsWith("https://")) u = q;
        else if (!q.contains(" ") && q.contains(".")) u = "https://" + q;
        else u = "https://www.google.com/search?q=" + android.net.Uri.encode(q);
        load(u);
        wv.requestFocus();
    }

    @Override
    protected void onDetachedFromWindow() {
        leaveLayer();
        if (wv != null) {
            try { wv.stopLoading(); wv.destroy(); } catch (Exception ignored) { }
            wv = null;
        }
        super.onDetachedFromWindow();
    }
}
