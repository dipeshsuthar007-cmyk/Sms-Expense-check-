package com.smsexpense.tracker;

import org.json.JSONException;
import org.json.JSONObject;

/** One debit found in an SMS, plus the user's choice of sheet and category. */
public final class Txn {
    public static final String PENDING = "pending";
    public static final String SENT = "sent";
    public static final String SKIPPED = "skipped";

    public String id = "";
    public long time;          // when the SMS arrived (millis)
    public double amount;
    public String payee = "";
    public String account = "";
    public String bank = "";
    public String sender = "";
    public String body = "";

    public String status = PENDING;
    public String sheet = "";     // CarTracker / BikeTracker / Expenses, empty = not chosen
    public String category = "";
    public String note = "";
    public boolean noteEdited;    // false = note still holds the payee we prefilled
    public String error = "";
    public int row;               // sheet row written, once sent

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("time", time).put("amount", amount)
                    .put("payee", payee).put("account", account).put("bank", bank)
                    .put("sender", sender).put("body", body).put("status", status)
                    .put("sheet", sheet).put("category", category).put("note", note)
                    .put("noteEdited", noteEdited).put("error", error).put("row", row);
        } catch (JSONException ignored) {
            // put() only throws for NaN/infinite numbers, which we never store.
        }
        return o;
    }

    public static Txn fromJson(JSONObject o) {
        Txn t = new Txn();
        t.id = o.optString("id");
        t.time = o.optLong("time");
        t.amount = o.optDouble("amount", 0);
        t.payee = o.optString("payee");
        t.account = o.optString("account");
        t.bank = o.optString("bank");
        t.sender = o.optString("sender");
        t.body = o.optString("body");
        t.status = o.optString("status", PENDING);
        t.sheet = o.optString("sheet");
        t.category = o.optString("category");
        t.note = o.optString("note");
        t.noteEdited = o.optBoolean("noteEdited");
        t.error = o.optString("error");
        t.row = o.optInt("row");
        return t;
    }

    public boolean readyToSend() {
        return PENDING.equals(status) && !sheet.isEmpty() && !category.trim().isEmpty();
    }
}
