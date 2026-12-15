package com.smsexpense.tracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The "Add as Car · CNG" button on a notification: sends with the remembered choice. */
public class QuickAddReceiver extends BroadcastReceiver {
    public static final String EXTRA_ID = "id";

    @Override
    public void onReceive(Context context, Intent intent) {
        String id = intent.getStringExtra(EXTRA_ID);
        Txn t = id == null ? null : Store.get(context, id);
        if (t == null) return;
        PendingResult pending = goAsync();
        SheetClient.send(context, id, (ok, msg) -> {
            Notifier.result(context, t, ok, msg);
            MainActivity.refreshIfOpen();
            pending.finish();
        });
    }
}
