package com.tastin.checkin;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class ReminderActivity extends AppCompatActivity {
    private static final String WECHAT_PACKAGE = "com.tencent.mm";

    private ReminderScheduler reminder;
    private TextView status;
    private Button time, toggle, notifications, complete;
    private boolean scheduled;

    private final ActivityResultLauncher<String> requestNotifications = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> restoreAndRefresh());
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsChanged =
            (prefs, key) -> refresh();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reminder);
        reminder = new ReminderScheduler(this);
        ReminderReceiver.createChannel(this);

        status = findViewById(R.id.reminder_status);
        time = findViewById(R.id.reminder_time);
        toggle = findViewById(R.id.reminder_toggle);
        notifications = findViewById(R.id.reminder_notifications);
        complete = findViewById(R.id.reminder_mark_complete);
        findViewById(R.id.reminder_back).setOnClickListener(view -> finish());
        time.setOnClickListener(view -> chooseTime());
        toggle.setOnClickListener(view -> toggleReminder());
        notifications.setOnClickListener(view -> openNotificationSettings());
        complete.setOnClickListener(view -> confirmCompletion());
        findViewById(R.id.reminder_open_wechat).setOnClickListener(view -> openWechat());
    }

    @Override
    protected void onStart() {
        super.onStart();
        reminder.addSettingsListener(settingsChanged);
    }

    @Override
    protected void onResume() {
        super.onResume();
        restoreAndRefresh();
    }

    @Override
    protected void onStop() {
        reminder.removeSettingsListener(settingsChanged);
        super.onStop();
    }

    private void chooseTime() {
        new TimePickerDialog(this, (picker, hour, minute) -> {
            reminder.setTime(hour, minute);
            restoreAndRefresh();
        }, reminder.hour(), reminder.minute(), true).show();
    }

    private void toggleReminder() {
        boolean enabled = !reminder.enabled();
        reminder.setEnabled(enabled);
        restoreAndRefresh();
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void confirmCompletion() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.reminder_confirm_complete)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.reminder_complete, (dialog, which) -> {
                    reminder.completeToday();
                    restoreAndRefresh();
                }).show();
    }

    private void restoreAndRefresh() {
        scheduled = reminder.restore();
        refresh();
    }

    private void refresh() {
        boolean enabled = reminder.enabled();
        boolean completed = reminder.completedToday();
        boolean canNotify = ReminderReceiver.notificationsEnabled(this);

        String dailyTime = String.format(Locale.getDefault(), "%02d:%02d",
                reminder.hour(), reminder.minute());
        time.setText(getString(R.string.reminder_daily_time, dailyTime));
        toggle.setText(enabled ? R.string.reminder_turn_off : R.string.reminder_turn_on);
        complete.setText(completed ? R.string.reminder_completed : R.string.reminder_complete);
        complete.setEnabled(!completed);
        notifications.setVisibility(enabled && !canNotify ? View.VISIBLE : View.GONE);

        StringBuilder message = new StringBuilder();
        if (!enabled) {
            message.append(getText(R.string.reminder_disabled));
        } else if (!scheduled) {
            message.append(getText(R.string.reminder_schedule_failed));
        } else {
            String next = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(new Date(reminder.nextAt()));
            message.append(getString(R.string.reminder_next, next));
        }
        if (enabled && !canNotify) {
            message.append('\n').append(getText(R.string.reminder_notifications_blocked));
        } else if (enabled && scheduled && !reminder.canScheduleExactly()) {
            message.append('\n').append(getText(R.string.reminder_may_be_delayed));
        }
        status.setText(message);
    }

    private void openNotificationSettings() {
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null && manager.areNotificationsEnabled()) {
                intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderReceiver.CHANNEL_ID);
            } else {
                intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            }
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        } else {
            intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null));
        }
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.reminder_notifications_blocked, Toast.LENGTH_LONG).show();
        }
    }

    private void openWechat() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(WECHAT_PACKAGE);
        if (intent != null) {
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException ignored) {
                // 微信可能在按钮按下前已经被卸载。
            }
        }
        Toast.makeText(this, R.string.reminder_wechat_unavailable, Toast.LENGTH_LONG).show();
    }
}
