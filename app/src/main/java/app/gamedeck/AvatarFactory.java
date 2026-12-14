package app.gamedeck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;

import java.io.File;

/** memilih karakter klip animasi bila ada, selain itu karakter gambar kode */
final class AvatarFactory {
    private AvatarFactory() { }

    static Avatar make(Context c, Store store, int accent) {
        int kind = store.geti("charKind", 0);
        if (Build.VERSION.SDK_INT >= 28 && store.getb("emoOn", true) && kind != 4 && EmotionView.available(c)) {
            return new EmotionView(c);
        }
        Bitmap custom = null;
        if (kind == 4) {
            File f = new File(c.getFilesDir(), "char.png");
            if (f.exists()) custom = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (custom == null) kind = 0;
        }
        CharacterView cv = new CharacterView(c);
        cv.set(kind, custom, accent);
        return cv;
    }
}
