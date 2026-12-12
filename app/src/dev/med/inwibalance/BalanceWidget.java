package dev.med.inwibalance;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class BalanceWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "dev.med.inwibalance.REFRESH";
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    enum State { OK, BUSY, OFFLINE, LIMITED, AUTH }

    @Override
    public void onReceive(final Context ctx, Intent intent) {
        String a = intent.getAction();
        boolean refresh = ACTION_REFRESH.equals(a);
        if (!refresh && !AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(a)) { super.onReceive(ctx, intent); return; }

        Snapshot cached = Snapshot.load(Api.prefs(ctx));
        if (!Api.signedIn(ctx)) { draw(ctx, State.AUTH, null); return; }
        RefreshJob.startPeriodic(ctx);
        boolean stale = cached == null || System.currentTimeMillis() - cached.at > RefreshJob.EVERY_MS;
        if (refresh || stale) {
            draw(ctx, State.BUSY, cached);
            RefreshJob.now(ctx);
        } else draw(ctx, State.OK, cached);
    }

    @Override
    public void onDisabled(Context ctx) { if (count(ctx) == 0) RefreshJob.stopPeriodic(ctx); }

    /** Widgets on the home screen, both sizes. */
    static int count(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        return m.getAppWidgetIds(new ComponentName(ctx, BalanceWidget.class)).length
                + m.getAppWidgetIds(new ComponentName(ctx, SmallWidget.class)).length;
    }

    /** Fetch and redraw. Called from RefreshJob, which has network access even in the background. */
    static State runFetch(Context ctx) {
        if (!RUNNING.compareAndSet(false, true)) return State.BUSY;   // one fetch at a time
        long t0 = System.currentTimeMillis();
        State st;
        try {
            Snapshot s = Api.fetch(ctx);
            long left = 900 - (System.currentTimeMillis() - t0);
            if (left > 0) try { Thread.sleep(left); } catch (InterruptedException ignored) { }
            st = State.OK;
            draw(ctx, st, s);
            try { Alerts.check(ctx, s); } catch (Throwable t) { android.util.Log.w("InwiBalance", "alert failed: " + t); }
        } catch (Api.AuthException e) {
            st = State.AUTH;
            draw(ctx, st, Snapshot.load(Api.prefs(ctx)));
        } catch (Throwable t) {
            android.util.Log.w("InwiBalance", "fetch failed: " + t);
            st = String.valueOf(t.getMessage()).endsWith("429") ? State.LIMITED : State.OFFLINE;
            draw(ctx, st, Snapshot.load(Api.prefs(ctx)));
        } finally {
            RUNNING.set(false);
        }
        return st;
    }

    /** Redraw every widget instance. Colours come from resources, so light/dark follows the phone. */
    static void draw(Context ctx, State st, Snapshot s) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        boolean auth = st == State.AUTH && (s == null || !Api.signedIn(ctx));
        v.setViewVisibility(R.id.gate, auth ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.content, auth ? View.GONE : View.VISIBLE);

        Intent refreshI = new Intent(ctx, BalanceWidget.class).setAction(ACTION_REFRESH);
        v.setOnClickPendingIntent(R.id.btn_refresh, PendingIntent.getBroadcast(ctx, 1, refreshI,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        PendingIntent app = PendingIntent.getActivity(ctx, 3, new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.gate_btn, app);
        Intent win = ctx.getPackageManager().getLaunchIntentForPackage("ma.inwi.win");
        v.setOnClickPendingIntent(R.id.root, win == null ? app
                : PendingIntent.getActivity(ctx, 2, win, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        if (s != null) {
            boolean low = s.isLow();
            // internet
            String dn, du, dm; int dp;
            if (s.dataUnlimited) { dn = "Unlimited"; du = ""; dm = ""; dp = 1000; }
            else {
                String[] g = size(s.dataRest); dn = g[0]; du = g[1];
                dm = "of " + size(s.dataTotal)[0].replace(".0", "") + " " + size(s.dataTotal)[1] + " · " + pct(s.dataRest, s.dataTotal);
                dp = s.dataTotal > 0 ? (int) Math.min(1000, s.dataRest * 1000 / s.dataTotal) : 0;
            }
            v.setTextViewText(R.id.data_n, dn); v.setTextViewText(R.id.data_n_low, dn);
            v.setViewVisibility(R.id.data_n, low ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.data_n_low, low ? View.VISIBLE : View.GONE);
            float sz = s.dataUnlimited ? 20 : 26;
            v.setTextViewTextSize(R.id.data_n, TypedValue.COMPLEX_UNIT_SP, sz);
            v.setTextViewTextSize(R.id.data_n_low, TypedValue.COMPLEX_UNIT_SP, sz);
            v.setTextViewText(R.id.data_u, du); v.setTextViewText(R.id.data_meta, dm);
            v.setProgressBar(R.id.data_bar, 1000, dp, false); v.setProgressBar(R.id.data_bar_low, 1000, dp, false);
            v.setViewVisibility(R.id.data_bar, low ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.data_bar_low, low ? View.VISIBLE : View.GONE);

            // calls
            String cn, cu, cm; int cp;
            if (s.callsUnlimited) { cn = "Unlimited"; cu = ""; cm = ""; cp = 1000; }
            else {
                long mins = s.secRest / 60;
                if (mins >= 100) { cn = (mins / 60) + "h " + String.format(Locale.US, "%02d", mins % 60); cu = ""; }
                else { cn = String.valueOf(mins); cu = "min"; }
                long tm = s.secTotal / 60;
                cm = "of " + (tm >= 100 ? (tm / 60) + " h" : tm + " min") + " · " + pct(s.secRest, s.secTotal);
                cp = s.secTotal > 0 ? (int) Math.min(1000, s.secRest * 1000 / s.secTotal) : 0;
            }
            v.setTextViewText(R.id.calls_n, cn); v.setTextViewText(R.id.calls_u, cu); v.setTextViewText(R.id.calls_meta, cm);
            v.setTextViewTextSize(R.id.calls_n, TypedValue.COMPLEX_UNIT_SP, s.callsUnlimited ? 20 : 26);
            v.setProgressBar(R.id.calls_bar, 1000, cp, false);
        }

        String t;
        if (st == State.BUSY) t = "Updating";
        else if (s == null) t = "";
        else {
            String hm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(s.at));
            t = (st == State.OFFLINE ? "Offline" : st == State.LIMITED ? "Try later" : st == State.AUTH ? "Sign in" : "Updated") + "\n" + hm;
        }
        v.setTextViewText(R.id.tv_time, t);
        boolean busy = st == State.BUSY;
        v.setViewVisibility(R.id.spin, busy ? View.VISIBLE : View.GONE);
        v.setInt(R.id.btn_refresh, "setImageAlpha", busy ? 0 : 255);
        float a = st == State.BUSY ? 0.55f : 1f;
        v.setFloat(R.id.data_n, "setAlpha", a); v.setFloat(R.id.data_n_low, "setAlpha", a); v.setFloat(R.id.calls_n, "setAlpha", a);

        AppWidgetManager.getInstance(ctx).updateAppWidget(new ComponentName(ctx, BalanceWidget.class), v);
        drawSmall(ctx, st, s);
    }

    /** The 2×1 widget: internet number + bar, calls and update time on one line. */
    static void drawSmall(Context ctx, State st, Snapshot s) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_small);
        boolean auth = st == State.AUTH && (s == null || !Api.signedIn(ctx));
        v.setViewVisibility(R.id.gate, auth ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.content, auth ? View.GONE : View.VISIBLE);
        v.setOnClickPendingIntent(R.id.btn_refresh, PendingIntent.getBroadcast(ctx, 1,
                new Intent(ctx, BalanceWidget.class).setAction(ACTION_REFRESH), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        PendingIntent app = PendingIntent.getActivity(ctx, 3, new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent win = ctx.getPackageManager().getLaunchIntentForPackage("ma.inwi.win");
        v.setOnClickPendingIntent(R.id.root, auth || win == null ? app
                : PendingIntent.getActivity(ctx, 2, win, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        if (s != null) {
            boolean low = s.isLow();
            String dn, du; int dp;
            if (s.dataUnlimited) { dn = "Unlimited"; du = ""; dp = 1000; }
            else {
                String[] g = size(s.dataRest); dn = g[0]; du = g[1];
                dp = s.dataTotal > 0 ? (int) Math.min(1000, s.dataRest * 1000 / s.dataTotal) : 0;
            }
            v.setTextViewText(R.id.data_n, dn); v.setTextViewText(R.id.data_n_low, dn); v.setTextViewText(R.id.data_u, du);
            v.setViewVisibility(R.id.data_n, low ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.data_n_low, low ? View.VISIBLE : View.GONE);
            v.setProgressBar(R.id.data_bar, 1000, dp, false); v.setProgressBar(R.id.data_bar_low, 1000, dp, false);
            v.setViewVisibility(R.id.data_bar, low ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.data_bar_low, low ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.calls_n, s.callsUnlimited ? "Unlimited calls" : (s.secRest / 60) + " min");
        }
        String t;
        if (st == State.BUSY) t = "Updating";
        else if (s == null) t = "";
        else {
            String hm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(s.at));
            t = st == State.OFFLINE ? "Offline " + hm : st == State.LIMITED ? "Try later" : st == State.AUTH ? "Sign in" : hm;
        }
        v.setTextViewText(R.id.tv_time, t);
        boolean busy = st == State.BUSY;
        v.setViewVisibility(R.id.spin, busy ? View.VISIBLE : View.GONE);
        v.setInt(R.id.btn_refresh, "setImageAlpha", busy ? 0 : 255);
        float a = busy ? 0.55f : 1f;
        v.setFloat(R.id.data_n, "setAlpha", a); v.setFloat(R.id.data_n_low, "setAlpha", a);
        AppWidgetManager.getInstance(ctx).updateAppWidget(new ComponentName(ctx, SmallWidget.class), v);
    }

    /** {number, unit} in decimal units, the way Win reports plans (60 GB = 60,000,000,000 bytes). */
    static String[] size(long bytes) {
        if (bytes >= 1_000_000_000L) return new String[]{String.format(Locale.US, "%.1f", bytes / 1e9), "GB"};
        return new String[]{String.valueOf(bytes / 1_000_000L), "MB"};
    }

    static String pct(long rest, long total) { return total > 0 ? Math.round(rest * 100.0 / total) + "%" : ""; }
}
