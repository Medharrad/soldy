package dev.med.inwibalance;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.text.InputType;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Sign in, home (balance + widget), and how-it-works. One activity, animated screen changes. */
public class MainActivity extends Activity {
    private View signinScreen, homeScreen, helpScreen, current;
    private EditText email, password;
    private TextView error, signinLbl, refreshTxt, updated, next, widgetState;
    private ProgressBar signinSpin;
    private View signinBtn, refreshBtn, refreshIcon, card;
    private ObjectAnimator spin;
    private boolean busy;
    private final DecelerateInterpolator decel = new DecelerateInterpolator(2f);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        signinScreen = findViewById(R.id.screen_signin);
        homeScreen = findViewById(R.id.screen_home);
        helpScreen = findViewById(R.id.screen_help);
        email = findViewById(R.id.email); password = findViewById(R.id.password);
        error = findViewById(R.id.error); signinLbl = findViewById(R.id.signin_lbl); signinSpin = findViewById(R.id.signin_spin);
        signinBtn = findViewById(R.id.signin); refreshBtn = findViewById(R.id.refresh);
        refreshIcon = findViewById(R.id.refresh_icon); refreshTxt = findViewById(R.id.refresh_txt);
        updated = findViewById(R.id.h_updated); next = findViewById(R.id.h_next);
        widgetState = findViewById(R.id.tile_widget_state); card = findViewById(R.id.card);

        signinBtn.setOnClickListener(v -> signIn());
        password.setOnEditorActionListener((v, id, e) -> { if (id == EditorInfo.IME_ACTION_DONE) { signIn(); return true; } return false; });
        ImageButton eye = findViewById(R.id.eye);
        eye.setOnClickListener(v -> {
            boolean show = password.getInputType() != (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            int sel = password.getSelectionEnd();
            password.setInputType(InputType.TYPE_CLASS_TEXT | (show ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            password.setSelection(Math.max(0, sel));
            eye.animate().alpha(show ? 1f : 0.7f).setDuration(150).start();
            eye.setContentDescription(show ? "Hide password" : "Show password");
        });
        refreshBtn.setOnClickListener(v -> refresh());
        findViewById(R.id.tile_help).setOnClickListener(v -> go(helpScreen, true));
        findViewById(R.id.back).setOnClickListener(v -> go(homeScreen, false));
        findViewById(R.id.tile_widget).setOnClickListener(v -> chooseWidget());
        findViewById(R.id.alerts_row).setOnClickListener(v -> toggleAlerts());
        findViewById(R.id.update_btn).setOnClickListener(v ->
                startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Updates.PAGE))));
        ((TextView) findViewById(R.id.version)).setText("WBW " + Updates.current(this));
        Alerts.channels(this);
        findViewById(R.id.signout).setOnClickListener(v -> {
            Api.signOut(this);
            Alerts.clear(this);
            RefreshJob.stopPeriodic(this);
            BalanceWidget.draw(this, BalanceWidget.State.AUTH, null);
            go(signinScreen, false);
        });
        buildHelp();

