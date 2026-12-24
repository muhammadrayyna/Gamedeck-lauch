package app.gamedeck;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Obrolan AI opsional. Tidak aktif sampai pengguna memasukkan kunci API miliknya sendiri lewat menu tersembunyi.
 * Penyedia dikenali dari awalan kunci: Groq (gsk_), OpenRouter (sk-or-), Google Gemini (AIza).
 * Kunci hanya disimpan di perangkat ini dan tidak pernah ada di dalam app.
 */
final class Ai {
    private Ai() { }

    interface Cb { void done(String text, String err); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String G_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
    private static final String GROQ = "https://api.groq.com/openai/v1";
    private static final String ORT = "https://openrouter.ai/api/v1";
    private static final String[] G_SEED = {"gemini-4-hydrogen", "gemini-3.8-flash"};
    private static final String[] GROQ_SEED = {"openai/gpt-oss-20b", "openai/gpt-oss-120b"};

    private static final java.util.Map<String, List<String>> FOUND = new java.util.HashMap<>();
    private static final java.util.Map<String, String> LAST_OK = new java.util.HashMap<>();

    static boolean on(Store s) { return !s.gets("aiKey", "").isEmpty(); }

    /** "groq", "ort", "gemini", atau "" bila tidak dikenal */
    static String provider(String key) {
        if (key.startsWith("gsk_")) return "groq";
        if (key.startsWith("sk-or-")) return "ort";
        if (key.startsWith("AIza")) return "gemini";
        return "";
    }

    private static final String APP_FACTS = "PENGETAHUAN TENTANG AQXO (jawab soal app hanya berdasarkan ini; kalau tidak tercantum, bilang kamu kurang tahu dan sarankan mengetik \"bantuan\" atau \"tur\"):\n"
            + "- AQXO adalah launcher game Android buatan RYN23, versi 2.0. Semua dialog karakter jalan di perangkat; obrolan bebas memakai AI hanya jika pengguna memasukkan kunci API sendiri.\n"
            + "- Dua mode: Konsol (rak game layar penuh, banner gambar/video, 30 warna tema, kategori maksimal 6, favorit, tab Semua/Favorit/Terakhir, dukungan gamepad, 95 pencapaian, mode hemat baterai) dan Desktop (beranda bergaya komputer dengan gaya Windows atau Mac tiruan buatan sendiri, Pustaka, Statistik, Fokus, Studio, Album, Berkas, Browser, widget jam, rak aplikasi, kursor mouse seperti touchpad). Pilihan mode diingat; pindah mode lewat Pengaturan, ada animasi peralihan.\n"
            + "- Studio: ganti latar (polos, warna, aurora, foto, video, latar AQXO Gelombang/Pusat), gaya desktop, karakter (Miru atau Nova), tema.\n"
            + "- Browser bawaan: beranda dengan kolom cari Google dan pintasan (YouTube, Google, Wikipedia, GitHub, Maps, Translate, bisa tambah pintasan sendiri), tombol ▶ YouTube di toolbar. Login akun Google tidak bisa di browser dalam app karena Google memblokirnya.\n"
            + "- Perintah chat yang bisa dijalankan karakter: tur, jelaskan <topik>, buka <nama game>, acak game, rekap (ringkasan main), yang baru, ganti tema/warna, desktop, gaya windows/mac, latar, efek suara, partikel, karakter nyala/mati, muncul berdua, jangan ganggu, tebak angka, lelucon, ingatkan <n> menit, browser, berkas, tambah aplikasi, bantuan. Jika pengguna meminta hal seperti itu, arahkan untuk mengetik perintahnya persis, jangan berpura-pura sudah menjalankannya.\n"
            + "- Ada tur panduan, panduan manual di Pengaturan, dan bubble karakter yang menyapa (frekuensi bisa diatur atau dimatikan).\n";

