package app.gamedeck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;

/** memilih karakter PNG per ekspresi bila ada, selain itu karakter gambar kode */
final class AvatarFactory {
    private AvatarFactory() { }

    static Avatar make(Context c, Store store, int accent) {
        Skins.apply(c, store);
        int kind = store.geti("charKind", 0);
        if (kind != 4 && PngAvatar.available(c)) return new PngAvatar(c);
        Bitmap custom = null;
        if (kind == 4) {
            File f = store.img("char.png");
            if (f.exists()) custom = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (custom == null) kind = 0;
        }
        CharacterView cv = new CharacterView(c);
        cv.set(kind, custom, accent);
        return cv;
    }
}
