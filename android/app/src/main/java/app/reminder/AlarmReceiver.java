package app.reminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONObject;
import java.util.List;

public class AlarmReceiver extends BroadcastReceiver {
    static final String DONE = "app.reminder.DONE";

    @Override
    public void onReceive(Context c, Intent i) {
        if (i != null && DONE.equals(i.getAction())) {
            List<JSONObject> d = Store.due(c);
            if (!d.isEmpty()) Store.markDone(c, d.get(0).optString("id"));
            if (Store.due(c).isEmpty()) {
                c.stopService(new Intent(c, AlarmService.class));
            } else {
                AlarmService.ensure(c);
            }
            return;
        }
        fire(c);
    }

    static void fire(Context c) {
        if (Store.due(c).isEmpty()) return;
        AlarmService.ensure(c);
    }
}
