package com.smsexpense.tracker;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int GREEN = Color.parseColor("#1E7A4C");
    private static final int GREY = Color.parseColor("#6B7280");
    private static final int RED = Color.parseColor("#B91C1C");
    private static final int PAGE = Color.parseColor("#F2F4F3");
    private static final long DAY = 24L * 60 * 60 * 1000;

    private static WeakReference<MainActivity> current = new WeakReference<>(null);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private String tab = Txn.PENDING;
    private LinearLayout list;
    private LinearLayout banner;
    private Button addAllButton;
    private final Button[] tabButtons = new Button[3];

    /** Called by the SMS receiver so a new payment shows up immediately. */
    public static void refreshIfOpen() {
        MAIN.post(() -> {
            MainActivity a = current.get();
            if (a != null && !a.isFinishing()) a.render();
        });
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Store.startTime(this);
        buildLayout();
        askPermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        current = new WeakReference<>(this);
        render();
        scanInbox(Store.startTime(this), false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (current.get() == this) current = new WeakReference<>(null);
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (!has(Manifest.permission.READ_SMS)) need.add(Manifest.permission.READ_SMS);
        if (!has(Manifest.permission.RECEIVE_SMS)) need.add(Manifest.permission.RECEIVE_SMS);
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    private boolean has(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        render();
        scanInbox(Store.startTime(this), false);
    }

    // ------------------------------------------------------------------ menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Google Sheet link");
        menu.add(0, 2, 0, "Load older messages");
        menu.add(0, 3, 0, "Check for new messages");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case 1: showSettings(); return true;
            case 2: showLoadOlder(); return true;
            case 3: scanInbox(Store.startTime(this), true); return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------------ layout

    private void buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAGE);

        banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.VERTICAL);
        root.addView(banner);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(8), dp(8), dp(8), 0);
        String[] ids = {Txn.PENDING, Txn.SENT, Txn.SKIPPED};
        for (int i = 0; i < 3; i++) {
            Button b = new Button(this);
            b.setAllCaps(false);
            final String id = ids[i];
            b.setOnClickListener(v -> { tab = id; render(); });
            tabs.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            tabButtons[i] = b;
        }
        root.addView(tabs);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(10), dp(6), dp(10), dp(16));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        addAllButton = new Button(this);
        addAllButton.setAllCaps(false);
        addAllButton.setTextColor(Color.WHITE);
        addAllButton.setBackgroundColor(GREEN);
        addAllButton.setOnClickListener(v -> addAllReady());
        root.addView(addAllButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        setContentView(root);
    }

    private void render() {
        List<Txn> pending = Store.withStatus(this, Txn.PENDING);
        List<Txn> sent = Store.withStatus(this, Txn.SENT);
        List<Txn> skipped = Store.withStatus(this, Txn.SKIPPED);
        tabButtons[0].setText("To sort (" + pending.size() + ")");
        tabButtons[1].setText("Added (" + sent.size() + ")");
        tabButtons[2].setText("Skipped (" + skipped.size() + ")");
        String[] ids = {Txn.PENDING, Txn.SENT, Txn.SKIPPED};
        for (int i = 0; i < 3; i++) {
            boolean on = ids[i].equals(tab);
            tabButtons[i].setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            tabButtons[i].setTextColor(on ? GREEN : GREY);
        }

        renderBanner();

        list.removeAllViews();
        List<Txn> shown = Txn.PENDING.equals(tab) ? pending : Txn.SENT.equals(tab) ? sent : skipped;
        if (shown.isEmpty()) {
            TextView empty = text(emptyMessage(), 15, GREY);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(48), dp(16), dp(16));
            list.addView(empty);
        }
        for (Txn t : shown) {
            list.addView(Txn.PENDING.equals(tab) ? pendingCard(t) : doneCard(t));
        }
        updateAddAll();
    }

    private String emptyMessage() {
        if (Txn.SENT.equals(tab)) return "Nothing added to the sheet yet.";
        if (Txn.SKIPPED.equals(tab)) return "No skipped payments.";
        String since = new SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(new Date(Store.startTime(this)));
        return "No payments to sort.\n\nNew bank debit messages will appear here.\n"
                + "Watching messages since " + since + ".\n\n"
                + "To pick up earlier ones: menu ⋮ → Load older messages.";
    }

    private void renderBanner() {
        banner.removeAllViews();
        if (!has(Manifest.permission.READ_SMS) || !has(Manifest.permission.RECEIVE_SMS)) {
            banner.addView(bannerRow("The app needs SMS permission to find your payments.",
                    "Allow", v -> askPermissions()));
        }
        if (Store.url(this).isEmpty()) {
            banner.addView(bannerRow("Connect your Google Sheet first.", "Set up", v -> showSettings()));
        }
    }

    private View bannerRow(String msg, String action, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(Color.parseColor("#FFF4CE"));
        row.setPadding(dp(14), dp(6), dp(8), dp(6));
        row.addView(text(msg, 14, Color.BLACK), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button b = new Button(this);
        b.setText(action);
        b.setOnClickListener(l);
        row.addView(b);
        return row;
    }

    private void updateAddAll() {
        int ready = 0;
        for (Txn t : Store.withStatus(this, Txn.PENDING)) if (t.readyToSend()) ready++;
        boolean show = Txn.PENDING.equals(tab) && ready > 0;
        addAllButton.setVisibility(show ? View.VISIBLE : View.GONE);
        addAllButton.setText("Add all ticked to sheet (" + ready + ")");
    }

    // ------------------------------------------------------------------ cards

    private View pendingCard(Txn t) {
        LinearLayout card = card();

        card.addView(text(Notifier.money(t.amount) + (t.payee.isEmpty() ? "" : "  ·  " + t.payee), 18, Color.BLACK, true));
        String when = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(new Date(t.time));
        String acct = (t.bank + " " + t.account).trim();
        card.addView(text(when + (acct.isEmpty() ? "" : "  ·  " + acct), 13, GREY));

        TextView sms = text(t.body, 13, Color.DKGRAY);
        sms.setVisibility(View.GONE);
        sms.setPadding(dp(8), dp(6), dp(8), dp(6));
        sms.setBackgroundColor(PAGE);
        TextView toggle = text("Show message ▾", 13, GREEN);
        toggle.setPadding(0, dp(4), 0, dp(4));
        toggle.setOnClickListener(v -> {
            boolean open = sms.getVisibility() == View.VISIBLE;
            sms.setVisibility(open ? View.GONE : View.VISIBLE);
            toggle.setText(open ? "Show message ▾" : "Hide message ▴");
        });
        card.addView(toggle);
        card.addView(sms);

        // 1. Which sheet?
        card.addView(label("1. Which sheet?"));
        RadioGroup sheets = new RadioGroup(this);
        sheets.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < Sheets.IDS.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(Sheets.LABELS[i]);
            rb.setTag(Sheets.IDS[i]);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            sheets.addView(rb, new RadioGroup.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (Sheets.IDS[i].equals(t.sheet)) rb.setChecked(true);
        }
        card.addView(sheets);

        // 2. What for?
        LinearLayout step2 = new LinearLayout(this);
        step2.setOrientation(LinearLayout.VERTICAL);
        card.addView(step2);

        Button add = new Button(this);
        add.setText("Add to sheet");
        add.setAllCaps(false);
        Button skip = new Button(this);
        skip.setText("Skip");
        skip.setAllCaps(false);
        TextView status = text(t.error.isEmpty() ? "" : "⚠ " + t.error, 13, RED);
        status.setVisibility(t.error.isEmpty() ? View.GONE : View.VISIBLE);

        Runnable refreshButtons = () -> {
            Txn now = Store.get(this, t.id);
            boolean ready = now != null && now.readyToSend();
            add.setEnabled(ready);
            add.setTextColor(ready ? Color.WHITE : Color.LTGRAY);
            add.setBackgroundColor(ready ? GREEN : Color.parseColor("#E5E7EB"));
            updateAddAll();
        };

        buildStep2(step2, t, refreshButtons);
        sheets.setOnCheckedChangeListener((group, checkedId) -> {
            RadioButton rb = group.findViewById(checkedId);
            if (rb == null) return;
            Txn now = Store.get(this, t.id);
            if (now == null) return;
            String newSheet = (String) rb.getTag();
            if (!newSheet.equals(now.sheet)) {
                now.sheet = newSheet;
                // Keep the category only if it exists for the new sheet.
                if (!Arrays.asList(Sheets.categories(newSheet)).contains(now.category)) now.category = "";
                Store.update(this, now);
            }
            buildStep2(step2, now, refreshButtons);
            refreshButtons.run();
        });

        LinearLayout buttons = new LinearLayout(this);
        buttons.setPadding(0, dp(10), 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
        lp.setMargins(0, 0, dp(8), 0);
        buttons.addView(add, lp);
        buttons.addView(skip, new LinearLayout.LayoutParams(0, dp(46), 0.6f));
        card.addView(status);
        card.addView(buttons);
        refreshButtons.run();

        add.setOnClickListener(v -> {
            add.setEnabled(false);
            add.setText("Adding…");
            SheetClient.send(this, t.id, (ok, msg) -> {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                if (ok) {
                    Notifier.cancel(this, t);
                    render();
                } else {
                    add.setText("Add to sheet");
                    status.setText("⚠ " + msg);
                    status.setVisibility(View.VISIBLE);
                    refreshButtons.run();
                }
            });
        });
        skip.setOnClickListener(v -> {
            Txn now = Store.get(this, t.id);
            if (now == null) return;
            now.status = Txn.SKIPPED;
            Store.update(this, now);
            Notifier.cancel(this, now);
            render();
        });
        return card;
    }

    /** Category dropdown (+ own text) and note, for the chosen sheet. */
    private void buildStep2(LinearLayout step2, Txn t, Runnable onChange) {
        step2.removeAllViews();
        if (t.sheet.isEmpty()) return;

        step2.addView(label("2. What for?"));
        String[] cats = Sheets.categories(t.sheet);
        List<String> items = new ArrayList<>();
        items.add("— choose —");
        items.addAll(Arrays.asList(cats));
        items.add(Sheets.TYPE_OWN);

        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        step2.addView(spinner);

        EditText own = new EditText(this);
        own.setHint("Type the category, e.g. medicine");
        own.setSingleLine(true);
        own.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        step2.addView(own);

        int index = items.indexOf(t.category);
        boolean custom = index < 0 && !t.category.isEmpty();
        spinner.setSelection(custom ? items.size() - 1 : Math.max(index, 0), false);
        own.setVisibility(custom ? View.VISIBLE : View.GONE);
        if (custom) own.setText(t.category);

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                Txn now = Store.get(MainActivity.this, t.id);
                if (now == null) return;
                String picked = items.get(position);
                if (Sheets.TYPE_OWN.equals(picked)) {
                    own.setVisibility(View.VISIBLE);
                    now.category = own.getText().toString().trim();
                    own.requestFocus();
                } else {
                    own.setVisibility(View.GONE);
                    now.category = position == 0 ? "" : picked;
                }
                Store.update(MainActivity.this, now);
                onChange.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        own.addTextChangedListener(new SimpleWatcher(s -> {
            Txn now = Store.get(this, t.id);
            if (now == null) return;
            now.category = s.trim();
            Store.update(this, now);
            onChange.run();
        }));

        EditText note = new EditText(this);
        note.setHint(noteHint(t.sheet));
        note.setText(t.note);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        step2.addView(label("Note (optional)"));
        step2.addView(note);
        note.addTextChangedListener(new SimpleWatcher(s -> {
            Txn now = Store.get(this, t.id);
            if (now == null) return;
            now.note = s;
            now.noteEdited = true;
            Store.update(this, now);
        }));
    }

    private static String noteHint(String sheet) {
        return Sheets.GENERAL.equals(sheet) ? "Description, e.g. Dmart shopping" : "Notes, e.g. Mumbai to Ahmedabad";
    }

    private View doneCard(Txn t) {
        LinearLayout card = card();
        card.addView(text(Notifier.money(t.amount) + (t.payee.isEmpty() ? "" : "  ·  " + t.payee), 16, Color.BLACK, true));
        String when = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(new Date(t.time));
        card.addView(text(when, 13, GREY));
        if (Txn.SENT.equals(t.status)) {
            String where = "✓ " + Sheets.label(t.sheet) + " · " + t.category + (t.row > 0 ? "  (row " + t.row + ")" : "");
            card.addView(text(where, 14, GREEN));
            if (!t.note.isEmpty()) card.addView(text(t.note, 13, GREY));
        } else {
            Button back = new Button(this);
            back.setText("Move back to sort");
            back.setAllCaps(false);
            back.setOnClickListener(v -> {
                Txn now = Store.get(this, t.id);
                if (now == null) return;
                now.status = Txn.PENDING;
                Store.update(this, now);
                render();
            });
            card.addView(back);
        }
        return card;
    }

    // ------------------------------------------------------------------ actions

    private void addAllReady() {
        List<Txn> ready = new ArrayList<>();
        for (Txn t : Store.withStatus(this, Txn.PENDING)) if (t.readyToSend()) ready.add(t);
        if (ready.isEmpty()) return;
        addAllButton.setEnabled(false);
        addAllButton.setText("Adding " + ready.size() + "…");
        final int[] left = {ready.size()};
        final int[] failed = {0};
        for (Txn t : ready) {
            SheetClient.send(this, t.id, (ok, msg) -> {
                if (ok) Notifier.cancel(this, t);
                else failed[0]++;
                if (--left[0] == 0) {
                    addAllButton.setEnabled(true);
                    Toast.makeText(this, failed[0] == 0
                            ? "All " + ready.size() + " added"
                            : failed[0] + " couldn't be added. See the message on each.", Toast.LENGTH_LONG).show();
                    render();
                }
            });
        }
    }

    private void showLoadOlder() {
        String[] labels = {"Today", "Last 3 days", "Last 7 days", "Last 30 days"};
        int[] days = {0, 3, 7, 30};
        new AlertDialog.Builder(this)
                .setTitle("Load payments from")
                .setItems(labels, (d, which) -> {
                    long since;
                    if (days[which] == 0) {
                        java.util.Calendar cal = java.util.Calendar.getInstance();
                        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
                        cal.set(java.util.Calendar.MINUTE, 0);
                        cal.set(java.util.Calendar.SECOND, 0);
                        since = cal.getTimeInMillis();
                    } else {
                        since = System.currentTimeMillis() - days[which] * DAY;
                    }
                    scanInbox(since, true);
                })
                .show();
    }

    /** Reads the SMS inbox for debits newer than {@code since} that the app hasn't seen yet. */
    private void scanInbox(long since, boolean report) {
        if (!has(Manifest.permission.READ_SMS)) return;
        Context c = getApplicationContext();
        new Thread(() -> {
            int found = 0;
            try (Cursor cur = getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI,
                    new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE},
                    Telephony.Sms.DATE + " > ?", new String[]{String.valueOf(since)},
                    Telephony.Sms.DATE + " DESC")) {
                while (cur != null && cur.moveToNext() && cur.getPosition() < 3000) {
                    Txn t = SmsParser.parse(cur.getString(0), cur.getString(1), cur.getLong(2));
                    if (t != null && Store.addIfNew(c, t)) found++;
                }
            } catch (Exception e) {
                // Some phones restrict inbox reads; the live receiver still works.
            }
            final int n = found;
            MAIN.post(() -> {
                if (isFinishing()) return;
                if (n > 0) tab = Txn.PENDING;
                render();
                if (report) Toast.makeText(this, n == 0 ? "No new payments found"
                        : "Found " + n + " new payment" + (n == 1 ? "" : "s"), Toast.LENGTH_SHORT).show();
            });
        }).start();
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);

        box.addView(text("Web app link from Apps Script (Deploy → Web app):", 13, GREY));
        EditText url = new EditText(this);
        url.setHint("https://script.google.com/macros/s/…/exec");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(Store.url(this));
        box.addView(url);

        box.addView(text("Secret key (the SECRET in the script):", 13, GREY));
        EditText secret = new EditText(this);
        secret.setSingleLine(true);
        secret.setText(Store.secret(this));
        box.addView(secret);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Google Sheet link")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    Store.saveSettings(this, url.getText().toString(), secret.getText().toString());
                    render();
                })
                .setNeutralButton("Test", null)
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            Store.saveSettings(this, url.getText().toString(), secret.getText().toString());
            Toast.makeText(this, "Testing…", Toast.LENGTH_SHORT).show();
            SheetClient.ping(this, (ok, msg) ->
                    Toast.makeText(this, (ok ? "✓ " : "✗ ") + msg, Toast.LENGTH_LONG).show());
        }));
        dialog.show();
    }

    // ------------------------------------------------------------------ view helpers

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), Color.parseColor("#E5E7EB"));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        card.setLayoutParams(lp);
        return card;
    }

    private TextView label(String s) {
        TextView t = text(s, 14, Color.BLACK, true);
        t.setPadding(0, dp(10), 0, dp(2));
        return t;
    }

    private TextView text(String s, int sp, int color) {
        return text(s, sp, color, false);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static final class SimpleWatcher implements TextWatcher {
        interface OnText { void changed(String s); }
        private final OnText cb;
        SimpleWatcher(OnText cb) { this.cb = cb; }
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void afterTextChanged(Editable s) { cb.changed(s.toString()); }
    }
}
