package app.reminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;

final class Scheduler {
    static PendingIntent pi(Context c, int code) {
        return PendingIntent.getBroadcast(c, code, new Intent(c, AlarmReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void reschedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        SharedPreferences sp = Store.sp(c);
        Set<String> old = sp.getStringSet("codes", new HashSet<String>());
        for (String s : old) {
            try { am.cancel(pi(c, Integer.parseInt(s))); } catch (Exception e) { }
        }
        Set<String> codes = new HashSet<>();
        long now = System.currentTimeMillis();
        try {
            JSONArray a = new JSONArray(Store.get(c));
            PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                long due = o.optLong("due", 0);
                if (o.optBoolean("done", false) || due <= now) continue;
                int code = o.optString("id").hashCode();
                try {
                    am.setAlarmClock(new AlarmManager.AlarmClockInfo(due, show), pi(c, code));
                    codes.add(String.valueOf(code));
                } catch (Exception e) {
                    sp.edit().putString("lastErr", "alarm: " + e.getClass().getSimpleName()).apply();
                }
            }
        } catch (Exception e) { }
        sp.edit().putStringSet("codes", codes).apply();
    }
}
