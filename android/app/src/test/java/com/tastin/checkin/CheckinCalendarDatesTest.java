package com.tastin.checkin;

import org.junit.Test;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Arrays;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class CheckinCalendarDatesTest {
    @Test
    public void leapMonthStartsThursdayAndHas29Days() {
        Calendar month = CheckinCalendarDates.fromKey("2024-02-01");
        assertEquals(3, CheckinCalendarDates.firstColumn(month));
        assertEquals(29, month.getActualMaximum(Calendar.DAY_OF_MONTH));
        assertNotNull(CheckinCalendarDates.fromKey("2024-02-29"));
        assertNull(CheckinCalendarDates.fromKey("2025-02-29"));
    }

    @Test
    public void streakAcrossMonthsAllowsTodayToStillBeOpen() {
        Set<String> days = new HashSet<>(Arrays.asList("2026-11-30", "2026-12-01", "2026-12-02"));
        Calendar today = CheckinCalendarDates.fromKey("2026-12-03");
        assertEquals(2, CheckinCalendarDates.monthCount(days, CheckinCalendarDates.monthOf(today)));
        assertEquals(3, CheckinCalendarDates.currentStreak(days, today));
        days.remove("2026-12-02");
        assertEquals(0, CheckinCalendarDates.currentStreak(days, today));
    }
}
