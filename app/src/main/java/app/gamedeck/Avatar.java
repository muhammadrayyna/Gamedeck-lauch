package app.gamedeck;

import android.view.View;

/** karakter pendamping: gambar vektor (CharacterView) atau PNG per ekspresi (PngAvatar) */
interface Avatar {
    View view();
    void setTalking(boolean t);
    void setOnTapListener(Runnable r);
    void setOnLongListener(Runnable r);
    void bounce();
    /** emosi sesaat: netral, senang, sedih, marah, kaget, malu, lelah, kepanasan, berpikir */
    void emote(String e);
    /** ekspresi yang bertahan sampai diganti (dipakai bubble Miru) */
    default void pose(String e) { emote(e); }
    /** ukuran tampilan (px) untuk sisi dasar tertentu */
    int[] size(int base);
}
