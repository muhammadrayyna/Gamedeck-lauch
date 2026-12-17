package app.gamedeck;

import android.content.Context;
import android.view.View;

/** pengganti Desktop saat mode Konsol: tidak menggambar apa pun dan tidak menjalankan apa pun */
final class NullShell extends View implements Shell {
    NullShell(Context c) { super(c); }

    @Override public void show(int page) { }
    @Override public void reload() { }
    @Override public void look() { }
    @Override public void setInsets(int l, int t, int r, int b) { }
    @Override public boolean key(int code) { return false; }
    @Override public void focusRandom(GameInfo g) { }
    @Override public boolean back() { return false; }
}
