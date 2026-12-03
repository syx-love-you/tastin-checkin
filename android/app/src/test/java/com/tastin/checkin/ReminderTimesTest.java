package com.tastin.checkin;

import org.junit.Test;

import java.time.Instant;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class ReminderTimesTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void firstScheduleUsesNextFutureOccurrence() {
        assertEquals(ms("2026-12-02T07:00:00Z"), ReminderTimes.nextDailyAt(
                ms("2026-12-02T06:59:00Z"), 7, 0, 0, false, UTC));
        assertEquals(ms("2026-12-03T07:00:00Z"), ReminderTimes.nextDailyAt(
                ms("2026-12-02T07:05:00Z"), 7, 0, 0, false, UTC));
    }

    @Test
    public void restoreKeepsOverdueAlarmForTodayButSkipsCompletedDay() {
        long todayAt = ms("2026-12-02T07:00:00Z");
        long now = ms("2026-12-02T07:05:00Z");
        assertEquals(todayAt, ReminderTimes.nextDailyAt(now, 7, 0, todayAt, false, UTC));
        assertEquals(ms("2026-12-03T07:00:00Z"),
                ReminderTimes.nextDailyAt(now, 7, 0, todayAt, true, UTC));
    }

    @Test
    public void timeZoneChangeKeepsLocalHour() {
        TimeZone zone = TimeZone.getTimeZone("Asia/Shanghai");
        assertEquals(ms("2026-12-02T23:00:00Z"), ReminderTimes.nextDailyAt(
                ms("2026-12-02T01:00:00Z"), 7, 0, ms("2026-12-02T07:00:00Z"), false, zone));
    }

    @Test
    public void tomorrowUsesLocalTimeAcrossDaylightSavingChange() {
        TimeZone zone = TimeZone.getTimeZone("America/New_York");
        assertEquals(ms("2026-03-08T11:00:00Z"), ReminderTimes.nextDailyAt(
                ms("2026-03-07T13:00:00Z"), 7, 0, 0, false, zone));
    }

    @Test
    public void snoozeThatCrossesLocalMidnightIsOutsideToday() {
        TimeZone zone = TimeZone.getTimeZone("Asia/Shanghai");
        long fiveToMidnight = ms("2026-12-02T15:55:00Z");
        assertFalse(ReminderTimes.sameDay(fiveToMidnight,
                fiveToMidnight + ReminderTimes.SNOOZE_DELAY_MS, zone));
    }

    private static long ms(String instant) {
        return Instant.parse(instant).toEpochMilli();
    }
}
