package app.gamedeck;

/** Kerangka tampilan utama: desain baru (HomeV2) dan Desktop PC (DesktopV3) memakai antarmuka yang sama. */
interface Shell {
    void show(int page);
    void reload();
    void look();
    void setInsets(int l, int t, int r, int b);
    boolean key(int code);
    void focusRandom(GameInfo g);
    boolean back();
}
