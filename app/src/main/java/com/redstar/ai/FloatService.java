package com.redstar.ai;

import android.accessibilityservice.AccessibilityService;
import android.graphics.*;
import android.util.Base64;
import android.view.*;
import android.view.accessibility.*;
import android.webkit.WebView;
import org.json.*;
import java.io.ByteArrayOutputStream;

public class FloatService extends AccessibilityService {
    static FloatService self;
    private WebView web;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private boolean busy;

    @Override protected void onServiceConnected() {
        self = this;
        wm = getSystemService(WindowManager.class);
        show();
    }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    void show() {
        if (web != null) return;
        web = Bridge.makeWeb(this);
        web.addJavascriptInterface(new Bridge(this, web), "Android");
        web.loadUrl("file:///android_asset/index.html#float");
        lp = new WindowManager.LayoutParams(dp(320), dp(440),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START; lp.x = dp(20); lp.y = dp(100);
        wm.addView(web, lp);
    }
    void window(String cmd, float x, float y) {
        if (cmd.equals("show")) { show(); return; }
        if (web == null) return;
        if (cmd.equals("close")) { hide(); return; }
        if (cmd.equals("move")) { lp.x += dp(x); lp.y += dp(y); }
        if (cmd.equals("mini")) { lp.width = dp(64); lp.height = dp(64); lp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; }
        if (cmd.equals("full")) { lp.width = dp(320); lp.height = dp(440); lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; }
        wm.updateViewLayout(web, lp);
    }
    private void hide() {
        if (web != null) { wm.removeView(web); web.destroy(); web = null; }
    }

    void scan(final Bridge b) {
        if (busy) return;
        busy = true;
        if (web != null) web.setVisibility(View.INVISIBLE);
        new android.os.Handler(getMainLooper()).postDelayed(new Runnable() { public void run() {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    Bitmap hw = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                    final Bitmap soft = hw.copy(Bitmap.Config.ARGB_8888, false);
                    r.getHardwareBuffer().close();
                    restore();
                    new Thread(new Runnable() { public void run() { solve(b, soft); } }).start();
                }
                @Override public void onFailure(int code) {
                    restore(); busy = false;
                    b.js("reply", "Layar tidak bisa dibaca (kode " + code + ").");
                }
            }); }}, 250);
    }
    private void restore() { if (web != null) web.setVisibility(View.VISIBLE); }

    private void solve(final Bridge b, Bitmap bmp) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out);
            String url = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            String prompt = "Bantu saya memahami isi layar ini. Jika ada pertanyaan, jelaskan cara berpikir dan berikan petunjuk atau pembahasan yang membantu saya belajar. "
                    + "Jangan memilih atau mengetuk jawaban secara otomatis. Jika teks tidak terbaca atau konteksnya tidak cukup, katakan dengan jelas.";
            JSONArray parts = new JSONArray()
                    .put(new JSONObject().put("type", "text").put("text", prompt))
                    .put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject().put("url", url)));
            final String answer = b.call(new JSONArray().put(new JSONObject().put("role", "user").put("content", parts)));
            b.web.post(new Runnable() { public void run() {
                busy = false;
                b.js("reply", answer);
            }});
        } catch (Exception e) {
            busy = false;
            b.js("reply", "Gagal: " + e.getMessage());
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    @Override public boolean onUnbind(android.content.Intent i) { hide(); self = null; return false; }
}
