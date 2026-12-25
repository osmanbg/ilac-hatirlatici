package com.ornek.ilachatirlatici;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {
    private static final String PREF = "ilac_hatirlatici";
    private static final String CHANNEL = "ilac_hatirlatma_sesli";
        public static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "İlaç hatırlatmaları", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(sound, attrs);
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[]{0, 400, 200, 400});
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);

        if ("MARK".equals(intent.getAction())) {
            mark(context, prefs, intent);
            return;
        }

        String medicineId = intent.getStringExtra("medicineId");
        String timeId = intent.getStringExtra("timeId");
        String date = intent.getStringExtra("date");
        if (date == null) date = todayKey();

        try {
            JSONArray meds = new JSONArray(prefs.getString("medicines", "[]"));
            JSONObject history = new JSONObject(prefs.getString("dose_history", "{}"));
            JSONObject day = history.optJSONObject(date);

            int hour = -1, minute = -1;
            for (int i = 0; i < meds.length(); i++) {
                JSONObject m = meds.getJSONObject(i);
                if (!m.getString("id").equals(medicineId)) continue;
                JSONArray times = m.optJSONArray("times");
                if (times == null) break;
                for (int j = 0; j < times.length(); j++) {
                    JSONObject t = times.getJSONObject(j);
                    if (t.getString("id").equals(timeId)) {
                        hour = t.getInt("hour");
                        minute = t.getInt("minute");
                    }
                }
            }
            if (hour < 0) return;

            Calendar cal = Calendar.getInstance();
            try {
                cal.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date));
            } catch (Exception ignored) {}
            int weekday = cal.get(Calendar.DAY_OF_WEEK);

            List<String> names = new ArrayList<>();
            List<String> details = new ArrayList<>();
            List<String> keys = new ArrayList<>();

            for (int i = 0; i < meds.length(); i++) {
                JSONObject m = meds.getJSONObject(i);
                if (!scheduled(m, weekday)) continue;
                JSONArray times = m.optJSONArray("times");
                if (times == null) continue;
                for (int j = 0; j < times.length(); j++) {
                    JSONObject t = times.getJSONObject(j);
                    if (t.getInt("hour") != hour || t.getInt("minute") != minute) continue;

                    String key = m.getString("id") + "_" + t.getString("id");
                    String status = day == null ? "pending" : day.optString(key, "pending");
                    if (!"pending".equals(status)) continue;

                    names.add(m.getString("name"));
                    details.add(m.getString("name") + ": " + m.optString("amount", "1 tablet"));
                    keys.add(key);

                    scheduleNext(context, m, t);
                }
            }
            if (names.isEmpty()) return;

            String title = "İlaç zamanı: " + join(names, ", ");
            String text = join(details, " • ") + ". Aldıysanız işaretleyin.";
            showNotification(context, title, text, date, join(keys, ","));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void showNotification(Context context, String title, String text,
                                  String date, String keys) {
        NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "İlaç hatırlatmaları", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(sound, attrs);
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[]{0, 400, 200, 400});
            nm.createNotificationChannel(ch);
        }

        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);

        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openPi)
                .setAutoCancel(true)
                .setSound(sound, attrs)
                .setVibrate(new long[]{0, 400, 200, 400})
                .setPriority(Notification.PRIORITY_HIGH)
                .setCategory(Notification.CATEGORY_ALARM)
                .addAction(android.R.drawable.checkbox_on_background, "✓ İçtim",
                        markIntent(context, date, keys, "taken", 2))
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "✕ Unuttum",
                        markIntent(context, date, keys, "forgotten", 3));

        nm.notify(1001, b.build());
    }

    private PendingIntent markIntent(Context context, String date, String keys,
                                     String status, int code) {
        Intent i = new Intent(context, AlarmReceiver.class);
        i.setAction("MARK");
        i.putExtra("date", date);
        i.putExtra("keys", keys);
        i.putExtra("status", status);
        return PendingIntent.getBroadcast(context, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void mark(Context context, SharedPreferences prefs, Intent intent) {
        try {
            String date = intent.getStringExtra("date");
            String keys = intent.getStringExtra("keys");
            String status = intent.getStringExtra("status");
            JSONObject history = new JSONObject(prefs.getString("dose_history", "{}"));
            JSONObject day = history.optJSONObject(date);
            if (day == null) day = new JSONObject();
            for (String key : keys.split(",")) day.put(key, status);
            history.put(date, day);
            prefs.edit().putString("dose_history", history.toString()).apply();
        } catch (Exception e) {
            e.printStackTrace();
        }
        NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(1001);
    }

    private boolean scheduled(JSONObject m, int weekday) throws Exception {
        if (m.optBoolean("everyDay", true)) return true;
        JSONArray days = m.optJSONArray("days");
        if (days == null) return false;
        for (int i = 0; i < days.length(); i++)
            if (days.getInt(i) == weekday) return true;
        return false;
    }

    private void scheduleNext(Context context, JSONObject m, JSONObject t) {
        try {
            Calendar now = Calendar.getInstance();
            Calendar next = Calendar.getInstance();
            next.set(Calendar.SECOND, 0);
            next.set(Calendar.MILLISECOND, 0);
            next.set(Calendar.HOUR_OF_DAY, t.getInt("hour"));
            next.set(Calendar.MINUTE, t.getInt("minute"));

            boolean found = false;
            for (int i = 0; i < 8; i++) {
                if (scheduled(m, next.get(Calendar.DAY_OF_WEEK)) && next.after(now)) {
                    found = true;
                    break;
                }
                next.add(Calendar.DAY_OF_YEAR, 1);
            }
            if (!found) return;

            Intent intent = new Intent(context, AlarmReceiver.class);
            intent.putExtra("medicineId", m.getString("id"));
            intent.putExtra("timeId", t.getString("id"));
            intent.putExtra("medicineName", m.getString("name"));
            intent.putExtra("amount", m.optString("amount", "1 tablet"));
            intent.putExtra("date",
                    new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(next.getTime()));

            int code = (m.getString("id") + "_" + t.getString("id")).hashCode() & 0x7fffffff;
            PendingIntent pi = PendingIntent.getBroadcast(context, code, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            try {
                if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms())
                    am.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
                else
                    am.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(s);
        }
        return sb.toString();
    }

    private String todayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(Calendar.getInstance().getTime());
    }
}
