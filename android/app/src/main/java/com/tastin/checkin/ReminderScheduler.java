package com.tastin.checkin;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

/** 仅调度本地通知。时间和完成状态保存在独立的本地配置中。 */
final class ReminderScheduler {
    private static final String TAG = "CheckinReminder";
    private static final String ENABLED = "enabled";
    private static final String HOUR = "hour";
    private static final String MINUTE = "minute";
    private static final String COMPLETED_DAY = "completed_day";
    static final String COMPLETED_DAYS = "completed_days";
    private static final String HANDLED_DAY = "handled_day";
    private static final String DAILY_AT = "daily_at";
    private static final String SNOOZE_AT = "snooze_at";
    private static final String LAST_ALARM_AT = "last_alarm_at";
    private static final String LAST_NOTIFICATION_AT = "last_notification_at";
    private static final String LAST_TEST_NOTIFICATION_AT = "last_test_notification_at";
    private static final int DAILY_REQUEST = 4101;
    private static final int SNOOZE_REQUEST = 4102;

    private final Context context;
    private final SharedPreferences prefs;
    private final AlarmManager alarms;

    ReminderScheduler(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences("local_checkin_reminder", Context.MODE_PRIVATE);
        alarms = this.context.getSystemService(AlarmManager.class);
    }

    boolean enabled() { return prefs.getBoolean(ENABLED, false); }
    int hour() { return prefs.getInt(HOUR, 7); }
    int minute() { return prefs.getInt(MINUTE, 0); }
    long lastAlarmAt() { return prefs.getLong(LAST_ALARM_AT, 0L); }
    long lastNotificationAt() { return prefs.getLong(LAST_NOTIFICATION_AT, 0L); }
    long lastTestNotificationAt() { return prefs.getLong(LAST_TEST_NOTIFICATION_AT, 0L); }

    boolean sendTestNotification() {
        if (!ReminderReceiver.postTestNotification(context)) return false;
        prefs.edit().putLong(LAST_TEST_NOTIFICATION_AT, System.currentTimeMillis()).apply();
        return true;
    }

