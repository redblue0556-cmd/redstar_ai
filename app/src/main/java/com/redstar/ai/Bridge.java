package com.redstar.ai;

import android.content.*;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Jembatan antara UI (HTML) dan Android: kunci API, chat, baca layar. */
class Bridge {
    final Context c; final WebView web;
    Bridge(Context c, WebView web) { this.c = c; this.web = web; }

    static WebView makeWeb(Context c) {
        WebView w = new WebView(c);
        w.getSettings().setJavaScriptEnabled(true);
        w.setBackgroundColor(0);
        return w;
    }
    SharedPreferences prefs() { return c.getSharedPreferences("rs", 0); }
    void js(String fn, String arg) {
        web.post(new Runnable() { public void run() { web.evaluateJavascript(fn + "(" + JSONObject.quote(arg) + ")", null); } });
    }

    @JavascriptInterface public void save(String key, String model) {
        SharedPreferences.Editor e = prefs().edit();
        if (!key.trim().isEmpty()) e.putString("enrai_key", key.trim());
        if (!model.trim().isEmpty()) e.putString("enrai_model", model.trim());
        e.apply();
    }
    @JavascriptInterface public void ask(final String history) {
        new Thread(new Runnable() { public void run() {
            try { js("reply", call(new JSONArray(history))); }
            catch (Exception e) { js("reply", "Gagal: " + e.getMessage()); }
        }}).start();
    }
    @JavascriptInterface public void scan() {
        final FloatService s = FloatService.self;
        if (s == null) js("reply", "Aktifkan dulu layanan RedStar AI di menu Aksesibilitas.");
        else web.post(new Runnable() { public void run() { s.scan(Bridge.this); } });
    }
    @JavascriptInterface public void clearKey() {
        prefs().edit().remove("enrai_key").apply();
    }
    @JavascriptInterface public void access() {
        c.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    @JavascriptInterface public void window(final String cmd, final float x, final float y) {
        final FloatService s = FloatService.self;
        if (s != null) web.post(new Runnable() { public void run() { s.window(cmd, x, y); } });
    }

    String call(JSONArray messages) throws Exception {
        String key = prefs().getString("enrai_key", "");
        if (key.isEmpty()) throw new Exception("Isi API key di Pengaturan.");
        JSONArray conversation = new JSONArray();
        conversation.put(new JSONObject()
                .put("role", "system")
                .put("content", "Kamu adalah RedStar AI, asisten AI yang ramah, jujur, dan membantu. "
                        + "Jika pengguna bertanya siapa yang membuatmu, siapa pembuatmu, atau siapa penciptamu, "
                        + "jawab dengan jelas: \"redblue0556 yang membuat saya.\" "
                        + "Jangan mengaku dibuat oleh orang lain. Jangan mengarang kemampuan atau hasil."));
        for (int i = 0; i < messages.length(); i++) conversation.put(messages.get(i));
        JSONObject body = new JSONObject().put("model", prefs().getString("enrai_model", "GLM 5.2")).put("messages", conversation).put("max_tokens", 4096);
        HttpURLConnection h = (HttpURLConnection) new URL("https://enrai.web.id/v1/chat/completions").openConnection();
        h.setConnectTimeout(20000); h.setReadTimeout(120000); h.setDoOutput(true);
        h.setRequestProperty("Authorization", "Bearer " + key);
        h.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        int code = h.getResponseCode();
        InputStream in = code < 300 ? h.getInputStream() : h.getErrorStream();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        if (in != null) try (InputStream src = in) { byte[] chunk = new byte[8192]; for (int n; (n = src.read(chunk)) > 0; ) buf.write(chunk, 0, n); }
        String text = buf.toString("UTF-8");
        if (code >= 300) throw new Exception("HTTP " + code + " " + text);
        return new JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
    }
}
