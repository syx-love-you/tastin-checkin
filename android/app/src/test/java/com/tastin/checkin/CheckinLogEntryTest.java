package com.tastin.checkin;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CheckinLogEntryTest {
    @Test
    public void openingAfterBackgroundFailuresShowsOneAutomaticResult() {
        List<CheckinLogEntry> entries = CheckinLogEntry.summarize(List.of(
                "2026-12-09 09:30|打开应用｜签到成功",
                "2026-12-09 08:00|✗ 重试｜网络异常",
                "2026-12-09 07:00|✗ 定时｜网络异常"));

        assertEquals(1, entries.size());
        CheckinLogEntry result = entries.get(0);
        assertFalse(result.failed);
        assertEquals("09:30", result.time);
        assertEquals("自动签到 · 3 次｜打开应用｜签到成功", result.displayMessage());
    }

    @Test
    public void latestFailureReasonRemainsWhenNoAutomaticAttemptSucceeded() {
        List<CheckinLogEntry> entries = CheckinLogEntry.summarize(List.of(
                "2026-12-09 10:00|✗打开应用｜登录已失效",
                "2026-12-09 09:00|✗ 重试｜网络异常",
                "2026-12-08 07:00|定时｜签到成功",
                "2026-12-08 06:00|✗ 补签｜网络异常"));

        assertEquals(2, entries.size());
        assertTrue(entries.get(0).failed);
        assertEquals("自动签到 · 2 次｜打开应用｜登录已失效", entries.get(0).displayMessage());
        assertEquals("2026-12-08", entries.get(1).day);
        assertFalse(entries.get(1).failed);
        assertEquals("自动签到 · 2 次｜定时｜签到成功", entries.get(1).displayMessage());
    }

    @Test
    public void automaticSuccessSurvivesLaterFailureAndManualEntriesStaySeparate() {
        List<CheckinLogEntry> entries = CheckinLogEntry.summarize(List.of(
                "2026-12-09 11:00|手动｜签到成功",
                "2026-12-09 10:00|✗ 重试｜网络异常",
                "2026-12-09 09:30|✗ 手动｜网络异常",
                "旧版日志中未带时间戳的换行残片",
                "2026-12-09 09:00|补签｜签到成功",
                "2026-12-09 07:00|✗ 定时｜网络异常"));

        assertEquals(3, entries.size());
        assertEquals("手动｜签到成功", entries.get(0).displayMessage());
        assertTrue(entries.get(1).failed);
        assertEquals("手动｜网络异常", entries.get(1).displayMessage());
        assertEquals("09:00", entries.get(2).time);
        assertFalse(entries.get(2).failed);
        assertEquals("自动签到 · 3 次｜补签｜签到成功", entries.get(2).displayMessage());
    }
}
