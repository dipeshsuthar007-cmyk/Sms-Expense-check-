package com.expensebook.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** A free-form sheet for personal notes: a grid of text cells, nothing calculated. */
public final class NoteSheet {
    public static final int START_ROWS = 20;
    public static final int START_COLS = 5;

    public String id = "";
    public String name = "";
    public final List<List<String>> rows = new ArrayList<>();
    public int cols = START_COLS;

    public static NoteSheet create(String name) {
        NoteSheet s = new NoteSheet();
        s.id = "n-" + System.currentTimeMillis();
        s.name = name;
        for (int r = 0; r < START_ROWS; r++) s.rows.add(emptyRow(s.cols));
        return s;
    }

    static List<String> emptyRow(int cols) {
        List<String> r = new ArrayList<>();
        for (int c = 0; c < cols; c++) r.add("");
        return r;
    }

    public String get(int r, int c) {
        if (r >= rows.size()) return "";
        List<String> row = rows.get(r);
        return c < row.size() ? row.get(c) : "";
    }

    public void set(int r, int c, String v) {
        while (rows.size() <= r) rows.add(emptyRow(cols));
        List<String> row = rows.get(r);
        while (row.size() <= c) row.add("");
        row.set(c, v);
    }

    public void addRow() { rows.add(emptyRow(cols)); }

    public void insertRow(int at) { rows.add(Math.max(0, Math.min(at, rows.size())), emptyRow(cols)); }

    public void deleteRow(int at) {
        if (at >= 0 && at < rows.size()) rows.remove(at);
        if (rows.isEmpty()) addRow();
    }

    public void addColumn() {
        cols++;
        for (List<String> r : rows) while (r.size() < cols) r.add("");
    }

    public void insertColumn(int at) {
        cols++;
        for (List<String> r : rows) {
            while (r.size() < cols - 1) r.add("");
            r.add(Math.max(0, Math.min(at, r.size())), "");
        }
    }

    public void deleteColumn(int at) {
        if (cols <= 1) {
            for (List<String> r : rows) if (!r.isEmpty()) r.set(0, "");
            return;
        }
        cols--;
        for (List<String> r : rows) if (at < r.size()) r.remove(at);
    }

    /** Rows up to the last one that has any text, for export. */
    public int usedRows() {
        for (int r = rows.size() - 1; r >= 0; r--) {
            for (String v : rows.get(r)) if (v != null && !v.trim().isEmpty()) return r + 1;
        }
        return 0;
    }

    public JSONObject toJson() throws JSONException {
        JSONArray rs = new JSONArray();
        for (List<String> r : rows) {
            JSONArray a = new JSONArray();
            for (String v : r) a.put(v);
            rs.put(a);
        }
        return new JSONObject().put("id", id).put("name", name).put("cols", cols).put("rows", rs);
    }

    public static NoteSheet fromJson(JSONObject o) {
        NoteSheet s = new NoteSheet();
        s.id = o.optString("id");
        s.name = o.optString("name");
        s.cols = Math.max(1, o.optInt("cols", START_COLS));
        JSONArray rs = o.optJSONArray("rows");
        if (rs != null) {
            for (int i = 0; i < rs.length(); i++) {
                JSONArray a = rs.optJSONArray(i);
                List<String> r = new ArrayList<>();
                if (a != null) for (int j = 0; j < a.length(); j++) r.add(a.optString(j));
                while (r.size() < s.cols) r.add("");
                s.rows.add(r);
            }
        }
        if (s.rows.isEmpty()) s.addRow();
        return s;
    }
}
