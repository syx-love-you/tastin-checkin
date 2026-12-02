package com.tastin.checkin;

import android.app.Application;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;

import java.time.Instant;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 35, instrumentedPackages = "com.tastin.checkin")
public class CheckinCalendarTest {
    private Application app;
    private TimeZone previousZone;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        previousZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        SystemClock.setCurrentTimeMillis(Instant.parse("2026-12-03T02:00:00Z").toEpochMilli());
    }

    @After
    public void restoreTimeZone() {
        TimeZone.setDefault(previousZone);
    }

    @Test
    public void legacyDatesSurviveLogClearAndNewResultsAddOnlyOneDay() {
        app.getSharedPreferences("tastin_config", Context.MODE_PRIVATE).edit()
                .putString("last_run", "2026-12-02")
                .putString("last_msg", "已签到")
                .putString("run_log", "2026-11-30 07:00|已签到\n"
                        + "2026-12-01 07:00|✗ 未成功\n"
                        + "2026-02-31 07:00|无效日期")
                .apply();
        Config config = new Config(app);
        config.clearLogs();
        assertEquals(2, config.successfulCheckinDays().size());
        assertTrue(config.successfulCheckinDays().contains("2026-11-30"));
        assertTrue(config.successfulCheckinDays().contains("2026-12-02"));
        String recordedDay = TastinApi.today();
        int expectedDays = config.successfulCheckinDays().contains(recordedDay) ? 2 : 3;
        config.recordRun("已签到");
        config.recordRun("已签到");
        assertEquals(expectedDays, new Config(app).successfulCheckinDays().size());
        assertTrue(config.successfulCheckinDays().contains(recordedDay));
    }

    @Test
    public void manualCompletionMigratesAndAddsOrRemovesOnlySelectedDay() {
        app.getSharedPreferences("local_checkin_reminder", Context.MODE_PRIVATE).edit()
                .putString("completed_day", "2026-12-02").apply();
        ReminderScheduler reminder = new ReminderScheduler(app);
        reminder.completeToday();
        reminder.setCalendarCompletion("2026-12-01", true);
        reminder.setCalendarCompletion("2026-12-04", true);
        assertEquals(3, reminder.completedDays().size());
        assertTrue(reminder.completedToday());
        reminder.setCalendarCompletion("2026-12-02", false);
        assertTrue(new ReminderScheduler(app).completedToday());
        assertFalse(reminder.completedDays().contains("2026-12-02"));
    }

    @Test
    public void calendarEditsPastDaysAndTreatsSavedSuccessAsReadOnly() {
        app.getSharedPreferences("tastin_config", Context.MODE_PRIVATE).edit()
                .putString("last_run", "2026-12-02").putString("last_msg", "已签到").apply();
        try (ActivityController<CheckinCalendarActivity> controller =
                     Robolectric.buildActivity(CheckinCalendarActivity.class).setup()) {
            CheckinCalendarActivity activity = controller.get();
            View grid = activity.findViewById(R.id.calendar_grid);
            TextView month = activity.findViewById(R.id.calendar_month);
            Button edit = activity.findViewById(R.id.calendar_edit_record);
            activity.findViewById(R.id.calendar_previous).performClick();
            assertEquals("2026 年 11 月", month.getText());
            activity.findViewById(R.id.calendar_today).performClick();
            assertEquals("2026 年 12 月", month.getText());
            grid.findViewWithTag("2026-12-01").performClick();
            edit.performClick();
            assertTrue(new ReminderScheduler(app).completedDays().contains("2026-12-01"));
            edit.performClick();
            assertFalse(new ReminderScheduler(app).completedDays().contains("2026-12-01"));
            grid.findViewWithTag("2026-12-02").performClick();
            assertEquals(View.GONE, edit.getVisibility());
            grid.findViewWithTag("2026-12-04").performClick();
            assertEquals(View.GONE, edit.getVisibility());
        }
    }
}