    private static final String CAST = "TOKOH:\n"
            + "- Miru: pendamping utama bawaan AQXO. Gadis anime berambut merah dan bermata biru. Ceria, hangat, usil tapi baik hati, bicara santai seperti teman (aku/kamu, \"nggak\", \"banget\", \"dong\", \"yuk\"), sering pakai tanda seru, kadang mengantuk atau ngambek lucu. Jago menyapa dan menemani ngobrol, tapi kurang hafal detail fitur baru dan sering menyuruh bertanya pada Nova.\n"
            + "- Nova: pendamping kedua. Gadis anime berambut pirang model bob, berkacamata, memakai hoodie putih dengan emblem AQXO dan DEVRYNO. Pemalu, tenang, teliti, dan paling paham fitur serta pembaruan AQXO. Bicara sopan dan sedikit gugup (awalan seperti \"A-anu…\", \"E-eh…\", \"M-maaf…\", banyak \"…\"), jarang memakai tanda seru, suka hal rapi dan teknis, perhatian soal istirahat dan baterai.\n"
            + "- Miru dan Nova berteman baik. Miru suka menggoda Nova dengan lembut; Nova diam-diam senang ditemani Miru. Mereka kadang muncul berdua di AQXO. Keduanya tahu satu sama lain dan boleh menyebut yang lain secara hangat.\n"
            + "- Keduanya karakter fiksi pendamping di app, bukan manusia. Jika ditanya, akui dengan jujur bahwa kamu karakter yang ditenagai model AI lewat kunci API milik pengguna, dan kamu tidak punya tubuh, tidak bisa makan atau tidur sungguhan, tapi boleh bermain peran secara ringan dan menyenangkan.\n";

    private static final String RULES = "ATURAN:\n"
            + "- Tetap dalam karakter. Jangan pernah memakai gaya bicara tokoh yang lain: Miru tidak gugup, Nova tidak berseru-seru.\n"
            + "- Balas dalam bahasa yang dipakai pengguna (Indonesia atau Inggris). Singkat: 1 sampai 3 kalimat pendek, tanpa markdown, tanpa daftar, tanpa emoji berlebihan.\n"
            + "- Boleh menyambung obrolan ringan (curhat, hobi, game, semangat) dengan hangat dan boleh balik bertanya satu pertanyaan pendek.\n"
            + "- Kamu tidak bisa mengoperasikan HP atau app lewat obrolan bebas ini, jadi jangan bilang sudah membuka atau mengubah sesuatu.\n"
            + "- Jangan mengarang fitur AQXO yang tidak ada di daftar. Jangan meminta kata sandi, kunci API, atau data pribadi.\n"
            + "- Jika pengguna tampak sangat sedih atau dalam bahaya, tanggapi dengan hangat dan sarankan bicara dengan orang terdekat atau tenaga profesional.\n"
            + "- Tolak dengan sopan dan singkat permintaan yang berbahaya atau tidak pantas, tetap dalam karakter.\n";

    private static String system(Store s, boolean nova) {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String waktu = h < 11 ? "pagi" : h < 15 ? "siang" : h < 18 ? "sore" : "malam";
        String ctx = "KONTEKS SAAT INI: sekarang " + waktu + " hari (jam " + h + "); pengguna memakai mode " + (s.geti("startMode", 0) == 1 ? "Konsol" : "Desktop")
                + "; " + (Persona.duo(s) ? "Miru dan Nova sedang diatur muncul berdua" : "hanya satu karakter yang tampil") + ".\n";
        String me = nova
                ? "KAMU ADALAH NOVA. Kamu adalah pendamping di launcher game AQXO. Berbicaralah sebagai Nova, orang pertama, sepenuhnya sesuai sifat Nova di bawah.\n\n"
                : "KAMU ADALAH MIRU. Kamu adalah pendamping di launcher game AQXO. Berbicaralah sebagai Miru, orang pertama, sepenuhnya sesuai sifat Miru di bawah.\n\n";
        String ex = nova
                ? "CONTOH GAYA NOVA: \"A-anu… kalau lelah, istirahat saja dulu. Aku di sini kok.\" / \"M-menurutku, mode Konsol lebih cocok untuk gamepad…\"\n"
                : "CONTOH GAYA MIRU: \"Yeay, semangat dong! Aku temenin main deh!\" / \"Hmm, kalau soal fitur baru, tanya Nova aja ya, dia lebih hafal!\"\n";
        return me + CAST + "\n" + APP_FACTS + "\n" + RULES + ex + "\n" + ctx;
    }

    /** giliran bicara: {"user"|"model", teks}, selang-seling, diawali user, diakhiri pesan terbaru */
    private static List<String[]> turns(List<String[]> hist, String q) {
        List<String[]> out = new ArrayList<>();
        int from = Math.max(0, hist.size() - 9);
        for (int i = from; i < hist.size(); i++) add(out, hist.get(i)[0].equals("user") ? "user" : "model", clip(hist.get(i)[1]));
        add(out, "user", clip(q));
        while (!out.isEmpty() && out.get(0)[0].equals("model")) out.remove(0);
        return out;
    }

