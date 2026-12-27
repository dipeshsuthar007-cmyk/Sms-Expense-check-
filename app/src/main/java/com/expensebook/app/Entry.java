package com.expensebook.app;

import org.json.JSONException;
import org.json.JSONObject;

/** One expense: a row in CarTracker, BikeTracker or Expenses, or a payment still to sort. */
public final class Entry {
    public static final String SORTED = "sorted";
    public static final String PENDING = "pending";
    public static final String SKIPPED = "skipped";

    public String id = "";        // UPI ref for Paytm payments, generated otherwise
    public String status = PENDING;
    public String sheet = "";     // Sheets.CAR / BIKE / GENERAL, empty = not chosen yet
    public int year;
    public int month;             // 1-12
    public int day;
    public String time = "";
    public double amount;
    public String category = "";
    public String note = "";
    public String payee = "";
    public String tag = "";       // Paytm's own tag, e.g. "Fuel"
    public String account = "";
    public String source = "";    // "paytm", "workbook", "manual"
    public String reason = "";    // why it needs an answer, shown on the card

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("status", status).put("sheet", sheet).put("year", year)
                    .put("month", month).put("day", day).put("time", time).put("amount", amount)
                    .put("category", category).put("note", note).put("payee", payee).put("tag", tag)
                    .put("account", account).put("source", source).put("reason", reason);
        } catch (JSONException ignored) {
            // Only thrown for NaN/infinite numbers, never stored.
        }
        return o;
    }

    public static Entry fromJson(JSONObject o) {
        Entry e = new Entry();
        e.id = o.optString("id");
        e.status = o.optString("status", PENDING);
        e.sheet = o.optString("sheet");
        e.year = o.optInt("year");
        e.month = o.optInt("month");
        e.day = o.optInt("day");
        e.time = o.optString("time");
        e.amount = o.optDouble("amount", 0);
        e.category = o.optString("category");
        e.note = o.optString("note");
        e.payee = o.optString("payee");
        e.tag = o.optString("tag");
        e.account = o.optString("account");
        e.source = o.optString("source");
        e.reason = o.optString("reason");
        return e;
    }

    /** Copies every field from {@code o} (used by Undo). */
    public void copyFrom(Entry o) {
        id = o.id; status = o.status; sheet = o.sheet; year = o.year; month = o.month; day = o.day;
        time = o.time; amount = o.amount; category = o.category; note = o.note; payee = o.payee;
        tag = o.tag; account = o.account; source = o.source; reason = o.reason;
    }

    public Entry copy() {
        Entry e = new Entry();
        e.copyFrom(this);
        return e;
    }

    public boolean complete() {
        return Sheets.isSheet(sheet) && !category.trim().isEmpty() && amount > 0 && month >= 1 && month <= 12;
    }

    /** Sort key: newest first. */
    public long dateKey() {
        int hhmm = 0;
        try {
            String[] t = time.split(":");
            if (t.length >= 2) hhmm = Integer.parseInt(t[0].trim()) * 100 + Integer.parseInt(t[1].trim());
        } catch (NumberFormatException ignored) {
        }
        return year * 100000000L + month * 1000000L + day * 10000L + hhmm;
    }
}