        current = Api.signedIn(this) ? homeScreen : signinScreen;
        current.setVisibility(View.VISIBLE);
        enter(current);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (current == homeScreen || current == helpScreen) { renderHome(false); renderWidgetTile(); renderAlerts(); checkUpdate(); }
    }

    // ---- alerts ---------------------------------------------------------------------------

    private static final int ASK_NOTIFY = 7;

    private void renderAlerts() {
        ((android.widget.Switch) findViewById(R.id.alerts_switch)).setChecked(Alerts.enabled(this) && Alerts.allowed(this));
    }

    private void toggleAlerts() {
        boolean on = Alerts.enabled(this) && Alerts.allowed(this);
        if (on) { Alerts.setEnabled(this, false); renderAlerts(); return; }
        Alerts.setEnabled(this, true);
        if (Alerts.allowed(this)) renderAlerts(); else askNotify(true);
    }

    /** Android 13+ needs the user's OK to show notifications. */
    private void askNotify(boolean fromSwitch) {
        if (android.os.Build.VERSION.SDK_INT < 33 || Alerts.allowed(this)) return;
        android.content.SharedPreferences p = Alerts.prefs(this);
        if (!fromSwitch && p.getBoolean("asked", false)) return;
        p.edit().putBoolean("asked", true).putBoolean("fromSwitch", fromSwitch).apply();
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, ASK_NOTIFY);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code != ASK_NOTIFY) return;
        boolean granted = res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean fromSwitch = Alerts.prefs(this).getBoolean("fromSwitch", false);
        if (!granted && fromSwitch && android.os.Build.VERSION.SDK_INT >= 33
                && !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
            // Android won't ask again: send them to WBW's notification settings.
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
        renderAlerts();
    }

    // ---- updates --------------------------------------------------------------------------

    private void checkUpdate() {
        new Thread(() -> {
            String v = Updates.checkFromApp(this);
            runOnUiThread(() -> {
                View b = findViewById(R.id.update_banner);
                if (v == null) { b.setVisibility(View.GONE); return; }
                ((TextView) findViewById(R.id.update_txt)).setText("WBW " + v + " is out. You have " + Updates.current(this) + ".");
                if (b.getVisibility() == View.VISIBLE) return;
                b.setAlpha(0f); b.setTranslationY(-dp(8)); b.setVisibility(View.VISIBLE);
                b.animate().alpha(1f).translationY(0).setDuration(260).setInterpolator(decel).start();
            });
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (current == helpScreen) go(homeScreen, false); else super.onBackPressed();
    }

    // ---- screens --------------------------------------------------------------------------

    /** Slide + fade between screens: forward goes left, back goes right. */
    private void go(View to, boolean forward) {
        if (to == current) return;
        hideKeyboard();
        final View from = current;
        float dx = getResources().getDisplayMetrics().widthPixels * 0.12f * (forward ? 1 : -1);
        from.animate().translationX(-dx).alpha(0f).setDuration(200).setInterpolator(decel)
                .withEndAction(() -> { from.setVisibility(View.GONE); from.setTranslationX(0); from.setAlpha(1f); }).start();
        to.setTranslationX(dx); to.setAlpha(0f); to.setVisibility(View.VISIBLE);
        to.animate().translationX(0).alpha(1f).setDuration(300).setStartDelay(60).setInterpolator(decel).start();
        current = to;
        enter(to);
    }

    /** First frame of a screen: fill it and stagger its blocks in. */
    private void enter(View screen) {
        if (screen == homeScreen) { renderHome(false); renderWidgetTile(); renderAlerts(); checkUpdate(); stagger(findViewById(R.id.home_list)); }
        else if (screen == helpScreen) stagger(findViewById(R.id.help_list));
        else {
            email.setText(email.getText().length() == 0 ? Creds.email(this) : email.getText());
            ((ProgressBar) findViewById(R.id.pv_data)).setProgress(0);
            ((ProgressBar) findViewById(R.id.pv_calls)).setProgress(0);
            signinScreen.postDelayed(() -> {
                ((ProgressBar) findViewById(R.id.pv_data)).setProgress(880, true);
                ((ProgressBar) findViewById(R.id.pv_calls)).setProgress(690, true);
            }, 350);
        }
    }

    private void stagger(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            c.setAlpha(0f); c.setTranslationY(dp(14));
            c.animate().alpha(1f).translationY(0).setDuration(320).setStartDelay(90 + i * 45L).setInterpolator(decel).start();
        }
    }

    // ---- sign in --------------------------------------------------------------------------

    private void signIn() {
        if (busy) return;
        String e = email.getText().toString().trim(), p = password.getText().toString();
        if (e.isEmpty() || !e.contains("@")) { fail("Enter the email you use in the Win app."); return; }
        if (p.isEmpty()) { fail("Enter your Win password."); return; }
        hideError();
        hideKeyboard();
        setWaiting(signinBtn, signinLbl, signinSpin, true);
        new Thread(() -> {
            String msg = null;
            try { Api.signIn(this, e, p); }
            catch (Api.AuthException x) { msg = "That email and password didn't work. Check them in the Win app and try again."; }
            catch (Api.NetException x) {
                msg = "too many attempts".equals(x.getMessage())
                        ? "inwi is refusing sign-ins for a while (too many attempts). Try again later."
                        : "Couldn't reach inwi. Check your connection and try again.";
            }
            final String m = msg;
            runOnUiThread(() -> {
                setWaiting(signinBtn, signinLbl, signinSpin, false);
                if (m != null) { fail(m); return; }
                password.setText("");
                RefreshJob.startPeriodic(this);
                askNotify(false);
                go(homeScreen, true);
                refresh();
            });
        }).start();
    }

    private void setWaiting(View btn, View label, View spinner, boolean on) {
        busy = on;
        btn.setEnabled(on ? false : true);
        btn.setClickable(!on);
        (on ? label : spinner).animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(140)
                .withEndAction(() -> (on ? label : spinner).setVisibility(View.INVISIBLE)).start();
        View in = on ? spinner : label;
        in.setVisibility(View.VISIBLE); in.setAlpha(0f); in.setScaleX(0.8f); in.setScaleY(0.8f);
        in.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).setStartDelay(100).start();
    }

    private void fail(String m) {
        boolean wasShown = error.getVisibility() == View.VISIBLE;
        error.setText(m);
        if (!wasShown) {
            error.setVisibility(View.VISIBLE); error.setAlpha(0f); error.setTranslationY(-dp(6));
            error.animate().alpha(1f).translationY(0).setDuration(220).start();
        }
        ObjectAnimator.ofFloat(error, View.TRANSLATION_X, 0, -dp(8), dp(8), -dp(5), dp(5), 0).setDuration(360).start();
    }

    private void hideError() { error.setVisibility(View.GONE); }

    // ---- home -----------------------------------------------------------------------------

    private void refresh() {
        if (busy) return;
        busy = true;
        refreshBtn.setClickable(false);
        refreshTxt.setText("Refreshing…");
        spin = ObjectAnimator.ofFloat(refreshIcon, View.ROTATION, 0f, 360f);
        spin.setDuration(800); spin.setRepeatCount(ValueAnimator.INFINITE); spin.setInterpolator(new LinearInterpolator());
        spin.start();
        card.animate().alpha(0.55f).setDuration(200).start();
        BalanceWidget.draw(this, BalanceWidget.State.BUSY, Snapshot.load(Api.prefs(this)));
        new Thread(() -> {
            BalanceWidget.State st = BalanceWidget.runFetch(this);
            runOnUiThread(() -> {
                busy = false;
                spin.end(); refreshIcon.animate().rotation(0).setDuration(1).start();
                refreshTxt.setText("Refresh now");
                refreshBtn.setClickable(true);
                card.animate().alpha(1f).setDuration(220).start();
                if (st == BalanceWidget.State.AUTH && !Api.signedIn(this)) {
                    go(signinScreen, false);
                    fail("Your session ended. Sign in again.");
                    return;
                }
                renderHome(true);
                if (st == BalanceWidget.State.LIMITED) note("inwi asked to try again later. Showing your last numbers.");
                else if (st == BalanceWidget.State.OFFLINE) note("Couldn't reach inwi. Showing your last numbers.");
            });
        }).start();
    }

    private void note(String m) { updated.setText(m); updated.setTextColor(getColor(R.color.err)); }

    private final float[] shown = {-1, -1};

    private void renderHome(boolean animate) {
        Snapshot s = Snapshot.load(Api.prefs(this));
        String e = Creds.email(this);
        ((TextView) findViewById(R.id.avatar)).setText(e.isEmpty() ? "W" : e.substring(0, 1).toUpperCase(Locale.ROOT));
        updated.setTextColor(getColor(R.color.sub));
        if (s == null) { updated.setText("No balance yet. Tap refresh."); next.setText(""); return; }

        // internet
        boolean gbScale = s.dataRest >= 1_000_000_000L;
        float data = gbScale ? s.dataRest / 1e9f : s.dataRest / 1e6f;
        ((TextView) findViewById(R.id.h_data_u)).setText(s.dataUnlimited ? "" : gbScale ? "GB" : "MB");
        count(R.id.h_data, 0, s.dataUnlimited ? -1 : data, gbScale ? "%.1f" : "%.0f", animate);
        String[] tot = BalanceWidget.size(s.dataTotal);
        ((TextView) findViewById(R.id.h_data_of)).setText(s.dataUnlimited ? "Unlimited plan" : "of " + tot[0].replace(".0", "") + " " + tot[1]);
        ((TextView) findViewById(R.id.h_data_pct)).setText(s.dataUnlimited ? "" : BalanceWidget.pct(s.dataRest, s.dataTotal));
        bar(R.id.h_data_bar, s.dataUnlimited ? 1000 : frac(s.dataRest, s.dataTotal), animate);

        // calls
        float min = s.secRest / 60f;
        count(R.id.h_calls, 1, s.callsUnlimited ? -1 : min, "%.0f", animate);
        ((TextView) findViewById(R.id.h_calls_u)).setText(s.callsUnlimited ? "" : "min");
        ((TextView) findViewById(R.id.h_calls_of)).setText(s.callsUnlimited ? "Unlimited calls" : "of " + (s.secTotal / 60) + " min");
        ((TextView) findViewById(R.id.h_calls_pct)).setText(s.callsUnlimited ? "" : BalanceWidget.pct(s.secRest, s.secTotal));
        bar(R.id.h_calls_bar, s.callsUnlimited ? 1000 : frac(s.secRest, s.secTotal), animate);

        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.getDefault());
        long n = s.at + RefreshJob.EVERY_MS;
        updated.setText("Updated " + hm.format(new Date(s.at)));
        next.setText(n > System.currentTimeMillis() ? "Next ~" + hm.format(new Date(n)) : "Next soon");
        if (animate) { updated.setAlpha(0f); updated.animate().alpha(1f).setDuration(300).start(); }
    }

    /** Count a number up from what's on screen to the new value. -1 = unlimited. */
    private void count(int id, int slot, float to, String fmt, boolean animate) {
        TextView t = findViewById(id);
        if (to < 0) { t.setText("Unlimited"); shown[slot] = -1; return; }
        float from = shown[slot] < 0 || !animate ? (animate ? 0 : to) : shown[slot];
        shown[slot] = to;
        if (!animate || from == to) { t.setText(String.format(Locale.US, fmt, to)); return; }
        ValueAnimator va = ValueAnimator.ofFloat(from, to);
        va.setDuration(700); va.setInterpolator(decel);
        va.addUpdateListener(a -> t.setText(String.format(Locale.US, fmt, (float) a.getAnimatedValue())));
        va.start();
    }

    private void bar(int id, int p, boolean animate) { ((ProgressBar) findViewById(id)).setProgress(p, animate); }

    private static int frac(long rest, long total) { return total > 0 ? (int) Math.min(1000, rest * 1000 / total) : 0; }

    private int widgetCount() { return BalanceWidget.count(this); }

    private void renderWidgetTile() {
        boolean on = widgetCount() > 0;
        widgetState.setText(on ? "On your home screen" : "Tap to add it");
        widgetState.setTextColor(getColor(on ? R.color.ok : R.color.data));
    }

    /** Pick a size, then ask the launcher to place it. Launchers without pinning get the how-to. */
    private void chooseWidget() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (!m.isRequestPinAppWidgetSupported()) { go(helpScreen, true); return; }
        String[] sizes = {"Large · 4×2 · internet and calls", "Small · 2×1 · internet, calls on one line"};
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Add a widget")
                .setItems(sizes, (d, i) -> m.requestPinAppWidget(
                        new ComponentName(this, i == 0 ? BalanceWidget.class : SmallWidget.class), null, null))
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- how it works ---------------------------------------------------------------------

    private void buildHelp() {
        LinearLayout steps = findViewById(R.id.steps);
        String[][] st = {
                {"Add the widget", "Tap the Widget tile in this app and pick Large (4×2) or Small (2×1). Or long-press your home screen, open Widgets and pick Win's Balance Widget."},
                {"Leave it to update", "It refreshes every 15 minutes by itself. The time under its button shows the last update."},
                {"Tap to refresh or open Win", "The round button refreshes right away. Tapping the rest of the widget opens the Win app."}};
        View mini = findViewById(R.id.mini);
        ((ViewGroup) mini.getParent()).removeView(mini);
        for (int i = 0; i < st.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, i == 0 ? 0 : dp(16), 0, 0);
            TextView n = new TextView(this);
            n.setText(String.valueOf(i + 1)); n.setGravity(Gravity.CENTER); n.setTextSize(14);
            n.setTextColor(getColor(R.color.btnfg)); n.setTypeface(n.getTypeface(), android.graphics.Typeface.BOLD);
            n.setBackgroundResource(R.drawable.btn_circle);
            row.addView(n, new LinearLayout.LayoutParams(dp(30), dp(30)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(text(st[i][0], 15, R.color.fg, true));
            TextView body = text(st[i][1], 13.5f, R.color.sub, false);
            body.setPadding(0, dp(3), 0, 0);
            col.addView(body);
            if (i == 0) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(10);
                col.addView(mini, lp);
            }
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.leftMargin = dp(12);
            row.addView(col, cp);
            steps.addView(row);
        }

        LinearLayout faq = findViewById(R.id.faq);
        String[][] qa = {
                {"Why every 15 minutes, not 5?", "15 minutes is the shortest interval Android allows for apps working in the background. Tap the round button any time for an instant update."},
                {"Is my password safe?", "It's encrypted with a key kept in your phone's secure hardware and is only sent to inwi's own server, the same place the Win app sends it. Signing out removes it."},
                {"The widget says \"Try later\"", "inwi limits how often you can sign in. Your last numbers stay on screen and the widget tries again on its next update."},
                {"The widget says \"Sign in\"", "Your Win password changed or the session ended. Open this app and sign in again."},
                {"The bar turned pink", "You have less than 10 GB of internet left, or less than a fifth of your plan."},
                {"When do alerts come?", "Once when internet drops under 10 GB, once more under 2 GB, and once when calls drop under 10 minutes. They start again after your plan renews. Turn them off on the home screen."},
                {"How do I update WBW?", "When a new version is out, a banner shows here and you get one notification. Download the new file and install it over the old one; you stay signed in."}};
        for (int i = 0; i < qa.length; i++) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setBackgroundResource(R.drawable.bg_tile);
            item.setPadding(dp(16), dp(4), dp(12), dp(4));
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
            head.setMinimumHeight(dp(48));
            TextView q = text(qa[i][0], 14, R.color.fg, true);
            head.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView plus = text("+", 22, R.color.sub, false);
            plus.setGravity(Gravity.CENTER);
            head.addView(plus, new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView a = text(qa[i][1], 13.5f, R.color.sub, false);
            a.setPadding(0, 0, dp(8), dp(12));
            a.setVisibility(View.GONE);
            item.addView(head); item.addView(a);
            item.setClickable(true); item.setFocusable(true);
            item.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(this, R.animator.press));
            item.setOnClickListener(v -> {
                boolean open = a.getVisibility() != View.VISIBLE;
                TransitionManager.beginDelayedTransition((ViewGroup) helpScreen, new AutoTransition().setDuration(220));
                a.setVisibility(open ? View.VISIBLE : View.GONE);
                plus.animate().rotation(open ? 45f : 0f).setDuration(220).setInterpolator(decel).start();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = i == 0 ? 0 : dp(8);
            faq.addView(item, lp);
        }
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(getColor(color));
        t.setLineSpacing(0, 1.25f);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void hideKeyboard() {
        View f = getCurrentFocus();
        if (f != null) getSystemService(InputMethodManager.class).hideSoftInputFromWindow(f.getWindowToken(), 0);
    }
}
