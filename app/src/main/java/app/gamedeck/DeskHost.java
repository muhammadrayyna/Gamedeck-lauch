package app.gamedeck;

import android.graphics.drawable.Drawable;
import android.view.View;

import java.util.List;
import java.util.Set;

/** antarmuka antara Desktop dan MainActivity, plus warna latar dan lencana bawaan */
final class DeskHost {
    private DeskHost() { }

    interface Host {
        List<GameInfo> games();
        List<GameInfo> others();
        Drawable cover(GameInfo g);
        Drawable banner(GameInfo g);
        void launch(GameInfo g);
        void gameMenu(GameInfo g);
        View page(int oldTab);   // 1 statistik, 2 fokus
        View statsMac();         // statistik khusus mode Mac
        View advanced();         // pengaturan lama (tema, LED, font, jam, intro)
        void settings();
        default View settingsPane(int cat, android.view.ViewGroup gate, Runnable dismiss) { return null; }
        default void reloadGames() { }
        default void smartPanel() { }
        default void packExport() { }
        default void packImport() { }
        default void console() { }
        default void conPick(String pkg, int kind) { }
        default void conClose() { }
        default void conMode(int mode) { }
        void quick();
        Set<String> favs();
        void toggleFav(String pkg);
        void tick();
        void random();
        boolean dnd();
        void setDnd(boolean on);
        boolean policyOk();
        void pick(int kind);
        void removeImage(int kind);
        void rebuild();
        boolean mediaGranted();
        void askMedia();
        String[] themeNames();
        int[] themeColors();
        int themeIndex();
        void setTheme(int i);
        int[] accents();
        void setAccent(int c);
        void assistant();
        void miru();
        void addApps();
        void pickFolder();
        void tool(int kind);
    }

    static final int[] BADGE = {0xFFFF4D6D, 0xFF3DA9FF, 0xFF2ED47A, 0xFFFFC145, 0xFF9B6BFF, 0xFF1FD1C1};
    static final int[][] WALLS = {
            {0xFF12081F, 0xFF3B1450, 0xFF8A2F52},
            {0xFF04101F, 0xFF0A3558, 0xFF0F6B8A},
            {0xFF05140E, 0xFF0E3B2A, 0xFF2A7A4B},
            {0xFF05060C, 0xFF151A3A, 0xFF2B2F6B},
            {0xFF0A0510, 0xFF4A0A2E, 0xFFB8153F},
            {0xFF0B0C10, 0xFF191B22, 0xFF2A2D38}};
}
