package com.tastin.checkin;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Log;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String TAG = "CheckinReminder";
    private static final String PREFIX = "com.tastin.checkin.reminder.";
    static final String DAILY_ALARM = PREFIX + "DAILY_ALARM";
    static final String SNOOZE_ALARM = PREFIX + "SNOOZE_ALARM";
    private static final String SNOOZE = PREFIX + "SNOOZE";
    private static final String COMPLETE = PREFIX + "COMPLETE";
    static final String EXTRA_AT = "scheduled_at";
    private static final String EXTRA_DAY = "notification_day";
    static final String CHANNEL_ID = "local_checkin_reminders";
    private static final int NOTIFICATION_ID = 4100;
    private static final int SNOOZE_ACTION = 4103;
    private static final int COMPLETE_ACTION = 4104;

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        ReminderScheduler reminder = new ReminderScheduler(context);
        switch (action) {
            case DAILY_ALARM:
                reminder.onAlarm(false, intent.getLongExtra(EXTRA_AT, 0L));
                break;
            case SNOOZE_ALARM:
                reminder.onAlarm(true, intent.getLongExtra(EXTRA_AT, 0L));
                break;
            case SNOOZE:
                reminder.snooze(intent.getStringExtra(EXTRA_DAY));
                break;
            case COMPLETE:
                if (reminder.enabled()) reminder.complete(intent.getStringExtra(EXTRA_DAY));
                break;
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_MY_PACKAGE_REPLACED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
            case "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED":
                reminder.restore();
                break;
        }
    }

    static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL_ID,
                    context.getText(R.string.reminder_title), NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    static boolean notificationsEnabled(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
            return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
        }
        return true;
    }

    static void postNotification(Context context, String day, boolean allowSnooze) {
        createChannel(context);
        if (!notificationsEnabled(context)) return;

        Intent open = new Intent(context, ReminderActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openReminder = PendingIntent.getActivity(context, NOTIFICATION_ID, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID) : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(context.getText(R.string.reminder_title))
                .setContentText(context.getText(R.string.reminder_notification_body))
                .setStyle(new Notification.BigTextStyle()
                        .bigText(context.getText(R.string.reminder_notification_body)))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openReminder)
                .setAutoCancel(true);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setDefaults(Notification.DEFAULT_ALL);
        }
        if (allowSnooze) {
            builder.addAction(action(context, SNOOZE_ACTION, SNOOZE, day,
                    android.R.drawable.ic_menu_recent_history, R.string.reminder_snooze));
        }
        builder.addAction(action(context, COMPLETE_ACTION, COMPLETE, day,
                android.R.drawable.checkbox_on_background, R.string.reminder_complete));
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            try {
                manager.notify(NOTIFICATION_ID, builder.build());
            } catch (SecurityException e) {
                Log.i(TAG, "通知权限已撤销");
            }
        }
    }

    private static Notification.Action action(Context context, int request, String action, String day,
                                               int icon, int label) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action)
                .putExtra(EXTRA_DAY, day);
        PendingIntent operation = PendingIntent.getBroadcast(context, request, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(context, icon),
                context.getText(label), operation).build();
    }

    static void cancelNotification(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(NOTIFICATION_ID);
    }
}
