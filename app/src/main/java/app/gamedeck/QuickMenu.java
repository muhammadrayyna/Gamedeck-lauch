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
        card.addView(u.toggle("Karakter pendamping", null, store.getb("charOn", true), b -> { store.putb("charOn", b); host.changed(); }), u.lpm(-1, -2, 0, 0, 0, 8));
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
        TextView set = u.button("Pengaturan", true);
        set.setOnClickListener(v -> { dismiss(); host.openSettings(); });
        card.addView(set, u.lpm(-1, -2, 0, 0, 0, 0));
        LayoutParams lp = new LayoutParams(u.dp(300), -2);
        lp.gravity = Gravity.CENTER;
        addView(card, lp);
    }

    void dismiss() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }
}
