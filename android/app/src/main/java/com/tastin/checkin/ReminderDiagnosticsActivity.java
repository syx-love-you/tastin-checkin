package com.tastin.checkin;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.text.DateFormat;
import java.util.Date;

public final class ReminderDiagnosticsActivity extends AppCompatActivity {
    private ReminderScheduler reminder;
    private TextView checks;
    private TextView history;
    private TextView result;
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsChanged =
            (prefs, key) -> refresh();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reminder_diagnostics);
        reminder = new ReminderScheduler(this);
        ReminderReceiver.createChannel(this);
        checks = findViewById(R.id.diagnostics_checks);
        history = findViewById(R.id.diagnostics_history);
        result = findViewById(R.id.diagnostics_result);
        findViewById(R.id.diagnostics_back).setOnClickListener(view -> finish());
        findViewById(R.id.diagnostics_settings).setOnClickListener(view ->
                ReminderReceiver.openNotificationSettings(this));
        findViewById(R.id.diagnostics_send_test).setOnClickListener(view -> sendTest());
    }

    @Override
    protected void onStart() {
        super.onStart();
        reminder.addSettingsListener(settingsChanged);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onStop() {
        reminder.removeSettingsListener(settingsChanged);
        super.onStop();
    }

    private void sendTest() {
        boolean sent = reminder.sendTestNotification();
        result.setText(sent ? R.string.diagnostics_test_sent : R.string.diagnostics_test_failed);
        result.setVisibility(View.VISIBLE);
        refresh();
    }

    private void refresh() {
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM);
        ReminderReceiver.NotificationAccess access = ReminderReceiver.notificationAccess(this);
        long nextAt = reminder.enabled() ? reminder.nextAt() : 0L;
        checks.setText(TextUtils.join("\n", new String[] {
                getString(R.string.diagnostics_reminder_state, getString(reminder.enabled()
                        ? R.string.diagnostics_enabled : R.string.diagnostics_disabled)),
                getString(R.string.diagnostics_notification_state, getString(access.label)),
                getString(R.string.diagnostics_exact_alarm, getString(reminder.canScheduleExactly()
                        ? R.string.diagnostics_exact_available : R.string.diagnostics_exact_delayed)),
                getString(R.string.diagnostics_next, nextAt > 0L
                        ? format.format(new Date(nextAt)) : getString(R.string.diagnostics_no_schedule))
        }));
        history.setText(TextUtils.join("\n", new String[] {
                getString(R.string.diagnostics_last_alarm, formatHistory(format, reminder.lastAlarmAt())),
                getString(R.string.diagnostics_last_notification,
                        formatHistory(format, reminder.lastNotificationAt())),
                getString(R.string.diagnostics_last_test,
                        formatHistory(format, reminder.lastTestNotificationAt()))
        }));
    }

    private String formatHistory(DateFormat format, long time) {
        return time > 0L ? format.format(new Date(time)) : getString(R.string.diagnostics_no_history);
    }
}
