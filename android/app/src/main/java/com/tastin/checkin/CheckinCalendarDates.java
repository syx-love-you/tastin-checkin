package com.tastin.checkin;

import java.util.Calendar;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;

final class CheckinCalendarDates {
    private static final Pattern DAY_KEY = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    private CheckinCalendarDates() {}

    static Calendar today() {
        Calendar local = Calendar.getInstance(TimeZone.getDefault(), Locale.ROOT);
        local.setTimeInMillis(System.currentTimeMillis());
        return date(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH));
    }

    /** 日期运算使用 UTC 日历，避免跨夏令时或修改手机时区时改写已有日期。 */
    static Calendar date(int year, int month, int dayOfMonth) {
        Calendar date = Calendar.getInstance(UTC, Locale.ROOT);
        date.clear();
        date.setLenient(false);
        date.set(year, month, dayOfMonth);
        return date;
    }

    static Calendar fromKey(String key) {
        if (key == null || !DAY_KEY.matcher(key).matches()) return null;
        Calendar date = date(Integer.parseInt(key.substring(0, 4)),
                Integer.parseInt(key.substring(5, 7)) - 1, Integer.parseInt(key.substring(8, 10)));
        try {
            date.getTimeInMillis();
            return date;
        } catch (IllegalArgumentException invalidDate) {
            return null;
        }
    }

    static Calendar monthOf(Calendar day) {
        return date(day.get(Calendar.YEAR), day.get(Calendar.MONTH), 1);
    }

    static int firstColumn(Calendar month) {
        return (month.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    static int monthCount(Set<String> days, Calendar month) {
        String monthKey = ReminderTimes.dayKey(month).substring(0, 7) + "-";
        int count = 0;
        for (String day : days) {
            if (day.startsWith(monthKey)) count++;
        }
        return count;
    }

    static int currentStreak(Set<String> days, Calendar today) {
        Calendar day = (Calendar) today.clone();
        if (!days.contains(ReminderTimes.dayKey(day))) day.add(Calendar.DAY_OF_MONTH, -1);
        int count = 0;
        while (days.contains(ReminderTimes.dayKey(day))) {
            count++;
            day.add(Calendar.DAY_OF_MONTH, -1);
        }
        return count;
    }
}
