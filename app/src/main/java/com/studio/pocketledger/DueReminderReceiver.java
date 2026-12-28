package com.studio.pocketledger;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import org.json.JSONArray;
import org.json.JSONObject;

public class DueReminderReceiver extends BroadcastReceiver {
    public static final String CHANNEL_ID = "due_reminders";
    private static final String PREFS = "pl_due_prefs";
    private static final String KEY_JSON = "reminders_json";
    private static final String KEY_IDS = "scheduled_ids";
    private static final String EXTRA_ID = "notif_id";
    private static final String EXTRA_TITLE = "notif_title";
    private static final String EXTRA_BODY = "notif_body";
    private static final int MAX_ALARMS = 250;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String saved = sp.getString(KEY_JSON, "[]");
            scheduleFromJson(context, saved);
            return;
        }
        int id = intent.getIntExtra(EXTRA_ID, 0);
        String title = intent.getStringExtra(EXTRA_TITLE);
        String body = intent.getStringExtra(EXTRA_BODY);
        if (title != null && !title.isEmpty()) {
            showNotification(context, id, title, body != null ? body : "");
        }
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = nm.getNotificationChannel(CHANNEL_ID);
            if (ch == null) {
                ch = new NotificationChannel(CHANNEL_ID, "Due Date Reminders", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Alerts 4x a day starting 3 days before a bill due date");
                ch.enableVibration(true);
                nm.createNotificationChannel(ch);
            }
        }
    }

    public static void showNotification(Context context, int id, String title, String body) {
        ensureChannel(context);
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return;

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPending = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(contentPending);

        NotificationManagerCompat.from(context).notify(id, builder.build());
    }

    public static void saveAndSchedule(Context context, String jsonArray) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_JSON, jsonArray != null ? jsonArray : "[]").apply();
        scheduleFromJson(context, jsonArray != null ? jsonArray : "[]");
    }

    private static void cancelPrevious(Context context, AlarmManager am, SharedPreferences sp) {
        String prevStr = sp.getString(KEY_IDS, "[]");
        try {
            JSONArray prev = new JSONArray(prevStr);
            for (int i = 0; i < prev.length(); i++) {
                int reqCode = prev.getInt(i);
                Intent intent = new Intent(context, DueReminderReceiver.class);
                PendingIntent pi = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
                );
                if (pi != null && am != null) {
                    am.cancel(pi);
                    pi.cancel();
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void scheduleFromJson(Context context, String jsonArray) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        cancelPrevious(context, am, sp);
        ensureChannel(context);

        JSONArray scheduledIds = new JSONArray();
        long now = System.currentTimeMillis();
        long maxAhead = now + (45L * 24L * 60L * 60L * 1000L);
        boolean canExact = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            canExact = am.canScheduleExactAlarms();
        }

        try {
            JSONArray arr = new JSONArray(jsonArray);
            int count = 0;
            for (int i = 0; i < arr.length() && count < MAX_ALARMS; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                int id = o.optInt("id", 10000 + i);
                long triggerAt = o.optLong("at", 0L);
                String title = o.optString("title", "");
                String body = o.optString("body", "");
                if (triggerAt <= now + 1000L || triggerAt > maxAhead || title.isEmpty()) continue;

                Intent intent = new Intent(context, DueReminderReceiver.class);
                intent.putExtra(EXTRA_ID, id);
                intent.putExtra(EXTRA_TITLE, title);
                intent.putExtra(EXTRA_BODY, body);

                PendingIntent pi = PendingIntent.getBroadcast(
                    context,
                    id,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                if (canExact) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
                scheduledIds.put(id);
                count++;
            }
        } catch (Exception ignored) {
        }
        sp.edit().putString(KEY_IDS, scheduledIds.toString()).apply();
    }
}
