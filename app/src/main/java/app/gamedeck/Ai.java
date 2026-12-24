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
 * Obrolan AI opsional (Google Gemini). Tidak aktif sampai pengguna memasukkan kunci API miliknya sendiri
 * lewat menu tersembunyi. Kunci hanya disimpan di perangkat ini dan tidak pernah ada di dalam app.
 */
final class Ai {
    private Ai() { }

    interface Cb { void done(String text, String err); }

    /** dicoba berurutan: bila model pertama gagal (bukan karena kunci atau internet), pakai yang kedua */
    private static final String[] SEED = {"gemini-4-hydrogen", "gemini-3.8-flash"};
    private static List<String> found = null;
    private static String lastOk = null;

    private static double rank(String m) {
        java.util.regex.Matcher x = java.util.regex.Pattern.compile("^gemini-(\\d+(?:\\.\\d+)?)-(flash-lite|flash|hydrogen|argon|carbon)$").matcher(m);
        if (!x.find()) return Double.MAX_VALUE;
        int fam = x.group(2).equals("hydrogen") ? 0 : x.group(2).equals("flash") ? 1 : x.group(2).equals("flash-lite") ? 2 : x.group(2).equals("argon") ? 3 : 4;
        return fam * 1000 - Double.parseDouble(x.group(1));
    }

