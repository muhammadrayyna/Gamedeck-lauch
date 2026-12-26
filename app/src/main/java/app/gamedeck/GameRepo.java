package app.gamedeck;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Membaca aplikasi terpasang dan memisahkan mana yang dianggap game. */
public class GameRepo {

    public static class Result {
        public List<GameInfo> games = new ArrayList<>();
        public List<GameInfo> others = new ArrayList<>();
    }

    @SuppressWarnings("deprecation")
    public static Result load(Context c, Store s) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);

        Set<String> inc = s.getSet("include");
        Set<String> exc = s.getSet("exclude");
        Set<String> seen = new HashSet<>();
        Result r = new Result();

        for (ResolveInfo ri : list) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName()) || !seen.add(pkg)) continue;
            ApplicationInfo ai = ri.activityInfo.applicationInfo;

            GameInfo g = new GameInfo();
            g.pkg = pkg;
            g.defaultLabel = String.valueOf(ri.loadLabel(pm));
            String custom = s.getName(pkg);
            g.label = custom.isEmpty() ? g.defaultLabel : custom;

            boolean auto = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0
                    || ai.category == ApplicationInfo.CATEGORY_GAME;
            boolean isGame = (auto && !exc.contains(pkg)) || inc.contains(pkg);

            if (isGame) {
                g.icon = ri.loadIcon(pm);
                r.games.add(g);
            } else {
                g.icon = ri.loadIcon(pm);
                r.others.add(g);
            }
        }
        IsoLib.append(c, s, r);
        Collections.sort(r.games, (a, b) -> a.label.compareToIgnoreCase(b.label));
        Collections.sort(r.others, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return r;
    }
}
