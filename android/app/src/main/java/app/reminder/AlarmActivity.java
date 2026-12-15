package app.reminder;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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
        }
        try {
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(1002);
        } catch (Exception e) { }
        AlarmService.ensure(this);
    }

    private void finishAlarm() {
        stopService(new Intent(this, AlarmService.class));
        try {
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(1001);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(1002);
        } catch (Exception e) { }
        finish();
    }

    @Override
    public void onBackPressed() { }
}
