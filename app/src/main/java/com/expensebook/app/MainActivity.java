package com.expensebook.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

public class MainActivity extends Activity {

    private static final int GREEN = Color.parseColor("#1E7A4C");
    private static final int GREEN_SOFT = Color.parseColor("#E3F1EA");
    private static final int GREY = Color.parseColor("#6B7280");
    private static final int LINE = Color.parseColor("#E5E7EB");
    private static final int PAGE = Color.parseColor("#F2F4F3");
    private static final int WARN_BG = Color.parseColor("#FFF4CE");
    private static final int WARN = Color.parseColor("#7A4A00");

    private static final int REQ_OPEN = 1;
    private static final int REQ_EXPORT = 2;
    private static final int REQ_BACKUP = 3;

    private static final String TAB_SORT = "sort", TAB_SUMMARY = "summary", TAB_SKIPPED = "skipped", TAB_NOTES = "notes";
    private static final String[] TAB_IDS = {TAB_SORT, Sheets.CAR, Sheets.BIKE, Sheets.GENERAL, TAB_SUMMARY, TAB_NOTES};
    private static final String[] TAB_NAMES = {"To sort", "🚗 Car", "🏍 Bike", "🧾 General", "Summary", "📝 Notes"};

    private final Handler main = new Handler(Looper.getMainLooper());
    private Book book;
    private String tab = TAB_SORT;
    private boolean listMode;                 // To sort: list of forms instead of one question at a time
    private int questionOffset;               // "Later" moves on without answering
    private final java.util.ArrayDeque<List<Entry[]>> undo = new java.util.ArrayDeque<>();   // {live, before}
    private NoteSheet openNote;               // Notes: the sheet being edited
    private final Runnable saveSoon = () -> book.save();
    private int summaryYear;
    private int exportYear;

    private LinearLayout list;
    private ScrollView scroll;
    private Button bottomButton;
    private final Button[] tabButtons = new Button[TAB_IDS.length];

