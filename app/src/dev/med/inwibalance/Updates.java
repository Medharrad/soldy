package dev.med.inwibalance;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks GitHub for a newer release, at most every few hours. Nothing is sent but the request itself. */
final class Updates {
    static final String REPO = "Medharrad/wins-balance-widget";
    static final String PAGE = "https://github.com/" + REPO + "/releases/latest";
    private static final long APP_EVERY = 6 * 3600_000L, JOB_EVERY = 24 * 3600_000L;
    private static final int ID = 20;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("update", Context.MODE_PRIVATE); }

    static String current(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "0"; }
    }

    /** Newer version name than the installed one, or null. Uses the last check, no network. */
    static String available(Context c) {
        String v = prefs(c).getString("latest", null);
        return v != null && newer(v, current(c)) ? v : null;
    }

    /** From the app: refresh the cached answer if it is older than 6 hours. Blocking. */
    static String checkFromApp(Context c) {
        if (System.currentTimeMillis() - prefs(c).getLong("at", 0) > APP_EVERY) fetch(c);
        return available(c);
    }

    /** From the background job: once a day, and one notification per new version. */
    static void checkFromJob(Context c) {
        if (System.currentTimeMillis() - prefs(c).getLong("at", 0) < JOB_EVERY) return;
        fetch(c);
        String v = available(c);
        if (v == null || v.equals(prefs(c).getString("told", null)) || !Alerts.allowed(c)) return;
        prefs(c).edit().putString("told", v).apply();
        Alerts.channels(c);
        PendingIntent pi = PendingIntent.getActivity(c, ID, new Intent(Intent.ACTION_VIEW, Uri.parse(PAGE)),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, Alerts.CH_UPDATE)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(c.getColor(R.color.data))
                .setContentTitle("WBW " + v + " is available")
                .setContentText("Tap to download it from GitHub.")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        c.getSystemService(NotificationManager.class).notify(ID, n);
    }

    private static void fetch(Context c) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO + "/releases/latest").openConnection();
            h.setConnectTimeout(10_000); h.setReadTimeout(10_000);
            h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setRequestProperty("User-Agent", "WBW/" + current(c));
            if (h.getResponseCode() != 200) return;
            InputStream in = h.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            String tag = new JSONObject(out.toString("UTF-8")).optString("tag_name", "");
            if (tag.startsWith("v")) tag = tag.substring(1);
            if (!tag.isEmpty()) prefs(c).edit().putString("latest", tag).putLong("at", System.currentTimeMillis()).apply();
        } catch (Exception e) {
            android.util.Log.w("InwiBalance", "update check failed: " + e);
        } finally {
            if (h != null) h.disconnect();
        }
    }

    /** "1.10.0" > "1.9" */
    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9].*", "")); } catch (NumberFormatException e) { return 0; }
    }
}
