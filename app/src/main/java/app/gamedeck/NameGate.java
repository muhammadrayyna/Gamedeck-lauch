package app.gamedeck;

import android.content.Context;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** layar untuk membuat atau mengganti username (identitas pengguna di AQXO dan Miru) */
final class NameGate extends FrameLayout {
    interface Done { void saved(String name); }

    /** nama yang sudah dirapikan, atau null bila tidak valid (2 sampai 16 huruf, angka, spasi, titik, strip) */
    static String clean(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replaceAll("\\s+", " ");
        if (s.length() < 2 || s.length() > 16) return null;
        if (!s.matches("[\\p{L}\\p{N} ._-]+")) return null;
        return s;
    }

    static String get(Store store) { return store.gets("userName", "").trim(); }

    static EditText field(Context c, Ui u, String init) {
        EditText et = new I18nEditText(c);
        et.setSingleLine(true);
        et.setTextSize(20);
        et.setTextColor(u.text);
        et.setHintTextColor(u.muted);
        et.setHint(I18n.t("Nama panggilan"));
        et.setText(init);
        et.setSelection(et.getText().length());
        et.setGravity(Gravity.CENTER);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        et.setImeOptions(EditorInfo.IME_ACTION_DONE);
        et.setBackground(u.rr(0x22FFFFFF, 16));
        et.setPadding(u.dp(16), u.dp(10), u.dp(16), u.dp(10));
        return et;
    }

    NameGate(Context c, final Ui u, final Store store, final boolean cancellable, final Done done) {
        super(c);
        setBackgroundColor(0xF2080A10);
        setClickable(true);
        LinearLayout col = u.vbox();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(u.tv("☺", 38, u.accent, true));
        col.addView(u.tv(cancellable ? "Ganti username" : "Siapa namamu?", 22, u.text, true), u.lpm(-2, -2, 0, 4, 0, 4));
        TextView sub = u.tv("Username jadi identitasmu di AQXO. Miru dan layar desktop akan memanggilmu dengan nama ini.", 12, u.muted, false);
        sub.setGravity(Gravity.CENTER);
        col.addView(sub, u.lpm(u.dp(340), -2, 0, 0, 0, 14));
        final EditText et = field(c, u, get(store));
        col.addView(et, new LinearLayout.LayoutParams(u.dp(280), -2));
        final TextView err = u.tv("", 11, 0xFFFF7B7B, false);
        col.addView(err, u.lpm(-2, -2, 0, 6, 0, 0));
        LinearLayout row = u.hbox();
        row.setGravity(Gravity.CENTER);
        final Runnable save = () -> {
            String n = clean(et.getText().toString());
            if (n == null) { err.setText("Pakai 2 sampai 16 karakter: huruf, angka, spasi, titik, atau strip."); return; }
            store.puts("userName", n);
            dismiss();
            if (done != null) done.saved(n);
        };
        if (cancellable) {
            TextView cancel = u.button("Batal", false);
            cancel.setOnClickListener(v -> dismiss());
            row.addView(cancel, u.lpm(-2, -2, 0, 0, 8, 0));
        }
        TextView ok = u.button("Simpan", true);
        ok.setOnClickListener(v -> save.run());
        row.addView(ok);
        col.addView(row, u.lpm(-2, -2, 0, 14, 0, 0));
        et.setOnEditorActionListener((v, a, e) -> { save.run(); return true; });
        addView(col, new LayoutParams(-2, -2, Gravity.CENTER));
    }

    boolean isCancellable;

    void dismiss() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }
}
