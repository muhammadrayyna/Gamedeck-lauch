package app.gamedeck;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.util.HashMap;
import java.util.Map;

/** Efek suara UI singkat lewat SoundPool. */
public class Sfx {
    private SoundPool pool;
    private final Map<String, Integer> ids = new HashMap<>();
    private final Store store;
    private static Sfx last;

    /** dipakai layar game mini yang tidak memegang Sfx sendiri */
    static void playLast(String name) { if (last != null) last.play(name); }

    public Sfx(Context c, Store store) {
        this.store = store;
        last = this;
        try {
            pool = new SoundPool.Builder()
                    .setMaxStreams(3)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .build();
            for (String n : new String[]{"tick", "ok", "boot", "mg_count", "mg_go", "mg_ok", "mg_bad", "mg_star", "mg_win", "mg_lose"}) {
                try {
                    AssetFileDescriptor fd = c.getAssets().openFd("sfx/" + n + ".wav");
                    ids.put(n, pool.load(fd, 1));
                    fd.close();
                } catch (Exception ignored) {
                }
            }
        } catch (Exception e) {
            pool = null;
        }
    }

    public void play(String name) {
        if (pool == null || !store.sound()) return;
        Integer id = ids.get(name);
        if (id != null) pool.play(id, 0.45f, 0.45f, 1, 0, 1f);
    }

    public void release() {
        if (last == this) last = null;
        if (pool != null) pool.release();
        pool = null;
    }
}
