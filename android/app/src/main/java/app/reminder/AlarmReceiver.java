package app.reminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import org.json.JSONObject;
import java.util.List;

public class AlarmReceiver extends BroadcastReceiver {
    static final String DONE = "app.reminder.DONE";
    static final String SNOOZE = "app.reminder.SNOOZE";

    @Override
    public void onReceive(Context c, Intent i) {
        if (i != null && (DONE.equals(i.getAction()) || SNOOZE.equals(i.getAction()))) {
            List<JSONObject> d = Store.due(c);
            if (!d.isEmpty()) {
                if (DONE.equals(i.getAction())) Store.markDone(c, d.get(0).optString("id"));
                else Store.snooze(c, d.get(0).optString("id"), i.getIntExtra("m", 5));
            }
            Scheduler.reschedule(c);
            if (Store.due(c).isEmpty()) {
                c.stopService(new Intent(c, AlarmService.class));
                ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(1002);
            } else {
                AlarmService.ensure(c);
            }
            return;
        }
        Store.sp(c).edit().putLong("lastFire", System.currentTimeMillis()).apply();
        fire(c);
    }

    static void fire(Context c) {
        if (Store.due(c).isEmpty()) return;
        if (!AlarmService.ensure(c)) fallback(c);
    }

    // Used when Android refuses to start the foreground service: a loud insistent notification.
    static void fallback(Context c) {
        List<JSONObject> d = Store.due(c);
        if (d.isEmpty()) return;
        boolean uk = Store.lang(c).equals("uk");
        String title = uk ? "Нагадування" : "Напоминание";
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("alarm_snd", title + " (звук)", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        ch.enableVibration(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
        Intent ai = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 3, ai,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, "alarm_snd")
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(title)
                .setContentText(d.get(0).optString("text"))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(pi)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
        n.flags |= Notification.FLAG_INSISTENT;
        try { nm.notify(1002, n); } catch (Exception e) { }
    }
}