    // ================================================================ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        book = Book.load(this);
        summaryYear = Calendar.getInstance().get(Calendar.YEAR);
        if (book.with(Entry.PENDING).isEmpty() && !book.entries.isEmpty()) tab = Sheets.GENERAL;
        buildLayout();
        render();
        handleIntent(getIntent());
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(saveSoon);
        book.save();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    /** A file shared or opened from another app, e.g. the Paytm download notification. */
    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri uri = null;
        if (Intent.ACTION_SEND.equals(intent.getAction())) uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        else if (Intent.ACTION_VIEW.equals(intent.getAction())) uri = intent.getData();
        if (uri != null) {
            setIntent(new Intent(this, MainActivity.class));   // don't import twice on rotation
            importFile(uri);
        }
    }

    // ================================================================ menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Import Paytm statement");
        menu.add(0, 2, 0, "Add expense by hand");
        menu.add(0, 3, 0, "Export to Excel");
        menu.add(0, 4, 0, "Import my old expense workbook");
        menu.add(0, 5, 0, "Skipped payments");
        menu.add(0, 6, 0, "Back up my data");
        menu.add(0, 7, 0, "Restore from backup");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case 1: case 4: pickFile(); return true;
            case 2: editDialog(null); return true;
            case 3: chooseExportYear(); return true;
            case 5: tab = TAB_SKIPPED; render(); return true;
            case 6: startBackup(); return true;
            case 7: pickFile(); return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ================================================================ files

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel", "text/csv", "text/comma-separated-values", "application/octet-stream",
                "application/json", "text/plain"});
        startActivityForResult(i, REQ_OPEN);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQ_OPEN) importFile(data.getData());
        else if (requestCode == REQ_EXPORT) writeExport(data.getData());
        else if (requestCode == REQ_BACKUP) writeBackup(data.getData());
    }

    private void importFile(Uri uri) {
        Toast.makeText(this, "Reading file…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            Map<String, List<List<String>>> sheets;
            String error = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                byte[] bytes = XlsxReader.readAll(in);
                String asText = bytes.length > 0 && bytes[0] == '{' ? new String(bytes, java.nio.charset.StandardCharsets.UTF_8) : "";
                if (Book.isBackup(asText)) {
                    main.post(() -> confirmRestore(asText));
                    return;
                }
                sheets = XlsxReader.read(bytes);
            } catch (Exception e) {
                sheets = null;
                error = "Couldn't open this file: " + e.getMessage();
            }
            final Map<String, List<List<String>>> s = sheets;
            final String err = error;
            main.post(() -> {
                if (err != null) { alert("Can't read the file", err); return; }
                handleSheets(s);
            });
        }).start();
    }

    private void handleSheets(Map<String, List<List<String>>> sheets) {
        List<Entry> payments = Importer.parsePaytm(sheets);
        if (payments != null) {
            Importer.Result r = Importer.addPaytm(payments, book.entries, book.payees);
            book.save();
            tab = r.asked > 0 ? TAB_SORT : Sheets.GENERAL;
            render();
            alert("Paytm statement imported", r.message() + (r.asked > 0 ? "\n\nAnswer the questions in “To sort”." : ""));
            return;
        }
        if (Importer.isWorkbook(sheets)) {
            confirmWorkbook(sheets);
            return;
        }
        String hint = "Use the Excel file from Paytm (Balance & History → Download Statement → Excel). "
                + "It has a “Passbook Payment History” tab with one row per payment.";
        alert("No payments found in this file", hint);
    }

    private void confirmRestore(String text) {
        new AlertDialog.Builder(this)
                .setTitle("Restore this backup?")
                .setMessage("Everything in the app now is replaced by the backup.")
                .setPositiveButton("Restore", (d, w) -> {
                    try {
                        book.restore(text);
                        tab = book.with(Entry.PENDING).isEmpty() ? Sheets.GENERAL : TAB_SORT;
                        render();
                        Toast.makeText(this, "Restored " + book.entries.size() + " entries", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        alert("Couldn't restore", e.getMessage());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        Calendar c = Calendar.getInstance();
        i.putExtra(Intent.EXTRA_TITLE, String.format(Locale.ROOT, "Expense Book backup %d-%02d-%02d.json",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)));
        startActivityForResult(i, REQ_BACKUP);
    }

    private void writeBackup(Uri uri) {
        try (OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
            os.write(book.toJsonString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(this, "Backup saved", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            alert("Couldn't save the backup", e.getMessage());
        }
    }

    private void confirmWorkbook(Map<String, List<List<String>>> sheets) {
        int thisYear = Calendar.getInstance().get(Calendar.YEAR);
        String[] years = {String.valueOf(thisYear), String.valueOf(thisYear - 1)};
        new AlertDialog.Builder(this)
                .setTitle("Which year are these rows from?")
                .setItems(years, (d, which) -> {
                    int year = Integer.parseInt(years[which]);
                    List<Entry> rows = Importer.parseWorkbook(sheets, year);
                    int car = 0, bike = 0, gen = 0;
                    for (Entry e : rows) {
                        if (Sheets.CAR.equals(e.sheet)) car++;
                        else if (Sheets.BIKE.equals(e.sheet)) bike++;
                        else gen++;
                    }
                    String msg = "CarTracker: " + car + " rows\nBikeTracker: " + bike + " rows\nExpenses: " + gen + " rows\n\n"
                            + "Only these three sheets are read. Odometer readings aren't kept."
                            + (book.hasWorkbookRows() ? "\n\nRows from your earlier workbook import will be replaced." : "");
                    new AlertDialog.Builder(this)
                            .setTitle("Import " + rows.size() + " rows for " + year + "?")
                            .setMessage(msg)
                            .setPositiveButton("Import", (d2, w) -> {
                                book.replaceWorkbookRows(rows);
                                book.save();
                                tab = Sheets.GENERAL;
                                render();
                                Toast.makeText(this, rows.size() + " rows imported", Toast.LENGTH_LONG).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .show();
    }

    private void chooseExportYear() {
        TreeSet<Integer> years = book.years();
        if (years.isEmpty()) {
            alert("Nothing to export", "Import a Paytm statement or add an expense first.");
            return;
        }
        if (years.size() == 1) {
            startExport(years.first());
            return;
        }
        List<Integer> ys = new ArrayList<>(years.descendingSet());
        String[] labels = new String[ys.size()];
        for (int i = 0; i < ys.size(); i++) labels[i] = String.valueOf(ys.get(i));
        new AlertDialog.Builder(this).setTitle("Export which year?")
                .setItems(labels, (d, w) -> startExport(ys.get(w))).show();
    }

    private void startExport(int year) {
        exportYear = year;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        i.putExtra(Intent.EXTRA_TITLE, "Expenses " + year + ".xlsx");
        startActivityForResult(i, REQ_EXPORT);
    }

    private void writeExport(Uri uri) {
        try (OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
            Importer.export(book.entries, exportYear, book.notes).write(os);
            Toast.makeText(this, "Saved Expenses " + exportYear + ".xlsx", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            alert("Couldn't save", e.getMessage());
        }
    }

    // ================================================================ layout

    private void buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAGE);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(6), dp(6), dp(6), 0);
        for (int i = 0; i < TAB_IDS.length; i++) {
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            b.setMinWidth(0);
            b.setPadding(dp(12), 0, dp(12), 0);
            final String id = TAB_IDS[i];
            b.setOnClickListener(v -> { tab = id; if (TAB_NOTES.equals(id)) openNote = null; render(); });
            tabs.addView(b);
            tabButtons[i] = b;
        }
        hs.addView(tabs);
        root.addView(hs);

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(10), dp(4), dp(10), dp(16));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        bottomButton = new Button(this);
        bottomButton.setAllCaps(false);
        bottomButton.setTextColor(Color.WHITE);
        bottomButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        bottomButton.setBackgroundColor(GREEN);
        root.addView(bottomButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        setContentView(root);
    }

    private void render() {
        int pending = book.with(Entry.PENDING).size();
        for (int i = 0; i < TAB_IDS.length; i++) {
            boolean on = TAB_IDS[i].equals(tab);
            String name = TAB_NAMES[i];
            if (TAB_SORT.equals(TAB_IDS[i]) && pending > 0) name += " (" + pending + ")";
            tabButtons[i].setText(name);
            tabButtons[i].setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            tabButtons[i].setTextColor(on ? GREEN : GREY);
        }
        list.removeAllViews();
        if (TAB_NOTES.equals(tab)) renderNotes();
        else if (book.entries.isEmpty()) renderWelcome();
        else if (TAB_SORT.equals(tab)) { if (listMode) renderToSort(); else renderQuestions(); }
        else if (TAB_SKIPPED.equals(tab)) renderSkipped();
        else if (TAB_SUMMARY.equals(tab)) renderSummary();
        else renderSheet(tab);
        updateBottom();
    }

    private void updateBottom() {
        int ready = 0;
        for (Entry e : book.with(Entry.PENDING)) if (e.complete()) ready++;
        if (TAB_NOTES.equals(tab)) {
            if (openNote == null) {
                bottomButton.setText("＋ New notes sheet");
                bottomButton.setOnClickListener(v -> newNoteSheet());
            } else {
                bottomButton.setText("＋ Add row");
                bottomButton.setOnClickListener(v -> { openNote.addRow(); book.save(); render(); scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); });
            }
        } else if (TAB_SORT.equals(tab) && listMode && ready > 0) {
            bottomButton.setText("Add all filled in (" + ready + ")");
            bottomButton.setOnClickListener(v -> addAllFilled());
        } else if (Sheets.isSheet(tab)) {
            bottomButton.setText("＋ Add expense by hand");
            bottomButton.setOnClickListener(v -> editDialog(newManual(tab)));
        } else {
            bottomButton.setText("📄 Import Paytm statement");
            bottomButton.setOnClickListener(v -> pickFile());
        }
    }

    // ================================================================ screens

    private void renderWelcome() {
        LinearLayout c = card();
        c.addView(text("Welcome to Expense Book", 20, Color.BLACK, true));
        c.addView(pad(text("Everything stays on this phone. Nothing is sent anywhere.", 14, GREY, false), 0, 4, 0, 10));
        c.addView(text("1. Bring your current expenses (optional)", 15, Color.BLACK, true));
        c.addView(pad(text("Import your expense Excel file so this year's rows are included. Only CarTracker, "
                + "BikeTracker and Expenses are read.", 14, GREY, false), 0, 2, 0, 6));
        Button wb = button("Import my expense workbook", false);
        wb.setOnClickListener(v -> pickFile());
        c.addView(wb);
        c.addView(pad(text("2. Import a Paytm statement", 15, Color.BLACK, true), 0, 14, 0, 0));
        c.addView(pad(text("In Paytm: Balance & History → Download Statement → Excel. Then tap the download "
                + "notification → Share → Expense Book. Or tap the button below and pick the file.", 14, GREY, false), 0, 2, 0, 6));
        Button pt = button("Import Paytm statement", true);
        pt.setOnClickListener(v -> pickFile());
        c.addView(pt);
        list.addView(c);
    }


    // ================================================================ one question at a time

    private void renderQuestions() {
        List<Entry> pending = book.with(Entry.PENDING);
        if (pending.isEmpty()) {
            LinearLayout c = card();
            TextView t = text("✓ All sorted", 22, GREEN, true);
            t.setGravity(Gravity.CENTER);
            c.addView(t);
            TextView sub = text("Import a new Paytm statement every few weeks. Payments already imported never come back, "
                    + "so overlapping dates are fine.", 14, GREY, false);
            sub.setGravity(Gravity.CENTER);
            c.addView(pad(sub, 0, dp(6), 0, 0));
            if (!undo.isEmpty()) {
                Button u = button("↶ Undo last answer", false);
                u.setOnClickListener(v -> undoLast());
                c.addView(pad(u, 0, dp(12), 0, 0));
            }
            list.addView(pad(c, 0, dp(16), 0, 0));
            addSkippedLink();
            return;
        }
        int i = Math.floorMod(questionOffset, pending.size());
        Entry e = pending.get(i);

        // Progress
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(4), dp(8), dp(4), dp(4));
        top.addView(text(pending.size() + (pending.size() == 1 ? " question left" : " questions left"), 15, GREY, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView asList = text("Show as list", 14, GREEN, false);
        asList.setOnClickListener(v -> { listMode = true; render(); });
        top.addView(asList);
        list.addView(top);

        LinearLayout c = card();
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        TextView amount = text(Fmt.money(e.amount), 30, Color.BLACK, true);
        c.addView(amount);
        c.addView(text(e.payee.isEmpty() ? "Payment" : e.payee, 18, Color.BLACK, true));
        String meta = e.day + " " + Sheets.MONTHS[Math.max(0, e.month - 1)] + " " + e.year
                + (e.time.length() >= 5 ? " · " + e.time.substring(0, 5) : "")
                + (e.account.isEmpty() ? "" : " · " + e.account);
        c.addView(text(meta, 13, GREY, false));
        if (!e.tag.isEmpty()) c.addView(pad(text("Paytm tag: " + e.tag, 13, GREY, false), 0, dp(2), 0, 0));

        TextView q = text(Importer.question(e), 18, Color.BLACK, true);
        q.setPadding(0, dp(16), 0, dp(8));
        c.addView(q);

        List<Entry> same = book.samePayeePending(e);
        CheckBox alsoOthers = new CheckBox(this);
        if (!same.isEmpty()) {
            StringBuilder amounts = new StringBuilder();
            for (int k = 0; k < Math.min(3, same.size()); k++) amounts.append(k == 0 ? "" : ", ").append(Fmt.money(same.get(k).amount));
            if (same.size() > 3) amounts.append("…");
            alsoOthers.setText("Same answer for " + same.size() + " more from " + e.payee + " (" + amounts + ")");
            alsoOthers.setChecked(true);
            alsoOthers.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        }

        // One-tap answers
        for (String[] a : Importer.quickAnswers(e, book.usual(Sheets.GENERAL, 6))) {
            Button b = answerButton(Sheets.label(a[0]) + "  ·  " + a[1], true);
            b.setOnClickListener(v -> answer(e, a[0], a[1], alsoOthers.isChecked() && !same.isEmpty()));
            c.addView(b);
        }
        Button skip = answerButton(Importer.isTransfer(e) ? "🚫  Not an expense (skip)" : "🚫  Skip, not an expense", false);
        skip.setOnClickListener(v -> answer(e, null, null, alsoOthers.isChecked() && !same.isEmpty()));
        c.addView(skip);

        // Something else: sheet, then group, then item
        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.VERTICAL);
        more.setVisibility(View.GONE);
        Button other = answerButton("…  Something else", false);
        other.setOnClickListener(v -> {
            other.setVisibility(View.GONE);
            more.setVisibility(View.VISIBLE);
            fillMore(more, e, null, () -> alsoOthers.isChecked() && !same.isEmpty());
        });
        c.addView(other);
        c.addView(more);

        // Note
        TextView addNote = text("＋ Add a note" + (e.note.isEmpty() || e.note.equals(e.payee) ? "" : " (" + e.note + ")"), 14, GREEN, false);
        addNote.setPadding(0, dp(12), 0, dp(4));
        EditText note = new EditText(this);
        note.setHint("Note, e.g. Mumbai trip");
        note.setText(e.note);
        note.setVisibility(View.GONE);
        note.addTextChangedListener(watcher(t -> e.note = t.trim()));
        addNote.setOnClickListener(v -> { addNote.setVisibility(View.GONE); note.setVisibility(View.VISIBLE); note.requestFocus(); });
        c.addView(addNote);
        c.addView(note);
        if (!same.isEmpty()) c.addView(pad(alsoOthers, 0, dp(6), 0, 0));
        list.addView(c);

        // Undo / Later
        LinearLayout nav = new LinearLayout(this);
        nav.setPadding(0, dp(6), 0, 0);
        Button undoB = button("↶ Undo", false);
        undoB.setEnabled(!undo.isEmpty());
        undoB.setAlpha(undo.isEmpty() ? 0.4f : 1f);
        undoB.setOnClickListener(v -> undoLast());
        Button later = button("Later ›", false);
        later.setEnabled(pending.size() > 1);
        later.setAlpha(pending.size() > 1 ? 1f : 0.4f);
        later.setOnClickListener(v -> { questionOffset++; render(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
        lp.setMargins(0, 0, dp(8), 0);
        nav.addView(undoB, lp);
        nav.addView(later, new LinearLayout.LayoutParams(0, dp(48), 1));
        list.addView(nav);
        addSkippedLink();
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    private interface Flag { boolean get(); }

    /** Sheet buttons, then the chosen sheet's groups and items as buttons, plus "type my own". */
    private void fillMore(LinearLayout more, Entry e, String sheet, Flag also) {
        more.removeAllViews();
        more.addView(label("Which sheet?"));
        LinearLayout sheets = new LinearLayout(this);
        for (String id : Sheets.IDS) {
            Button b = chip(Sheets.label(id), id.equals(sheet));
            b.setOnClickListener(v -> fillMore(more, e, id, also));
            sheets.addView(b, chipParams());
        }
        more.addView(sheets);
        if (sheet == null) return;
        for (Categories.Group g : Categories.groups(sheet, book.usual(sheet, 6))) {
            more.addView(pad(text(g.name, 14, GREY, true), 0, dp(10), 0, dp(2)));
            LinearLayout row = null;
            for (int k = 0; k < g.items.length; k++) {
                if (k % 3 == 0) {
                    row = new LinearLayout(this);
                    more.addView(row);
                }
                String item = g.items[k];
                Button b = chip(item, false);
                b.setOnClickListener(v -> answer(e, sheet, item, also.get()));
                row.addView(b, chipParams());
            }
            for (int k = g.items.length % 3; k > 0 && k < 3; k++) row.addView(new View(this), chipParams());
        }
        more.addView(pad(text("✏️ Type my own", 14, GREY, true), 0, dp(10), 0, dp(2)));
        LinearLayout ownRow = new LinearLayout(this);
        EditText own = new EditText(this);
        own.setHint("e.g. car loan, printer ink");
        own.setSingleLine(true);
        Button ok = button("Add", true);
        ok.setOnClickListener(v -> {
            String t = own.getText().toString().trim();
            if (t.isEmpty()) return;
            answer(e, sheet, Categories.canonical(sheet, t), also.get());
        });
        ownRow.addView(own, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ownRow.addView(ok, new LinearLayout.LayoutParams(dp(80), dp(46)));
        more.addView(ownRow);
    }

    /** Records an answer (sheet null = skip) for e, and for the same payee's other waiting payments if asked. */
    private void answer(Entry e, String sheet, String category, boolean alsoSamePayee) {
        List<Entry> targets = new ArrayList<>();
        targets.add(e);
        if (alsoSamePayee) targets.addAll(book.samePayeePending(e));
        List<Entry[]> step = new ArrayList<>();
        for (Entry t : targets) {
            step.add(new Entry[]{t, t.copy()});
            if (sheet == null) {
                t.status = Entry.SKIPPED;
                t.reason = "Skipped by you";
            } else {
                t.status = Entry.SORTED;
                t.sheet = sheet;
                t.category = category;
                t.reason = "";
                if (t != e && t.note.isEmpty()) t.note = t.payee;
            }
        }
        if (sheet != null) book.remember(e);
        book.save();
        undo.push(step);
        if (undo.size() > 30) undo.removeLast();
        String msg = sheet == null ? "Skipped" : "✓ " + Sheets.label(sheet) + " · " + category;
        if (targets.size() > 1) msg += " (" + targets.size() + " payments)";
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        render();
    }

    private void undoLast() {
        if (undo.isEmpty()) return;
        for (Entry[] pair : undo.pop()) pair[0].copyFrom(pair[1]);
        book.save();
        questionOffset = 0;
        Toast.makeText(this, "Undone", Toast.LENGTH_SHORT).show();
        render();
    }

    private void addSkippedLink() {
        int skipped = book.with(Entry.SKIPPED).size();
        if (skipped == 0) return;
        TextView link = text("Skipped payments (" + skipped + ") ›", 15, GREEN, false);
        link.setPadding(dp(4), dp(14), dp(4), dp(12));
        link.setOnClickListener(v -> { tab = TAB_SKIPPED; render(); });
        list.addView(link);
    }

    private Button answerButton(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(12), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        if (primary) {
            bg.setColor(GREEN_SOFT);
            bg.setStroke(dp(1), GREEN);
            b.setTextColor(GREEN);
            b.setTypeface(null, Typeface.BOLD);
        } else {
            bg.setColor(Color.WHITE);
            bg.setStroke(dp(1), LINE);
            b.setTextColor(Color.DKGRAY);
        }
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(0, dp(5), 0, dp(5));
        b.setLayoutParams(lp);
        return b;
    }

    private Button chip(String s, boolean on) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(4), dp(10), dp(4), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(on ? GREEN_SOFT : Color.WHITE);
        bg.setStroke(dp(on ? 2 : 1), on ? GREEN : LINE);
        b.setBackground(bg);
        b.setTextColor(on ? GREEN : Color.BLACK);
        return b;
    }

    private LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        return lp;
    }

    // ================================================================ notes

    private void renderNotes() {
        if (openNote != null && !book.notes.contains(openNote)) openNote = null;
        if (openNote != null) { renderGrid(openNote); return; }
        list.addView(pad(text("Your own sheets for personal notes. Type anything; nothing is calculated. "
                + "They're included in Back up and in Export to Excel.", 14, GREY, false), dp(4), dp(8), dp(4), dp(6)));
        if (book.notes.isEmpty()) {
            TextView t = text("No notes sheets yet.\nTap “＋ New notes sheet” below.", 15, GREY, false);
            t.setGravity(Gravity.CENTER);
            list.addView(pad(t, dp(16), dp(30), dp(16), dp(16)));
        }
        for (NoteSheet n : book.notes) {
            LinearLayout c = card();
            c.addView(text("📝 " + n.name, 17, Color.BLACK, true));
            int used = n.usedRows();
            c.addView(text(used == 0 ? "Empty" : used + " row" + (used == 1 ? "" : "s") + " · " + n.cols + " columns", 13, GREY, false));
            c.setOnClickListener(v -> { openNote = n; render(); });
            c.setOnLongClickListener(v -> { noteMenu(n); return true; });
            list.addView(c);
        }
    }

    private void newNoteSheet() {
        EditText name = new EditText(this);
        name.setHint("e.g. Shopping list, Car service log");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this).setTitle("New notes sheet").setView(box)
                .setPositiveButton("Create", (d, w) -> {
                    String n = name.getText().toString().trim();
                    NoteSheet s = NoteSheet.create(n.isEmpty() ? "Notes " + (book.notes.size() + 1) : n);
                    book.notes.add(s);
                    book.save();
                    openNote = s;
                    render();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void noteMenu(NoteSheet n) {
        new AlertDialog.Builder(this).setTitle(n.name)
                .setItems(new String[]{"Rename", "Delete sheet"}, (d, w) -> {
                    if (w == 0) {
                        EditText name = new EditText(this);
                        name.setText(n.name);
                        name.setSingleLine(true);
                        LinearLayout box = new LinearLayout(this);
                        box.setPadding(dp(20), dp(8), dp(20), 0);
                        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                        new AlertDialog.Builder(this).setTitle("Rename").setView(box)
                                .setPositiveButton("Save", (d2, w2) -> {
                                    String t = name.getText().toString().trim();
                                    if (!t.isEmpty()) n.name = t;
                                    book.save();
                                    render();
                                }).setNegativeButton("Cancel", null).show();
                    } else {
                        new AlertDialog.Builder(this).setMessage("Delete “" + n.name + "” and everything in it?")
                                .setPositiveButton("Delete", (d2, w2) -> {
                                    book.notes.remove(n);
                                    if (openNote == n) openNote = null;
                                    book.save();
                                    render();
                                }).setNegativeButton("Cancel", null).show();
                    }
                }).show();
    }

    /** Excel-like grid: column letters, row numbers, a text box per cell. Row 1 is bold, for headings. */
    private void renderGrid(NoteSheet n) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(2), dp(6), dp(2), dp(6));
        TextView back = text("‹ All notes", 15, GREEN, false);
        back.setPadding(dp(4), dp(8), dp(12), dp(8));
        back.setOnClickListener(v -> { book.save(); openNote = null; render(); });
        bar.addView(back);
        TextView title = text(n.name, 17, Color.BLACK, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button addCol = button("＋ Column", false);
        addCol.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        addCol.setOnClickListener(v -> { n.addColumn(); book.save(); render(); });
        bar.addView(addCol, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        TextView menu = text("  ⋮  ", 22, Color.DKGRAY, true);
        menu.setOnClickListener(v -> noteMenu(n));
        bar.addView(menu);
        list.addView(bar);
        list.addView(pad(text("Tap a cell to type. Long-press a row number or column letter to insert or delete.", 12, GREY, false),
                dp(4), 0, dp(4), dp(6)));

        int cellW = dp(130), headW = dp(40);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setBackgroundColor(LINE);
        grid.setPadding(dp(1), dp(1), dp(1), dp(1));

        LinearLayout head = new LinearLayout(this);
        head.addView(headerCell("", headW));
        for (int c = 0; c < n.cols; c++) {
            final int col = c;
            TextView h = headerCell(XlsxWriter.col(c), cellW);
            h.setOnLongClickListener(v -> { columnMenu(n, col); return true; });
            head.addView(h);
        }
        grid.addView(head);

        for (int r = 0; r < n.rows.size(); r++) {
            final int row = r;
            LinearLayout line = new LinearLayout(this);
            TextView num = headerCell(String.valueOf(r + 1), headW);
            num.setOnLongClickListener(v -> { rowMenu(n, row); return true; });
            line.addView(num);
            for (int c = 0; c < n.cols; c++) {
                final int col = c;
                EditText cell = new EditText(this);
                cell.setText(n.get(r, c));
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                cell.setTextColor(Color.BLACK);
                cell.setBackgroundColor(Color.WHITE);
                cell.setPadding(dp(6), dp(8), dp(6), dp(8));
                cell.setMinHeight(dp(44));
                cell.setMaxLines(4);
                cell.setGravity(Gravity.TOP | Gravity.START);
                cell.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                if (r == 0) cell.setTypeface(null, Typeface.BOLD);
                cell.addTextChangedListener(watcher(t -> {
                    n.set(row, col, t);
                    main.removeCallbacks(saveSoon);
                    main.postDelayed(saveSoon, 800);
                }));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW, ViewGroup.LayoutParams.MATCH_PARENT);
                lp.setMargins(dp(1), dp(1), 0, 0);
                line.addView(cell, lp);
            }
            grid.addView(line);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(grid);
        list.addView(hs);
    }

    private TextView headerCell(String s, int width) {
        TextView t = text(s, 13, GREY, true);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundColor(Color.parseColor("#F3F4F6"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.setMargins(dp(1), dp(1), 0, 0);
        t.setLayoutParams(lp);
        t.setMinHeight(dp(32));
        return t;
    }

    private void rowMenu(NoteSheet n, int row) {
        new AlertDialog.Builder(this).setTitle("Row " + (row + 1))
                .setItems(new String[]{"Insert row above", "Insert row below", "Delete row"}, (d, w) -> {
                    if (w == 0) n.insertRow(row);
                    else if (w == 1) n.insertRow(row + 1);
                    else n.deleteRow(row);
                    book.save();
                    render();
                }).show();
    }

    private void columnMenu(NoteSheet n, int col) {
        new AlertDialog.Builder(this).setTitle("Column " + XlsxWriter.col(col))
                .setItems(new String[]{"Insert column left", "Insert column right", "Delete column"}, (d, w) -> {
                    if (w == 0) n.insertColumn(col);
                    else if (w == 1) n.insertColumn(col + 1);
                    else n.deleteColumn(col);
                    book.save();
                    render();
                }).show();
    }

    private void renderToSort() {
        List<Entry> pending = book.with(Entry.PENDING);
        if (pending.isEmpty()) {
            TextView t = text("✓ Nothing to sort.\n\nImport a new Paytm statement every few weeks. Payments already "
                    + "imported never come back, so overlapping dates are fine.", 15, GREY, false);
            t.setGravity(Gravity.CENTER);
            list.addView(pad(t, dp(16), dp(40), dp(16), dp(16)));
        } else {
            list.addView(pad(text(pending.size() + " payment" + (pending.size() == 1 ? "" : "s")
                    + " need your answer. Everything else was sorted automatically.", 14, GREY, false), dp(4), dp(6), dp(4), dp(2)));
            TextView qa = text("Answer one at a time ›", 15, GREEN, true);
            qa.setPadding(dp(4), dp(6), dp(4), dp(6));
            qa.setOnClickListener(v -> { listMode = false; render(); });
            list.addView(qa);
        }
        for (Entry e : pending) list.addView(sortCard(e));
        int skipped = book.with(Entry.SKIPPED).size();
        if (skipped > 0) {
            TextView link = text("Skipped payments (" + skipped + ") ›", 15, GREEN, false);
            link.setPadding(dp(4), dp(12), dp(4), dp(12));
            link.setOnClickListener(v -> { tab = TAB_SKIPPED; render(); });
            list.addView(link);
        }
    }

    private View sortCard(Entry e) {
        LinearLayout c = card();
        c.addView(headline(e));
        if (!e.reason.isEmpty()) c.addView(warn("❓ " + e.reason));
        c.addView(form(e, this::updateBottom));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setPadding(0, dp(10), 0, 0);
        Button add = button("Add", true);
        Button skip = button("Skip", false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
        lp.setMargins(0, 0, dp(8), 0);
        buttons.addView(add, lp);
        buttons.addView(skip, new LinearLayout.LayoutParams(0, dp(46), 0.6f));
        c.addView(buttons);

        add.setOnClickListener(v -> {
            if (!e.complete()) {
                Toast.makeText(this, "Choose a sheet and what it was for", Toast.LENGTH_SHORT).show();
                return;
            }
            e.status = Entry.SORTED;
            e.category = e.category.trim();
            e.reason = "";
            book.remember(e);
            int more = book.prefillSamePayee(e);
            book.save();
            Toast.makeText(this, "Added to " + e.sheet + (more > 0 ? ". Filled in " + more + " more from " + e.payee : ""),
                    Toast.LENGTH_SHORT).show();
            render();
        });
        skip.setOnClickListener(v -> {
            e.status = Entry.SKIPPED;
            e.reason = "Skipped by you";
            book.save();
            render();
        });
        return c;
    }

    private void addAllFilled() {
        int n = 0;
        for (Entry e : book.with(Entry.PENDING)) {
            if (!e.complete()) continue;
            e.status = Entry.SORTED;
            e.category = e.category.trim();
            e.reason = "";
            book.remember(e);
            n++;
        }
        book.save();
        Toast.makeText(this, n + " added", Toast.LENGTH_SHORT).show();
        render();
    }

    private void renderSkipped() {
        List<Entry> skipped = book.with(Entry.SKIPPED);
        list.addView(pad(text("Skipped payments are not in any sheet. Tap “Sort it” to put one back.", 14, GREY, false),
                dp(4), dp(6), dp(4), dp(4)));
        for (Entry e : skipped) {
            LinearLayout c = card();
            c.addView(headline(e));
            if (!e.reason.isEmpty()) c.addView(pad(text(e.reason, 13, GREY, false), 0, dp(4), 0, 0));
            Button back = button("Sort it", false);
            back.setOnClickListener(v -> {
                e.status = Entry.PENDING;
                e.reason = "You moved it back from Skipped";
                book.save();
                Toast.makeText(this, "Moved to To sort", Toast.LENGTH_SHORT).show();
                render();
            });
            c.addView(back);
            list.addView(c);
        }
    }

    private void renderSheet(String sheet) {
        List<Entry> rows = book.sheet(sheet);
        if (rows.isEmpty()) {
            TextView t = text("No expenses in " + Sheets.label(sheet) + " yet.", 15, GREY, false);
            t.setGravity(Gravity.CENTER);
            list.addView(pad(t, dp(16), dp(40), dp(16), dp(16)));
            return;
        }
        int curYear = -1, curMonth = -1;
        LinearLayout group = null;
        TextView groupTotal = null;
        double total = 0;
        for (Entry e : rows) {
            if (e.year != curYear || e.month != curMonth) {
                if (groupTotal != null) groupTotal.setText(Fmt.money(total));
                curYear = e.year;
                curMonth = e.month;
                total = 0;
                LinearLayout head = new LinearLayout(this);
                head.setPadding(dp(4), dp(14), dp(4), dp(4));
                head.addView(text(Sheets.MONTHS[e.month - 1] + " " + e.year, 16, Color.BLACK, true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                groupTotal = text("", 16, Color.BLACK, true);
                head.addView(groupTotal);
                list.addView(head);
                group = card();
                group.setPadding(dp(12), dp(4), dp(12), dp(4));
                list.addView(group);
            }
            total += e.amount;
            group.addView(sheetRow(e));
        }
        if (groupTotal != null) groupTotal.setText(Fmt.money(total));
    }

    private View sheetRow(Entry e) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9));
        TextView day = text(e.day > 0 ? String.valueOf(e.day) : "–", 15, GREY, false);
        row.addView(day, new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(text(e.category, 15, Color.BLACK, false));
        if (!e.note.isEmpty()) {
            TextView n = text(e.note, 13, GREY, false);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mid.addView(n);
        }
        row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(text(Fmt.money(e.amount), 15, Color.BLACK, true));
        row.setOnClickListener(v -> editDialog(e));
        return row;
    }

    private void renderSummary() {
        TreeSet<Integer> years = book.years();
        if (!years.isEmpty() && !years.contains(summaryYear)) summaryYear = years.last();

        LinearLayout yearRow = new LinearLayout(this);
        yearRow.setGravity(Gravity.CENTER_VERTICAL);
        yearRow.setPadding(dp(4), dp(8), dp(4), dp(4));
        Button prev = button("‹", false);
        Button next = button("›", false);
        TextView y = text(String.valueOf(summaryYear), 20, Color.BLACK, true);
        y.setGravity(Gravity.CENTER);
        prev.setOnClickListener(v -> { summaryYear--; render(); });
        next.setOnClickListener(v -> { summaryYear++; render(); });
        yearRow.addView(prev, new LinearLayout.LayoutParams(dp(56), dp(44)));
        yearRow.addView(y, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        yearRow.addView(next, new LinearLayout.LayoutParams(dp(56), dp(44)));
        list.addView(yearRow);

        double[][] t = new double[13][4];   // [month][car, bike, general, total]
        for (Entry e : book.entries) {
            if (!Entry.SORTED.equals(e.status) || e.year != summaryYear || e.month < 1) continue;
            int k = Sheets.CAR.equals(e.sheet) ? 0 : Sheets.BIKE.equals(e.sheet) ? 1 : 2;
            t[e.month - 1][k] += e.amount;
            t[e.month - 1][3] += e.amount;
            t[12][k] += e.amount;
            t[12][3] += e.amount;
        }
        LinearLayout c = card();
        c.setPadding(dp(10), dp(6), dp(10), dp(6));
        c.addView(summaryRow("Month", "Car", "Bike", "General", "Total", true));
        for (int m = 0; m < 12; m++) {
            if (t[m][3] == 0) continue;
            c.addView(summaryRow(Sheets.MONTHS[m].substring(0, 3), Fmt.short_(t[m][0]), Fmt.short_(t[m][1]),
                    Fmt.short_(t[m][2]), Fmt.short_(t[m][3]), false));
        }
        c.addView(summaryRow("Year", Fmt.short_(t[12][0]), Fmt.short_(t[12][1]), Fmt.short_(t[12][2]),
                Fmt.short_(t[12][3]), true));
        list.addView(c);
        if (t[12][3] == 0) list.addView(pad(text("No expenses in " + summaryYear + ".", 14, GREY, false), dp(4), dp(6), 0, 0));
        Button exp = button("Export " + summaryYear + " to Excel", false);
        exp.setOnClickListener(v -> startExport(summaryYear));
        list.addView(pad(exp, 0, dp(10), 0, 0));
    }

    private View summaryRow(String a, String b, String c, String d, String e, boolean bold) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, dp(7), 0, dp(7));
        String[] cells = {a, b, c, d, e};
        float[] w = {1.0f, 1.1f, 1.0f, 1.2f, 1.2f};
        for (int i = 0; i < 5; i++) {
            TextView t = text(cells[i], 14, Color.BLACK, bold || i == 4);
            t.setGravity(i == 0 ? Gravity.START : Gravity.END);
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w[i]));
        }
        return r;
    }

    // ================================================================ the sheet + category form

    /** "1. Which sheet?" ticks, "2. What for?" dropdown (or own text) and a note. Edits {@code e} directly. */
    private LinearLayout form(Entry e, Runnable onChange) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.addView(label("1. Which sheet?"));
        RadioGroup sheets = new RadioGroup(this);
        sheets.setOrientation(RadioGroup.HORIZONTAL);
        for (String id : Sheets.IDS) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(Sheets.label(id));
            rb.setTag(id);
            rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            sheets.addView(rb, new RadioGroup.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (id.equals(e.sheet)) rb.setChecked(true);
        }
        f.addView(sheets);
        LinearLayout step2 = new LinearLayout(this);
        step2.setOrientation(LinearLayout.VERTICAL);
        f.addView(step2);
        fillStep2(step2, e, onChange);
        sheets.setOnCheckedChangeListener((g, checked) -> {
            RadioButton rb = g.findViewById(checked);
            if (rb == null) return;
            String s = (String) rb.getTag();
            if (!s.equals(e.sheet)) {
                e.sheet = s;
                if (!book.allCategories(s).contains(e.category)) e.category = Importer.defaultCategory(s, e);
            }
            fillStep2(step2, e, onChange);
            onChange.run();
        });
        return f;
    }

    private void fillStep2(LinearLayout step2, Entry e, Runnable onChange) {
        step2.removeAllViews();
        if (!Sheets.isSheet(e.sheet)) return;
        step2.addView(label("2. What for?"));
        List<String> items = new ArrayList<>();
        items.add("— choose —");
        for (String c : book.usual(e.sheet, 6)) items.add(c);                     // most used first
        for (String c : book.allCategories(e.sheet)) if (!items.contains(c)) items.add(c);
        items.add("✏️ Type my own…");
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        step2.addView(sp);
        EditText own = new EditText(this);
        own.setHint("Type the category");
        own.setSingleLine(true);
        step2.addView(own);
        int idx = items.indexOf(e.category);
        boolean custom = idx < 0 && !e.category.isEmpty();
        sp.setSelection(custom ? items.size() - 1 : Math.max(idx, 0), false);
        own.setVisibility(custom ? View.VISIBLE : View.GONE);
        if (custom) own.setText(e.category);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos == items.size() - 1) {
                    own.setVisibility(View.VISIBLE);
                    e.category = own.getText().toString().trim();
                } else {
                    own.setVisibility(View.GONE);
                    e.category = pos == 0 ? "" : items.get(pos);
                }
                onChange.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        own.addTextChangedListener(watcher(s -> { e.category = s.trim(); onChange.run(); }));

        step2.addView(label("Note (optional)"));
        EditText note = new EditText(this);
        note.setText(e.note);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        step2.addView(note);
        note.addTextChangedListener(watcher(s -> e.note = s.trim()));
    }

    // ================================================================ edit / add dialog

    private Entry newManual(String sheet) {
        Calendar c = Calendar.getInstance();
        Entry e = new Entry();
        e.id = "m-" + System.currentTimeMillis();
        e.source = "manual";
        e.status = Entry.SORTED;
        e.sheet = Sheets.isSheet(sheet) ? sheet : "";
        e.year = c.get(Calendar.YEAR);
        e.month = c.get(Calendar.MONTH) + 1;
        e.day = c.get(Calendar.DAY_OF_MONTH);
        e.time = String.format(Locale.ROOT, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        return e;
    }

    /** Edit an entry, or add a new one when {@code original} is null or not yet in the book. */
    private void editDialog(Entry original) {
        if (original == null) original = newManual(Sheets.isSheet(tab) ? tab : "");
        final Entry target = original;
        final boolean isNew = !book.entries.contains(target);
        final Entry e = Entry.fromJson(target.toJson());   // edit a copy

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), 0);
        if (!e.payee.isEmpty()) box.addView(text(e.payee, 15, Color.BLACK, true));

        box.addView(label("Amount (₹)"));
        EditText amount = new EditText(this);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (e.amount > 0) amount.setText(Fmt.plain(e.amount));
        box.addView(amount);

        box.addView(label("Date"));
        Button date = button(dateText(e), false);
        date.setOnClickListener(v -> new DatePickerDialog(this, (dp, y, m, d) -> {
            e.year = y;
            e.month = m + 1;
            e.day = d;
            date.setText(dateText(e));
        }, e.year > 0 ? e.year : Calendar.getInstance().get(Calendar.YEAR), Math.max(0, e.month - 1), Math.max(1, e.day)).show());
        box.addView(date);
        box.addView(form(e, () -> {}));

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Add expense" : "Edit expense")
                .setView(sv)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null);
        if (!isNew) b.setNeutralButton("Delete", null);
        AlertDialog d = b.create();
        d.setOnShowListener(x -> {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                double a = Importer.number(amount.getText().toString());
                if (!(a > 0)) { Toast.makeText(this, "Enter the amount", Toast.LENGTH_SHORT).show(); return; }
                e.amount = Math.round(a * 100) / 100.0;
                if (!e.complete()) { Toast.makeText(this, "Choose a sheet and what it was for", Toast.LENGTH_SHORT).show(); return; }
                e.category = e.category.trim();
                e.status = Entry.SORTED;
                if (isNew) book.entries.add(e);
                else book.entries.set(book.entries.indexOf(target), e);
                book.remember(e);
                book.save();
                d.dismiss();
                if (Sheets.isSheet(tab) && !tab.equals(e.sheet)) tab = e.sheet;
                render();
            });
            if (!isNew) d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                    new AlertDialog.Builder(this)
                            .setMessage("Delete " + Fmt.money(target.amount) + " " + target.category + "?")
                            .setPositiveButton("Delete", (q, w) -> {
                                if ("paytm".equals(target.source)) {
                                    target.status = Entry.SKIPPED;   // keep it, so a re-import doesn't bring it back
                                    target.reason = "Deleted by you";
                                } else {
                                    book.entries.remove(target);
                                }
                                book.save();
                                d.dismiss();
                                render();
                            })
                            .setNegativeButton("Cancel", null).show());
        });
        d.show();
    }

    private static String dateText(Entry e) {
        return (e.day > 0 ? e.day + " " : "") + Sheets.MONTHS[Math.max(0, e.month - 1)] + " " + e.year;
    }

    // ================================================================ view helpers

    private View headline(Entry e) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        top.addView(text(e.payee.isEmpty() ? "Payment" : e.payee, 17, Color.BLACK, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(text(Fmt.money(e.amount), 18, Color.BLACK, true));
        box.addView(top);
        String meta = e.day + " " + Sheets.MONTHS[Math.max(0, e.month - 1)].substring(0, 3) + " " + e.year
                + (e.time.length() >= 5 ? ", " + e.time.substring(0, 5) : "")
                + (e.account.isEmpty() ? "" : " · " + e.account)
                + (e.tag.isEmpty() ? "" : " · " + e.tag);
        box.addView(text(meta, 13, GREY, false));
        return box;
    }

    private TextView warn(String s) {
        TextView t = text(s, 14, WARN, false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(WARN_BG);
        bg.setCornerRadius(dp(8));
        t.setBackground(bg);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, 0);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), LINE);
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        c.setLayoutParams(lp);
        return c;
    }

    private Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        if (primary) {
            b.setTextColor(Color.WHITE);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(GREEN);
            bg.setCornerRadius(dp(10));
            b.setBackground(bg);
        } else {
            b.setTextColor(GREEN);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(GREEN_SOFT);
            bg.setCornerRadius(dp(10));
            b.setBackground(bg);
        }
        return b;
    }

    private TextView label(String s) {
        TextView t = text(s, 14, Color.BLACK, true);
        t.setPadding(0, dp(10), 0, dp(2));
        return t;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private static <T extends View> T pad(T v, int l, int t, int r, int b) {
        v.setPadding(l, t, r, b);
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void alert(String title, String msg) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton("OK", null).show();
    }

    private interface OnText { void changed(String s); }

    private static TextWatcher watcher(OnText cb) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { cb.changed(s.toString()); }
        };
    }
}
