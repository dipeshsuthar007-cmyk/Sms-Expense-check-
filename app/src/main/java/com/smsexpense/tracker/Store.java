package com.smsexpense.tracker;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Everything the app keeps on the phone: found payments, remembered payees, settings. */
public final class Store {
    private Store() {}

    private static final String PREFS = "store";
    private static final String KEY_TXNS = "txns";
    private static final String KEY_PAYEES = "payees";
    private static final String KEY_URL = "url";
    private static final String KEY_SECRET = "secret";
    private static final String KEY_START = "startTime";
    private static final int MAX_DONE_KEPT = 300;

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- settings ----------

    public static String url(Context c) { return prefs(c).getString(KEY_URL, ""); }
    public static String secret(Context c) { return prefs(c).getString(KEY_SECRET, ""); }

    public static void saveSettings(Context c, String url, String secret) {
        prefs(c).edit().putString(KEY_URL, url.trim()).putString(KEY_SECRET, secret.trim()).apply();
    }

    /** Messages before this time are ignored. Set on first use, so old payments are never imported. */
    public static synchronized long startTime(Context c) {
        long t = prefs(c).getLong(KEY_START, 0);
        if (t == 0) {
            t = System.currentTimeMillis();
            prefs(c).edit().putLong(KEY_START, t).apply();
        }
        return t;
    }

    // ---------- payments ----------

    public static synchronized List<Txn> all(Context c) {
        List<Txn> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY_TXNS, "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(Txn.fromJson(arr.getJSONObject(i)));
        } catch (JSONException ignored) {
            // Corrupt data: start fresh rather than crash.
        }
        return list;
    }

    private static void saveAll(Context c, List<Txn> list) {
        // Newest first; trim old finished items so storage stays small.
        Collections.sort(list, (a, b) -> Long.compare(b.time, a.time));
        JSONArray arr = new JSONArray();
        int done = 0;
        for (Txn t : list) {
            if (!Txn.PENDING.equals(t.status) && ++done > MAX_DONE_KEPT) continue;
            arr.put(t.toJson());
        }
        prefs(c).edit().putString(KEY_TXNS, arr.toString()).commit();
    }

    public static synchronized Txn get(Context c, String id) {
        for (Txn t : all(c)) if (t.id.equals(id)) return t;
        return null;
    }

    /** Adds the payment unless it is already known. Returns true if it was new. */
    public static synchronized boolean addIfNew(Context c, Txn txn) {
        List<Txn> list = all(c);
        for (Txn t : list) if (t.id.equals(txn.id)) return false;
        applyMemory(c, txn);
        list.add(txn);
        saveAll(c, list);
        return true;
    }

    public static synchronized void update(Context c, Txn txn) {
        List<Txn> list = all(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(txn.id)) {
                list.set(i, txn);
                saveAll(c, list);
                return;
            }
        }
    }

    public static List<Txn> withStatus(Context c, String status) {
        List<Txn> out = new ArrayList<>();
        for (Txn t : all(c)) if (t.status.equals(status)) out.add(t);
        return out;
    }

    // ---------- remembered payees ----------

    private static String payeeKey(Txn t) {
        return t.payee.trim().toLowerCase(Locale.ROOT);
    }

    /** Pre-select the sheet and category used last time for this payee. */
    private static void applyMemory(Context c, Txn t) {
        if (t.payee.isEmpty()) {
            t.note = "";
            return;
        }
        t.note = t.payee;  // prefilled; replaced if the user types a note
        try {
            JSONObject all = new JSONObject(prefs(c).getString(KEY_PAYEES, "{}"));
            JSONObject m = all.optJSONObject(payeeKey(t));
            if (m != null) {
                t.sheet = m.optString("sheet");
                t.category = m.optString("category");
            }
        } catch (JSONException ignored) {
        }
    }

    public static synchronized void remember(Context c, Txn t) {
        if (t.payee.isEmpty()) return;
        try {
            JSONObject all = new JSONObject(prefs(c).getString(KEY_PAYEES, "{}"));
            all.put(payeeKey(t), new JSONObject().put("sheet", t.sheet).put("category", t.category));
            prefs(c).edit().putString(KEY_PAYEES, all.toString()).apply();
        } catch (JSONException ignored) {
        }
    }
}
