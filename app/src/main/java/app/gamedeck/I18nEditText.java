package app.gamedeck;

import android.content.Context;
import android.widget.EditText;

/** EditText yang menerjemahkan petunjuk (hint) saja; isi ketikan tidak diubah. */
class I18nEditText extends EditText {
    I18nEditText(Context c) { super(c); }

    @Override
    public void setHint(CharSequence hint) {
        super.setHint(I18n.tr(hint));
    }
}
