package dev.med.inwibalance;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class BalanceWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "dev.med.inwibalance.REFRESH";
    static final String ACTION_STYLE = "dev.med.inwibalance.STYLE";
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    enum State { OK, BUSY, OFFLINE, LIMITED, AUTH }

    @Override
    public void onReceive(final Context ctx, Intent intent) {
        String a = intent.getAction();
        if (ACTION_STYLE.equals(a)) {       // a widget pinned from the app, with the style picked there
            int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) setStyle(ctx, id, intent.getIntExtra("style", 0));
            draw(ctx, Api.signedIn(ctx) ? State.OK : State.AUTH, Snapshot.load(Api.prefs(ctx)));
            return;
        }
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

    // ---- styles ---------------------------------------------------------------------------

    static final String[] STYLE_NAMES = {"Bars", "Rings", "Glance", "Win", "Tiles"};
    static final String[] STYLE_INFO = {
            "Both numbers with their plan totals and a bar each.",
            "Two round gauges with the number in the middle.",
            "No card: a big number straight on your wallpaper.",
            "A solid card in Win's colours: mint in light mode, purple in dark.",
            "Internet and calls as two separate tiles."};
    static final int[] BIG = {R.layout.widget, R.layout.widget_rings, R.layout.widget_glance, R.layout.widget_win, R.layout.widget_tiles};
    static final int[] SMALL = {R.layout.widget_small, R.layout.widget_small_rings, R.layout.widget_small_glance, R.layout.widget_small_win, R.layout.widget_small_tiles};

    static int style(Context ctx, int id) {
        int s = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE).getInt("s" + id, 0);
        return s >= 0 && s < BIG.length ? s : 0;
    }

    static void setStyle(Context ctx, int id, int style) {
        ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE).edit().putInt("s" + id, style).apply();
    }

    static boolean isSmall(Context ctx, int id) {
        android.appwidget.AppWidgetProviderInfo i = AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id);
        return i != null && i.provider.getClassName().endsWith(".SmallWidget");
    }

    @Override
    public void onDeleted(Context ctx, int[] ids) {
        android.content.SharedPreferences.Editor e = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE).edit();
        for (int id : ids) e.remove("s" + id);
        e.apply();
    }

    /** Redraw every widget, each in its own style. Colours come from resources, so light/dark follows the phone. */
    static void draw(Context ctx, State st, Snapshot s) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, BalanceWidget.class)))
            m.updateAppWidget(id, build(ctx, BIG[style(ctx, id)], st, s, true));
        for (int id : m.getAppWidgetIds(new ComponentName(ctx, SmallWidget.class)))
            m.updateAppWidget(id, build(ctx, SMALL[style(ctx, id)], st, s, true));
    }

    /**
     * Fill any widget layout. Layouts share view ids and include only the ones they show;
     * RemoteViews skips actions on ids a layout doesn't have. live=false builds a preview with no taps.
     */
    static RemoteViews build(Context ctx, int layout, State st, Snapshot s, boolean live) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), layout);
        boolean auth = st == State.AUTH && (s == null || !Api.signedIn(ctx));
        v.setViewVisibility(R.id.gate, auth ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.content, auth ? View.GONE : View.VISIBLE);

        if (live) {
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            v.setOnClickPendingIntent(R.id.btn_refresh, PendingIntent.getBroadcast(ctx, 1,
                    new Intent(ctx, BalanceWidget.class).setAction(ACTION_REFRESH), fl));
            PendingIntent app = PendingIntent.getActivity(ctx, 3, new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl);
            v.setOnClickPendingIntent(R.id.gate_btn, app);
            Intent win = ctx.getPackageManager().getLaunchIntentForPackage("ma.inwi.win");
            v.setOnClickPendingIntent(R.id.root, auth || win == null ? app : PendingIntent.getActivity(ctx, 2, win, fl));
        }

        if (s != null) {
            boolean low = s.isLow();
            // internet
            String dn, du, dof, dpct; int dp;
            if (s.dataUnlimited) { dn = "\u221E"; du = "unlimited"; dof = "Unlimited plan"; dpct = ""; dp = 1000; }
            else {
                String[] g = size(s.dataRest), t = size(s.dataTotal);
                dn = g[0]; du = g[1];
                dof = "of " + t[0].replace(".0", "") + " " + t[1];
                dpct = pct(s.dataRest, s.dataTotal);
                dp = s.dataTotal > 0 ? (int) Math.min(1000, s.dataRest * 1000 / s.dataTotal) : 0;
            }
            v.setTextViewText(R.id.data_n, dn); v.setTextViewText(R.id.data_n_low, dn); v.setTextViewText(R.id.data_u, du);
            v.setTextViewText(R.id.data_of, dof); v.setTextViewText(R.id.data_pct, dpct);
            v.setTextViewText(R.id.data_meta, dpct.isEmpty() ? dof : dof + " · " + dpct);
            int[][] pairs = {{R.id.data_n, R.id.data_n_low}, {R.id.data_bar, R.id.data_bar_low}, {R.id.data_ring, R.id.data_ring_low}};
            for (int[] p : pairs) {
                v.setViewVisibility(p[0], low ? View.GONE : View.VISIBLE);
                v.setViewVisibility(p[1], low ? View.VISIBLE : View.GONE);
            }
            for (int id : new int[]{R.id.data_bar, R.id.data_bar_low, R.id.data_ring, R.id.data_ring_low}) v.setProgressBar(id, 1000, dp, false);

            // calls
            String cn, cu, cof, cpct, line; int cp;
            if (s.callsUnlimited) { cn = "\u221E"; cu = "unlimited"; cof = "Unlimited calls"; cpct = ""; line = "Unlimited calls"; cp = 1000; }
            else {
                long mins = s.secRest / 60, tm = s.secTotal / 60;
                if (mins >= 100) { cn = (mins / 60) + "h " + String.format(Locale.US, "%02d", mins % 60); cu = ""; }
                else { cn = String.valueOf(mins); cu = "min"; }
                line = cu.isEmpty() ? cn : cn + " min";
                cof = "of " + (tm >= 100 ? (tm / 60) + " h" : tm + " min");
                cpct = pct(s.secRest, s.secTotal);
                cp = s.secTotal > 0 ? (int) Math.min(1000, s.secRest * 1000 / s.secTotal) : 0;
            }
            v.setTextViewText(R.id.calls_n, cn); v.setTextViewText(R.id.calls_u, cu); v.setTextViewText(R.id.calls_of, cof);
            v.setTextViewText(R.id.calls_pct, cpct); v.setTextViewText(R.id.calls_line, line);
            v.setTextViewText(R.id.calls_meta, cpct.isEmpty() ? cof : cof + " · " + cpct);
            v.setProgressBar(R.id.calls_bar, 1000, cp, false); v.setProgressBar(R.id.calls_ring, 1000, cp, false);
        }

        String tall, line;
        if (st == State.BUSY) { tall = "Updating"; line = "Updating"; }
        else if (s == null) { tall = ""; line = ""; }
        else {
            String hm = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(s.at));
            String w = st == State.OFFLINE ? "Offline" : st == State.LIMITED ? "Try later" : st == State.AUTH ? "Sign in" : null;
            tall = (w == null ? "Updated" : w) + "\n" + hm;
            line = w == null ? hm : st == State.OFFLINE ? "Offline " + hm : w;
        }
        v.setTextViewText(R.id.tv_time, tall); v.setTextViewText(R.id.time_line, line);
        boolean busy = st == State.BUSY;
        v.setViewVisibility(R.id.spin, busy ? View.VISIBLE : View.GONE);
        v.setInt(R.id.btn_refresh, "setImageAlpha", busy ? 0 : 255);
        float a = busy ? 0.55f : 1f;
        for (int id : new int[]{R.id.data_n, R.id.data_n_low, R.id.calls_n, R.id.calls_line}) v.setFloat(id, "setAlpha", a);
        return v;
    }

    /** {number, unit} in decimal units, the way Win reports plans (60 GB = 60,000,000,000 bytes). */
    static String[] size(long bytes) {
        if (bytes >= 1_000_000_000L) return new String[]{String.format(Locale.US, "%.1f", bytes / 1e9), "GB"};
        return new String[]{String.valueOf(bytes / 1_000_000L), "MB"};
    }

    static String pct(long rest, long total) { return total > 0 ? Math.round(rest * 100.0 / total) + "%" : ""; }
}
