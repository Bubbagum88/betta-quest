package io.github.bubbagum88.questshell.notifications;

import android.app.AlertDialog;
import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Dialogs;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * The notifications panel, rewritten from stock SystemUX 455910822's
 * notifications panel app (feed view, list adapter, view holder, group
 * manager, auto-group helper, source handler; specs 13 and 59; checklist in
 * docs/PORT-OVERLAY-NOTIFICATIONS-QS.md). Stock's arrangement in an
 * 800 x 500 panel:
 *
 * <ul>
 * <li>A 36 round settings button 26 from the left at the top (opens
 *     notification settings); the app filter on the right, 48 tall.</li>
 * <li>The feed: 90 from the top, 32 at the sides and bottom; rows at least 64
 *     tall, corner 16, 12 apart; a 40 app icon with 12 margin, title and time
 *     on one line (time secondary, 8 from the end), body up to two lines or a
 *     progress bar; a 36 round "more" button at the top right (the
 *     notification's own buttons, then Remove).</li>
 * <li>A group shows two 10-tall slivers under it, inset 10 and 20; tapping
 *     the group opens its children below it, with "Show less" above.</li>
 * <li>Seen states as stock ({@link SeenStates}): opening the feed reads the
 *     top five rows; a clicked row is drawn selected (dimmer).</li>
 * </ul>
 *
 * Dropped: the headset/phone filter pill (phone notifications come through
 * Meta's companion app), the notification inspector (Meta's), social quick
 * replies (account). Betta keeps "Clear all" and the compact view for its
 * own main screen.
 */
public final class NotificationsFeature implements ShellFeature {
    private static final int COMPACT_ROWS = 3;
    // Spec 59 newer dark set.
    private static final int CARD = 0x19FFFFFF, HOVER = 0x33FFFFFF, SECONDARY = 0x99FFFFFF;

    private final boolean compact;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Context context;
    private Theme theme;
    private ShellHost host;
    private LinearLayout list, header;
    private TextView filterLabel;
    private LinearLayout filterMenu;
    private String filter;
    private boolean watching;
    private final Set<String> expanded = new HashSet<>();
    private String moreOpen;
    private final Runnable redraw = this::draw;

    /** @param compact the newest few only, for a screen shared with other features */
    public NotificationsFeature(boolean compact) {
        this.compact = compact;
    }

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.NOTIFICATIONS; }
    @Override public String title() { return "Notifications"; }
    @Override public boolean fillsSpace() { return !compact; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        context = parent.getContext();
        theme = Themes.current(context);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        if (compact) {
            LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            column.addView(header);
            column.addView(list);
            draw();
            return column;
        }

        FrameLayout root = new FrameLayout(context);
        ScrollView scroll = new ScrollView(context);
        scroll.setPadding(dp(32), dp(90), dp(32), dp(32));
        scroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(header);
        content.addView(list);
        scroll.addView(content);
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Settings button: 36 round, 26 from the left, centred on the 20-down nav line.
        View settings = roundButton(Glyph.GEAR);
        settings.setContentDescription("Notification settings");
        settings.setOnClickListener(v -> { if (host != null) host.open("systemux://settings/sound/notifications"); });
        FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.START | Gravity.TOP);
        sLp.leftMargin = dp(26);
        sLp.topMargin = dp(20) + (dp(32) - dp(36)) / 2;
        root.addView(settings, sLp);

        // App filter on the right, 48 tall (stock select), 32 from the edge.
        filterLabel = text("All apps", theme.text, 14, false);
        LinearLayout select = pill(filterLabel);
        select.setOnClickListener(v -> filterMenu.setVisibility(filterMenu.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        FrameLayout.LayoutParams fLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48), Gravity.END | Gravity.TOP);
        fLp.rightMargin = dp(32);
        fLp.topMargin = dp(20) + (dp(32) - dp(48)) / 2;
        root.addView(select, fLp);

        filterMenu = new LinearLayout(context);
        filterMenu.setOrientation(LinearLayout.VERTICAL);
        filterMenu.setBackground(rounded(0xFF0E161B, 16));   // menus 0E161B, corner 16
        filterMenu.setPadding(dp(8), dp(8), dp(8), dp(8));
        filterMenu.setVisibility(View.GONE);
        FrameLayout.LayoutParams mLp = new FrameLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP);
        mLp.rightMargin = dp(32);
        mLp.topMargin = dp(20) + dp(40);
        root.addView(filterMenu, mLp);

        draw();
        return root;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onShow() {
        if (watching) return;
        watching = true;
        NotificationHub.watch(redraw);
        if (!compact) markOpened();
        draw();
        if (!NotificationHub.connected() && !autoGrantTried) {
            autoGrantTried = true;
            grantWithRoot();
        }
    }

    /** Stock: opening the feed reads the top five rows and sees the rest. */
    private void markOpened() {
        List<String> keys = new ArrayList<>();
        for (FeedRules.Entry e : FeedRules.feed(NotificationHub.notes(), filter, TimeZone.getDefault())) {
            keys.add(e.parent.key);
        }
        NotificationHub.seen().feedOpened(keys);
    }

    /** One silent root grant per process; the buttons stay for a retry. */
    private static boolean autoGrantTried;

    @Override
    public void onHide() {
        watching = false;
        NotificationHub.unwatch(redraw);
        moreOpen = null;
    }

    private void draw() {
        if (context == null) return;
        header.removeAllViews();
        list.removeAllViews();
        if (!NotificationHub.connected()) {
            header.addView(caption("Betta can't read notifications yet: it needs notification access."));
            LinearLayout row = new LinearLayout(context);
            row.addView(textButton("Allow with root", this::grantWithRoot));
            row.addView(textButton("Android's settings", this::openListenerSettings));
            header.addView(row);
            return;
        }
        List<Note> notes = NotificationHub.notes();
        trimOverflow(notes);
        drawFilterMenu(notes);
        List<FeedRules.Entry> feed = FeedRules.feed(notes, compact ? null : filter, TimeZone.getDefault());
        if (feed.isEmpty()) {
            if (filter != null) {
                filter = null;
                draw();
                return;
            }
            TextView empty = caption(compact ? "No notifications" : "No new notifications");
            empty.setGravity(Gravity.CENTER);
            header.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    compact ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(300)));
            return;
        }
        if (!compact && NotificationRules.count(notes) > 0) {
            LinearLayout bar = new LinearLayout(context);
            bar.setGravity(Gravity.END);
            bar.addView(textButton("Clear all", NotificationHub::dismissAll));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(12);
            header.addView(bar, lp);
        }
        int shown = 0;
        for (FeedRules.Entry e : feed) {
            if (compact && shown >= COMPACT_ROWS) break;
            list.addView(entryView(e));
            shown++;
        }
        if (compact && feed.size() > shown) list.addView(textButton("Show all " + NotificationRules.count(notes), this::showAll));
    }

    /** Stock removes feed items past 48 (oldest first); Betta does it through the listener. */
    private void trimOverflow(List<Note> notes) {
        for (Note n : FeedRules.overflow(notes)) if (n.clearable) NotificationHub.dismiss(n);
    }

    private void drawFilterMenu(List<Note> notes) {
        if (filterMenu == null) return;
        filterMenu.removeAllViews();
        Map<String, String> apps = new LinkedHashMap<>();
        for (Note n : FeedRules.kept(notes)) apps.putIfAbsent(n.packageName, n.appLabel);
        filterMenu.addView(menuItem("All apps", () -> setFilter(null, "All apps")));
        for (Map.Entry<String, String> a : apps.entrySet()) {
            filterMenu.addView(menuItem(a.getValue(), () -> setFilter(a.getKey(), a.getValue())));
        }
        filterLabel.setText(filter == null ? "All apps" : apps.getOrDefault(filter, "All apps"));
    }

    private void setFilter(String pkg, String label) {
        filter = pkg;
        filterLabel.setText(label);
        filterMenu.setVisibility(View.GONE);
        draw();
    }

    // ------------------------------------------------------------------ rows

    private View entryView(FeedRules.Entry e) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        boolean open = e.isGroup() && expanded.contains(e.parent.key);
        if (open) {
            LinearLayout bar = new LinearLayout(context);
            bar.setGravity(Gravity.END);
            bar.addView(textButton("Show less", () -> { expanded.remove(e.parent.key); draw(); }));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(12);
            box.addView(bar, lp);
        }
        View row = noteRow(e.parent, e.isGroup() && !open ? () -> { expanded.add(e.parent.key); draw(); } : null);
        box.addView(row);
        if (e.isGroup() && !open) {
            // Two slivers under a closed group: 10 tall, inset 10 then 20.
            box.addView(sliver(10), sliverLp(10));
            box.addView(sliver(20), sliverLp(20));
        }
        if (open) {
            for (Note child : e.children) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(12);
                box.addView(noteRow(child, null), lp);
            }
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        box.setLayoutParams(lp);
        return box;
    }

    private View sliver(int inset) {
        View v = new View(context);
        GradientDrawable d = new GradientDrawable();
        d.setColor(inset == 10 ? 0x14FFFFFF : 0x0CFFFFFF);
        float r = dp(16);
        d.setCornerRadii(new float[] {0, 0, 0, 0, r, r, r, r});
        v.setBackground(d);
        return v;
    }

    private LinearLayout.LayoutParams sliverLp(int inset) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        lp.leftMargin = dp(inset);
        lp.rightMargin = dp(inset);
        return lp;
    }

    /** One row. {@code openGroup} non-null: a tap opens the group instead of the notification. */
    private View noteRow(Note n, Runnable openGroup) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(context);
        row.setMinimumHeight(dp(64));
        boolean clicked = NotificationHub.seen().get(n.key) == SeenStates.State.CLICKED;
        GradientDrawable bg = rounded(clicked ? 0x0CFFFFFF : CARD, 16);
        row.setBackground(bg);
        hover(row, bg, clicked ? 0x0CFFFFFF : CARD);

        ImageView icon = new ImageView(context);
        Drawable d = appIcon(n.packageName);
        if (d != null) icon.setImageDrawable(d);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        iLp.setMargins(dp(12), dp(12), 0, dp(12));
        row.addView(icon, iLp);

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleLine = new LinearLayout(context);
        TextView title = text(n.title.isEmpty() ? n.appLabel : n.title, theme.text, 14, true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titleLine.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView time = text(FeedRules.timeAgo(System.currentTimeMillis(), n.postTime, TimeZone.getDefault()), SECONDARY, 14, false);
        time.setPadding(dp(8), 0, dp(8), 0);
        titleLine.addView(time);
        texts.addView(titleLine);
        if (n.progress >= 0) {
            ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgress(Math.round(n.progress * 100));
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
            pLp.setMargins(0, dp(8), dp(52), dp(12));
            texts.addView(bar, pLp);
        } else if (!n.text.isEmpty()) {
            TextView body = text(n.text, theme.text, 14, false);
            body.setSingleLine(false);
            body.setMaxLines(2);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setPadding(0, 0, dp(8), dp(12));
            texts.addView(body);
        }
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMargins(dp(12), dp(12), 0, 0);
        row.addView(texts, tLp);

        View more = roundButton(Glyph.MORE);
        more.setContentDescription("More");
        more.setOnClickListener(v -> { moreOpen = n.key.equals(moreOpen) ? null : n.key; draw(); });
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        mLp.setMargins(0, dp(14), dp(14), 0);
        row.addView(more, mLp);

        row.setClickable(true);
        row.setOnClickListener(v -> {
            if (openGroup != null) { openGroup.run(); return; }
            NotificationHub.seen().set(n.key, SeenStates.State.CLICKED);
            if (!NotificationHub.open(n)) say("Nothing to open for this one.");
            draw();
        });
        outer.addView(row);

        if (n.key.equals(moreOpen)) outer.addView(moreMenu(n));
        return outer;
    }

    /** Stock's "more" dropdown: the notification's own buttons, then Remove. */
    private View moreMenu(Note n) {
        LinearLayout menu = new LinearLayout(context);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(rounded(0xFF0E161B, 16));
        menu.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (Notification.Action action : NotificationHub.actions(n)) {
            menu.addView(menuItem(action.title.toString(), () -> { moreOpen = null; NotificationHub.runAction(action); draw(); }));
        }
        if (n.clearable) menu.addView(menuItem("Remove", () -> { moreOpen = null; NotificationHub.dismiss(n); }));
        LinearLayout wrap = new LinearLayout(context);
        wrap.setGravity(Gravity.END);
        wrap.addView(menu, new LinearLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.setPadding(0, dp(4), 0, 0);
        return wrap;
    }

    // ------------------------------------------------------------------ pieces

    private enum Glyph { GEAR, MORE }

    private View roundButton(Glyph glyph) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0);
        View v = new View(context) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas c) {
                float w = getWidth(), u = w / 36f, cx = w / 2f, cy = getHeight() / 2f;
                p.setColor(theme.text);
                if (glyph == Glyph.MORE) {
                    for (int i = -1; i <= 1; i++) c.drawCircle(cx + i * 6 * u, cy, 1.8f * u, p);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2f * u);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    c.drawCircle(cx, cy, 3.5f * u, p);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3;
                        c.drawLine(cx + (float) Math.cos(a) * 6.5f * u, cy + (float) Math.sin(a) * 6.5f * u,
                                cx + (float) Math.cos(a) * 9 * u, cy + (float) Math.sin(a) * 9 * u, p);
                    }
                }
            }
        };
        v.setBackground(bg);
        v.setClickable(true);
        hover(v, bg, 0);
        return v;
    }

    private LinearLayout pill(TextView label) {
        LinearLayout b = new LinearLayout(context);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable bg = rounded(CARD, 20);
        b.setBackground(bg);
        b.addView(label);
        b.setClickable(true);
        hover(b, bg, CARD);
        return b;
    }

    private View menuItem(String label, Runnable click) {
        TextView t = text(label, theme.text, 14, false);
        t.setPadding(dp(12), 0, dp(12), 0);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(40));
        GradientDrawable bg = rounded(0, 12);
        t.setBackground(bg);
        t.setClickable(true);
        hover(t, bg, 0);
        t.setOnClickListener(v -> click.run());
        return t;
    }

    private View textButton(String label, Runnable click) {
        TextView t = text(label, theme.text, 14, true);
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable bg = rounded(CARD, 20);
        t.setBackground(bg);
        t.setClickable(true);
        hover(t, bg, CARD);
        t.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView caption(String s) {
        TextView t = text(s, SECONDARY, 11, false);   // Body 2, secondary
        t.setSingleLine(false);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        return t;
    }

    private TextView text(String s, int color, float sp, boolean bold) {
        TextView t = new TextView(context);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        t.setSingleLine(true);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private static void hover(View v, GradientDrawable bg, int base) {
        v.setOnHoverListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_HOVER_ENTER) bg.setColor(over(base, HOVER));
            else if (a == MotionEvent.ACTION_HOVER_EXIT) bg.setColor(base);
            return false;
        });
    }

    /** Hover overlay on a translucent base: adds the alphas (both are white). */
    private static int over(int base, int overlay) {
        int a = Math.min(255, ((base >>> 24) & 0xFF) + ((overlay >>> 24) & 0xFF));
        return (a << 24) | 0xFFFFFF;
    }

    private Drawable appIcon(String pkg) {
        try {
            return context.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** The full list in a dialog, from the compact view. */
    private void showAll() {
        NotificationsFeature full = new NotificationsFeature(false);
        LinearLayout holder = new LinearLayout(context);
        View view = full.createView(host, holder);
        full.onShow();
        FrameLayout frame = new FrameLayout(context);
        frame.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(480)));
        Dialogs.show(context, new AlertDialog.Builder(context).setTitle("Notifications").setView(frame).setPositiveButton("Close", null).setOnDismissListener(d -> full.onHide()));
    }

    /** Grants Betta's own listener as root (a fixed command: no typed text). */
    private void grantWithRoot() {
        String component = NotificationHub.component(context).flattenToString();
        new Thread(() -> {
            Root.Result result = Root.run("cmd notification allow_listener " + component, 30);
            main.post(() -> say(result.ok() ? "Notification access allowed." : "Couldn't allow it (" + result.output + ")."));
        }, "notifications-grant").start();
    }

    private void openListenerSettings() {
        if (host != null) host.startSystemActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        else say("This firmware has no notification access page.");
    }

    private void say(String message) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
