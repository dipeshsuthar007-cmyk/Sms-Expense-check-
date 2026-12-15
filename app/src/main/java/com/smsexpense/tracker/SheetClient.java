package com.smsexpense.tracker;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sends a payment to the Google Apps Script web app attached to the user's sheet. */
public final class SheetClient {
    private SheetClient() {}

    public interface Callback { void done(boolean ok, String message); }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Sends one payment; on success marks it sent and remembers the payee. Callback runs on the main thread. */
    public static void send(Context ctx, String txnId, Callback cb) {
        Context c = ctx.getApplicationContext();
        POOL.execute(() -> {
            Txn t = Store.get(c, txnId);
            if (t == null || !t.readyToSend()) {
                post(cb, false, "Choose a sheet and a category first");
                return;
            }
            try {
                JSONObject body = new JSONObject()
                        .put("action", "add")
                        .put("id", t.id)
                        .put("sheet", t.sheet)
                        .put("day", Integer.parseInt(new SimpleDateFormat("d", Locale.ENGLISH).format(new Date(t.time))))
                        .put("month", new SimpleDateFormat("MMMM", Locale.ENGLISH).format(new Date(t.time)))
                        .put("amount", t.amount)
                        .put("category", t.category.trim())
                        .put("note", t.note.trim());
                JSONObject res = call(c, body);
                if (res.optBoolean("ok")) {
                    t.status = Txn.SENT;
                    t.row = res.optInt("row");
                    t.error = "";
                    Store.update(c, t);
                    Store.remember(c, t);
                    post(cb, true, "Added to " + t.sheet + (t.row > 0 ? " row " + t.row : ""));
                } else {
                    t.error = res.optString("error", "The sheet refused the row");
                    Store.update(c, t);
                    post(cb, false, t.error);
                }
            } catch (Exception e) {
                Txn fresh = Store.get(c, txnId);
                if (fresh != null) {
                    fresh.error = "Couldn't reach the sheet: " + e.getMessage();
                    Store.update(c, fresh);
                }
                post(cb, false, "Couldn't reach the sheet: " + e.getMessage());
            }
        });
    }

    /** Checks the link and secret key without writing anything. */
    public static void ping(Context ctx, Callback cb) {
        Context c = ctx.getApplicationContext();
        POOL.execute(() -> {
            try {
                JSONObject res = call(c, new JSONObject().put("action", "ping"));
                if (res.optBoolean("ok")) post(cb, true, "Connected to “" + res.optString("name", "your sheet") + "”");
                else post(cb, false, res.optString("error", "Unknown error"));
            } catch (Exception e) {
                post(cb, false, "Couldn't reach the sheet: " + e.getMessage());
            }
        });
    }

    private static void post(Callback cb, boolean ok, String msg) {
        if (cb != null) MAIN.post(() -> cb.done(ok, msg));
    }

    private static JSONObject call(Context c, JSONObject body) throws Exception {
        String url = Store.url(c);
        if (url.isEmpty()) throw new IllegalStateException("set the Google Sheet link in Settings");
        body.put("secret", Store.secret(c));

        // Apps Script runs the POST, then answers with a redirect to where the result can be read.
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(false);
        con.setConnectTimeout(20000);
        con.setReadTimeout(30000);
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = con.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = con.getResponseCode();
        int hops = 0;
        while ((code == 301 || code == 302 || code == 303 || code == 307) && hops++ < 5) {
            String next = con.getHeaderField("Location");
            con.disconnect();
            con = (HttpURLConnection) new URL(next).openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(20000);
            con.setReadTimeout(30000);
            code = con.getResponseCode();
        }
        String text = read(code >= 400 ? con.getErrorStream() : con.getInputStream());
        con.disconnect();
        if (code != 200) throw new IllegalStateException("HTTP " + code);
        try {
            return new JSONObject(text);
        } catch (Exception e) {
            // Usually an HTML login page: the web app isn't shared with "Anyone".
            throw new IllegalStateException("the link didn't return data. Check that the script is deployed with access “Anyone”");
        }
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }
}
