package dev.med.inwibalance;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Low-balance notifications. Each level notifies once; it re-arms when the balance goes back up
 * (renewal or top-up). Levels: internet low (pink bar), internet almost gone, calls low.
 */
final class Alerts {
    static final String CH_LOW = "low", CH_UPDATE = "update";
    private static final int ID_DATA = 10, ID_CALLS = 11;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("alerts", Context.MODE_PRIVATE); }

    static boolean enabled(Context c) { return prefs(c).getBoolean("on", true); }

    static void setEnabled(Context c, boolean on) { prefs(c).edit().putBoolean("on", on).apply(); }

    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** 0 = fine, 1 = low (under 10 GB or a fifth of the plan), 2 = almost gone (under 2 GB or a twentieth). */
    static int dataLevel(Snapshot s) {
        if (s.dataUnlimited || s.dataTotal <= 0) return 0;
        if (s.dataRest < Math.min(2_000_000_000L, s.dataTotal / 20)) return 2;
        return s.isLow() ? 1 : 0;
    }

    /** 1 = under 10 minutes left, on plans bigger than that. */
    static int callsLevel(Snapshot s) {
        return !s.callsUnlimited && s.secTotal > 600 && s.secRest < 600 ? 1 : 0;
    }

    static void check(Context c, Snapshot s) {
        SharedPreferences p = prefs(c);
        int d = dataLevel(s), k = callsLevel(s);
        int dWas = p.getInt("data", 0), kWas = p.getInt("calls", 0);
        p.edit().putInt("data", d).putInt("calls", k).apply();
        if (!enabled(c) || !allowed(c)) return;

        if (d > dWas) {
            String left = BalanceWidget.size(s.dataRest)[0] + " " + BalanceWidget.size(s.dataRest)[1];
            String total = BalanceWidget.size(s.dataTotal)[0].replace(".0", "") + " " + BalanceWidget.size(s.dataTotal)[1];
            post(c, ID_DATA, d == 2 ? "Internet almost gone" : "Internet running low",
                    left + " left of " + total + " (" + BalanceWidget.pct(s.dataRest, s.dataTotal) + "). Tap to open Win.");
        }
        if (k > kWas) {
            post(c, ID_CALLS, "Call minutes running low",
                    (s.secRest / 60) + " min left of " + (s.secTotal / 60) + " min. Tap to open Win.");
        }
    }

    static void clear(Context c) {
        prefs(c).edit().remove("data").remove("calls").apply();
        c.getSystemService(NotificationManager.class).cancel(ID_DATA);
        c.getSystemService(NotificationManager.class).cancel(ID_CALLS);
    }

    private static void post(Context c, int id, String title, String text) {
        channels(c);
        Intent win = c.getPackageManager().getLaunchIntentForPackage("ma.inwi.win");
        Intent open = win != null ? win : new Intent(c, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CH_LOW)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(c.getColor(R.color.data))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        c.getSystemService(NotificationManager.class).notify(id, n);
    }

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel low = new NotificationChannel(CH_LOW, "Low balance", NotificationManager.IMPORTANCE_DEFAULT);
        low.setDescription("When internet or call minutes run low");
        NotificationChannel up = new NotificationChannel(CH_UPDATE, "App updates", NotificationManager.IMPORTANCE_LOW);
        up.setDescription("When a new version of Soldy is out");
        nm.createNotificationChannel(low);
        nm.createNotificationChannel(up);
    }
}