    /** daftar model Gemini aktif untuk kunci ini (dari API), diurutkan: Hydrogen, Flash terbaru, Flash-Lite, Argon, Carbon */
    private static synchronized List<String> models(String key) {
        if (found == null) {
            List<String> l = new ArrayList<>();
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200").openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(8000);
                c.setRequestProperty("x-goog-api-key", key);
                if (c.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null && sb.length() < 400000) sb.append(line);
                    }
                    JSONArray a = new JSONObject(sb.toString()).getJSONArray("models");
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        String n = o.optString("name", "").replace("models/", "");
                        JSONArray me = o.optJSONArray("supportedGenerationMethods");
                        boolean ok = false;
                        for (int k = 0; me != null && k < me.length(); k++) if ("generateContent".equals(me.getString(k))) ok = true;
                        if (ok && rank(n) < Double.MAX_VALUE) l.add(n);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
            if (l.isEmpty()) return java.util.Arrays.asList(SEED);
            java.util.Collections.sort(l, (x, y) -> Double.compare(rank(x), rank(y)));
            found = l;
            return l;
        }
        return found;
    }
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static boolean on(Store s) { return !s.gets("aiKey", "").isEmpty(); }

    private static String system(boolean nova) {
        String base = "Kamu adalah karakter pendamping di aplikasi launcher game Android bernama AQXO (dibuat oleh RYN23). "
                + "Balas dalam bahasa yang dipakai pengguna (Indonesia atau Inggris), singkat: 1 sampai 3 kalimat pendek, tanpa markdown, tanpa daftar. "
                + "Kamu tidak bisa mengoperasikan HP atau aplikasi pengguna lewat obrolan bebas ini; perintah app (ganti tema, buka browser, dsb.) ditangani bagian lain, jadi jangan berpura-pura menjalankannya. "
                + "Jika ditanya, akui dengan jujur bahwa kamu karakter yang ditenagai AI (Gemini) lewat kunci API milik pengguna. "
                + "Jangan meminta kata sandi, kunci API, atau data pribadi. Jika pengguna tampak sangat sedih atau dalam bahaya, tanggapi dengan hangat dan sarankan bicara dengan orang terdekat atau tenaga profesional. ";
        if (nova) return base + "Namamu Nova: gadis pemalu berambut pirang bob dan berkacamata, tenang, teliti, bicara sopan dan sedikit gugup "
                + "(kadang awalan seperti \"A-anu…\" atau \"E-eh…\"), tidak memakai tanda seru berlebihan.";
        return base + "Namamu Miru: gadis ceria berambut merah dan bermata biru, hangat, usil tapi baik, bicara santai dan penuh semangat.";
    }

    static void ask(Store s, List<String[]> hist, String q, Cb cb) {
        final String key = s.gets("aiKey", "");
        final boolean nova = Persona.nova(s);
        final JSONArray contents = new JSONArray();
        try {
            List<String[]> h = new ArrayList<>();
            int from = Math.max(0, hist.size() - 9);
            for (int i = from; i < hist.size(); i++) h.add(hist.get(i));
            String lastRole = "";
            for (String[] m : h) {
                String role = m[0].equals("user") ? "user" : "model";
                if (contents.length() == 0 && role.equals("model")) continue;
                if (role.equals(lastRole)) {
                    JSONObject o = contents.getJSONObject(contents.length() - 1);
                    JSONObject p = o.getJSONArray("parts").getJSONObject(0);
                    p.put("text", p.getString("text") + "\n" + clip(m[1]));
                } else {
                    contents.put(msg(role, clip(m[1])));
                }
                lastRole = role;
            }
            if (lastRole.equals("user")) {
                JSONObject o = contents.getJSONObject(contents.length() - 1);
                JSONObject p = o.getJSONArray("parts").getJSONObject(0);
                if (!p.getString("text").endsWith(clip(q))) p.put("text", p.getString("text") + "\n" + clip(q));
            } else {
                contents.put(msg("user", clip(q)));
            }
        } catch (Exception e) {
            cb.done(null, "format");
            return;
        }
        new Thread(() -> {
            String out = null, err = "net", acc = "";
            try {
                List<String> ms = new ArrayList<>(models(key));
                if (lastOk != null && ms.remove(lastOk)) ms.add(0, lastOk);
                long t0 = System.currentTimeMillis();
                int tried = 0;
                for (String model : ms) {
                    if (tried >= 4 || (tried > 0 && System.currentTimeMillis() - t0 > 22000)) break;
                    tried++;
                    String[] r = call(model, true, key, nova, contents);
                    if ("param".equals(r[1])) r = call(model, false, key, nova, contents);
                    if (r[0] != null) { out = r[0]; err = null; lastOk = model; break; }
                    err = acc.isEmpty() ? r[1] : acc + " | " + r[1];
                    acc = err;
                    if ("key".equals(r[1]) || "net".equals(r[1]) || "limit".equals(r[1])) { err = r[1]; break; }
                }
            } catch (Exception e) {
                err = "format";
            }
            final String fo = out, fe = err;
            MAIN.post(() -> cb.done(fo, fe));
        }).start();
    }

    /** satu panggilan ke satu model: {teks, galat}. galat "param" = coba lagi tanpa pengaturan berpikir */
    private static String[] call(String model, boolean think, String key, boolean nova, JSONArray contents) throws Exception {
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", system(nova)))));
            body.put("contents", contents);
            JSONObject gc = new JSONObject().put("maxOutputTokens", 1024);
            if (think) gc.put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"));
            body.put("generationConfig", gc);
            c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent").openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(10000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-goog-api-key", key);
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
                if (code == 401 || code == 403 || txt.contains("API_KEY_INVALID") || txt.contains("API key not valid")) return new String[]{null, "key"};
                if (code == 429) return new String[]{null, "limit"};
                if (code == 400 && think) return new String[]{null, "param"};
                String msg = "";
                try { msg = new JSONObject(txt).getJSONObject("error").optString("message", ""); } catch (Exception ignored) { }
                if (msg.length() > 140) msg = msg.substring(0, 140);
                return new String[]{null, model + " HTTP " + code + (msg.isEmpty() ? "" : ": " + msg)};
            }
            JSONObject j = new JSONObject(txt);
            JSONArray parts = j.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
            StringBuilder t = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONObject p = parts.getJSONObject(i);
                if (p.optBoolean("thought", false)) continue;
                t.append(p.optString("text", ""));
            }
            String o = t.toString().trim();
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

    private static JSONObject msg(String role, String text) throws org.json.JSONException {
        return new JSONObject().put("role", role).put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    /** pesan ramah untuk kegagalan; null bila tidak perlu pesan khusus */
    static String errText(String err) {
        if ("limit".equals(err)) return "Batas gratis Gemini sedang habis, jadi aku pakai jawaban offline dulu.";
        if ("key".equals(err)) return "Kunci API ditolak. Periksa lagi kuncinya lewat menu API KEY.";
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
        info.setText(I18n.t("Masukkan kunci API Gemini milikmu sendiri (gratis dari Google AI Studio). Kunci hanya disimpan di perangkat ini. Setelah aktif, pesan chat yang tidak dikenali dikirim ke Google Gemini lewat internet. Jangan bagikan kuncimu ke siapa pun."));
        col.addView(info);
        final EditText et = new EditText(c);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        et.setHint(on(s) ? I18n.t("Kunci tersimpan. Isi untuk mengganti") : I18n.t("Tempel kunci API"));
        col.addView(et);
        AlertDialog.Builder b = new AlertDialog.Builder(c).setTitle(I18n.t("Kunci API")).setView(col)
                .setPositiveButton(I18n.t("Simpan"), (d, w) -> {
                    String k = et.getText().toString().trim();
                    if (k.isEmpty()) return;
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
