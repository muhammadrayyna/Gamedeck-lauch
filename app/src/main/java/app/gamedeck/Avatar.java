package app.gamedeck;

import android.view.View;

/** karakter pendamping: gambar vektor (CharacterView) atau klip animasi beremosi (EmotionView) */
interface Avatar {
    View view();
    void setTalking(boolean t);
    void setOnTapListener(Runnable r);
    void setOnLongListener(Runnable r);
    void bounce();
    /** emosi sesaat: netral, senang, sedih, marah, kaget, malu, lelah, kepanasan, berpikir */
    void emote(String e);
    /** ukuran tampilan (px) untuk sisi dasar tertentu */
    int[] size(int base);
}