    void addSettingsListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    void removeSettingsListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }

    boolean completedToday() {
        return completedOn(ReminderTimes.localDay(System.currentTimeMillis(), TimeZone.getDefault()));
    }

    Set<String> completedDays() {
        Set<String> saved = prefs.getStringSet(COMPLETED_DAYS, null);
        if (saved != null) return new HashSet<>(saved);
        Set<String> legacy = new HashSet<>();
        String day = prefs.getString(COMPLETED_DAY, "");
        if (CheckinCalendarDates.fromKey(day) != null) legacy.add(day);
        return legacy;
    }

    private boolean completedOn(String day) {
        Set<String> saved = prefs.getStringSet(COMPLETED_DAYS, null);
        return saved == null ? day.equals(prefs.getString(COMPLETED_DAY, "")) : saved.contains(day);
    }

    long nextAt() {
        long daily = prefs.getLong(DAILY_AT, 0L);
        long snooze = prefs.getLong(SNOOZE_AT, 0L);
        return snooze == 0L || (daily != 0L && daily < snooze) ? daily : snooze;
    }

    boolean canScheduleExactly() {
        return alarms != null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || alarms.canScheduleExactAlarms());
    }

    void setTime(int hour, int minute) {
        if (hour == hour() && minute == minute()) return;
        prefs.edit().putInt(HOUR, hour).putInt(MINUTE, minute).remove(DAILY_AT).apply();
    }

    void setEnabled(boolean enabled) {
        SharedPreferences.Editor editor = prefs.edit().putBoolean(ENABLED, enabled);
        if (!enabled) {
            editor.remove(DAILY_AT).remove(SNOOZE_AT);
        }
        editor.apply();
        if (!enabled) {
            cancelAlarm(ReminderReceiver.DAILY_ALARM, DAILY_REQUEST);
            cancelAlarm(ReminderReceiver.SNOOZE_ALARM, SNOOZE_REQUEST);
            ReminderReceiver.cancelNotification(context);
        }
    }

    /** 重启、应用升级、日期或权限变化后，重新登记仍有效的计划。 */
    boolean restore() {
        if (!enabled() || alarms == null) return false;

        long now = System.currentTimeMillis();
        TimeZone zone = TimeZone.getDefault();
        String today = ReminderTimes.localDay(now, zone);
        boolean completed = completedOn(today);
        long previousDaily = prefs.getLong(DAILY_AT, 0L);
        long daily = ReminderTimes.nextDailyAt(now, hour(), minute(), previousDaily,
                completed || today.equals(prefs.getString(HANDLED_DAY, "")), zone);
        prefs.edit().putLong(DAILY_AT, daily).apply();
        boolean dailyScheduled = arm(ReminderReceiver.DAILY_ALARM, DAILY_REQUEST, daily);

        long snooze = prefs.getLong(SNOOZE_AT, 0L);
        if (snooze == 0L) return dailyScheduled;
        if (completed || !ReminderTimes.sameDay(now, snooze, zone)) {
            prefs.edit().remove(SNOOZE_AT).apply();
            cancelAlarm(ReminderReceiver.SNOOZE_ALARM, SNOOZE_REQUEST);
            return dailyScheduled;
        }
        boolean snoozeScheduled = arm(ReminderReceiver.SNOOZE_ALARM, SNOOZE_REQUEST, snooze);
        return dailyScheduled && snoozeScheduled;
    }

    void onAlarm(boolean isSnooze, long at) {
        String key = isSnooze ? SNOOZE_AT : DAILY_AT;
        if (!enabled() || at == 0L || at != prefs.getLong(key, 0L)) return;

        long now = System.currentTimeMillis();
        TimeZone zone = TimeZone.getDefault();
        if (at > now || !ReminderTimes.sameDay(at, now, zone)) {
            restore();
            return;
        }
        String today = ReminderTimes.localDay(now, zone);
        if (isSnooze) prefs.edit().remove(SNOOZE_AT).apply();
        boolean shouldNotify = !completedOn(today)
                && (isSnooze || !today.equals(prefs.getString(HANDLED_DAY, "")));
        SharedPreferences.Editor event = prefs.edit().putLong(LAST_ALARM_AT, now);
        if (shouldNotify && !isSnooze) event.putString(HANDLED_DAY, today);
        event.apply();
        restore();
        if (shouldNotify && ReminderReceiver.postNotification(context, today,
                ReminderTimes.sameDay(now, now + ReminderTimes.SNOOZE_DELAY_MS, zone))) {
            prefs.edit().putLong(LAST_NOTIFICATION_AT, System.currentTimeMillis()).apply();
        }
    }

    void snooze(String notificationDay) {
        long now = System.currentTimeMillis();
        TimeZone zone = TimeZone.getDefault();
        String today = ReminderTimes.localDay(now, zone);
        long at = now + ReminderTimes.SNOOZE_DELAY_MS;
        if (!enabled() || !today.equals(notificationDay) || completedOn(today)
                || !ReminderTimes.sameDay(now, at, zone)) return;

        if (arm(ReminderReceiver.SNOOZE_ALARM, SNOOZE_REQUEST, at)) {
            prefs.edit().putLong(SNOOZE_AT, at).apply();
            ReminderReceiver.cancelNotification(context);
        }
    }

    void completeToday() {
        complete(ReminderTimes.localDay(System.currentTimeMillis(), TimeZone.getDefault()));
    }

    void complete(String day) {
        String today = ReminderTimes.localDay(System.currentTimeMillis(), TimeZone.getDefault());
        if (today.equals(day)) saveCompletion(day, true, true);
    }

    void setCalendarCompletion(String day, boolean completed) {
        String today = ReminderTimes.localDay(System.currentTimeMillis(), TimeZone.getDefault());
        if (CheckinCalendarDates.fromKey(day) == null || day.compareTo(today) > 0) return;
        saveCompletion(day, completed, day.equals(today));
    }

    private void saveCompletion(String day, boolean completed, boolean isToday) {
        Set<String> days = completedDays();
        if (completed) days.add(day);
        else days.remove(day);
        SharedPreferences.Editor edit = prefs.edit().putStringSet(COMPLETED_DAYS, days)
                .remove(COMPLETED_DAY);
        if (isToday && completed) edit.remove(SNOOZE_AT);
        edit.apply();
        if (isToday) {
            if (completed) {
                cancelAlarm(ReminderReceiver.SNOOZE_ALARM, SNOOZE_REQUEST);
                ReminderReceiver.cancelNotification(context);
            }
            restore();
        }
    }

    private boolean arm(String action, int request, long at) {
        if (alarms == null) return false;
        PendingIntent operation = operation(action, request, PendingIntent.FLAG_UPDATE_CURRENT, at);
        try {
            if (canScheduleExactly()) {
                try {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation);
                    return true;
                } catch (SecurityException e) {
                    Log.i(TAG, "精确闹钟不可用，使用系统弹性提醒");
                }
            }
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "本地提醒登记失败", e);
            return false;
        }
    }

    private void cancelAlarm(String action, int request) {
        if (alarms == null) return;
        PendingIntent operation = operation(action, request, PendingIntent.FLAG_NO_CREATE, 0L);
        if (operation != null) {
            alarms.cancel(operation);
            operation.cancel();
        }
    }

    private PendingIntent operation(String action, int request, int flags, long at) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action)
                .putExtra(ReminderReceiver.EXTRA_AT, at);
        return PendingIntent.getBroadcast(context, request, intent, flags | PendingIntent.FLAG_IMMUTABLE);
    }
}
