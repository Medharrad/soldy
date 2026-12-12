package dev.med.soldy;

import android.animation.AnimatorInflater;
import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Pick a widget style, with live previews built from the real widget layouts.
 * Three ways in: the launcher configuring a new widget, the launcher's "customise" on an existing one,
 * or the app's Widget tile (pick size + style, then pin).
 */
public class StyleActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private boolean fromLauncher, small;
    private LinearLayout list, sizeRow, mine;
    private TextView title, lead;
    private final DecelerateInterpolator decel = new DecelerateInterpolator(2f);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(RESULT_CANCELED);           // backing out of the launcher's flow doesn't add the widget
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        fromLauncher = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID;
        if (fromLauncher) small = BalanceWidget.isSmall(this, widgetId);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(48), dp(20), dp(32));
        scroll.addView(page);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_back);
        back.setBackgroundResource(R.drawable.bg_soft_circle);
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        back.setContentDescription("Back");
        back.setStateListAnimator(AnimatorInflater.loadStateListAnimator(this, R.animator.press));
        back.setOnClickListener(v -> finish());
        head.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        title = text("", 22, R.color.fg, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(12);
        head.addView(title, tp);
        page.addView(head);

        lead = text("", 14, R.color.sub, false);
        lead.setPadding(0, dp(12), 0, 0);
        page.addView(lead);

        sizeRow = new LinearLayout(this);
        sizeRow.setPadding(0, dp(16), 0, 0);
        page.addView(sizeRow);

        mine = new LinearLayout(this);
        mine.setOrientation(LinearLayout.VERTICAL);
        page.addView(mine);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(8), 0, 0);
        page.addView(list);

        setContentView(scroll);
        render(true);
    }

    private void render(boolean animate) {
        boolean editing = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID;
        title.setText(editing ? "Widget style" : "Add a widget");
        lead.setText(editing
                ? "Pick how this " + (small ? "small" : "large") + " widget looks. Every style follows your phone's light or dark theme."
                : "Pick a size, then tap Add to home screen under the style you like. Every style follows your phone's light or dark theme.");

        sizeRow.removeAllViews();
        sizeRow.setVisibility(editing ? View.GONE : View.VISIBLE);
        if (!editing) {
            sizeRow.addView(pill("Large · 4×2", !small, v -> { small = false; render(true); }), weight());
            View gap = new View(this);
            sizeRow.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
            sizeRow.addView(pill("Small · 2×1", small, v -> { small = true; render(true); }), weight());
        }

        mine.removeAllViews();
        if (!editing) renderMine();

        list.removeAllViews();
        Snapshot s = Snapshot.load(Api.prefs(this));
        if (s == null) s = sample();
        int current = editing ? BalanceWidget.style(this, widgetId) : -1;
        for (int i = 0; i < BalanceWidget.STYLE_NAMES.length; i++) {
            final int style = i;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_tile);
            card.setPadding(dp(16), dp(14), dp(16), dp(16));
            card.setClickable(true);
            card.setFocusable(true);
            card.setStateListAnimator(AnimatorInflater.loadStateListAnimator(this, R.animator.press));
            card.setContentDescription(BalanceWidget.STYLE_NAMES[i] + " style. " + BalanceWidget.STYLE_INFO[i]);
            card.setOnClickListener(v -> pick(style));

            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(BalanceWidget.STYLE_NAMES[i], 16, R.color.fg, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i == current) {
                TextView tag = text("In use", 12, R.color.btnfg, true);
                tag.setBackgroundResource(R.drawable.btn_pill);
                tag.setPadding(dp(10), dp(3), dp(10), dp(3));
                top.addView(tag);
            }
            card.addView(top);
            TextView info = text(BalanceWidget.STYLE_INFO[i], 13, R.color.sub, false);
            info.setPadding(0, dp(3), 0, dp(12));
            card.addView(info);

            // preview: the real widget layout on a wallpaper-like background
            FrameLayout wall = new FrameLayout(this);
            wall.setBackgroundResource(R.drawable.bg_preview_wall);
            wall.setPadding(dp(12), dp(12), dp(12), dp(12));
            FrameLayout box = new FrameLayout(this);
            View w = BalanceWidget.build(this, (small ? BalanceWidget.SMALL : BalanceWidget.BIG)[i], BalanceWidget.State.OK, s, false)
                    .apply(this, box);
            box.addView(w, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            wall.addView(box, small ? new FrameLayout.LayoutParams(dp(176), dp(70)) : new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
            card.addView(wall, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // The obvious way in: a real button under each preview.
            boolean inUse = i == current;
            TextView add = text(editing ? (inUse ? "In use" : "Use this style") : "+  Add to home screen", 15,
                    inUse ? R.color.sub : R.color.btnfg, true);
            add.setBackgroundResource(inUse ? R.drawable.btn_ghost : R.drawable.btn_primary);
            add.setGravity(Gravity.CENTER);
            add.setMinHeight(dp(52));
            add.setEnabled(!inUse);
            if (!inUse) {
                add.setClickable(true);
                add.setFocusable(true);
                add.setStateListAnimator(AnimatorInflater.loadStateListAnimator(this, R.animator.press));
                add.setContentDescription((editing ? "Use the " : "Add the ") + BalanceWidget.STYLE_NAMES[i] + (editing ? " style" : " widget to your home screen"));
                add.setOnClickListener(v -> pick(style));
            }
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.topMargin = dp(12);
            card.addView(add, bp);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            list.addView(card, lp);
            if (animate) {
                card.setAlpha(0f);
                card.setTranslationY(dp(14));
                card.animate().alpha(1f).translationY(0).setDuration(300).setStartDelay(60 + i * 45L).setInterpolator(decel).start();
            }
        }
    }

    /** Widgets already on the home screen: tap one to restyle it. */
    private void renderMine() {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        int[] big = m.getAppWidgetIds(new ComponentName(this, BalanceWidget.class));
        int[] sm = m.getAppWidgetIds(new ComponentName(this, SmallWidget.class));
        if (big.length + sm.length == 0) return;
        TextView h = text("On your home screen", 13, R.color.sub, true);
        h.setPadding(0, dp(20), 0, dp(4));
        mine.addView(h);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.VERTICAL);
        for (int[] group : new int[][]{big, sm}) {
            for (int id : group) {
                boolean isSmall = group == sm;
                LinearLayout c = new LinearLayout(this);
                c.setBackgroundResource(R.drawable.bg_tile);
                c.setGravity(Gravity.CENTER_VERTICAL);
                c.setPadding(dp(16), 0, dp(16), 0);
                c.setMinimumHeight(dp(48));
                String name = (isSmall ? "Small · " : "Large · ") + BalanceWidget.STYLE_NAMES[BalanceWidget.style(this, id)];
                c.addView(text(name, 14, R.color.fg, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                c.addView(text("Change", 14, R.color.data, true));
                c.setContentDescription(name + " widget. Change its style.");
                c.setClickable(true);
                c.setFocusable(true);
                c.setStateListAnimator(AnimatorInflater.loadStateListAnimator(this, R.animator.press));
                c.setOnClickListener(v -> { widgetId = id; small = isSmall; render(true); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(8);
                chips.addView(c, lp);
            }
        }
        mine.addView(chips);
        TextView h2 = text("Or add a new one", 13, R.color.sub, true);
        h2.setPadding(0, dp(20), 0, 0);
        mine.addView(h2);
    }

    private void pick(int style) {
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            BalanceWidget.setStyle(this, widgetId, style);
            redraw();
            if (fromLauncher) setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
            else Toast.makeText(this, BalanceWidget.STYLE_NAMES[style] + " style applied", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (!m.isRequestPinAppWidgetSupported()) {     // some launchers can't take widgets from apps
            new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Add it from your home screen")
                    .setMessage("Your launcher doesn't let apps place widgets. Long-press an empty spot on your home screen, tap Widgets, find Soldy and drag it onto the screen. You'll pick the style there.")
                    .setPositiveButton("Got it", null)
                    .show();
            return;
        }
        Snapshot s = Snapshot.load(Api.prefs(this));
        Bundle extras = new Bundle();
        extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,
                BalanceWidget.build(this, (small ? BalanceWidget.SMALL : BalanceWidget.BIG)[style], BalanceWidget.State.OK, s == null ? sample() : s, false));
        // The system adds the new widget's id to this broadcast; the receiver stores the style for it.
        PendingIntent done = PendingIntent.getBroadcast(this, 100 + style + (small ? 10 : 0),
                new Intent(this, BalanceWidget.class).setAction(BalanceWidget.ACTION_STYLE).putExtra("style", style),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        m.requestPinAppWidget(new ComponentName(this, small ? SmallWidget.class : BalanceWidget.class), extras, done);
        finish();
    }

    private void redraw() {
        Snapshot s = Snapshot.load(Api.prefs(this));
        BalanceWidget.draw(this, Api.signedIn(this) ? BalanceWidget.State.OK : BalanceWidget.State.AUTH, s);
    }

    private static Snapshot sample() {
        Snapshot s = new Snapshot();
        s.dataRest = 52_700_000_000L; s.dataTotal = 60_000_000_000L; s.secRest = 41 * 60; s.secTotal = 3600;
        s.at = System.currentTimeMillis();
        return s;
    }

    private TextView pill(String label, boolean on, View.OnClickListener l) {
        TextView t = text(label, 14, on ? R.color.btnfg : R.color.fg, true);
        t.setBackgroundResource(on ? R.drawable.btn_primary : R.drawable.btn_ghost);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setClickable(true);
        t.setFocusable(true);
        t.setSelected(on);
        t.setStateListAnimator(AnimatorInflater.loadStateListAnimator(this, R.animator.press));
        t.setOnClickListener(on ? null : l);
        return t;
    }

    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(getColor(color));
        t.setLineSpacing(0, 1.2f);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        return t;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
