package app.lifemanager;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int BLUE = Color.rgb(53, 99, 233);
    private static final int INK = Color.rgb(25, 35, 58);
    private static final int MUTED = Color.rgb(105, 116, 139);
    private static final int BACKGROUND = Color.rgb(244, 246, 251);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private android.content.SharedPreferences preferences;
    private String token;
    private boolean registering;
    private EditText serverInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(Color.WHITE);
        preferences = getSharedPreferences("life-manager", MODE_PRIVATE);
        try {
            token = SecureTokenStore.load(preferences);
        } catch (Exception e) {
            token = null;
            Toast.makeText(this, "Saved cloud session could not be unlocked. Sign in again.", Toast.LENGTH_LONG).show();
        }
        if (token == null) {
            showAuth();
        } else {
            showDashboard();
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdown();
        super.onDestroy();
    }

    private void showAuth() {
        LinearLayout page = page();
        page.setGravity(Gravity.CENTER_VERTICAL);
        label(page, "LIFE MANAGER", 13, BLUE, true);
        label(page, "Your plans,\nin one place.", 32, INK, true).setPadding(0, 12, 0, 8);
        label(page, "Sign in to manage your savings.", 16, MUTED, false);
        gap(page, 28);

        serverInput = field("Backend URL (e.g. https://api.example.com)");
        serverInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        serverInput.setText(preferences.getString("server", "http://10.0.2.2:8080"));
        page.addView(serverInput);
        EditText email = field("Email");
        email.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        page.addView(email);
        EditText password = field("Password (at least 8 characters)");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(password);
        gap(page, 8);
        Button submit = button(registering ? "Create account" : "Sign in", true);
        page.addView(submit);
        Button switchMode = button(registering ? "Already have an account? Sign in" : "Create an account", false);
        page.addView(switchMode);
        Button offline = button("Continue offline", false);
        page.addView(offline);
        offline.setOnClickListener(v -> startActivity(new android.content.Intent(this, WorkspaceActivity.class)));

        submit.setOnClickListener(v -> {
            String baseUrl;
            try {
                baseUrl = validBaseUrl(serverInput.getText().toString());
            } catch (IllegalArgumentException e) {
                toast(e.getMessage());
                return;
            }
            String userEmail = email.getText().toString().trim();
            String userPassword = password.getText().toString();
            if (userEmail.isEmpty() || userPassword.length() < 8) {
                toast("Enter a valid email and a password of at least 8 characters.");
                return;
            }
            JSONObject request = new JSONObject();
            try {
                request.put("email", userEmail);
                request.put("password", userPassword);
            } catch (JSONException e) {
                toast("Could not prepare sign-in request.");
                return;
            }
            submit.setEnabled(false);
            ApiClient client = new ApiClient(baseUrl);
            String path = "/api/v1/auth/" + (registering ? "register" : "login");
            call(() -> client.request("POST", path, request, null), result -> {
                String accessToken = result.optString("accessToken", "");
                if (accessToken.isEmpty()) {
                    submit.setEnabled(true);
                    toast("The server returned no access token.");
                    return;
                }
                try {
                    SecureTokenStore.save(preferences, accessToken);
                    preferences.edit().putString("server", baseUrl).apply();
                    token = accessToken;
                } catch (Exception e) {
                    submit.setEnabled(true);
                    toast("Could not securely save the cloud session.");
                    return;
                }
                showDashboard();
            }, error -> {
                submit.setEnabled(true);
                toast(error);
            });
        });
        switchMode.setOnClickListener(v -> {
            registering = !registering;
            showAuth();
        });
        setPage(page);
    }

    private void showDashboard() {
        LinearLayout page = page();
        LinearLayout top = row(page);
        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        top.addView(heading, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        label(heading, "LIFE MANAGER", 12, BLUE, true);
        label(heading, "Savings", 30, INK, true).setPadding(0, 4, 0, 0);
        Button workspace = button("Full app", false);
        setWrapContent(workspace);
        top.addView(workspace);
        workspace.setOnClickListener(v -> startActivity(new android.content.Intent(this, WorkspaceActivity.class)));
        Button logout = button("Log out", false);
        setWrapContent(logout);
        top.addView(logout);
        logout.setOnClickListener(v -> {
            SecureTokenStore.clear(preferences);
            token = null;
            showAuth();
        });

        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setPadding(0, 20, 0, 4);
        page.addView(summary);
        LinearLayout summaryTop = row(summary);
        TextView balance = card(summaryTop, "BALANCE", "…");
        TextView deposits = card(summaryTop, "DEPOSITS", "…");
        LinearLayout summaryBottom = row(summary);
        TextView extra = card(summaryBottom, "EXTRA", "…");
        TextView withdrawals = card(summaryBottom, "WITHDRAWALS", "…");

        gap(page, 16);
        label(page, "Add a transaction", 20, INK, true);
        gap(page, 8);
        Spinner type = spinner(new String[]{"Deposit", "Extra", "Withdrawal"});
        page.addView(type);
        Spinner status = spinner(new String[]{"Completed", "Planned"});
        page.addView(status);
        EditText amount = field("Amount");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        page.addView(amount);
        EditText date = field("Date (YYYY-MM-DD)");
        date.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()));
        page.addView(date);
        EditText note = field("Note (optional)");
        page.addView(note);
        LinearLayout transactions = new LinearLayout(this);
        transactions.setOrientation(LinearLayout.VERTICAL);
        Button add = button("Save transaction", true);
        page.addView(add);
        add.setOnClickListener(v -> {
            String value = amount.getText().toString().trim();
            if (value.isEmpty()) {
                toast("Enter an amount.");
                return;
            }
            JSONObject body = new JSONObject();
            try {
                body.put("type", new String[]{"DEPOSIT", "EXTRA", "WITHDRAWAL"}[type.getSelectedItemPosition()]);
                body.put("status", status.getSelectedItemPosition() == 0 ? "COMPLETED" : "PLANNED");
                body.put("amount", new BigDecimal(value));
                body.put("date", date.getText().toString().trim());
                body.put("note", note.getText().toString().trim());
            } catch (JSONException | NumberFormatException e) {
                toast("Enter a valid amount and date.");
                return;
            }
            add.setEnabled(false);
            call(() -> api().request("POST", "/api/v1/savings", body, token), result -> {
                amount.setText("");
                note.setText("");
                add.setEnabled(true);
                toast("Transaction saved.");
                loadDashboard(balance, deposits, extra, withdrawals, transactions);
            }, error -> {
                add.setEnabled(true);
                toast(error);
            });
        });

        gap(page, 24);
        label(page, "Recent transactions", 20, INK, true);
        page.addView(transactions);
        setPage(page);
        loadDashboard(balance, deposits, extra, withdrawals, transactions);
    }

    private void loadDashboard(TextView balance, TextView deposits, TextView extra, TextView withdrawals,
                               LinearLayout transactions) {
        call(() -> api().request("GET", "/api/v1/savings/summary", null, token), result -> {
            balance.setText(money(result.optString("balance", "0")));
            deposits.setText(money(result.optString("deposits", "0")));
            extra.setText(money(result.optString("extra", "0")));
            withdrawals.setText(money(result.optString("withdrawals", "0")));
        }, this::toast);
        call(() -> api().request("GET", "/api/v1/savings?size=50&sort=date,desc", null, token), result -> {
            transactions.removeAllViews();
            JSONArray items = result.optJSONArray("items");
            if (items == null || items.length() == 0) {
                label(transactions, "No transactions yet.", 15, MUTED, false).setPadding(0, 12, 0, 24);
                return;
            }
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null) {
                    addTransactionRow(transactions, item, balance, deposits, extra, withdrawals, transactions);
                }
            }
        }, this::toast);
    }

    private void addTransactionRow(LinearLayout list, JSONObject item, TextView balance, TextView deposits,
                                   TextView extra, TextView withdrawals, LinearLayout transactions) {
        LinearLayout row = row(list);
        row.setPadding(12, 12, 8, 12);
        row.setBackground(background(Color.WHITE, 14));
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        row.addView(details, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        String type = item.optString("type", "Transaction");
        label(details, title(type), 15, INK, true);
        label(details, item.optString("date", "") + " · " + title(item.optString("status", "")), 13, MUTED, false);
        TextView amount = label(row, money(item.optString("amount", "0")), 15, INK, true);
        amount.setGravity(Gravity.CENTER_VERTICAL);
        setWrapContent(amount);
        Button delete = button("Delete", false);
        setWrapContent(delete);
        row.addView(delete);
        row.setLayoutParams(spaced(0, 0, 0, 8));
        delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Delete transaction?")
                .setMessage("This action cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    String id = item.optString("id", "");
                    if (id.isEmpty()) {
                        toast("Transaction ID is missing.");
                        return;
                    }
                    call(() -> api().request("DELETE", "/api/v1/savings/" + id, null, token), result -> {
                        toast("Transaction deleted.");
                        loadDashboard(balance, deposits, extra, withdrawals, transactions);
                    }, this::toast);
                })
                .show());
    }

    private void call(Work work, Success success, Failure failure) {
        executor.execute(() -> {
            try {
                JSONObject result = work.run();
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        success.accept(result);
                    }
                });
            } catch (Exception e) {
                String message = e.getMessage();
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        if (e instanceof ApiClient.ApiException && ((ApiClient.ApiException) e).status == 401
                                && token != null) {
                            SecureTokenStore.clear(preferences);
                            token = null;
                            showAuth();
                            toast("Your session expired. Sign in again.");
                            return;
                        }
                        failure.accept(message == null || message.isEmpty() ? "Could not connect to the server." : message);
                    }
                });
            }
        });
    }

    private ApiClient api() {
        return new ApiClient(preferences.getString("server", "http://10.0.2.2:8080"));
    }

    static void scheduleReminder(android.content.Context context, LocalDatabase.Entry entry) {
        if (entry.reminderAt <= System.currentTimeMillis()) return;
        android.app.AlarmManager alarms = (android.app.AlarmManager) context.getSystemService(
                android.content.Context.ALARM_SERVICE);
        if (alarms == null) return;
        android.content.Intent intent = new android.content.Intent(context, ReminderReceiver.class)
                .setAction("app.lifemanager.REMINDER." + entry.id)
                .putExtra("id", (int) entry.id)
                .putExtra(ReminderReceiver.EXTRA_TITLE, entry.title)
                .putExtra(ReminderReceiver.EXTRA_DETAILS, entry.details);
        android.app.PendingIntent pending = android.app.PendingIntent.getBroadcast(
                context, (int) entry.id, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, entry.reminderAt, pending);
    }

    private String validBaseUrl(String value) {
        String trimmed = value.trim().replaceAll("/+$", "");
        try {
            URI uri = URI.create(trimmed);
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException();
            }
            if ("http".equals(uri.getScheme()) && !"10.0.2.2".equals(uri.getHost())) {
                throw new IllegalArgumentException();
            }
            return trimmed;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Use a valid HTTPS backend URL, or http://10.0.2.2:8080 in the Android emulator.");
        }
    }

    private LinearLayout page() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(22, 24, 22, 28);
        content.setBackgroundColor(BACKGROUND);
        return content;
    }

    private void setPage(LinearLayout page) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(layout, spaced(0, 0, 0, 0));
        return layout;
    }

    private TextView card(LinearLayout parent, String title, String value) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(10, 12, 10, 12);
        card.setBackground(background(Color.WHITE, 14));
        parent.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (parent.getChildCount() > 1) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) card.getLayoutParams();
            params.leftMargin = 6;
            card.setLayoutParams(params);
        }
        label(card, title, 10, MUTED, true);
        TextView amount = label(card, value, 16, INK, true);
        amount.setPadding(0, 6, 0, 0);
        return amount;
    }

    private TextView label(LinearLayout parent, String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        parent.addView(view, spaced(0, 0, 0, 0));
        return view;
    }

    private EditText field(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setTextSize(15);
        field.setPadding(14, 12, 14, 12);
        field.setBackground(background(Color.WHITE, 12));
        LinearLayout.LayoutParams params = spaced(0, 0, 0, 10);
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        field.setLayoutParams(params);
        return field;
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setPadding(8, 4, 8, 4);
        spinner.setBackground(background(Color.WHITE, 12));
        spinner.setLayoutParams(spaced(0, 0, 0, 10));
        return spinner;
    }

    private Button button(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(primary ? Color.WHITE : BLUE);
        button.setTextSize(15);
        button.setBackground(background(primary ? BLUE : Color.WHITE, 12));
        button.setLayoutParams(spaced(0, 4, 0, 8));
        return button;
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius * getResources().getDisplayMetrics().density);
        return drawable;
    }

    private LinearLayout.LayoutParams spaced(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        float density = getResources().getDisplayMetrics().density;
        params.setMargins((int) (left * density), (int) (top * density), (int) (right * density), (int) (bottom * density));
        return params;
    }

    private void gap(LinearLayout parent, int dp) {
        View view = new View(this);
        parent.addView(view, new LinearLayout.LayoutParams(1, (int) (dp * getResources().getDisplayMetrics().density)));
    }

    private String money(String amount) {
        try {
            NumberFormat format = NumberFormat.getNumberInstance();
            format.setMinimumFractionDigits(2);
            format.setMaximumFractionDigits(2);
            return format.format(new BigDecimal(amount).setScale(2, RoundingMode.HALF_UP));
        } catch (NumberFormatException e) {
            return amount;
        }
    }

    private void setWrapContent(View view) {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
        params.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        view.setLayoutParams(params);
    }

    private String title(String value) {
        String lower = value.toLowerCase(Locale.ROOT).replace('_', ' ');
        return lower.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private interface Work {
        JSONObject run() throws Exception;
    }

    private interface Success {
        void accept(JSONObject result);
    }

    private interface Failure {
        void accept(String message);
    }
}
