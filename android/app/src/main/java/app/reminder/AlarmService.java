package app.reminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import org.json.JSONObject;
import java.util.List;

public class AlarmService extends Service {
    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    private PowerManager.WakeLock wl;
    private boolean active = false;
    private int round = 0, n = 0;
    private String curId = null;

    static boolean ensure(Context c) {
        try {
            c.startForegroundService(new Intent(c, AlarmService.class));
            return true;
        } catch (Exception e) {
            Store.sp(c).edit().putString("lastErr", "fgs: " + e.getClass().getSimpleName()).apply();
            return false;
        }
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        List<JSONObject> d = Store.due(this);
        boolean uk = Store.lang(this).equals("uk");
        String title = uk ? "Нагадування" : "Напоминание";
        String text = d.isEmpty() ? title : d.get(0).optString("text");
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("alarm", title, NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
        Intent ai = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 1, ai,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent di = new Intent(this, AlarmReceiver.class).setAction(AlarmReceiver.DONE);
        PendingIntent dpi = PendingIntent.getBroadcast(this, 2, di,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        android.widget.RemoteViews big = new android.widget.RemoteViews(getPackageName(), R.layout.notif_snooze);
        big.setTextViewText(R.id.n_text, text);
        int[] sid = {R.id.n_s5, R.id.n_s10, R.id.n_s15};
        int[] smin = {5, 10, 15};
        for (int k = 0; k < 3; k++) {
            big.setTextViewText(sid[k], smin[k] + (uk ? " хв" : " мин"));
            Intent si = new Intent(this, AlarmReceiver.class).setAction(AlarmReceiver.SNOOZE).putExtra("m", smin[k]);
            big.setOnClickPendingIntent(sid[k], PendingIntent.getBroadcast(this, 10 + k, si,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        Notification nt = new Notification.Builder(this, "alarm")
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(pi)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_notif, uk ? "Виконано" : "Выполнил", dpi)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomBigContentView(big)
                .build();
        startForeground(1001, nt, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        if (d.isEmpty()) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        String id = d.get(0).optString("id");
        if (!id.equals(curId)) {
            curId = id;
            startSeq();
        }
        return START_NOT_STICKY;
    }

    private void startSeq() {
        stopSeq();
        active = true;
        round = 1;
        n = 0;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "app.reminder:alarm");
            wl.acquire(4 * 60 * 1000L);
        } catch (Exception e) { }
        h.post(this::beepTick);
    }

    private void stopSeq() {
        active = false;
        h.removeCallbacksAndMessages(null);
        stopPlayer();
        releaseLock();
    }

    private void releaseLock() {
        try {
            if (wl != null && wl.isHeld()) wl.release();
        } catch (Exception e) { }
        wl = null;
    }

    private void beepTick() {
        if (!active) return;
        n++;
        boolean custom = play();
        vibrate();
        int dur = 2500;
        if (custom && mp != null) {
            try {
                int md = mp.getDuration();
                dur = Math.max(2500, Math.min(md > 0 ? md : 2500, 20000)) + 200;
            } catch (Exception e) { }
        }
        h.postDelayed(() -> {
            stopPlayer();
            if (!active) return;
            if (n < 3) {
                h.postDelayed(this::beepTick, 700);
            } else if (round < 2) {
                round++;
                n = 0;
                h.postDelayed(this::beepTick, 60000);
            } else {
                releaseLock();
            }
        }, dur);
    }

    private boolean play() {
        boolean custom = Store.hasSound(this);
        Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        try {
            stopPlayer();
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (custom) mp.setDataSource(Store.soundFile(this).getPath());
            else mp.setDataSource(this, u);
            mp.prepare();
            mp.start();
            return custom;
        } catch (Exception e) {
            stopPlayer();
            try {
                new ToneGenerator(AudioManager.STREAM_ALARM, 100)
                        .startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500);
            } catch (Exception e2) { }
        }
        return false;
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

    @Override
    public void onDestroy() {
        stopSeq();
        super.onDestroy();
    }
}
