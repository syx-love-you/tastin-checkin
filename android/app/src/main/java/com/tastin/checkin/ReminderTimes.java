package com.tastin.checkin;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

final class ReminderTimes {
    static final long SNOOZE_DELAY_MS = 10 * 60_000L;

    private ReminderTimes() {}

    static long nextDailyAt(long now, int hour, int minute, long previousAt,
                            boolean doneForToday, TimeZone zone) {
        Calendar day = Calendar.getInstance(zone, Locale.ROOT);
        day.setTimeInMillis(now);
        long todayAt = atTime(day, hour, minute);
        if (!doneForToday && (todayAt > now || todayAt == previousAt)) {
            return todayAt;
        }
        day.add(Calendar.DAY_OF_MONTH, 1);
        return atTime(day, hour, minute);
    }

    private static long atTime(Calendar day, int hour, int minute) {
        Calendar time = (Calendar) day.clone();
        time.set(Calendar.HOUR_OF_DAY, hour);
        time.set(Calendar.MINUTE, minute);
        time.set(Calendar.SECOND, 0);
        time.set(Calendar.MILLISECOND, 0);
        return time.getTimeInMillis();
    }

    static String localDay(long at, TimeZone zone) {
        Calendar time = Calendar.getInstance(zone, Locale.ROOT);
        time.setTimeInMillis(at);
        return dayKey(time);
    }

    static String dayKey(Calendar day) {
        return String.format(Locale.ROOT, "%04d-%02d-%02d", day.get(Calendar.YEAR),
                day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH));
    }

    static boolean sameDay(long first, long second, TimeZone zone) {
        return localDay(first, zone).equals(localDay(second, zone));
    }
}
