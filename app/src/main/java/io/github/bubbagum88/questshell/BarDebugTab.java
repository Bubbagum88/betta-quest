package io.github.bubbagum88.questshell;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.BarGlyph;
import io.github.bubbagum88.questshell.core.DebugTab;
import io.github.bubbagum88.questshell.core.PanelInput;
import io.github.bubbagum88.questshell.core.ProcStats;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.VrDepth;
import io.github.bubbagum88.questshell.core.VrTooltips;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The universal bar's debug tab, as stock draws it (quest1-DECOMP spec 60
 * section 6), in Betta's own code and glyphs.
 *
 * <p>Stock shows it only for Meta's employee flag; Betta shows it while
 * Android's developer options are on. It sits on the bar's <b>left</b> end,
 * tucked 18 dp under the bar and drawn behind it, only its left corners
 * rounded, a shade darker than the bar. It slides out when the pointer
 * enters the profile button and slides back 1 s after the pointer has left
 * it, unless it is pinned (the switch is in its details window, as stock's
 * is in its internal settings). Grid: developer options (gear) top left, bug
 * report top right, details (bone) bottom left, and a two-line readout of
 * Betta's own CPU and memory bottom right, redone every 2013 ms.
 *
 * <p>The timing lives in {@link DebugTab} (tested); this class only draws it.
 */
