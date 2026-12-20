package app.gamedeck;

import android.content.Context;
import android.widget.TextView;

/** TextView yang menerjemahkan teksnya saat bahasa Inggris dipilih. Teks mentah (mis. ketikan pengguna) lewat setRaw. */
class I18nTextView extends TextView {
    private boolean raw;

    I18nTextView(Context c) { super(c); }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(raw ? text : I18n.tr(text), type);
    }

    @Override
    public void setHint(CharSequence hint) {
        super.setHint(I18n.tr(hint));
    }

    /** tampilkan apa adanya, tanpa terjemahan */
    void setRaw(CharSequence text) {
        raw = true;
        setText(text);
    }
}
