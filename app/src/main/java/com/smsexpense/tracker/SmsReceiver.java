package com.smsexpense.tracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import java.util.LinkedHashMap;
import java.util.Map;

/** Every incoming SMS: if it's a bank debit, keep it as a pending payment and notify. */
public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0) return;

        Store.startTime(context);  // first SMS ever seen also marks the start

        // Long messages arrive in several parts; join them per sender.
        Map<String, StringBuilder> bodies = new LinkedHashMap<>();
        for (SmsMessage p : parts) {
            if (p == null) continue;
            String from = p.getDisplayOriginatingAddress();
            if (from == null) from = "";
            StringBuilder sb = bodies.get(from);
            if (sb == null) bodies.put(from, sb = new StringBuilder());
            sb.append(p.getDisplayMessageBody());
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<String, StringBuilder> e : bodies.entrySet()) {
            Txn t = SmsParser.parse(e.getKey(), e.getValue().toString(), now);
            if (t != null && Store.addIfNew(context, t)) {
                Notifier.newPayment(context, Store.get(context, t.id));
                MainActivity.refreshIfOpen();
            }
        }
    }
}
