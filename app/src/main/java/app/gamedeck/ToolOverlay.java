package app.gamedeck;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** layar penuh untuk alat bawaan (browser, berkas) di luar mode Desktop */
final class ToolOverlay extends FrameLayout {
    ToolOverlay(Context c, Ui u, String title, View body) {
        super(c);
        setBackgroundColor(0xF2080A10);
        setClickable(true);
        LinearLayout col = u.vbox();
        col.setPadding(u.dp(48), u.dp(10), u.dp(48), u.dp(8));
        LinearLayout bar = u.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(u.tv(title, 15, u.text, true), u.lp(0, -2, 1f));
        TextView x = u.tv("✕  Tutup", 13, u.text, true);
        x.setPadding(u.dp(14), u.dp(6), u.dp(14), u.dp(6));
        x.setBackground(u.rr(0x22FFFFFF, 14));
        x.setOnClickListener(v -> dismiss());
        bar.addView(x);
        col.addView(bar, u.lpm(-1, -2, 0, 0, 0, 6));
        col.addView(body, u.lp(-1, 0, 1f));
        addView(col, new LayoutParams(-1, -1));
    }

    void dismiss() {
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
    }
}