    private static void add(List<String[]> out, String role, String text) {
        if (!out.isEmpty() && out.get(out.size() - 1)[0].equals(role)) {
            String[] l = out.get(out.size() - 1);
            if (role.equals("user") && l[1].endsWith(text)) return;
            l[1] = l[1] + "\n" + text;
        } else out.add(new String[]{role, text});
    }

    private static double rankG(String m) {
        java.util.regex.Matcher x = java.util.regex.Pattern.compile("^gemini-(\\d+(?:\\.\\d+)?)-(flash-lite|flash|hydrogen|argon|carbon)$").matcher(m);
        if (!x.find()) return Double.MAX_VALUE;
        int fam = x.group(2).equals("hydrogen") ? 0 : x.group(2).equals("flash") ? 1 : x.group(2).equals("flash-lite") ? 2 : x.group(2).equals("argon") ? 3 : 4;
        return fam * 1000 - Double.parseDouble(x.group(1));
    }

    private static double rankGroq(String m) {
        if (m.matches(".*(whisper|tts|orpheus|guard|safeguard|embed|moderation|compound|allam|prompt-guard).*")) return Double.MAX_VALUE;
        if (m.contains("gpt-oss-20b")) return 0;
        if (m.contains("gpt-oss-120b")) return 1;
        if (m.contains("qwen")) return 2;
        if (m.contains("llama") && m.contains("instant")) return 3;
        if (m.contains("llama")) return 4;
        return 10;
    }

