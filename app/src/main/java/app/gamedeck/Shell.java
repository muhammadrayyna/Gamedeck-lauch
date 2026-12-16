package app.gamedeck;

/** Kerangka tampilan utama: tampilan Desktop (DesktopV3). */
interface Shell {
    void show(int page);
    void reload();
    void look();
    void setInsets(int l, int t, int r, int b);
    boolean key(int code);
    void focusRandom(GameInfo g);
    boolean back();
}
