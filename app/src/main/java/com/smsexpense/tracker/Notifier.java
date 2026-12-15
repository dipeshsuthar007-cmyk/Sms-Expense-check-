package com.smsexpense.tracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.Locale;

/** "₹60 paid to X: choose a sheet" notifications. */
public final class Notifier {
    private Notifier() {}

    private static final String CHANNEL = "payments";

    private static NotificationManager nm(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "New payments", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Asks where a new payment should go");
            nm.createNotificationChannel(ch);
        }
        return nm;
    }

    public static String money(double amount) {
        if (amount == Math.rint(amount)) return String.format(Locale.ENGLISH, "₹%,.0f", amount);
        return String.format(Locale.ENGLISH, "₹%,.2f", amount);
    }

    public static void newPayment(Context c, Txn t) {
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(c, t.id.hashCode(), open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String title = money(t.amount) + (t.payee.isEmpty() ? " paid" : " paid to " + t.payee);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(title)
                .setContentText(t.readyToSend()
                        ? "Last time: " + Sheets.shortLabel(t.sheet) + " · " + t.category + ". Tap to change."
                        : "Tap to choose the sheet and category")
                .setContentIntent(openPi)
                .setAutoCancel(true);

        if (t.readyToSend()) {
            Intent add = new Intent(c, QuickAddReceiver.class).putExtra(QuickAddReceiver.EXTRA_ID, t.id);
            PendingIntent addPi = PendingIntent.getBroadcast(c, t.id.hashCode(), add,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(null,
                    "Add as " + Sheets.shortLabel(t.sheet) + " · " + t.category, addPi).build());
        }
        try {
            nm(c).notify(t.id.hashCode(), b.build());
        } catch (SecurityException ignored) {
            // Notifications not allowed; the payment still waits in the app.
        }
    }

    public static void result(Context c, Txn t, boolean ok, String message) {
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle(ok ? "✓ " + money(t.amount) + " added" : "Couldn't add " + money(t.amount))
                .setContentText(message)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .setTimeoutAfter(ok ? 8000 : 0);
        try {
            nm(c).notify(t.id.hashCode(), b.build());
        } catch (SecurityException ignored) {
        }
    }

    public static void cancel(Context c, Txn t) {
        nm(c).cancel(t.id.hashCode());
    }
}
