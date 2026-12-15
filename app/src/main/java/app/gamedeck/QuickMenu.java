package app.gamedeck;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** menu kecil (popup) di pojok kanan atas: pintasan cepat */
final class QuickMenu extends FrameLayout {
    interface Host {
        void openSettings();
        void changed();
        void openMiru();
        void addApps();
        void tool(int kind);
    }

    QuickMenu(Context c, final Ui u, final Store store, final Sfx sfx, final Host host) {
        super(c);
        setBackgroundColor(0x66000000);
        setOnClickListener(v -> dismiss());
        LinearLayout card = u.vbox();
        card.setPadding(u.dp(16), u.dp(14), u.dp(16), u.dp(14));
        card.setBackground(u.rr((u.panel & 0xFFFFFF) | 0xF2000000, 18));
        card.setClickable(true);
        card.addView(u.tv("Menu cepat", 16, u.text, true), u.lpm(-2, -2, 2, 0, 0, 10));
        card.addView(u.toggle("Miru muncul sebagai bubble", null, store.getb("popOn", true), b -> store.putb("popOn", b)), u.lpm(-1, -2, 0, 0, 0, 8));
        card.addView(u.toggle("Efek suara", null, store.sound(), b -> {
            store.setSound(b);
            if (b) sfx.play("ok");
            host.changed();
        }), u.lpm(-1, -2, 0, 0, 0, 8));
        String[] mn = {"Jelajah", "Handheld", "Gamepad"};
        final TextView mode = u.button("Mode layar: " + mn[store.screenMode()] + "  ›", false);
        mode.setOnClickListener(v -> {
            int n = (store.screenMode() + 1) % 3;
            store.setScreenMode(n);
            mode.setText("Mode layar: " + mn[n] + "  ›");
            host.changed();
        });
        card.addView(mode, u.lpm(-1, -2, 0, 0, 0, 8));
        LinearLayout r1 = u.hbox();
        TextView miru = u.button("Chat Miru", false);
        miru.setOnClickListener(v -> { dismiss(); host.openMiru(); });
        TextView add = u.button("Tambah aplikasi", false);
        add.setOnClickListener(v -> { dismiss(); host.addApps(); });
        r1.addView(miru, u.lpm(0, -2, 0, 0, 4, 0));
        r1.addView(add, u.lpm(0, -2, 4, 0, 0, 0));
        ((LinearLayout.LayoutParams) miru.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) add.getLayoutParams()).weight = 1f;
        card.addView(r1, u.lpm(-1, -2, 0, 0, 0, 8));
        LinearLayout r2 = u.hbox();
        TextView br = u.button("Browser", false);
        br.setOnClickListener(v -> { dismiss(); host.tool(8); });
        TextView fl = u.button("Berkas", false);
        fl.setOnClickListener(v -> { dismiss(); host.tool(9); });
        r2.addView(br, u.lpm(0, -2, 0, 0, 4, 0));
        r2.addView(fl, u.lpm(0, -2, 4, 0, 0, 0));
        ((LinearLayout.LayoutParams) br.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) fl.getLayoutParams()).weight = 1f;
        card.addView(r2, u.lpm(-1, -2, 0, 0, 0, 8));
        TextView set = u.button("Pengaturan", true);
        set.setOnClickListener(v -> { dismiss(); host.openSettings(); });
        card.addView(set, u.lpm(-1, -2, 0, 0, 0, 0));
        android.widget.ScrollView sc = new android.widget.ScrollView(c);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(card);
        LayoutParams lp = new LayoutParams(u.dp(300), -2);
        lp.gravity = Gravity.CENTER;
        lp.topMargin = u.dp(12);
        lp.bottomMargin = u.dp(12);
        addView(sc, lp);
    }

    void dismiss() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }
}
