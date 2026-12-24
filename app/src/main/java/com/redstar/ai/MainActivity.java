package com.redstar.ai;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WebView w = Bridge.makeWeb(this);
        w.addJavascriptInterface(new Bridge(this, w), "Android");
        w.loadUrl("file:///android_asset/index.html");
        setContentView(w);
    }
}
