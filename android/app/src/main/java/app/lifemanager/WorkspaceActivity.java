package app.lifemanager;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WorkspaceActivity extends Activity {
    private static final String[] TABS = {"Today", "Plan", "Money", "Grow", "More"};
    private static final String[] PLAN = {LocalDatabase.TASK, LocalDatabase.STUDY,
            LocalDatabase.TIMETABLE, LocalDatabase.EVENT, LocalDatabase.GOAL};
    private static final String[] GROWTH = {LocalDatabase.SKILL, LocalDatabase.EDUCATION};
    private static final String[] CURRENCIES = {"USD", "EUR", "GBP", "INR", "CAD", "AUD"};
    private static final String DATE_FORMAT = "yyyy-MM-dd";
    private static final int BLUE = Color.rgb(53, 99, 233);
    private static final int TEAL = Color.rgb(12, 137, 126);
    private static final int ORANGE = Color.rgb(207, 117, 35);
    private static final int PURPLE = Color.rgb(125, 83, 200);
    private LocalDatabase database;
    private SharedPreferences preferences;
    private LinearLayout content;
    private LinearLayout nav;
    private ExecutorService worker;
    private int tab;
    private String category;
    private boolean dark;

    private int bg() { return dark ? Color.rgb(18, 22, 30) : Color.rgb(244, 246, 251); }
    private int surface() { return dark ? Color.rgb(31, 37, 49) : Color.WHITE; }
    private int ink() { return dark ? Color.rgb(241, 244, 250) : Color.rgb(25, 35, 58); }
    private int muted() { return dark ? Color.rgb(166, 177, 195) : Color.rgb(105, 116, 139); }

    @Override
    protected void onCreate(Bundle state) {
        preferences = getSharedPreferences("life-manager", MODE_PRIVATE);
        dark = preferences.getBoolean("dark_mode", false);
        setTheme(dark ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(state);
        database = new LocalDatabase(this);
        worker = Executors.newSingleThreadExecutor();
        getWindow().setStatusBarColor(bg());
        getWindow().setNavigationBarColor(surface());
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        buildShell();
        render();
        rescheduleReminders();
    }
    @Override
    protected void onDestroy() {
        worker.shutdown();
        database.close();
        super.onDestroy();
    }

    private void buildShell() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(bg());
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(24));
        content.setBackgroundColor(bg());
        scroll.addView(content);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(dp(4), dp(5), dp(4), dp(7));
        nav.setBackgroundColor(surface());
        shell.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        setContentView(shell);
    }

    private void render() {
        content.removeAllViews();
        String title = category == null ? TABS[tab] : categoryName(category);
        if (tab == 0) {
            String name = preferences.getString("profile_name", "").trim();
            title = category == null ? (name.isEmpty() ? "Your day, in focus" : "Hello, " + name) : title;
        }
        label(content, "LIFE MANAGER", 12, BLUE, true);
        label(content, title, 28, ink(), true).setPadding(0, dp(5), 0, dp(2));
        label(content, LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())),
                14, muted(), false).setPadding(0, 0, 0, dp(14));
        if (category != null) {
            renderCategory(category);
        } else if (tab == 0) {
            renderToday();
        } else if (tab == 1) {
            renderPlan();
        } else if (tab == 2) {
            renderMoney();
        } else if (tab == 3) {
            renderGrowth();
        } else {
            renderMore();
        }
        renderNavigation();
    }

    private void renderNavigation() {
        nav.removeAllViews();
        for (int index = 0; index < TABS.length; index++) {
            final int selected = index;
            Button item = button(TABS[index], index == tab);
            item.setTextSize(12);
            item.setMinHeight(dp(42));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            params.setMargins(dp(3), 0, dp(3), 0);
            nav.addView(item, params);
            item.setOnClickListener(view -> {
                tab = selected;
                category = null;
                render();
            });
        }
    }

    private void renderToday() {
        LinearLayout summary = row(content);
        metric(summary, "SAVINGS", money(savingsBalance()), BLUE);
        metric(summary, "INCOME", money(database.totalCents(LocalDatabase.INCOME, null, true)), TEAL);
        LinearLayout second = row(content);
        metric(second, "EXPENSES", money(database.totalCents(LocalDatabase.EXPENSE, null, true)), ORANGE);
        metric(second, "TASKS", database.countCompleted(LocalDatabase.TASK) + " / "
                + database.count(LocalDatabase.TASK), PURPLE);
        section("Today’s priorities");
        buttonRow(content, "Daily activity report", "Add", () -> openEditor(LocalDatabase.ACTIVITY, null));
        buttonRow(content, "Task", "Add", () -> openEditor(LocalDatabase.TASK, null));
        List<LocalDatabase.Entry> due = database.due(LocalDate.now().toString());
        if (due.isEmpty()) {
            empty("Nothing due today", "Add a task, study session or activity to start planning.");
        } else {
            for (LocalDatabase.Entry entry : due) {
                entryCard(entry);
            }
        }
        section("Recent daily reports");
        List<LocalDatabase.Entry> reports = database.list(LocalDatabase.ACTIVITY);
        if (reports.isEmpty()) {
            empty("No activity reports yet", "Record what you worked on and the time you spent.");
        } else {
            for (int index = 0; index < Math.min(3, reports.size()); index++) {
                entryCard(reports.get(index));
            }
        }
    }

    private void renderPlan() {
        section("Planning");
        for (String type : PLAN) {
            buttonRow(content, categoryName(type), database.count(type) + " records", () -> openCategory(type));
        }
        section("Upcoming and open");
        int count = 0;
        for (String type : PLAN) {
            for (LocalDatabase.Entry entry : database.list(type)) {
                if (!entry.completed) {
                    entryCard(entry);
                    count++;
                    if (count == 12) return;
                }
            }
        }
        if (count == 0) empty("No upcoming items", "Tasks, study, timetable, events and goals appear here.");
    }

    private void renderMoney() {
        LinearLayout first = row(content);
        metric(first, "SAVINGS BALANCE", money(savingsBalance()), BLUE);
        metric(first, "INCOME", money(database.totalCents(LocalDatabase.INCOME, null, true)), TEAL);
        LinearLayout second = row(content);
        metric(second, "EXPENSES", money(database.totalCents(LocalDatabase.EXPENSE, null, true)), ORANGE);
        metric(second, "NET", money(database.totalCents(LocalDatabase.INCOME, null, true)
                - database.totalCents(LocalDatabase.EXPENSE, null, true)), PURPLE);
        section("Money management");
        for (String type : new String[]{LocalDatabase.SAVINGS, LocalDatabase.INCOME, LocalDatabase.EXPENSE}) {
            buttonRow(content, categoryName(type), database.count(type) + " records", () -> openCategory(type));
        }
        section("Optional cloud savings");
        buttonRow(content, "Connect or manage backend account", "Open", () ->
                startActivity(new Intent(this, MainActivity.class)));
        label(content, "Planning records stay on this device. The included backend supports account sign-in and savings transactions.",
                13, muted(), false).setPadding(0, dp(6), 0, 0);
    }

    private void renderGrowth() {
        for (String type : GROWTH) {
            buttonRow(content, categoryName(type), database.count(type) + " records", () -> openCategory(type));
        }
        section("Recent learning");
        int count = 0;
        for (String type : GROWTH) {
            for (LocalDatabase.Entry entry : database.list(type)) {
                entryCard(entry);
                if (++count == 10) return;
            }
        }
        if (count == 0) empty("Growth starts with a plan", "Track a skill, course or qualification and update its progress.");
    }

    private void renderMore() {
        section("Review");
        buttonRow(content, "Progress analytics and history", "View", this::showAnalytics);
        buttonRow(content, "Daily reports", "View", () -> openCategory(LocalDatabase.ACTIVITY));
        buttonRow(content, "Profile and preferences", "Open", this::showSettings);
        section("Data and reminders");
        buttonRow(content, "Export local data", "Backup", this::exportBackup);
        buttonRow(content, "Restore local data", "Restore", this::importBackup);
        buttonRow(content, "Reminder permissions", "Settings", this::requestNotificationPermission);
    }

    private void renderCategory(String type) {
        LinearLayout tools = row(content);
        Button back = button("‹  Back", false);
        setWrapContent(back);
        tools.addView(back);
        back.setOnClickListener(view -> {
            category = null;
            render();
        });
        Button add = button("Add", true);
        setWrapContent(add);
        tools.addView(add);
        add.setOnClickListener(view -> openEditor(type, null));
        if (LocalDatabase.SAVINGS.equals(type)) {
            section("Available balance: " + money(savingsBalance()));
            label(content, "Only completed deposits and extras increase the balance. Withdrawals reduce it.",
                    13, muted(), false);
        }
        if (isProgressType(type)) {
            section("Average progress: " + percent(averageProgress(type)));
        }
        List<LocalDatabase.Entry> entries = database.list(type);
        if (entries.isEmpty()) {
            empty("No " + categoryName(type).toLowerCase(Locale.ROOT) + " yet",
                    "Add a record; it will be stored offline on this device.");
        } else {
            for (LocalDatabase.Entry entry : entries) entryCard(entry);
        }
    }

    private void entryCard(LocalDatabase.Entry entry) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(11), dp(11), dp(8));
        card.setBackground(background(surface(), 13));
        card.setElevation(dp(1));
        content.addView(card, margins(0, 4, 0, 7));
        LinearLayout heading = row(card);
        TextView title = label(heading, entry.title, 15, ink(), true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        label(heading, entry.completed ? "Done" : "Open", 12, entry.completed ? TEAL : ORANGE, true);
        String sub = entry.date + "  ·  " + categoryName(entry.category);
        if (entry.cents != 0) sub += "  ·  " + money(entry.cents);
        if (entry.quantity > 0) sub += "  ·  " + compact(entry.quantity) + " h";
        if (isProgressType(entry.category)) sub += "  ·  " + percent(entry.progress);
        label(card, sub, 12, muted(), false).setPadding(0, dp(4), 0, 0);
        if (!entry.details.isEmpty()) label(card, entry.details, 13, ink(), false)
                .setPadding(0, dp(4), 0, 0);
        LinearLayout actions = row(card);
        Button edit = button("Edit", false);
        setWrapContent(edit);
        actions.addView(edit);
        edit.setOnClickListener(view -> openEditor(entry.category, entry));
        if (isCompletable(entry.category)) {
            Button toggle = button(entry.completed ? "Reopen" : "Complete", false);
            setWrapContent(toggle);
            actions.addView(toggle);
            toggle.setOnClickListener(view -> runDb(() -> {
                database.setCompleted(entry.id, !entry.completed);
                return true;
            }, ignored -> render()));
        }
        if (LocalDatabase.EVENT.equals(entry.category)) {
            Button calendar = button("Calendar", false);
            setWrapContent(calendar);
            actions.addView(calendar);
            calendar.setOnClickListener(view -> addToCalendar(entry));
        }
        Button delete = button("Delete", false);
        setWrapContent(delete);
        actions.addView(delete);
        delete.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle("Delete record?")
                .setMessage("This action cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> runDb(() -> {
                    database.delete(entry.id);
                    cancelReminder(entry.id);
                    return true;
                }, ignored -> render())).show());
    }

    private void openEditor(String type, LocalDatabase.Entry old) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(5), dp(18), dp(4));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        EditText title = field("Title");
        title.setText(old == null ? "" : old.title);
        form.addView(title);

        Spinner kind = null;
        if (LocalDatabase.SAVINGS.equals(type)) {
            String[] kinds = {"DEPOSIT", "EXTRA", "WITHDRAWAL"};
            kind = spinner(kinds);
            int selected = old == null ? 0 : Arrays.asList(kinds).indexOf(old.kind);
            kind.setSelection(Math.max(0, selected));
            form.addView(kind);
        }

        EditText date = field("Date (YYYY-MM-DD)");
        date.setText(old == null ? LocalDate.now().toString() : old.date);
        date.setFocusable(false);
        form.addView(date);
        date.setOnClickListener(view -> pickDate(date));

        EditText amount = null;
        if (isMoneyType(type)) {
            amount = field("Amount");
            amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (old != null && old.cents != 0) {
                amount.setText(BigDecimal.valueOf(old.cents, 2).toPlainString());
            }
            form.addView(amount);
        }
        EditText hours = null;
        if (isTimeType(type)) {
            hours = field("Time spent (hours, optional)");
            hours.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (old != null && old.quantity > 0) hours.setText(compact(old.quantity));
            form.addView(hours);
        }
        EditText progress = null;
        if (isProgressType(type)) {
            progress = field("Progress (0-100%)");
            progress.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            progress.setText(old == null ? "0" : compact(old.progress));
            form.addView(progress);
        }
        EditText details = field("Notes / details");
        details.setSingleLine(false);
        details.setMinLines(2);
        details.setMaxLines(4);
        details.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        details.setText(old == null ? "" : old.details);
        form.addView(details);

        CheckBox completed = new CheckBox(this);
        completed.setText(LocalDatabase.SAVINGS.equals(type)
                ? "Completed (include in balance)" : "Mark as complete / posted");
        completed.setTextColor(ink());
        completed.setChecked(old == null ? defaultCompleted(type) : old.completed);
        form.addView(completed);

        CheckBox remind = null;
        if (supportsReminder(type)) {
            remind = new CheckBox(this);
            remind.setText("Remind me on this date at 9:00 AM");
            remind.setTextColor(ink());
            remind.setChecked(old != null && old.reminderAt > System.currentTimeMillis());
            form.addView(remind);
        }
        Spinner finalKind = kind;
        EditText finalAmount = amount;
        EditText finalHours = hours;
        EditText finalProgress = progress;
        CheckBox finalRemind = remind;

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle((old == null ? "Add " : "Edit ") + categoryName(type).toLowerCase(Locale.ROOT))
                .setView(scroll).setNegativeButton("Cancel", null)
                .setPositiveButton(old == null ? "Save" : "Update", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                String name = title.getText().toString().trim();
                if (name.isEmpty() || name.length() > 120) {
                    throw new IllegalArgumentException("Enter a title (up to 120 characters).");
                }
                LocalDate entryDate = LocalDate.parse(date.getText().toString().trim());
                String note = details.getText().toString().trim();
                if (note.length() > 2000) throw new IllegalArgumentException("Notes can contain up to 2,000 characters.");
                long cents = finalAmount == null ? 0 : parseCents(finalAmount.getText().toString());
                if (finalAmount != null && cents <= 0) throw new IllegalArgumentException("Enter an amount greater than zero.");
                double quantity = finalHours == null ? 0 : parseNonNegative(finalHours.getText().toString(), "time");
                if (quantity > 24) throw new IllegalArgumentException("Time must not exceed 24 hours.");
                double percent = finalProgress == null ? 0 : parseNonNegative(finalProgress.getText().toString(), "progress");
                if (percent > 100) throw new IllegalArgumentException("Progress must be between 0 and 100.");
                String kindValue = finalKind == null ? type : (String) finalKind.getSelectedItem();
                if (LocalDatabase.SAVINGS.equals(type) && completed.isChecked()) {
                    long balance = savingsBalance();
                    if (old != null && old.completed) balance -= savingsDelta(old);
                    balance += savingsDelta(kindValue, cents);
                    if (balance < 0) throw new IllegalArgumentException("Withdrawal exceeds the completed savings balance.");
                }
                long reminderAt = finalRemind != null && finalRemind.isChecked()
                        ? reminderTime(entryDate) : 0;
                runDb(() -> {
                    long id = old == null
                            ? database.insert(type, kindValue, name, note, entryDate.toString(), cents,
                                    quantity, percent, completed.isChecked(), reminderAt)
                            : old.id;
                    if (old != null) {
                        database.update(id, type, kindValue, name, note, entryDate.toString(), cents,
                                quantity, percent, completed.isChecked(), reminderAt);
                    }
                    LocalDatabase.Entry saved = database.get(id);
                    if (saved != null && saved.reminderAt > System.currentTimeMillis()) {
                        MainActivity.scheduleReminder(this, saved);
                    } else {
                        cancelReminder(id);
                    }
                    return true;
                }, ignoredResult -> {
                    dialog.dismiss();
                    if (reminderAt > 0) requestNotificationPermission();
                    render();
                });
            } catch (IllegalArgumentException e) {
                toast(e.getMessage());
            } catch (Exception e) {
                toast("Choose a valid date in YYYY-MM-DD format.");
            }
        }));
        dialog.show();
    }

    private void pickDate(EditText input) {
        LocalDate initial;
        try {
            initial = LocalDate.parse(input.getText().toString());
        } catch (Exception e) {
            initial = LocalDate.now();
        }
        new DatePickerDialog(this, (picker, year, month, day) ->
                input.setText(LocalDate.of(year, month + 1, day).toString()),
                initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth()).show();
    }

    private long reminderTime(LocalDate date) {
        long scheduled = date.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return scheduled > System.currentTimeMillis() ? scheduled : System.currentTimeMillis() + 60_000;
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7103);
        } else {
            Toast.makeText(this, "Reminder notifications are enabled.", Toast.LENGTH_SHORT).show();
        }
    }

    private void rescheduleReminders() {
        runDb(() -> {
            for (LocalDatabase.Entry entry : database.remindersAfter(System.currentTimeMillis())) {
                MainActivity.scheduleReminder(this, entry);
            }
            return true;
        }, ignored -> { });
    }

    private void cancelReminder(long id) {
        Intent intent = new Intent(this, ReminderReceiver.class).setAction("app.lifemanager.REMINDER." + id);
        PendingIntent pending = PendingIntent.getBroadcast(this, (int) id, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (pending != null && alarms != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
    }

    private void showAnalytics() {
        content.removeAllViews();
        label(content, "Progress analytics", 27, ink(), true);
        Button back = button("‹  More", false);
        setWrapContent(back);
        content.addView(back);
        back.setOnClickListener(view -> {
            tab = 4;
            render();
        });
        section("Money");
        metric(row(content), "SAVINGS", money(savingsBalance()), BLUE);
        metric(row(content), "INCOME", money(database.totalCents(LocalDatabase.INCOME, null, true)), TEAL);
        metric(row(content), "EXPENSES", money(database.totalCents(LocalDatabase.EXPENSE, null, true)), ORANGE);
        section("Progress");
        for (String type : new String[]{LocalDatabase.TASK, LocalDatabase.GOAL, LocalDatabase.SKILL,
                LocalDatabase.EDUCATION, LocalDatabase.STUDY}) {
            long all = database.count(type);
            long done = database.countCompleted(type);
            String value = all == 0 ? "No records yet" : done + " completed of " + all
                    + " · " + percent((double) done / all * 100);
            label(content, categoryName(type) + "  " + value, 14, ink(), false)
                    .setPadding(0, dp(7), 0, dp(7));
        }
        section("Recent history");
        List<LocalDatabase.Entry> recent = database.recent(50);
        if (recent.isEmpty()) {
            empty("No history yet", "Saved records will appear here.");
        } else {
            for (LocalDatabase.Entry entry : recent) entryCard(entry);
        }
    }

    private void showSettings() {
        content.removeAllViews();
        label(content, "Profile & settings", 27, ink(), true);
        Button back = button("‹  More", false);
        setWrapContent(back);
        content.addView(back);
        back.setOnClickListener(view -> {
            tab = 4;
            render();
        });
        section("Profile");
        String name = preferences.getString("profile_name", "").trim();
        String email = preferences.getString("profile_email", "").trim();
        label(content, name.isEmpty() ? "Add your name" : name, 18, ink(), true);
        label(content, email.isEmpty() ? "No email set" : email, 14, muted(), false)
                .setPadding(0, dp(4), 0, dp(8));
        buttonRow(content, "Edit profile", "Edit", this::editProfile);
        section("Preferences");
        buttonRow(content, "Currency", preferences.getString("currency", "USD"), this::chooseCurrency);
        buttonRow(content, "Appearance", dark ? "Dark mode" : "Light mode", this::toggleTheme);
        buttonRow(content, "Backend savings account", "Connect", () ->
                startActivity(new Intent(this, MainActivity.class)));
        section("Your data");
        buttonRow(content, "Export backup", "JSON", this::exportBackup);
        buttonRow(content, "Restore backup", "JSON", this::importBackup);
    }

    private void editProfile() {
        LinearLayout form = dialogForm();
        EditText name = field("Display name");
        name.setText(preferences.getString("profile_name", ""));
        form.addView(name);
        EditText email = field("Email (optional)");
        email.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setText(preferences.getString("profile_email", ""));
        form.addView(email);
        new AlertDialog.Builder(this).setTitle("Edit profile").setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String displayName = name.getText().toString().trim();
                    String address = email.getText().toString().trim();
                    if (displayName.length() > 80 || address.length() > 160
                            || (!address.isEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches())) {
                        toast("Enter a valid email and a name of up to 80 characters.");
                        return;
                    }
                    preferences.edit().putString("profile_name", displayName)
                            .putString("profile_email", address).apply();
                    showSettings();
                }).show();
    }

    private void chooseCurrency() {
        String[] choices = {"USD", "EUR", "GBP", "INR", "CAD", "AUD", "JPY"};
        int selected = Math.max(0, Arrays.asList(choices).indexOf(
                preferences.getString("currency", "USD")));
        new AlertDialog.Builder(this).setTitle("Currency").setSingleChoiceItems(choices, selected,
                (dialog, which) -> {
                    preferences.edit().putString("currency", choices[which]).apply();
                    dialog.dismiss();
                    showSettings();
                }).setNegativeButton("Cancel", null).show();
    }

    private void toggleTheme() {
        preferences.edit().putBoolean("dark_mode", !dark).apply();
        recreate();
    }

    private void exportBackup() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "LifeManager-backup.json");
        startActivityForResult(intent, 7101);
    }

    private void importBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        startActivityForResult(intent, 7102);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        if (request == 7101) {
            runDb(() -> {
                JSONObject settings = new JSONObject(BackupSettingsPolicy.exportSettings(
                        preferences.getString("profile_name", ""),
                        preferences.getString("profile_email", ""),
                        preferences.getString("currency", "USD"), dark));
                JSONObject backup = database.exportJson(settings);
                try (java.io.OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                    if (output == null) throw new IllegalStateException("Could not open the backup destination.");
                    output.write(backup.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                return true;
            }, ignored -> toast("Backup exported."));
        } else if (request == 7102) {
            new AlertDialog.Builder(this).setTitle("Replace local data?")
                    .setMessage("Restoring replaces local records and profile preferences. The backend URL remains unchanged.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Restore", (dialog, which) -> runDb(() -> {
                        StringBuilder text = new StringBuilder();
                        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                                new java.io.InputStreamReader(getContentResolver().openInputStream(uri),
                                        java.nio.charset.StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                text.append(line);
                                if (text.length() > 10_000_000) {
                                    throw new IllegalArgumentException("Backup file is too large.");
                                }
                            }
                        }
                        JSONObject restored = database.restoreJson(new JSONObject(text.toString()));
                        Map<String, Object> backupSettings = new HashMap<>();
                        Iterator<String> keys = restored.keys();
                        while (keys.hasNext()) {
                            String key = keys.next();
                            backupSettings.put(key, restored.opt(key));
                        }
                        Map<String, Object> safeSettings =
                                BackupSettingsPolicy.restoreSettings(backupSettings);
                        preferences.edit().putString("profile_name", (String) safeSettings.get("profileName"))
                                .putString("profile_email", (String) safeSettings.get("profileEmail"))
                                .putString("currency", (String) safeSettings.get("currency"))
                                .putBoolean("dark_mode", (Boolean) safeSettings.get("darkMode"))
                                .apply();
                        return true;
                    }, ignored -> {
                        render();
                        rescheduleReminders();
                        toast("Backup restored.");
                    })).show();
        }
    }

    private void addToCalendar(LocalDatabase.Entry entry) {
        try {
            LocalDate day = LocalDate.parse(entry.date);
            long start = day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            Intent event = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, entry.title)
                    .putExtra(CalendarContract.Events.DESCRIPTION, entry.details)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 60 * 60 * 1000)
                    .putExtra(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().getId());
            startActivity(event);
        } catch (android.content.ActivityNotFoundException e) {
            toast("No calendar app is available on this device.");
        } catch (Exception e) {
            toast("Could not open the calendar for this event.");
        }
    }

    private void openCategory(String value) {
        category = value;
        render();
    }

    private void buttonRow(LinearLayout parent, String title, String value, Runnable click) {
        LinearLayout item = row(parent);
        item.setPadding(dp(12), dp(9), dp(8), dp(9));
        item.setBackground(background(surface(), 12));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        item.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        label(text, title, 15, ink(), true);
        label(text, value, 12, muted(), false).setPadding(0, dp(3), 0, 0);
        TextView arrow = label(item, "›", 23, BLUE, false);
        setWrapContent(arrow);
        item.setLayoutParams(margins(0, 4, 0, 6));
        item.setOnClickListener(view -> click.run());
    }

    private void metric(LinearLayout parent, String title, String value, int accent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(11), dp(7), dp(11));
        card.setBackground(background(surface(), 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMargins(dp(3), dp(3), dp(3), dp(4));
        parent.addView(card, params);
        label(card, title, 10, muted(), true);
        label(card, value, 15, accent, true).setPadding(0, dp(5), 0, 0);
    }

    private void section(String text) {
        label(content, text, 18, ink(), true).setPadding(0, dp(14), 0, dp(7));
    }

    private void empty(String title, String message) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(background(surface(), 13));
        content.addView(card, margins(0, 4, 0, 8));
        label(card, title, 15, ink(), true);
        label(card, message, 13, muted(), false).setPadding(0, dp(5), 0, 0);
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row, margins(0, 0, 0, 0));
        return row;
    }

    private TextView label(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(text, margins(0, 0, 0, 0));
        return text;
    }

    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(primary ? Color.WHITE : BLUE);
        button.setMinHeight(dp(40));
        button.setBackground(background(primary ? BLUE : surface(), 11));
        button.setLayoutParams(margins(0, 3, 0, 4));
        return button;
    }

    private EditText field(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setTextSize(15);
        field.setTextColor(ink());
        field.setHintTextColor(muted());
        field.setPadding(dp(12), dp(8), dp(12), dp(8));
        field.setBackground(background(surface(), 10));
        field.setLayoutParams(margins(0, 0, 0, 8));
        return field;
    }

    private Spinner spinner(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(background(surface(), 10));
        spinner.setLayoutParams(margins(0, 0, 0, 8));
        return spinner;
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout.LayoutParams margins(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private void setWrapContent(View view) {
        ViewGroup.LayoutParams old = view.getLayoutParams();
        if (old instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) old;
            params.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            view.setLayoutParams(params);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout dialogForm() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(6), dp(18), dp(4));
        return form;
    }

    private boolean isMoneyType(String value) {
        return LocalDatabase.SAVINGS.equals(value) || LocalDatabase.INCOME.equals(value)
                || LocalDatabase.EXPENSE.equals(value) || LocalDatabase.GOAL.equals(value);
    }

    private boolean isTimeType(String value) {
        return LocalDatabase.ACTIVITY.equals(value) || LocalDatabase.STUDY.equals(value)
                || LocalDatabase.TIMETABLE.equals(value);
    }

    private boolean isProgressType(String value) {
        return LocalDatabase.SKILL.equals(value) || LocalDatabase.EDUCATION.equals(value)
                || LocalDatabase.GOAL.equals(value);
    }

    private boolean isCompletable(String value) {
        return LocalDatabase.TASK.equals(value) || LocalDatabase.GOAL.equals(value)
                || LocalDatabase.STUDY.equals(value) || LocalDatabase.TIMETABLE.equals(value)
                || LocalDatabase.ACTIVITY.equals(value);
    }

    private boolean supportsReminder(String value) {
        return LocalDatabase.ACTIVITY.equals(value) || LocalDatabase.STUDY.equals(value)
                || LocalDatabase.TIMETABLE.equals(value) || LocalDatabase.TASK.equals(value)
                || LocalDatabase.EVENT.equals(value) || LocalDatabase.GOAL.equals(value);
    }

    private boolean defaultCompleted(String value) {
        return !(LocalDatabase.TASK.equals(value) || LocalDatabase.GOAL.equals(value)
                || LocalDatabase.STUDY.equals(value) || LocalDatabase.TIMETABLE.equals(value));
    }

    private String categoryName(String value) {
        switch (value) {
            case LocalDatabase.ACTIVITY: return "Daily reports";
            case LocalDatabase.SAVINGS: return "Savings";
            case LocalDatabase.INCOME: return "Income";
            case LocalDatabase.EXPENSE: return "Expenses";
            case LocalDatabase.SKILL: return "Skills";
            case LocalDatabase.EDUCATION: return "Education";
            case LocalDatabase.STUDY: return "Study plans";
            case LocalDatabase.TIMETABLE: return "Timetable";
            case LocalDatabase.TASK: return "Tasks";
            case LocalDatabase.EVENT: return "Events";
            case LocalDatabase.GOAL: return "Goals";
            default: return value;
        }
    }

    private long savingsBalance() {
        return RecordRules.savingsBalance(
                database.totalCents(LocalDatabase.SAVINGS, "DEPOSIT", true),
                database.totalCents(LocalDatabase.SAVINGS, "EXTRA", true),
                database.totalCents(LocalDatabase.SAVINGS, "WITHDRAWAL", true));
    }

    private long savingsDelta(LocalDatabase.Entry entry) {
        return RecordRules.savingsDelta(entry.kind, entry.cents);
    }

    private long savingsDelta(String kind, long cents) {
        return RecordRules.savingsDelta(kind, cents);
    }

    private double averageProgress(String value) {
        List<LocalDatabase.Entry> entries = database.list(value);
        if (entries.isEmpty()) return 0;
        double sum = 0;
        for (LocalDatabase.Entry entry : entries) sum += entry.progress;
        return sum / entries.size();
    }

    private long parseCents(String raw) {
        return RecordRules.parseCents(raw);
    }

    private double parseNonNegative(String raw, String name) {
        return RecordRules.parseNonNegative(raw, name);
    }

    private String money(long cents) {
        java.util.Currency currency = java.util.Currency.getInstance(
                preferences.getString("currency", "USD"));
        NumberFormat format = NumberFormat.getCurrencyInstance();
        format.setCurrency(currency);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(BigDecimal.valueOf(cents, 2));
    }

    private String percent(double value) {
        return NumberFormat.getPercentInstance().format(value / 100.0);
    }

    private String compact(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private String today() {
        return LocalDate.now().toString();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void runDb(java.util.concurrent.Callable<?> task, java.util.function.Consumer<String> success) {
        worker.execute(() -> {
            try {
                Object result = task.call();
                String value = result == null ? "" : result.toString();
                runOnUiThread(() -> {
                    if (!isFinishing()) success.accept(value);
                });
            } catch (Exception e) {
                String message = e.getMessage();
                runOnUiThread(() -> {
                    if (!isFinishing()) toast(message == null ? "The local operation failed." : message);
                });
            }
        });
    }
}
