package com.tastin.checkin;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowNotificationManager;

import java.time.Instant;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, instrumentedPackages = "com.tastin.checkin")
public class ReminderSchedulerTest {
    private static final long BEFORE_REMINDER = Instant.parse("2026-12-02T06:50:00Z").toEpochMilli();
    private static final long TODAY_AT = Instant.parse("2026-12-02T07:00:00Z").toEpochMilli();
    private static final long TOMORROW_AT = Instant.parse("2026-12-03T07:00:00Z").toEpochMilli();

    private Application app;
    private AlarmManager alarms;
    private ShadowAlarmManager scheduled;
    private ShadowNotificationManager notifications;
    private ReminderScheduler reminder;
    private TimeZone previousZone;

    @Before
    public void setUp() {
        previousZone = TimeZone.getDefault();
        app = RuntimeEnvironment.getApplication();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SystemClock.setCurrentTimeMillis(BEFORE_REMINDER);
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        alarms = app.getSystemService(AlarmManager.class);
        scheduled = shadowOf(alarms);
        ShadowAlarmManager.setAutoSchedule(false);
        ShadowAlarmManager.setCanScheduleExactAlarms(true);
        notifications = shadowOf(app.getSystemService(NotificationManager.class));
        notifications.setNotificationsEnabled(true);
        reminder = new ReminderScheduler(app);
    }

    @After
    public void restoreTimeZone() {
        TimeZone.setDefault(previousZone);
    }

    @Test
    public void notificationCanBeSnoozedAndMarkedComplete() throws Exception {
        enable();
        assertEquals(TODAY_AT, nextAlarm().getTriggerAtMs());
        fireNext();
        Notification first = lastNotification();
        assertEquals(TOMORROW_AT, nextAlarm().getTriggerAtMs());

        send(first.actions[0].actionIntent);
        assertTrue(notifications.getAllNotifications().isEmpty());
        assertEquals(TODAY_AT + ReminderTimes.SNOOZE_DELAY_MS, nextAlarm().getTriggerAtMs());

        fireNext();
        send(lastNotification().actions[1].actionIntent);
        assertTrue(reminder.completedToday());
        assertTrue(notifications.getAllNotifications().isEmpty());
        assertEquals(TOMORROW_AT, nextAlarm().getTriggerAtMs());
    }

    @Test
    public void restoringAfterLostAlarmKeepsTodaysSchedule() {
        enable();
        alarms.cancel(nextAlarm().operation);
        SystemClock.setCurrentTimeMillis(TODAY_AT + 60_000L);
        new ReminderReceiver().onReceive(app, new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertEquals(TODAY_AT, nextAlarm().getTriggerAtMs());
    }

    @Test
    public void disablingCancelsDailyAndSnoozedAlarms() throws Exception {
        enable();
        fireNext();
        send(lastNotification().actions[0].actionIntent);
        assertEquals(2, scheduled.getScheduledAlarms().size());
        reminder.setEnabled(false);
        assertTrue(scheduled.getScheduledAlarms().isEmpty());
        assertTrue(notifications.getAllNotifications().isEmpty());
        assertFalse(new ReminderScheduler(app).restore());
    }

    @Test
    public void alreadyHandledAlarmDoesNotPostAgain() {
        enable();
        Intent duplicate = new Intent(shadowOf(nextAlarm().operation).getSavedIntent());
        fireNext();
        lastNotification();
        ReminderReceiver.cancelNotification(app);
        new ReminderReceiver().onReceive(app, duplicate);
        assertTrue(notifications.getAllNotifications().isEmpty());
        assertEquals(TOMORROW_AT, nextAlarm().getTriggerAtMs());
    }

    @Test
    public void missingPermissionsUseInexactAlarmAndDoNotPostNotification() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false);
        notifications.setNotificationsEnabled(false);
        enable();
        assertTrue(nextAlarm().isAllowWhileIdle());
        fireNext();
        assertTrue(notifications.getAllNotifications().isEmpty());
        assertEquals(TOMORROW_AT, nextAlarm().getTriggerAtMs());
    }

    @Test
    public void reminderScreenCanBeEnabledWithoutAccountConfiguration() {
        try (ActivityController<ReminderActivity> controller =
                     Robolectric.buildActivity(ReminderActivity.class).setup()) {
            ReminderActivity activity = controller.get();
            Button toggle = activity.findViewById(R.id.reminder_toggle);
            assertEquals(activity.getText(R.string.reminder_turn_on), toggle.getText());
            toggle.performClick();
            assertTrue(reminder.enabled());
            assertEquals(activity.getText(R.string.reminder_turn_off), toggle.getText());
            assertEquals(TODAY_AT, nextAlarm().getTriggerAtMs());
        }
    }

    @Test
    public void markingCompleteFromNotificationRefreshesTheOpenScreen() throws Exception {
        enable();
        try (ActivityController<ReminderActivity> controller =
                     Robolectric.buildActivity(ReminderActivity.class).setup()) {
            ReminderActivity activity = controller.get();
            Button complete = activity.findViewById(R.id.reminder_mark_complete);
            assertTrue(complete.isEnabled());
            fireNext();
            send(lastNotification().actions[1].actionIntent);
            assertEquals(activity.getText(R.string.reminder_completed), complete.getText());
            assertFalse(complete.isEnabled());
        }
    }

    private void enable() {
        reminder.setEnabled(true);
        assertTrue(reminder.restore());
    }

    private ShadowAlarmManager.ScheduledAlarm nextAlarm() {
        ShadowAlarmManager.ScheduledAlarm alarm = scheduled.peekNextScheduledAlarm();
        assertNotNull(alarm);
        return alarm;
    }

    private void fireNext() {
        ShadowAlarmManager.ScheduledAlarm alarm = nextAlarm();
        SystemClock.setCurrentTimeMillis(alarm.getTriggerAtMs());
        scheduled.fireAlarm(alarm);
        shadowOf(Looper.getMainLooper()).idle();
    }

    private Notification lastNotification() {
        assertEquals(1, notifications.getAllNotifications().size());
        return notifications.getAllNotifications().get(0);
    }

    private void send(PendingIntent action) throws PendingIntent.CanceledException {
        action.send();
        shadowOf(Looper.getMainLooper()).idle();
    }
}
