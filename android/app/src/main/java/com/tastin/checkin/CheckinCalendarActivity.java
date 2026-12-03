package com.tastin.checkin;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

public final class CheckinCalendarActivity extends AppCompatActivity {
    private static final String SELECTED_DATE = "selected_date";
    private static final int TEXT_DARK = Color.rgb(24, 26, 31);
    private static final int TEXT_MUTED = Color.rgb(139, 146, 158);
    private static final int BRAND_RED = Color.rgb(200, 50, 40);

    private Config config;
    private ReminderScheduler reminder;
    private GridLayout grid;
    private TextView monthTitle, stats, detail;
    private Button editRecord;
    private Calendar today, selected;
    private Set<String> manualDays;
    private Set<String> successfulDays;
    private final SharedPreferences.OnSharedPreferenceChangeListener recordsChanged = (prefs, key) -> {
        if (ReminderScheduler.COMPLETED_DAYS.equals(key) || Config.K_SUCCESS_DAYS.equals(key)) {
            refresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkin_calendar);
        config = new Config(this);
        reminder = new ReminderScheduler(this);
        today = CheckinCalendarDates.today();
        selected = savedInstanceState == null ? null
                : CheckinCalendarDates.fromKey(savedInstanceState.getString(SELECTED_DATE));
        if (selected == null) selected = today;
        successfulDays = config.successfulCheckinDays();

        grid = findViewById(R.id.calendar_grid);
        monthTitle = findViewById(R.id.calendar_month);
        stats = findViewById(R.id.calendar_stats);
        detail = findViewById(R.id.calendar_detail);
        editRecord = findViewById(R.id.calendar_edit_record);
        findViewById(R.id.calendar_back).setOnClickListener(view -> finish());
        findViewById(R.id.calendar_today).setOnClickListener(view -> select(CheckinCalendarDates.today()));
        findViewById(R.id.calendar_previous).setOnClickListener(view -> moveMonth(-1));
        findViewById(R.id.calendar_next).setOnClickListener(view -> moveMonth(1));
        editRecord.setOnClickListener(view -> {
            String day = ReminderTimes.dayKey(selected);
            reminder.setCalendarCompletion(day, !manualDays.contains(day));
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        reminder.addSettingsListener(recordsChanged);
        config.addCheckinListener(recordsChanged);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onStop() {
        reminder.removeSettingsListener(recordsChanged);
        config.removeCheckinListener(recordsChanged);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(SELECTED_DATE, ReminderTimes.dayKey(selected));
    }

    private void moveMonth(int offset) {
        Calendar month = CheckinCalendarDates.monthOf(selected);
        month.add(Calendar.MONTH, offset);
        select(month);
    }

    private void select(Calendar day) {
        selected = day;
        render();
    }

    private void refresh() {
        manualDays = reminder.completedDays();
        successfulDays = config.successfulCheckinDays();
        render();
    }

    private void render() {
        today = CheckinCalendarDates.today();
        Calendar month = CheckinCalendarDates.monthOf(selected);
        monthTitle.setText(getString(R.string.calendar_month, month.get(Calendar.YEAR),
                month.get(Calendar.MONTH) + 1));
        Set<String> recorded = new HashSet<>(manualDays);
        recorded.addAll(successfulDays);
        stats.setText(getString(R.string.calendar_stats, CheckinCalendarDates.monthCount(recorded, month),
                CheckinCalendarDates.currentStreak(recorded, today)));
        renderGrid(month);
        renderSelection();
    }

    private void renderGrid(Calendar month) {
        grid.removeAllViews();
        String[] weekdays = getResources().getStringArray(R.array.calendar_weekdays);
        for (int column = 0; column < weekdays.length; column++) {
            TextView label = addCell(0, column, 28);
            label.setText(weekdays[column]);
            label.setTextColor(TEXT_MUTED);
        }

        String selectedKey = ReminderTimes.dayKey(selected);
        String todayKey = ReminderTimes.dayKey(today);
        int first = CheckinCalendarDates.firstColumn(month);
        int length = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        int cells = ((first + length + 6) / 7) * 7;
        for (int index = 0; index < cells; index++) {
            TextView cell = addCell(1 + index / 7, index % 7, 44);
            int number = index - first + 1;
            if (number < 1 || number > length) {
                cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                continue;
            }
            Calendar day = CheckinCalendarDates.date(month.get(Calendar.YEAR),
                    month.get(Calendar.MONTH), number);
            String key = ReminderTimes.dayKey(day);
            boolean signed = successfulDays.contains(key) || manualDays.contains(key);
            cell.setTag(key);
            cell.setText(signed ? getString(R.string.calendar_checked_day, number)
                    : String.valueOf(number));
            cell.setTextColor(signed ? BRAND_RED : (day.after(today) ? TEXT_MUTED : TEXT_DARK));
            if (key.equals(todayKey)) cell.setTypeface(Typeface.DEFAULT_BOLD);
            cell.setBackgroundResource(R.drawable.calendar_day_background);
            cell.setActivated(signed);
            cell.setSelected(key.equals(selectedKey));
            cell.setContentDescription(getString(R.string.calendar_day_detail, label(day), status(day)));
            cell.setOnClickListener(view -> select(day));
        }
    }

    private TextView addCell(int row, int column, int heightDp) {
        TextView cell = new TextView(this);
        cell.setGravity(Gravity.CENTER);
        cell.setTextSize(14);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(row), GridLayout.spec(column, 1f));
        params.width = 0;
        float density = getResources().getDisplayMetrics().density;
        params.height = Math.round(heightDp * density);
        int gap = Math.round(2 * density);
        params.setMargins(gap, gap, gap, gap);
        grid.addView(cell, params);
        return cell;
    }

    private void renderSelection() {
        String day = ReminderTimes.dayKey(selected);
        detail.setText(getString(R.string.calendar_day_detail, label(selected), status(selected)));
        boolean manual = manualDays.contains(day);
        editRecord.setVisibility(!selected.after(today) && (manual || !successfulDays.contains(day))
                ? View.VISIBLE : View.GONE);
        editRecord.setText(manual ? R.string.calendar_remove_record : R.string.calendar_add_record);
    }

    private String label(Calendar day) {
        return getString(R.string.calendar_date, day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1,
                day.get(Calendar.DAY_OF_MONTH));
    }

    private CharSequence status(Calendar day) {
        String key = ReminderTimes.dayKey(day);
        if (successfulDays.contains(key)) return getText(R.string.calendar_success);
        if (manualDays.contains(key)) return getText(R.string.calendar_manual);
        return getText(day.after(today) ? R.string.calendar_future : R.string.calendar_unrecorded);
    }
}
