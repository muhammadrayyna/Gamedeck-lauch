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

/** browser mini di dalam QXO: WebView dengan tampilan desktop (bisa dialihkan ke seluler) */
final class BrowserView extends LinearLayout {
    private static final String UA_DESKTOP = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static String LAST = "https://duckduckgo.com/";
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
        bar.addView(rel, u.lpm(u.dp(30), u.dp(28), 0, 0, 6, 0));
        url = new EditText(c);
        url.setSingleLine(true);
        url.setTextSize(12);
        url.setTextColor(u.text);
        url.setHintTextColor(u.muted);
        url.setHint("Cari atau ketik alamat");
        url.setBackground(u.rr(0x22FFFFFF, 14));
        url.setPadding(u.dp(12), 0, u.dp(12), 0);
        url.setImeOptions(EditorInfo.IME_ACTION_GO);
        url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        url.setOnEditorActionListener((v, a, e) -> { go(url.getText().toString()); return true; });
        bar.addView(url, u.lp(0, u.dp(30), 1f));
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
                @Override public void onPageFinished(WebView v, String u2) { LAST = u2; url.setText(u2); pb.setVisibility(GONE); }
            });
            wv.setWebChromeClient(new WebChromeClient() {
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
        else u = "https://duckduckgo.com/?q=" + android.net.Uri.encode(q);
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