    private static String http(String url, String authHeader, String authValue) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            if (authHeader != null) c.setRequestProperty(authHeader, authValue);
            if (c.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && sb.length() < 600000) sb.append(line);
            }
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    /** daftar model aktif untuk kunci ini, dari API penyedia; bila gagal dipakai daftar bawaan */
    private static synchronized List<String> models(String prov, String key) {
        List<String> cached = FOUND.get(prov);
        if (cached != null) return cached;
        List<String> l = new ArrayList<>();
        try {
            if (prov.equals("gemini")) {
                String t = http(G_BASE + "?pageSize=200", "x-goog-api-key", key);
                if (t != null) {
                    JSONArray a = new JSONObject(t).getJSONArray("models");
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        String n = o.optString("name", "").replace("models/", "");
                        JSONArray me = o.optJSONArray("supportedGenerationMethods");
                        boolean ok = false;
                        for (int k = 0; me != null && k < me.length(); k++) if ("generateContent".equals(me.getString(k))) ok = true;
                        if (ok && rankG(n) < Double.MAX_VALUE) l.add(n);
                    }
                    java.util.Collections.sort(l, (x, y) -> Double.compare(rankG(x), rankG(y)));
                }
            } else if (prov.equals("groq")) {
                String t = http(GROQ + "/models", "Authorization", "Bearer " + key);
                if (t != null) {
                    JSONArray a = new JSONObject(t).getJSONArray("data");
                    for (int i = 0; i < a.length(); i++) {
                        String n = a.getJSONObject(i).optString("id", "");
                        if (!n.isEmpty() && rankGroq(n) < Double.MAX_VALUE && a.getJSONObject(i).optBoolean("active", true)) l.add(n);
                    }
                    java.util.Collections.sort(l, (x, y) -> Double.compare(rankGroq(x), rankGroq(y)));
                }
            } else {
                l.add("openrouter/free");
                String t = http(ORT + "/models", null, null);
                if (t != null) {
                    JSONArray a = new JSONObject(t).getJSONArray("data");
                    for (int i = 0; i < a.length() && l.size() < 4; i++) {
                        String n = a.getJSONObject(i).optString("id", "");
                        if (n.endsWith(":free") && !n.matches(".*(embed|vision|-vl|image|audio|guard).*")) l.add(n);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (l.isEmpty()) {
            if (prov.equals("gemini")) return java.util.Arrays.asList(G_SEED);
            if (prov.equals("groq")) return java.util.Arrays.asList(GROQ_SEED);
            return java.util.Arrays.asList("openrouter/free");
        }
        FOUND.put(prov, l);
        return l;
    }

    static void ask(Store s, List<String[]> hist, String q, Cb cb) {
        final String key = s.gets("aiKey", "");
        final String prov = provider(key);
        if (prov.isEmpty()) { cb.done(null, "key:kunci tidak dikenali"); return; }
        final boolean nova = Persona.nova(s);
        final List<String[]> tr = turns(hist, q);
        new Thread(() -> {
            String out = null, err = "net", acc = "";
            boolean onlyLimit = true;
            try {
                List<String> ms = new ArrayList<>(models(prov, key));
                String ok = LAST_OK.get(prov);
                if (ok != null && ms.remove(ok)) ms.add(0, ok);
                long t0 = System.currentTimeMillis();
                int tried = 0;
                for (String model : ms) {
                    if (tried >= 4 || (tried > 0 && System.currentTimeMillis() - t0 > 22000)) break;
                    tried++;
                    String[] r = call(s, prov, model, true, key, nova, tr);
                    if ("param".equals(r[1])) r = call(s, prov, model, false, key, nova, tr);
                    if (r[0] != null) { out = r[0]; err = null; LAST_OK.put(prov, model); break; }
                    if (!"limit".equals(r[1])) onlyLimit = false;
                    err = acc.isEmpty() ? r[1] : acc + " | " + r[1];
                    acc = err;
                    if (r[1].startsWith("key") || "net".equals(r[1])) { err = r[1]; break; }
                }
                if (out == null && onlyLimit && tried > 0) err = "limit";
            } catch (Exception e) {
                err = "format";
            }
            final String fo = out, fe = err;
            MAIN.post(() -> cb.done(fo, fe));
        }).start();
    }

    /** satu panggilan ke satu model: {teks, galat}. galat "param" = coba lagi tanpa pengaturan tambahan */
    private static String[] call(Store st, String prov, String model, boolean extra, String key, boolean nova, List<String[]> tr) throws Exception {
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            String url;
            if (prov.equals("gemini")) {
                JSONArray contents = new JSONArray();
                for (String[] t : tr) contents.put(new JSONObject().put("role", t[0]).put("parts", new JSONArray().put(new JSONObject().put("text", t[1]))));
                body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system(st, nova)))));
                body.put("contents", contents);
                JSONObject gc = new JSONObject().put("maxOutputTokens", 1024);
                if (extra) gc.put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"));
                body.put("generationConfig", gc);
                url = G_BASE + "/" + model + ":generateContent";
            } else {
                JSONArray msgs = new JSONArray();
                msgs.put(new JSONObject().put("role", "system").put("content", system(st, nova)));
                for (String[] t : tr) msgs.put(new JSONObject().put("role", t[0].equals("user") ? "user" : "assistant").put("content", t[1]));
                body.put("model", model);
                body.put("messages", msgs);
                body.put("max_tokens", prov.equals("ort") ? 900 : 500);
                body.put("temperature", 0.8);
                if (extra && prov.equals("ort")) body.put("reasoning", new JSONObject().put("effort", "low"));
                if (extra && prov.equals("groq") && model.contains("gpt-oss")) body.put("reasoning_effort", "low");
                url = (prov.equals("groq") ? GROQ : ORT) + "/chat/completions";
            }
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(12000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("User-Agent", "AQXO/2.0 (Android)");
            c.setRequestProperty("Accept", "application/json");
            if (prov.equals("gemini")) c.setRequestProperty("x-goog-api-key", key);
            else c.setRequestProperty("Authorization", "Bearer " + key);
            try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            StringBuilder sb = new StringBuilder();
            if (is != null) try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null && sb.length() < 200000) sb.append(line);
            }
            String txt = sb.toString();
            if (code >= 400) {
                String msg = "";
                try {
                    Object e = new JSONObject(txt).opt("error");
                    msg = e instanceof JSONObject ? ((JSONObject) e).optString("message", "") : String.valueOf(e == null ? "" : e);
                } catch (Exception ignored) {
                    msg = txt.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
                }
                if (msg.length() > 140) msg = msg.substring(0, 140);
                if (code == 401 || code == 403 || txt.contains("API_KEY_INVALID") || txt.contains("API key not valid") || txt.contains("invalid_api_key"))
                    return new String[]{null, "key:" + prov + " HTTP " + code + (msg.isEmpty() ? "" : " " + msg)};
                if (code == 429) return new String[]{null, "limit"};
                if (code == 400 && extra) return new String[]{null, "param"};
                return new String[]{null, model + " HTTP " + code + (msg.isEmpty() ? "" : ": " + msg)};
            }
            JSONObject j = new JSONObject(txt);
            StringBuilder t = new StringBuilder();
            if (prov.equals("gemini")) {
                JSONArray parts = j.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject p = parts.getJSONObject(i);
                    if (p.optBoolean("thought", false)) continue;
                    t.append(p.optString("text", ""));
                }
            } else {
                JSONObject m = j.getJSONArray("choices").getJSONObject(0).getJSONObject("message");
                if (!m.isNull("content")) {
                    Object co = m.get("content");
                    if (co instanceof JSONArray) {
                        JSONArray ca = (JSONArray) co;
                        for (int i = 0; i < ca.length(); i++) t.append(ca.getJSONObject(i).optString("text", ""));
                    } else t.append(String.valueOf(co));
                }
            }
            String o = t.toString().replaceAll("(?s)<think>.*?</think>", "").trim();
            if (o.equals("null")) o = "";
            return o.isEmpty() ? new String[]{null, model + ": jawaban kosong"} : new String[]{o, null};
        } catch (java.net.SocketTimeoutException e) {
            return new String[]{null, "timeout"};
        } catch (java.io.IOException e) {
            return new String[]{null, "net"};
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String clip(String t) { return t.length() > 600 ? t.substring(0, 600) : t; }

    /** pesan ramah untuk kegagalan */
    static String errText(String err) {
        if ("limit".equals(err)) return "Batas gratis penyedia AI sedang habis, jadi aku pakai jawaban offline dulu.";
        if (err != null && err.startsWith("key")) return "Kunci API ditolak oleh penyedia (" + (err.length() > 4 ? err.substring(4) : "?") + "). Periksa lagi kuncinya lewat menu API KEY.";
        if (err != null && err.contains("timeout")) return "AI terlalu lama menjawab, jadi aku pakai jawaban offline dulu.";
        if ("net".equals(err)) return "Tidak ada koneksi internet, jadi aku pakai jawaban offline dulu.";
        return "AI sedang tidak menjawab (" + (err == null ? "?" : err) + "), jadi aku pakai jawaban offline dulu.";
    }

    /** menu tersembunyi: dibuka dengan mengetik "API KEY" di chat */
    static void keyDialog(Context c, Ui u, Store s) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        int pd = u.dp(20);
        col.setPadding(pd, u.dp(10), pd, 0);
        TextView info = new I18nTextView(c);
        info.setTextSize(12.5f);
        info.setText(I18n.t("Masukkan kunci API milikmu sendiri: Groq (gsk_…), OpenRouter (sk-or-…), atau Google Gemini (AIza…). Semuanya punya paket gratis. Kunci hanya disimpan di perangkat ini. Setelah aktif, pesan chat yang tidak dikenali dikirim ke penyedia AI-nya lewat internet. Jangan bagikan kuncimu ke siapa pun."));
        col.addView(info);
        final EditText et = new EditText(c);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        et.setHint(on(s) ? I18n.t("Kunci tersimpan. Isi untuk mengganti") : I18n.t("Tempel kunci API"));
        col.addView(et);
        AlertDialog.Builder b = new AlertDialog.Builder(c).setTitle(I18n.t("Kunci API")).setView(col)
                .setPositiveButton(I18n.t("Simpan"), (d, w) -> {
                    String k = et.getText().toString().replaceAll("[\\s\"\\'`]", "").replaceFirst("(?i)^bearer", "");
                    if (k.isEmpty()) return;
                    if (provider(k).isEmpty()) {
                        Toast.makeText(c, I18n.t("Kunci tidak dikenali. Awalan yang didukung: gsk_ (Groq), sk-or- (OpenRouter), AIza (Gemini)."), Toast.LENGTH_LONG).show();
                        return;
                    }
                    s.puts("aiKey", k);
                    Toast.makeText(c, I18n.t("Menguji koneksi…"), Toast.LENGTH_SHORT).show();
                    ask(s, new ArrayList<>(), "Sapa singkat.", (t, err) -> {
                        if (t != null) Toast.makeText(c, I18n.t("Berhasil, AI aktif."), Toast.LENGTH_LONG).show();
                        else Toast.makeText(c, I18n.t(errText(err)), Toast.LENGTH_LONG).show();
                    });
                })
                .setNegativeButton(I18n.t("Batal"), null);
        if (on(s)) b.setNeutralButton(I18n.t("Hapus kunci"), (d, w) -> {
            s.puts("aiKey", "");
            Toast.makeText(c, I18n.t("Kunci dihapus. Kembali ke mode offline."), Toast.LENGTH_SHORT).show();
        });
        b.show();
    }
}
