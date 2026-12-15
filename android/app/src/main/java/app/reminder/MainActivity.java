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
        public String diag() {
            android.content.Context c = MainActivity.this;
            boolean uk = Store.lang(c).equals("uk");
            android.content.SharedPreferences sp = Store.sp(c);
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            boolean notif = nm.areNotificationsEnabled();
            boolean overlay = Settings.canDrawOverlays(c);
            boolean fs = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent();
            boolean exact = Build.VERSION.SDK_INT < 31
                    || ((android.app.AlarmManager) getSystemService(ALARM_SERVICE)).canScheduleExactAlarms();
            boolean bat = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName());
            long lf = sp.getLong("lastFire", 0);
            String err = sp.getString("lastErr", "");
            String yes = uk ? "так" : "да", no = uk ? "ні" : "нет";
            StringBuilder b = new StringBuilder();
            b.append(uk ? "Будильників: " : "Будильников: ").append(sp.getStringSet("codes", new java.util.HashSet<String>()).size());
            b.append(uk ? "\nСповіщення: " : "\nУведомления: ").append(notif ? yes : no);
            b.append(uk ? "\nПоверх вікон: " : "\nПоверх окон: ").append(overlay ? yes : no);
            b.append(uk ? "\nПовний екран: " : "\nПолный экран: ").append(fs ? yes : no);
            b.append(uk ? "\nТочні будильники: " : "\nТочные будильники: ").append(exact ? yes : no);
            b.append(uk ? "\nБатарея без обмежень: " : "\nБатарея без ограничений: ").append(bat ? yes : no);
            b.append(uk ? "\nОстанній сигнал: " : "\nПоследний сигнал: ");
            b.append(lf == 0 ? (uk ? "ще не було" : "ещё не было")
                    : new java.text.SimpleDateFormat("d MMM, HH:mm:ss", new Locale(uk ? "uk" : "ru")).format(new java.util.Date(lf)));
            if (!err.isEmpty()) b.append(uk ? "\nПомилка: " : "\nОшибка: ").append(err);
            return b.toString();
        }

        @JavascriptInterface
        public void pickSound() {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.setType("audio/*");
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i, 3);
                } catch (Exception e) {
                    wv.evaluateJavascript("try{window.onNativeSoundErr&&onNativeSoundErr()}catch(e){}", null);
                }
            });
        }

        @JavascriptInterface
        public void resetSound() {
            Store.soundFile(MainActivity.this).delete();
            Store.sp(MainActivity.this).edit().remove("soundName").apply();
        }

        @JavascriptInterface
        public String getSoundName() { return Store.soundName(MainActivity.this); }

        @JavascriptInterface
        public void openBattery() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception e2) { }
                }
            });
        }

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
        if (req == 3 && res == RESULT_OK && d != null && d.getData() != null) {
            saveSound(d.getData());
            return;
        }
        if (req == 1 && res == RESULT_OK && d != null) {
            ArrayList<String> r = d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                wv.evaluateJavascript("window.onNativeSpeech(" + JSONObject.quote(r.get(0)) + ")", null);
            }
        }
    }

    private android.media.MediaPlayer pv;

    private void preview() {
        try {
            if (pv != null) { try { pv.release(); } catch (Exception e) { } }
            pv = new android.media.MediaPlayer();
            pv.setDataSource(Store.soundFile(this).getPath());
            pv.prepare();
            pv.start();
            hh.postDelayed(() -> {
                try { pv.stop(); pv.release(); } catch (Exception e) { }
                pv = null;
            }, 4000);
        } catch (Exception e) { }
    }

    private void saveSound(Uri u) {
        String name = "";
        try (android.database.Cursor cu = getContentResolver().query(u, null, null, null, null)) {
            if (cu != null && cu.moveToFirst()) {
                int ix = cu.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (ix >= 0) name = cu.getString(ix);
            }
        } catch (Exception e) { }
        try (java.io.InputStream in = getContentResolver().openInputStream(u);
             java.io.OutputStream out = new java.io.FileOutputStream(Store.soundFile(this))) {
            byte[] bf = new byte[8192];
            int r;
            while ((r = in.read(bf)) > 0) out.write(bf, 0, r);
            Store.sp(this).edit().putString("soundName", name == null || name.isEmpty() ? "audio" : name).apply();
            preview();
            wv.evaluateJavascript("try{window.onNativeSound&&onNativeSound()}catch(e){}", null);
        } catch (Exception e) {
            Store.soundFile(this).delete();
            Store.sp(this).edit().remove("soundName").putString("lastErr", "sound: " + e.getClass().getSimpleName()).apply();
            wv.evaluateJavascript("try{window.onNativeSoundErr&&onNativeSoundErr()}catch(e){}", null);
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
