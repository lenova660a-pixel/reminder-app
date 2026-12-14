package app.reminder;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView wv;
    private final android.os.Handler hh = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable chk = new Runnable() {
        @Override
        public void run() {
            if (!Store.due(MainActivity.this).isEmpty()) {
                AlarmService.ensure(MainActivity.this);
                try { startActivity(new Intent(MainActivity.this, AlarmActivity.class)); } catch (Exception e) { }
            }
            hh.postDelayed(this, 2000);
        }
    };

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        wv = new WebView(this);
        setContentView(wv);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        wv.setWebViewClient(new WebViewClient());
        wv.setWebChromeClient(new WebChromeClient());
        wv.addJavascriptInterface(new Bridge(), "Android");
        wv.loadUrl("file:///android_asset/index.html");
        askPermissions();
    }

    class Bridge {
        @JavascriptInterface
        public String getTasks() { return Store.get(MainActivity.this); }

        @JavascriptInterface
        public void sync(String json) {
            Store.put(MainActivity.this, json);
            Scheduler.reschedule(MainActivity.this);
        }

        @JavascriptInterface
        public void setLang(String l) { Store.setLang(MainActivity.this, l); }

        @JavascriptInterface
        public void listen(final String lang) {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
                    startActivityForResult(i, 1);
                } catch (Exception e) {
                    wv.evaluateJavascript("try{window.onNativeSpeechErr&&onNativeSpeechErr()}catch(e){}", null);
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (req == 1 && res == RESULT_OK && d != null) {
            ArrayList<String> r = d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                wv.evaluateJavascript("window.onNativeSpeech(" + JSONObject.quote(r.get(0)) + ")", null);
            }
        }
    }

    private void askPermissions() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        if (!Settings.canDrawOverlays(this)) {
            final boolean uk = Locale.getDefault().getLanguage().equals("uk");
            new AlertDialog.Builder(this)
                    .setMessage(uk
                            ? "Щоб вікно нагадування з'являлося поверх інших програм, увімкни «Поверх інших вікон» для Напоминалка."
                            : "Чтобы окно напоминания появлялось поверх других приложений, включи «Поверх других окон» для Напоминалки.")
                    .setPositiveButton(uk ? "Відкрити налаштування" : "Открыть настройки", (dlg, w) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) { }
                    })
                    .setNegativeButton(uk ? "Пізніше" : "Позже", null)
                    .show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (wv != null) wv.evaluateJavascript("try{window.onAppResume&&onAppResume()}catch(e){}", null);
        hh.removeCallbacks(chk);
        hh.post(chk);
        askFullScreen();
    }

    private boolean askedFs = false;

    private void askFullScreen() {
        if (askedFs || Build.VERSION.SDK_INT < 34 || !Settings.canDrawOverlays(this)) return;
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm.canUseFullScreenIntent()) return;
        askedFs = true;
        final boolean uk = Locale.getDefault().getLanguage().equals("uk");
        new AlertDialog.Builder(this)
                .setMessage(uk
                        ? "Щоб нагадування показувалося на заблокованому екрані, дозволь «Повноекранні сповіщення» для Напоминалка."
                        : "Чтобы напоминание показывалось на заблокированном экране, разреши «Полноэкранные уведомления» для Напоминалки.")
                .setPositiveButton(uk ? "Відкрити налаштування" : "Открыть настройки", (dlg, w) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) { }
                })
                .setNegativeButton(uk ? "Пізніше" : "Позже", null)
                .show();
    }

    @Override
    protected void onPause() {
        hh.removeCallbacks(chk);
        super.onPause();
    }

    @Override
    public void onBackPressed() { moveTaskToBack(true); }
}
