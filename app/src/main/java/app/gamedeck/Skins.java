package app.gamedeck;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Skin dan karakter Miru. Bawaan: assets/emo. Skin atau karakter tambahan: satu folder di
 * assets/chars/NAMA_FOLDER yang berisi minimal idle.png (ekspresi lain boleh menyusul).
 */
final class Skins {
    private Skins() { }

    static final class Skin {
        final String id;
        final String label;
        final String dir;

        Skin(String id, String label, String dir) {
            this.id = id;
            this.label = label;
            this.dir = dir;
        }
    }

    private static String active = "emo";

    /** folder aset yang sedang dipakai */
    static String dir() { return active; }

    static List<Skin> list(Context c) {
        List<Skin> out = new ArrayList<>();
        out.add(new Skin("", "Miru", "emo"));
        try {
            String[] ds = c.getAssets().list("chars");
            if (ds != null) {
                java.util.Arrays.sort(ds);
                for (String d : ds) {
                    String[] fs = c.getAssets().list("chars/" + d);
                    boolean ok = false;
                    if (fs != null) for (String f : fs) if (f.equals("idle.png")) ok = true;
                    if (ok) out.add(new Skin(d, pretty(d), "chars/" + d));
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** skin hari ini: diacak sekali per hari (tidak sama dengan kemarin), disimpan sampai ganti hari */
    static String dailyId(Context c, Store store) {
        String today = new java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(new java.util.Date());
        List<Skin> all = list(c);
        String id = store.gets("skinDayId", "");
        boolean known = false;
        for (Skin s : all) if (s.id.equals(id)) known = true;
        if (!today.equals(store.gets("skinDayKey", "")) || !known) {
            String prev = id;
            String pick = prev;
            if (all.size() > 1) {
                java.util.Random r = new java.util.Random();
                for (int i = 0; i < 20 && pick.equals(prev); i++) pick = all.get(r.nextInt(all.size())).id;
            } else pick = all.get(0).id;
            store.puts("skinDayKey", today);
            store.puts("skinDayId", pick);
            id = pick;
        }
        return id;
    }

    static String labelOf(Context c, String id) {
        for (Skin s : list(c)) if (s.id.equals(id)) return s.label;
        return "Miru";
    }

    private static String pretty(String d) {
        StringBuilder sb = new StringBuilder();
        for (String w : d.replace('-', ' ').replace('_', ' ').trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return sb.length() == 0 ? d : sb.toString();
    }

    /** folder aset skin Miru yang dipilih (tidak peduli siapa karakter utama) */
    static String miruDir(Context c, Store store) {
        String want = store.gets("charSkin", "");
        if (want.equals("miru_gaun_merah")) { want = "miru_kimono_biru"; store.puts("charSkin", want); }
        if (store.getb("skinDaily", false)) want = dailyId(c, store);
        String dir = "emo";
        for (Skin s : list(c)) if (s.id.equals(want)) dir = s.dir;
        return dir;
    }

    /** menerapkan pilihan skin dari penyimpanan, dan merapikan data lama (Nova, Kiko, Bolt, Pudding) */
    static void apply(Context c, Store store) {
        int kind = store.geti("charKind", 0);
        if (kind >= 1 && kind <= 3) { store.puti("charKind", 0); kind = 0; }
        String nm = store.gets("charName", "Miru");
        if (nm.equals("Nova") || nm.equals("Kiko") || nm.equals("Bolt") || nm.equals("Pudding")) store.puts("charName", "Miru");
        String dir = Persona.nova(store) ? Persona.NOVA_DIR : miruDir(c, store);
        if (!dir.equals(active)) {
            active = dir;
            PngAvatar.reset();
        }
    }
}
