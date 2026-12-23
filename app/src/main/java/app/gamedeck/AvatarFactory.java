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
        if ((kind != 4 || Persona.nova(store)) && PngAvatar.available(c)) return new PngAvatar(c);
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

    /** karakter pendamping kedua (yang bukan karakter utama), untuk bubble berdua */
    static Avatar makeOther(Context c, Store store) {
        Skins.apply(c, store);
        String dir = Persona.nova(store) ? Skins.miruDir(c, store) : Persona.NOVA_DIR;
        PngAvatar a = new PngAvatar(c, dir);
        a.autoMood(false);
        return a;
    }
}
