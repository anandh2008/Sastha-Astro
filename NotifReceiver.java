package com.sastha.horoscope;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** Local notifications (daily panchangam / special days). Alarms are set by MainActivity (JS list) and restored after reboot. */
public class NotifReceiver extends BroadcastReceiver {
    static final String CH = "sastha_panchang";

    @Override
    public void onReceive(Context ctx, Intent in) {
        try {
            if (Intent.ACTION_BOOT_COMPLETED.equals(in.getAction())) {
                String j = ctx.getSharedPreferences("sastha", Context.MODE_PRIVATE).getString("notifJson", "");
                if (j != null && j.length() > 2) schedule(ctx, j);
                return;
            }
            show(ctx, in.getIntExtra("id", 1), in.getStringExtra("title"), in.getStringExtra("body"));
        } catch (Exception ignore) { }
    }

    static void show(Context ctx, int id, String title, String body) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel c = new NotificationChannel(CH, "பஞ்சாங்கம் / விசேஷ நாட்கள்", NotificationManager.IMPORTANCE_DEFAULT);
            nm.createNotificationChannel(c);
        }
        Intent open = new Intent(ctx, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, fl);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CH) : new Notification.Builder(ctx);
        b.setSmallIcon(ctx.getApplicationInfo().icon)
                .setContentTitle(title == null ? "Sastha Astro" : title)
                .setContentText(body == null ? "" : body)
                .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                .setContentIntent(pi)
                .setAutoCancel(true);
        nm.notify(id, b.build());
    }

    /** json = [{"id":int,"t":epochMs,"title":"..","body":".."}, ...] ; replaces every previously scheduled alarm. */
    static void schedule(Context ctx, String json) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences("sastha", Context.MODE_PRIVATE);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        String old = sp.getString("notifIds", "");
        if (old != null && old.length() > 0) {
            for (String s : old.split(",")) {
                try {
                    int id = Integer.parseInt(s.trim());
                    PendingIntent p = PendingIntent.getBroadcast(ctx, id, new Intent(ctx, NotifReceiver.class), fl);
                    am.cancel(p);
                } catch (Exception ignore) { }
            }
        }
        JSONArray a = new JSONArray(json);
        StringBuilder ids = new StringBuilder();
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            long t = o.getLong("t");
            if (t <= now + 2000) continue;
            int id = o.getInt("id");
            Intent in = new Intent(ctx, NotifReceiver.class);
            in.putExtra("id", id);
            in.putExtra("title", o.optString("title", "Sastha Astro"));
            in.putExtra("body", o.optString("body", ""));
            PendingIntent p = PendingIntent.getBroadcast(ctx, id, in, fl);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
            else am.set(AlarmManager.RTC_WAKEUP, t, p);
            if (ids.length() > 0) ids.append(',');
            ids.append(id);
        }
        sp.edit().putString("notifIds", ids.toString()).putString("notifJson", json).apply();
    }

    static void cancelAll(Context ctx) throws Exception {
        schedule(ctx, "[]");
        ctx.getSharedPreferences("sastha", Context.MODE_PRIVATE).edit().putString("notifJson", "").apply();
    }
}
