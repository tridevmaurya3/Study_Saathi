package com.tridev.studysaathi;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

public final class FocusTimerReminderReceiver extends BroadcastReceiver {
    static final String PREFS = "focus_timer";
    private static final int ALERT_ID = 731;

    @Override public void onReceive(Context context, Intent intent) {
        notifyIfPending(context, intent.getLongExtra("deadline", 0),
                intent.getBooleanExtra("study", true));
    }

    static void schedule(Context context, long deadline, boolean study) {
        Intent intent = new Intent(context, FocusTimerReminderReceiver.class);
        intent.putExtra("deadline", deadline).putExtra("study", study);
        PendingIntent pending = PendingIntent.getBroadcast(context, ALERT_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        context.getSystemService(AlarmManager.class)
                .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending);
    }

    static void cancel(Context context) {
        PendingIntent pending = PendingIntent.getBroadcast(context, ALERT_ID,
                new Intent(context, FocusTimerReminderReceiver.class),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            context.getSystemService(AlarmManager.class).cancel(pending);
            pending.cancel();
        }
    }

    static void notifyIfPending(Context context, long deadline, boolean study) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (deadline == 0 || prefs.getLong("deadline", 0) != deadline
                || prefs.getLong("last_alert", 0) == deadline) return;
        prefs.edit().putLong("last_alert", deadline).apply();
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;

        boolean sound = prefs.getBoolean("sound", true);
        String channelId = sound ? "focus_timer_alerts" : "focus_timer_silent";
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(channelId,
                sound ? "Focus Timer" : "Focus Timer (silent)",
                sound ? NotificationManager.IMPORTANCE_DEFAULT : NotificationManager.IMPORTANCE_LOW);
        if (!sound) channel.setSound(null, null);
        manager.createNotificationChannel(channel);
        PendingIntent open = PendingIntent.getActivity(context, ALERT_ID,
                new Intent(context, FocusTimerActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.notify(ALERT_ID, new Notification.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(study ? "Study session complete" : "Break complete")
                .setContentText(study ? "Time for a break." : "Ready for another study session?")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
