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
import android.widget.TextView;

/** browser mini di dalam AQXO: WebView dengan tampilan desktop (bisa dialihkan ke seluler) */
final class BrowserView extends LinearLayout {
    private static final String UA_DESKTOP = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final String HOME = "file:///android_asset/browser/home.html";
    private static String LAST = HOME;
    private static int CSSW = 1366; // lebar halaman (px CSS) di mode desktop; makin besar makin kecil tampilannya
    private WebView wv;
    private final EditText url;
    private final ProgressBar pb;
    private final TextView modeBtn;
    private boolean desktop = true;
    private String mobileUa;

    BrowserView(Context c, Ui u, Store store) {
        super(c);
        setOrientation(VERTICAL);
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, u.dp(4));
        TextView back = chip(u, "‹", () -> { if (wv != null && wv.canGoBack()) wv.goBack(); });
        TextView fwd = chip(u, "›", () -> { if (wv != null && wv.canGoForward()) wv.goForward(); });
        TextView rel = chip(u, "⟳", () -> { if (wv != null) wv.reload(); });
        bar.addView(back, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        bar.addView(fwd, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        bar.addView(rel, u.lpm(u.dp(30), u.dp(28), 0, 0, 4, 0));
        TextView home = chip(u, "\u2302", () -> { if (wv != null) wv.loadUrl(HOME); });
        bar.addView(home, u.lpm(u.dp(30), u.dp(28), 0, 0, 6, 0));
        url = new I18nEditText(c);
        url.setSingleLine(true);
        url.setTextSize(12);
        url.setTextColor(u.text);
        url.setHintTextColor(u.muted);
        url.setHint(I18n.t("Cari di Google atau ketik alamat"));
        url.setBackground(u.rr(0x22FFFFFF, 14));
        url.setPadding(u.dp(12), 0, u.dp(12), 0);
        url.setImeOptions(EditorInfo.IME_ACTION_GO);
        url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setOnEditorActionListener((v, a, e) -> { go(url.getText().toString()); return true; });
        bar.addView(url, u.lp(0, u.dp(30), 1f));
        bar.addView(chip(u, "\u2212", () -> zoom(1.2f)), u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        bar.addView(chip(u, "+", () -> zoom(1 / 1.2f)), u.lpm(u.dp(28), u.dp(28), 4, 0, 0, 0));
        TextView ext = chip(u, "\u2197", () -> { if (wv != null && wv.getUrl() != null && !wv.getUrl().startsWith("file:")) openExternal(wv.getUrl()); });
        bar.addView(ext, u.lpm(u.dp(28), u.dp(28), 6, 0, 0, 0));
        modeBtn = chip(u, "Desktop", () -> setDesktop(!desktop));
        modeBtn.setPadding(u.dp(10), 0, u.dp(10), 0);
        bar.addView(modeBtn, u.lpm(-2, u.dp(28), 6, 0, 0, 0));
        addView(bar, new LayoutParams(-1, -2));

        pb = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setVisibility(GONE);
        addView(pb, new LayoutParams(-1, u.dp(2)));

        try {
            wv = new WebView(c);
            WebSettings s = wv.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            s.setSupportZoom(true);
            s.setLoadWithOverviewMode(true);
            s.setUseWideViewPort(true);
            mobileUa = s.getUserAgentString();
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
                @Override public void onPageCommitVisible(WebView v, String u2) { fitWidth(); }
                @Override public void onPageFinished(WebView v, String u2) {
                    fitWidth();
                    boolean h = u2 != null && u2.startsWith("file:///android_asset");
                    if (u2 != null && !u2.startsWith("data:")) LAST = h ? HOME : u2;
                    url.setText(h ? "" : u2);
                    pb.setVisibility(GONE);
                }
                @Override public void onReceivedError(WebView v, android.webkit.WebResourceRequest rq, android.webkit.WebResourceError er) {
                    if (!rq.isForMainFrame()) return;
                    String f = rq.getUrl().toString();
                    String html = "<html><body style='font-family:sans-serif;background:#0b0e17;color:#e8eaf2;padding:24px'>"
                            + "<h2>Halaman tidak bisa dimuat</h2><p>" + android.text.TextUtils.htmlEncode(f) + "</p>"
                            + "<p style='color:#9aa3b8'>" + android.text.TextUtils.htmlEncode(String.valueOf(er.getDescription())) + "</p>"
                            + "<p>Periksa koneksi internet, atau situs ini mungkin diblokir oleh jaringanmu.</p>"
                            + "<p><a style='color:#38bdf8' href=\"" + f + "\">Coba lagi</a> &nbsp; "
                            + "<a style='color:#38bdf8' href=\"https://www.google.com/\">Buka Google</a> &nbsp; "
                            + "<a style='color:#38bdf8' href=\"file:///android_asset/browser/home.html\">Beranda</a></p></body></html>";
                    v.loadDataWithBaseURL(f, html, "text/html", "utf-8", f);
                }
            });
            wv.setWebChromeClient(new WebChromeClient() {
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
            wv.loadUrl(LAST);
        } catch (Exception e) {
            addView(u.tv("WebView tidak tersedia di perangkat ini.", 13, u.muted, false));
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
        return v;
    }

    private void applyMode() {
        if (wv == null) return;
        WebSettings s = wv.getSettings();
        s.setUserAgentString(desktop ? UA_DESKTOP : mobileUa);
        s.setUseWideViewPort(desktop);
        s.setLoadWithOverviewMode(desktop);
        modeBtn.setText(desktop ? "Desktop" : "Seluler");
    }

    /** memperlebar viewport halaman supaya tampilan desktop terlihat lebih kecil dan muat di layar */
    private void fitWidth() {
        if (wv == null || !desktop) return;
        String u = wv.getUrl();
        if (u == null || u.startsWith("file:") || u.startsWith("data:")) return;
        wv.evaluateJavascript("(function(){var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}m.content='width=" + CSSW + "';})()", null);
    }

    private void zoom(float f) {
        CSSW = Math.max(700, Math.min(2400, Math.round(CSSW * f)));
        fitWidth();
    }

    private void setDesktop(boolean d) {
        desktop = d;
        applyMode();
        if (wv != null) wv.reload();
    }

    private void go(String q) {
        q = q.trim();
        if (q.isEmpty() || wv == null) return;
        String u;
        if (q.startsWith("http://") || q.startsWith("https://")) u = q;
        else if (!q.contains(" ") && q.contains(".")) u = "https://" + q;
        else u = "https://www.google.com/search?q=" + android.net.Uri.encode(q);
        wv.loadUrl(u);
        wv.requestFocus();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (wv != null) {
            try { wv.stopLoading(); wv.destroy(); } catch (Exception ignored) { }
            wv = null;
        }
        super.onDetachedFromWindow();
    }
}
