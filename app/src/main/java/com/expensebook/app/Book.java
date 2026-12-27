package com.expensebook.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** The expense book, saved as one JSON file in the app's private storage. */
public final class Book {
    public final List<Entry> entries = new ArrayList<>();
    public final Map<String, String> payees = new HashMap<>();   // payee -> "sheet|category"
    private final File file;

    private Book(File file) {
        this.file = file;
    }

    public static Book load(Context c) {
        Book b = new Book(new File(c.getFilesDir(), "book.json"));
        if (!b.file.exists()) return b;
        try (FileInputStream in = new FileInputStream(b.file)) {
            JSONObject o = new JSONObject(new String(XlsxReader.readAll(in), StandardCharsets.UTF_8));
            JSONArray arr = o.optJSONArray("entries");
            if (arr != null) for (int i = 0; i < arr.length(); i++) b.entries.add(Entry.fromJson(arr.getJSONObject(i)));
            JSONObject p = o.optJSONObject("payees");
            if (p != null) {
                Iterator<String> it = p.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    b.payees.put(k, p.optString(k));
                }
            }
        } catch (Exception e) {
            // Keep a copy of the unreadable file rather than lose it.
            b.file.renameTo(new File(b.file.getPath() + ".broken-" + System.currentTimeMillis()));
        }
        return b;
    }

    /** Everything in the book, also used as the backup file. */
    public String toJsonString() throws Exception {
        JSONArray arr = new JSONArray();
        for (Entry e : entries) arr.put(e.toJson());
        JSONObject p = new JSONObject();
        for (Map.Entry<String, String> m : payees.entrySet()) p.put(m.getKey(), m.getValue());
        return new JSONObject().put("app", "Expense Book").put("version", 1).put("entries", arr).put("payees", p).toString();
    }

    /** True if the text is an Expense Book backup. */
    public static boolean isBackup(String text) {
        String t = text.trim();
        return t.startsWith("{") && t.contains("\"entries\"") && t.contains("Expense Book");
    }

    /** Replaces everything with the backup's content. */
    public void restore(String text) throws Exception {
        JSONObject o = new JSONObject(text);
        JSONArray arr = o.getJSONArray("entries");
        List<Entry> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) list.add(Entry.fromJson(arr.getJSONObject(i)));
        entries.clear();
        entries.addAll(list);
        payees.clear();
        JSONObject p = o.optJSONObject("payees");
        if (p != null) {
            Iterator<String> it = p.keys();
            while (it.hasNext()) {
                String k = it.next();
                payees.put(k, p.optString(k));
            }
        }
        save();
    }

    public void save() {
        try {
            String json = toJsonString();
            File tmp = new File(file.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(file)) throw new IllegalStateException("rename failed");
        } catch (Exception e) {
            throw new RuntimeException("Couldn't save: " + e.getMessage(), e);
        }
    }

    public List<Entry> with(String status) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) if (status.equals(e.status)) out.add(e);
        out.sort((a, b) -> Long.compare(b.dateKey(), a.dateKey()));
        return out;
    }

    public List<Entry> sheet(String sheet) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) if (Entry.SORTED.equals(e.status) && sheet.equals(e.sheet)) out.add(e);
        out.sort((a, b) -> Long.compare(b.dateKey(), a.dateKey()));
        return out;
    }

    public TreeSet<Integer> years() {
        TreeSet<Integer> y = new TreeSet<>();
        for (Entry e : entries) if (Entry.SORTED.equals(e.status) && e.year > 0) y.add(e.year);
        return y;
    }

    public boolean hasWorkbookRows() {
        for (Entry e : entries) if ("workbook".equals(e.source)) return true;
        return false;
    }

    /** Replaces rows from an earlier workbook import with these. */
    public void replaceWorkbookRows(List<Entry> rows) {
        entries.removeIf(e -> "workbook".equals(e.source));
        entries.addAll(rows);
    }

    public void remember(Entry e) {
        if (e.payee.isEmpty()) return;
        // Only real answers are remembered; a skip (like a ₹5 test payment) must not hide future payments.
        if (Entry.SORTED.equals(e.status)) payees.put(Importer.payeeKey(e.payee), e.sheet + "|" + e.category.trim());
    }

    /**
     * After the user answers for one payee, other waiting payments from that payee get the same
     * choice filled in. They still wait for a tap, in case one is different (like a ₹5 test payment).
     */
    public int prefillSamePayee(Entry answered) {
        int n = 0;
        if (answered.payee.isEmpty() || !Entry.SORTED.equals(answered.status)) return 0;
        String key = Importer.payeeKey(answered.payee);
        for (Entry e : entries) {
            if (e != answered && Entry.PENDING.equals(e.status) && e.sheet.isEmpty()
                    && key.equals(Importer.payeeKey(e.payee))) {
                e.sheet = answered.sheet;
                e.category = answered.category;
                e.reason = "Filled in from your answer for this payee. Check and tap Add.";
                n++;
            }
        }
        return n;
    }
}
