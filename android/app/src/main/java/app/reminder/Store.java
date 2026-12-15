package app.reminder;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Store {
    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("rem", Context.MODE_PRIVATE);
    }
    static String get(Context c) { return sp(c).getString("tasks", "[]"); }
    static void put(Context c, String json) { sp(c).edit().putString("tasks", json).apply(); }
    static java.io.File soundFile(Context c) { return new java.io.File(c.getFilesDir(), "alarm_sound"); }
    static boolean hasSound(Context c) { java.io.File f = soundFile(c); return f.exists() && f.length() > 0; }
    static String soundName(Context c) { return hasSound(c) ? sp(c).getString("soundName", "audio") : ""; }
    static String lang(Context c) { return sp(c).getString("lang", "ru"); }
    static void setLang(Context c, String l) { sp(c).edit().putString("lang", l).apply(); }

    static List<JSONObject> due(Context c) {
        List<JSONObject> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(get(c));
            long now = System.currentTimeMillis();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!o.optBoolean("done", false) && o.optLong("due", 0) <= now + 5000) r.add(o);
            }
        } catch (Exception e) { }
        Collections.sort(r, (x, y) -> Long.compare(x.optLong("due"), y.optLong("due")));
        return r;
    }

    static void markDone(Context c, String id) {
        try {
            JSONArray a = new JSONArray(get(c));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (id.equals(o.optString("id"))) o.put("done", true);
            }
            put(c, a.toString());
        } catch (Exception e) { }
    }
}
