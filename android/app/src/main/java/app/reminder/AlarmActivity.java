package app.reminder;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AlarmActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    private boolean active = false;
    private int round = 0, n = 0;
    private TextView kick, txt, when;
    private Button ok;
    private String curId = null;
    private boolean uk = false;

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView tv(int size, boolean bold) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 0, 0, dp(12));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        uk = Store.lang(this).equals("uk");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#E5391A"));
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        kick = tv(16, false);
        txt = tv(34, true);
        when = tv(16, false);
        ok = new Button(this);
        ok.setAllCaps(false);
        ok.setTextSize(24);
        ok.setTypeface(Typeface.DEFAULT_BOLD);
        ok.setTextColor(Color.parseColor("#14141F"));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(38));
        ok.setBackground(g);
        ok.setText(uk ? "Виконано" : "Выполнил");
        kick.setText(uk ? "Нагадування" : "Напоминание");
        root.addView(kick);
        root.addView(txt);
        root.addView(when);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(76));
        lp.topMargin = dp(40);
        root.addView(ok, lp);
        setContentView(root);
        ok.setOnClickListener(v -> {
            if (curId != null) Store.markDone(this, curId);
            curId = null;
            stopSeq();
            refresh();
        });
        refresh();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        refresh();
    }

    private void refresh() {
        List<JSONObject> d = Store.due(this);
        if (d.isEmpty()) { finishAlarm(); return; }
        JSONObject o = d.get(0);
        String id = o.optString("id");
        if (!id.equals(curId)) {
            curId = id;
            txt.setText(o.optString("text"));
            SimpleDateFormat f = new SimpleDateFormat("d MMM, HH:mm", new Locale(uk ? "uk" : "ru"));
            when.setText(f.format(new Date(o.optLong("due"))));
            startSeq();
        }
    }

    private void startSeq() {
        stopSeq();
        active = true;
        round = 1;
        n = 0;
        h.post(this::beepTick);
    }

    private void stopSeq() {
        active = false;
        h.removeCallbacksAndMessages(null);
        stopPlayer();
    }

    private void beepTick() {
        if (!active) return;
        n++;
        play();
        vibrate();
        h.postDelayed(() -> {
            stopPlayer();
            if (!active) return;
            if (n < 3) {
                h.postDelayed(this::beepTick, 700);
            } else if (round < 2) {
                round++;
                n = 0;
                h.postDelayed(this::beepTick, 60000);
            }
        }, 2500);
    }

    private void play() {
        Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        try {
            stopPlayer();
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(this, u);
            mp.prepare();
            mp.start();
        } catch (Exception e) {
            stopPlayer();
            try {
                new ToneGenerator(AudioManager.STREAM_ALARM, 100)
                        .startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500);
            } catch (Exception e2) { }
        }
    }

    private void stopPlayer() {
        try {
            if (mp != null) { mp.stop(); mp.release(); }
        } catch (Exception e) { }
        mp = null;
    }

    private void vibrate() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            v.vibrate(VibrationEffect.createWaveform(new long[]{0, 400, 200, 400}, -1));
        } catch (Exception e) { }
    }

    private void finishAlarm() {
        stopSeq();
        try {
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(1001);
        } catch (Exception e) { }
        finish();
    }

    @Override
    public void onBackPressed() { }

    @Override
    protected void onDestroy() {
        stopSeq();
        super.onDestroy();
    }
}