final class BarDebugTab {
    /** Stock tab: 93 dp wide, the bar's height; 18 dp of it is under the bar. */
    static final int WIDTH_DP = 93, TUCK_DP = 18;
    /** How far it sticks out past the bar's left end. */
    static final int ROOM_DP = WIDTH_DP - TUCK_DP;
    private static final int BUTTON_DP = 27, GLYPH_DP = 16;
    private static final int PAD_DP = 6, END_PAD_DP = 21;
    /** Stock slides in from 50 px and out to 100 px further right (behind the bar). */
    private static final int SLIDE_IN_PX = 50, SLIDE_OUT_PX = 100;
    private static final String PREFS = "betta_bar", KEY_PINNED = "debug_tab_pinned";
    private static final ExecutorService STATS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "betta-bar-stats");
        t.setDaemon(true);
        return t;
    });

    /** Whether the tab is allowed: Android's developer options switch. */
    static boolean enabled(Context context) {
        return Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0;
    }

    private final ShellHost host;
    private final Context context;
    private final float dp;
    private final DebugTab state = new DebugTab(false);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final FrameLayout tab;
    private final TextView readout;
    private boolean sliding;
    private long lastFrameMs;
    private boolean frameLoop;
    private long prevTotalTicks = -1, prevProcTicks = -1;

    BarDebugTab(ShellHost host, Context context, int barColor) {
        this.host = host;
        this.context = context;
        this.dp = context.getResources().getDisplayMetrics().density;

        tab = new FrameLayout(context);
        tab.setBackground(background(barColor));
        tab.setPaddingRelative(px(PAD_DP), px(PAD_DP), px(END_PAD_DP), px(PAD_DP));
        tab.setVisibility(View.INVISIBLE);

        int ink = context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_text);
        int cell = px(BUTTON_DP);
        tab.addView(button(BarGlyph.Kind.GEAR, ink, "Developer options", v -> openDeveloperOptions()),
                cellAt(cell, Gravity.TOP | Gravity.START));
        tab.addView(button(BarGlyph.Kind.BUG, ink, "Report a bug", v -> openBugReport()),
                cellAt(cell, Gravity.TOP | Gravity.END));
        tab.addView(button(BarGlyph.Kind.BONE, ink, "Debug details", v -> showDetails()),
                cellAt(cell, Gravity.BOTTOM | Gravity.START));

        readout = new TextView(context);
        readout.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        readout.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 8);   // stock: no font scaling
        readout.setLineSpacing(0f, 1f);
        readout.setLines(2);
        readout.setGravity(Gravity.CENTER);
        readout.setIncludeFontPadding(false);
        readout.setText(ProcStats.readout(0f, 0));
        readout.setOnClickListener(v -> showDetails());
        VrDepth.set(readout, VrDepth.DEFAULT_DEPTH);
        VrTooltips.attach(readout, "Betta's CPU and memory", PanelInput.MAIN_LAYER, "left",
                cmd -> host.sendCommand(cmd));
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        tab.addView(readout, rl);

        state.setPinned(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PINNED, false));
        state.setEnabled(true);
        if (state.isShown()) showNow();
    }

    /**
     * The tab's view. The bar lays it out at its own left edge (x 0, the bar
     * starting {@link #ROOM_DP} in), added before the bar so the bar draws
     * over its last {@link #TUCK_DP}.
     */
    View view() { return tab; }

    /** The pointer is (or is not) over the profile button. */
    void profileHover(boolean over) {
        if (!over) return;
        boolean was = state.isShown();
        state.profileHovered();
        if (!was && state.isShown()) slideIn();
    }

    /** The pointer is (or is not) over the tab. */
    void tabHover(boolean over) {
        state.tabHovered(over);
    }

    /** Whether a point in the tab's parent's coordinates is on the visible tab. */
    boolean contains(int x, int y) {
        if (tab.getVisibility() != View.VISIBLE) return false;
        Rect r = new Rect();
        tab.getHitRect(r);
        return r.contains(x, y);
    }

    /** The bar is hidden: stop counting frames. */
    void stop() {
        frameLoop = false;
    }

    /** The bar is shown again: a tab that is out (pinned) counts and refreshes again. */
    void resume() {
        if (state.isShown()) startFrames();
    }

    private void slideIn() {
        tab.animate().cancel();
        tab.setTranslationX(SLIDE_IN_PX);
        tab.setVisibility(View.VISIBLE);
        sliding = true;
        tab.animate().translationX(0).setDuration(DebugTab.SLIDE_MS)
                .withEndAction(() -> sliding = false).start();
        startFrames();
    }

    private void showNow() {
        tab.setTranslationX(0);
        tab.setVisibility(View.VISIBLE);
        startFrames();
    }

    private void slideOut() {
        sliding = true;
        tab.animate().cancel();
        tab.animate().translationX(SLIDE_OUT_PX).setDuration(DebugTab.SLIDE_MS)
                .withEndAction(() -> {
                    sliding = false;
                    tab.setVisibility(View.INVISIBLE);
                    state.dismissed();
                    frameLoop = false;
                }).start();
    }

    /** Stock counts the tab's time down per frame; so does this, while the tab is out. */
    private void startFrames() {
        if (frameLoop) return;
        frameLoop = true;
        lastFrameMs = SystemClock.uptimeMillis();
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            @Override public void doFrame(long frameTimeNanos) {
                if (!frameLoop) return;
                long now = SystemClock.uptimeMillis();
                if (state.frame(now - lastFrameMs)) refreshReadout();
                lastFrameMs = now;
                if (!sliding && state.shouldDismiss()) slideOut();
                Choreographer.getInstance().postFrameCallback(this);
            }
        });
    }

    private void refreshReadout() {
        STATS.execute(() -> {
            long total = ProcStats.totalTicks(firstLine("/proc/stat"));
            long proc = ProcStats.processTicks(firstLine("/proc/self/stat"));
            float cpu = 0f;
            if (total > 0 && proc >= 0 && prevTotalTicks > 0 && prevProcTicks >= 0) {
                cpu = ProcStats.cpuPercent(proc - prevProcTicks, total - prevTotalTicks,
                        Runtime.getRuntime().availableProcessors());
            }
            prevTotalTicks = total;
            prevProcTicks = proc;
            android.os.Debug.MemoryInfo info = new android.os.Debug.MemoryInfo();
            android.os.Debug.getMemoryInfo(info);
            String text = ProcStats.readout(cpu, info.getTotalPss() / 1024);
            ui.post(() -> readout.setText(text));
        });
    }

    private static String firstLine(String path) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(path))) {
            return r.readLine();
        } catch (java.io.IOException | SecurityException e) {
            return null;
        }
    }

    private void openDeveloperOptions() {
        try {
            host.startSystemActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (RuntimeException ignored) {
        }
    }

    private void openBugReport() {
        try {
            host.startSystemActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                    "https://github.com/Bubbagum88/betta-quest/issues/new/choose")));
        } catch (RuntimeException ignored) {
        }
    }

    /** The readout's fuller view, with the pin switch (stock keeps it in internal settings). */
    private void showDetails() {
        StringBuilder text = new StringBuilder();
        text.append("Betta process: ").append(readout.getText().toString().replace("\n", ", ")).append('\n');
        text.append("Wi-Fi address: ").append(BarDebugInfo.wifiAddress()).append('\n');
        text.append("adb over Wi-Fi: ").append(BarDebugInfo.adbEndpoint()).append('\n');
        java.io.File poses = new java.io.File("/dev/q1track/poses");
        text.append("Controller poses: ").append(poses.exists()
                ? "tracking data present (" + poses.length() + " bytes)" : "no tracking data").append('\n');
        text.append(BarDebugInfo.frameTimes());
        boolean pinned = state.isPinned();
        io.github.bubbagum88.questshell.core.Dialogs.show(context, new android.app.AlertDialog.Builder(context)
                .setTitle("Debug").setMessage(text)
                .setNeutralButton(pinned ? "Unpin debug tab" : "Pin debug tab", (d, w) -> setPinned(!pinned))
                .setPositiveButton("Close", null));
    }

    private void setPinned(boolean pinned) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PINNED, pinned).apply();
        boolean was = state.isShown();
        state.setPinned(pinned);
        if (!was && state.isShown()) slideIn();
    }

    private View button(BarGlyph.Kind kind, int ink, String label, View.OnClickListener click) {
        FrameLayout b = new FrameLayout(context);
        b.setBackgroundResource(io.github.bubbagum88.questshell.core.R.drawable.vr_circle_highlight);
        b.setContentDescription(label);
        b.addView(new BarGlyph(context, kind, ink),
                new FrameLayout.LayoutParams(px(GLYPH_DP), px(GLYPH_DP), Gravity.CENTER));
        b.setOnClickListener(click);
        VrDepth.set(b, VrDepth.DEFAULT_DEPTH);
        VrTooltips.attach(b, label, PanelInput.MAIN_LAYER, "left", cmd -> host.sendCommand(cmd));
        return b;
    }

    private static FrameLayout.LayoutParams cellAt(int size, int gravity) {
        return new FrameLayout.LayoutParams(size, size, gravity);
    }

    /** The bar's colour with a darker layer over it; rounded on the left only. */
    private android.graphics.drawable.Drawable background(int barColor) {
        float r = 20 * dp;   // panel radius, design system 2 (spec 60 section 2)
        float[] left = {r, r, 0, 0, 0, 0, r, r};
        GradientDrawable base = new GradientDrawable();
        base.setColor(barColor);
        base.setCornerRadii(left);
        GradientDrawable shade = new GradientDrawable();
        shade.setColor(0x26000000);   // side-area shade over the panel colour
        shade.setCornerRadii(left);
        return new LayerDrawable(new android.graphics.drawable.Drawable[] {base, shade});
    }

    private int px(int dps) { return Math.round(dps * dp); }

    /** Hover routing for the bar: sees every hover event before the bar's own views do. */
    static final class HoverFrame extends FrameLayout {
        private BarDebugTab tab;
        private View profile;
        private boolean overProfile, overTab;

        HoverFrame(Context context) { super(context); }

        void bind(BarDebugTab tab, View profile) { this.tab = tab; this.profile = profile; }

        @Override
        public boolean onInterceptHoverEvent(MotionEvent ev) {
            if (tab != null) {
                int x = (int) ev.getX(), y = (int) ev.getY();
                boolean leaving = ev.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT;
                boolean onProfile = !leaving && profile != null && inside(profile, x, y);
                boolean onTab = !leaving && tab.contains(x, y);
                if (onProfile != overProfile) { overProfile = onProfile; tab.profileHover(onProfile); }
                if (onTab != overTab) { overTab = onTab; tab.tabHover(onTab); }
            }
            return super.onInterceptHoverEvent(ev);
        }

        /** A descendant's bounds in this frame's coordinates. */
        private boolean inside(View v, int x, int y) {
            Rect r = new Rect(0, 0, v.getWidth(), v.getHeight());
            offsetDescendantRectToMyCoords(v, r);
            return r.contains(x, y);
        }
    }
}
