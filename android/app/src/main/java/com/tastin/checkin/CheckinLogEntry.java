package com.tastin.checkin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CheckinLogEntry {
    static final String FAILURE_PREFIX = "✗ ";
    private static final Pattern LOG_LINE = Pattern.compile(
            "([0-9]{4}-[0-9]{2}-[0-9]{2}) ((?:[01][0-9]|2[0-3]):[0-5][0-9])\\|(.+)");

    final String day;
    final String time;
    final String message;
    final boolean failed;
    private int automaticCount;

    private CheckinLogEntry(String day, String time, String message, boolean failed) {
        this.day = day;
        this.time = time;
        this.message = message;
        this.failed = failed;
    }

    static CheckinLogEntry parse(String line) {
        Matcher match = LOG_LINE.matcher(line);
        if (!match.matches()) return null;
        String message = match.group(3).trim();
        boolean failed = message.startsWith("✗");
        if (failed) message = message.substring(1).trim();
        if (message.isEmpty()) return null;
        return new CheckinLogEntry(match.group(1), match.group(2), message, failed);
    }

    private boolean isAutomatic() {
        return message.startsWith("定时｜") || message.startsWith("补签｜")
                || message.startsWith("重试｜") || message.startsWith("打开应用｜");
    }

    String displayMessage() {
        return automaticCount > 1 ? "自动签到 · " + automaticCount + " 次｜" + message : message;
    }

    /** 输入按写入时间从新到旧。当天有成功时保留最近的成功，否则保留最近的失败。 */
    static List<CheckinLogEntry> summarize(List<String> lines) {
        List<CheckinLogEntry> entries = new ArrayList<>();
        Map<String, CheckinLogEntry> automaticByDay = new HashMap<>();
        for (String line : lines) {
            CheckinLogEntry entry = parse(line);
            if (entry == null) continue;
            if (!entry.isAutomatic()) {
                entries.add(entry);
                continue;
            }

            CheckinLogEntry summary = automaticByDay.get(entry.day);
            if (summary == null || (summary.failed && !entry.failed)) {
                if (summary != null) entries.remove(summary);
                entry.automaticCount = summary == null ? 1 : summary.automaticCount + 1;
                automaticByDay.put(entry.day, entry);
                entries.add(entry);
            } else {
                summary.automaticCount++;
            }
        }
        return entries;
    }
}
