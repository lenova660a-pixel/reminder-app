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

    private static void addUnit(java.util.Calendar c, String u, int n) {
        switch (u) {
            case "sec": c.add(java.util.Calendar.SECOND, n); break;
            case "min": c.add(java.util.Calendar.MINUTE, n); break;
            case "hour": c.add(java.util.Calendar.HOUR_OF_DAY, n); break;
            case "day": c.add(java.util.Calendar.DAY_OF_MONTH, n); break;
            case "week": c.add(java.util.Calendar.DAY_OF_MONTH, 7 * n); break;
            case "month": c.add(java.util.Calendar.MONTH, n); break;
            default: c.add(java.util.Calendar.YEAR, n);
        }
    }

    static void advance(JSONObject o) throws Exception {
        JSONObject r = o.optJSONObject("rep");
        if (r == null) { o.put("done", true); return; }
        String u = r.optString("u", "day");
        int n = Math.max(1, r.optInt("n", 1));
        long base = o.has("orig") ? o.optLong("orig") : o.optLong("due");
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(base);
        long now = System.currentTimeMillis();
        int i = 0;
        do { addUnit(cal, u, n); i++; } while (cal.getTimeInMillis() <= now && i < 5000);
        if (cal.getTimeInMillis() <= now) { cal.setTimeInMillis(now); addUnit(cal, u, n); }
        o.put("due", cal.getTimeInMillis());
        o.remove("orig");
        o.put("done", false);
    }

    static void snooze(Context c, String id, int minutes) {
        try {
            JSONArray a = new JSONArray(get(c));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (id.equals(o.optString("id"))) {
                    if (o.has("rep") && !o.has("orig")) o.put("orig", o.optLong("due"));
                    o.put("due", System.currentTimeMillis() + minutes * 60000L);
                    o.put("done", false);
                }
            }
            put(c, a.toString());
        } catch (Exception e) { }
    }

    static void markDone(Context c, String id) {
        try {
            JSONArray a = new JSONArray(get(c));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (id.equals(o.optString("id"))) { if (o.has("rep")) advance(o); else o.put("done", true); }
            }
            put(c, a.toString());
        } catch (Exception e) { }
    }
}
