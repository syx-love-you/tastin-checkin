package com.tastin.checkin;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String TAG = "CheckinReminder";
    private static final String PREFIX = "com.tastin.checkin.reminder.";
    static final String DAILY_ALARM = PREFIX + "DAILY_ALARM";
    static final String SNOOZE_ALARM = PREFIX + "SNOOZE_ALARM";
    private static final String SNOOZE = PREFIX + "SNOOZE";
    private static final String COMPLETE = PREFIX + "COMPLETE";
    static final String EXTRA_AT = "scheduled_at";
    private static final String EXTRA_DAY = "notification_day";
    private static final String CHANNEL_ID = "local_checkin_reminders";
    private static final int NOTIFICATION_ID = 4100;
    private static final int SNOOZE_ACTION = 4103;
    private static final int COMPLETE_ACTION = 4104;
    private static final int TEST_NOTIFICATION_ID = 4110;

    enum NotificationAccess {
        AVAILABLE(R.string.diagnostics_notifications_available),
        APP_DISABLED(R.string.diagnostics_app_notifications_disabled),
        CHANNEL_DISABLED(R.string.diagnostics_channel_disabled),
        UNAVAILABLE(R.string.diagnostics_notifications_unavailable);

        final int label;

        NotificationAccess(int label) {
            this.label = label;
        }
    }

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
        return notificationAccess(context) == NotificationAccess.AVAILABLE;
    }

    static NotificationAccess notificationAccess(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return NotificationAccess.UNAVAILABLE;
        if (!manager.areNotificationsEnabled()) return NotificationAccess.APP_DISABLED;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
            if (channel == null) return NotificationAccess.UNAVAILABLE;
            if (channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                return NotificationAccess.CHANNEL_DISABLED;
            }
        }
        return NotificationAccess.AVAILABLE;
    }

    static boolean postNotification(Context context, String day, boolean allowSnooze) {
        Notification.Builder builder = notificationBuilder(context, ReminderActivity.class,
                NOTIFICATION_ID, R.string.reminder_title, R.string.reminder_notification_body);
        if (builder == null) return false;
        if (allowSnooze) {
            builder.addAction(action(context, SNOOZE_ACTION, SNOOZE, day,
                    android.R.drawable.ic_menu_recent_history, R.string.reminder_snooze));
        }
        builder.addAction(action(context, COMPLETE_ACTION, COMPLETE, day,
                android.R.drawable.checkbox_on_background, R.string.reminder_complete));
        return post(context, NOTIFICATION_ID, builder.build());
    }

    static boolean postTestNotification(Context context) {
        Notification.Builder builder = notificationBuilder(context, ReminderDiagnosticsActivity.class,
                TEST_NOTIFICATION_ID, R.string.diagnostics_test_title, R.string.diagnostics_test_body);
        return builder != null && post(context, TEST_NOTIFICATION_ID, builder.build());
    }

    private static Notification.Builder notificationBuilder(Context context,
            Class<? extends Activity> target, int id, int title, int body) {
        createChannel(context);
        if (!notificationsEnabled(context)) return null;

        Intent open = new Intent(context, target)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openReminder = PendingIntent.getActivity(context, id, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID) : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(context.getText(title))
                .setContentText(context.getText(body))
                .setStyle(new Notification.BigTextStyle().bigText(context.getText(body)))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openReminder)
                .setAutoCancel(true);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setDefaults(Notification.DEFAULT_ALL);
        }
        return builder;
    }

    private static boolean post(Context context, int id, Notification notification) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return false;
        try {
            manager.notify(id, notification);
            return true;
        } catch (SecurityException e) {
            Log.i(TAG, "通知权限已撤销");
            return false;
        }
    }

    static void openNotificationSettings(Activity activity) {
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationAccess access = notificationAccess(activity);
            if (access == NotificationAccess.AVAILABLE || access == NotificationAccess.CHANNEL_DISABLED) {
                intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID);
            } else {
                intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            }
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName());
        } else {
            intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", activity.getPackageName(), null));
        }
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.diagnostics_cannot_open_settings, Toast.LENGTH_LONG).show();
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
