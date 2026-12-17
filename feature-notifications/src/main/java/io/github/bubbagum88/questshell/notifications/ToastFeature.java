package io.github.bubbagum88.questshell.notifications;

import android.app.Notification;
import java.util.ArrayList;
import android.os.CountDownTimer;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ClipDrawable;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Slot;

import java.util.List;

/**
 * The toast layer: up to two toast cards (primary, then overflow), as the
 * stock toast controller fills its two slots ({@link ToastQueue}). Card look
 * from spec 59 section 6: 368 wide, corner 16, toast background 1C2B33, a
 * 40 icon with 12 margin, a 20-tall title line 12 from top and start, a
 * second line up to 2 lines, the notification's buttons 40 tall on the
 * right. Hover holds the toast's timer; clicking opens what it points to.
 * Takes no room when empty.
 */
public final class ToastFeature implements ShellFeature {
    /** Spec 59: toast background, primary and secondary text, hover overlay. */
    static final int BG = 0xFF1C2B33, TEXT = 0xFFF1F4F7, SECONDARY = 0x99FFFFFF, HOVER = 0x33FFFFFF,
            BUTTON = 0x19FFFFFF, ACCENT = 0xFF0064E0;

    private LinearLayout box;
    private float density;
    private boolean watching;
    private final Runnable redraw = this::draw;

    @Override public Slot slot() { return Slot.TOAST; }
    @Override public String title() { return ""; }

    @Override public boolean fillsSpace() { return false; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        Context context = parent.getContext();
        density = context.getResources().getDisplayMetrics().density;
        box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        // The layer is 420 wide (spec 59 section 4); cards are 368, centred.
        box.setMinimumWidth(dp(420));
        draw();
        return box;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onShow() {
        if (watching) return;
        watching = true;
        NotificationHub.watch(redraw);
        draw();
    }

    @Override
    public void onHide() {
        watching = false;
        NotificationHub.unwatch(redraw);
    }

    private void draw() {
        if (box == null) return;
        box.removeAllViews();
        Note primary = NotificationHub.toast();
        Note overflow = NotificationHub.overflowToast();
        if (primary != null) box.addView(card(primary));
        if (overflow != null) {
            View card = card(overflow);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
            lp.topMargin = dp(12);
            box.addView(card);
        }
        box.setVisibility(primary == null && overflow == null ? View.GONE : View.VISIBLE);
    }

    private View card(final Note note) {
        Context context = box.getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBackground(rounded(BG, 16));
        card.setForeground(hoverFill(16));
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(368), ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setMinimumHeight(dp(64));

        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackground(rounded(BUTTON, 20));
        int pad = dp(6);
        icon.setPadding(pad, pad, pad, pad);
        Drawable d = appIcon(context, note.packageName);
        if (d != null) icon.setImageDrawable(d);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        iLp.setMargins(dp(12), dp(12), 0, dp(12));
        card.addView(icon, iLp);

        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView title = new TextView(context);
        title.setTextColor(TEXT);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMinHeight(dp(20));
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setText(note.title.isEmpty() ? note.appLabel : note.title);
        words.addView(title);
        String second = note.title.isEmpty() ? note.text : note.text.isEmpty() ? note.appLabel : note.text;
        if (!second.isEmpty()) {
            TextView body = new TextView(context);
            body.setTextColor(SECONDARY);
            body.setTextSize(12);
            body.setMaxLines(2);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setText(second);
            words.addView(body);
        }
        card.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final List<CountDownTimer> countdowns = new ArrayList<>();
        List<Notification.Action> actions = NotificationHub.actions(note);
        if (!actions.isEmpty()) {
            LinearLayout buttons = new LinearLayout(context);
            buttons.setOrientation(LinearLayout.VERTICAL);
            buttons.setGravity(Gravity.CENTER_VERTICAL);
            buttons.setPadding(0, dp(12), dp(12), dp(12));
            for (int i = 0; i < actions.size() && i < 2; i++) {
                final Notification.Action action = actions.get(i);
                TextView b = new TextView(context);
                b.setText(action.title);
                b.setTextColor(TEXT);
                b.setTextSize(12);
                b.setGravity(Gravity.CENTER);
                b.setSingleLine(true);
                b.setPadding(dp(16), 0, dp(16), 0);
                b.setBackground(rounded(BUTTON, 20));
                b.setForeground(hoverFill(20));
                b.setOnClickListener(v -> NotificationHub.runAction(action));
                long countdown = ToastRules.countdownMs(
                        action.getExtras().getString(ToastRules.EXTRA_COUNT_DOWN));
                if (countdown > 0) countdowns.add(startCountdown(b, countdown));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                if (i > 0) bLp.topMargin = dp(8);
                buttons.addView(b, bLp);
            }
            card.addView(buttons);
        }

        card.setOnClickListener(v -> {
            // Stock: clicking a toast marks its notification clicked.
            NotificationHub.seen().set(note.key, SeenStates.State.CLICKED);
            // Stock: clicking the toast stops its action countdowns.
            for (CountDownTimer t : countdowns) t.cancel();
            NotificationHub.open(note);
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) NotificationHub.hoverEnter(note);
            else if (e.getAction() == MotionEvent.ACTION_HOVER_EXIT) NotificationHub.hoverExit(note);
            return false;
        });
        return card;
    }

    /**
     * Stock countdown action: the button fills left to right with the accent as its time runs
     * and clicks itself at the end.
     */
    private CountDownTimer startCountdown(final TextView button, final long totalMs) {
        final GradientDrawable fill = new GradientDrawable();
        fill.setColor(ACCENT);
        fill.setCornerRadius(dp(20));
        final ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        button.setBackground(new LayerDrawable(new Drawable[] {rounded(BUTTON, 20), clip}));
        CountDownTimer timer = new CountDownTimer(totalMs, 100) {
            @Override public void onTick(long left) {
                clip.setLevel(ToastRules.countdownPercent(totalMs, left) * 100);
            }

            @Override public void onFinish() {
                clip.setLevel(10000);
                button.performClick();
            }
        };
        timer.start();
        return timer;
    }

    private static Drawable appIcon(Context context, String pkg) {
        try {
            return context.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** Hover and press overlay at the card's corner (spec 59). */
    private Drawable hoverFill(int radiusDp) {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, rounded(BUTTON, radiusDp));
        s.addState(new int[]{android.R.attr.state_hovered}, rounded(HOVER, radiusDp));
        return s;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private int dp(int v) { return Math.round(v * density); }
}
