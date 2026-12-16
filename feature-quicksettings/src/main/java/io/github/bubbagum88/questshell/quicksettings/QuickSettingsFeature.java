package io.github.bubbagum88.questshell.quicksettings;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Helper;
import io.github.bubbagum88.questshell.core.Playspace;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Theme;
import io.github.bubbagum88.questshell.core.Themes;
import io.github.bubbagum88.questshell.core.services.QuickSettings;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Quick settings, rewritten from stock SystemUX 455910822's quick-settings
 * panel (layout, view, view model and button helper read 2026-12-16; specs
 * 03, 14, 59; checklist docs/PORT-OVERLAY-NOTIFICATIONS-QS.md). The stock
 * arrangement, top to bottom, in an 800 x 500 panel with 24 side padding:
 *
 * <ol>
 * <li>Header, 26 from the top, 40 tall: headset battery (24 icon, 4 gap, %),
 *     each connected controller (20 icon, 16 before it), the date centred
 *     (tap opens date and time), Settings on the right.</li>
 * <li>Large sliders, 26 below: volume (0-255) and brightness (0-99), 16 apart.</li>
 * <li>Tiles, 16 below, 132 tall: Wi-Fi and Guardian, 16 apart.</li>
 * <li>Toggles, 16 below: 112 x 40 pills, 16 apart, wrapping (six a row fit
 *     752). Stock order, then Betta's Lineage additions.</li>
 * </ol>
 *
 * State lives in the stream-5 backend ({@link QuickSettings}: mic, do not
 * disturb, hand tracking, volume) and, on Lineage, in Betta's root helper
 * (Wi-Fi, Bluetooth, wireless debugging, night display, brightness, Monado's
 * playspace). Dropped on purpose: Link and Air Link (PC/account), assistant,
 * bug report (Meta upload), face/eye tracking (no hardware), fitness overlay
 * (account), live captions (cloud), display-mode switch and passthrough tuner
 * (no Lineage backend yet), privacy side sheet (no permission feed yet).
 */
public final class QuickSettingsFeature implements ShellFeature {
    private Context context;
    private ShellHost host;
    private Theme theme;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean listening;

    private QsWidgets.GlyphView headsetBatteryIcon;
    private TextView headsetBattery, date;
    private QsWidgets.Slider volume, brightness;
    private QsWidgets.Tile wifi, guardian;
    private QsWidgets.Toggle mic, resetView, night, dnd, hands, bluetooth, adb;
    private final QsRules.NightShiftGate nightGate = new QsRules.NightShiftGate();
    private SimpleDateFormat dateFormat;

    /** Helper answers, read together off the main thread. */
    private static final String[] HELPER_READS = {
            "get wifi", "get bluetooth", "get adbwifi",
            "setting get secure night_display_activated",
            "setting get system screen_brightness",
            "get playspace",
    };

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(action)) showBattery(intent);
            else if (Intent.ACTION_DATE_CHANGED.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_LOCALE_CHANGED.equals(action)) {
                showDate();
            } else readHelper();
        }
    };

    private final Runnable serviceChanged = this::showService;

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.QUICK_SETTINGS; }
    @Override public String title() { return "Quick settings"; }
    @Override public boolean fillsSpace() { return false; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        context = parent.getContext();
        theme = Themes.current(context);
        Context c = context;
        int pad = QsWidgets.dp(c, 24), gap = QsWidgets.dp(c, 16), margin = QsWidgets.dp(c, 26);

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, 0, pad, pad);

        // 1. Header
        FrameLayout header = new FrameLayout(c);
        LinearLayout status = new LinearLayout(c);
        status.setGravity(Gravity.CENTER_VERTICAL);
        headsetBatteryIcon = new QsWidgets.GlyphView(c, QsWidgets.Glyph.BATTERY, theme.text);
        status.addView(headsetBatteryIcon, new LinearLayout.LayoutParams(QsWidgets.dp(c, 24), QsWidgets.dp(c, 24)));
        headsetBattery = QsWidgets.text(c, "", theme.text, 11, false);   // Body 2
        headsetBattery.setPadding(QsWidgets.dp(c, 4), 0, 0, 0);
        status.addView(headsetBattery);
        // Controller rows: stock hides a controller that isn't connected (and all of them
        // while hands are on). Lineage has no controller battery feed yet, so none show.
        header.addView(status, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START | Gravity.CENTER_VERTICAL));

        date = QsWidgets.text(c, "", theme.text, 14, false);              // Body 1
        LinearLayout dateButton = QsWidgets.headerButton(c, theme, null, date);
        dateButton.setOnClickListener(v -> open("systemux://settings/system/datetime"));
        header.addView(dateButton, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        TextView settingsLabel = QsWidgets.text(c, "Settings", theme.text, 14, false);
        LinearLayout settings = QsWidgets.headerButton(c, theme, QsWidgets.Glyph.SETTINGS, settingsLabel);
        settings.setOnClickListener(v -> open("systemux://settings"));
        header.addView(settings, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END | Gravity.CENTER_VERTICAL));

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, QsWidgets.dp(c, 40));
        headerLp.topMargin = margin;
        root.addView(header, headerLp);

        // 2. Sliders
        LinearLayout sliders = row(c);
        volume = new QsWidgets.Slider(c, theme, QsWidgets.Glyph.VOLUME, QsRules.VOLUME_MAX);
        volume.setContentDescription("Volume");
        volume.onChange(v -> { QuickSettings q = QuickSettings.Holder.get(); if (q != null) q.setVolume(v); });
        brightness = new QsWidgets.Slider(c, theme, QsWidgets.Glyph.BRIGHTNESS, QsRules.BRIGHTNESS_MAX);
        brightness.setContentDescription("Brightness");
        brightness.onRelease(() -> helper("setting put system screen_brightness "
                + QsRules.brightnessToAndroid(brightness.value())));
        brightness.setEnabled(false);   // until the helper answers
        sliders.addView(volume, weighted(c, 40, 0));
        sliders.addView(brightness, weighted(c, 40, gap));
        LinearLayout.LayoutParams slidersLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slidersLp.topMargin = margin;
        root.addView(sliders, slidersLp);

        // 3. Tiles
        LinearLayout tiles = row(c);
        wifi = new QsWidgets.Tile(c, theme, QsWidgets.Glyph.WIFI, "Wi-Fi");
        wifi.setOnClickListener(v -> open("systemux://settings/network/wifi"));
        guardian = new QsWidgets.Tile(c, theme, QsWidgets.Glyph.GUARDIAN, "Guardian");
        // Lineage never reports 3DoF; Home routes guardian links to Betta's play-area setup.
        guardian.setOnClickListener(v -> open(QsRules.guardianRoute(false)));
        tiles.addView(wifi, weighted(c, 132, 0));
        tiles.addView(guardian, weighted(c, 132, gap));
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tilesLp.topMargin = gap;
        root.addView(tiles, tilesLp);

        // 4. Toggles, stock order: mic, reset view, night shift, do not disturb, hands.
        List<View> toggles = new ArrayList<>();
        mic = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.MIC, true, "Microphone");
        mic.setOnClickListener(v -> {
            QuickSettings q = QuickSettings.Holder.get();
            if (q != null) q.setMicMuted(!q.micMuted());
        });
        toggles.add(mic);
        resetView = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.RESET_VIEW, false, "Reset view");
        resetView.setOnClickListener(v -> { if (host != null) host.resetView(); });
        toggles.add(resetView);
        night = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.NIGHT, false, "Night display");
        night.setOnClickListener(v -> {
            if (!nightGate.tap(SystemClock.uptimeMillis())) return;
            boolean next = !night.isOn();
            main.postDelayed(() -> {
                night.setOn(next);
                helper("setting put secure night_display_activated " + (next ? "1" : "0"));
            }, QsRules.NIGHT_SHIFT_DELAY_MS);
        });
        night.setEnabled(false);
        toggles.add(night);
        dnd = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.DND, false, "Do not disturb");
        dnd.setOnClickListener(v -> {
            QuickSettings q = QuickSettings.Holder.get();
            if (q != null) q.setDoNotDisturb(!q.doNotDisturb());
        });
        toggles.add(dnd);
        hands = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.HANDS, false, "Hand tracking");
        hands.setOnClickListener(v -> {
            QuickSettings q = QuickSettings.Holder.get();
            if (q != null) q.setHandTracking(!q.handTracking());
        });
        toggles.add(hands);
        // Betta's Lineage additions (not in stock): switched by the root helper.
        bluetooth = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.BLUETOOTH, false, "Bluetooth");
        bluetooth.setOnClickListener(v -> flipRadio(bluetooth, "bluetooth"));
        bluetooth.setEnabled(false);
        toggles.add(bluetooth);
        adb = new QsWidgets.Toggle(c, theme, QsWidgets.Glyph.DEBUG, false, "Wireless debugging");
        adb.setOnClickListener(v -> flipRadio(adb, "adbwifi"));
        adb.setEnabled(false);
        toggles.add(adb);

        LinearLayout.LayoutParams flowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flowLp.topMargin = gap;
        root.addView(flow(c, toggles), flowLp);

        showService();
        return root;
    }

    /** Stock's toggle flow: packed from the start, 16 apart both ways, wrapping. */
    private LinearLayout flow(Context c, List<View> items) {
        int perRow = 6;   // (752 + 16) / (112 + 16)
        int gap = QsWidgets.dp(c, 16);
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(c);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.topMargin = gap;
                column.addView(row, lp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(QsWidgets.dp(c, 112), QsWidgets.dp(c, 40));
            if (i % perRow != 0) lp.leftMargin = gap;
            row.addView(items.get(i), lp);
        }
        return column;
    }

    private static LinearLayout row(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private static LinearLayout.LayoutParams weighted(Context c, int heightDp, int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, QsWidgets.dp(c, heightDp), 1f);
        lp.leftMargin = leftMargin;
        return lp;
    }

    private void open(String link) {
        if (host != null) host.open(link);
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onShow() {
        if (listening || context == null) return;
        listening = true;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        filter.addAction("android.net.wifi.WIFI_STATE_CHANGED");
        filter.addAction("android.net.wifi.STATE_CHANGE");
        filter.addAction("android.bluetooth.adapter.action.STATE_CHANGED");
        Intent sticky = context.registerReceiver(changes, filter);
        if (sticky != null && Intent.ACTION_BATTERY_CHANGED.equals(sticky.getAction())) showBattery(sticky);
        QuickSettings q = QuickSettings.Holder.get();
        if (q != null) q.watch(serviceChanged);
        showDate();
        showService();
        readHelper();
    }

    @Override
    public void onHide() {
        if (!listening) return;
        listening = false;
        context.unregisterReceiver(changes);
        QuickSettings q = QuickSettings.Holder.get();
        if (q != null) q.unwatch(serviceChanged);
    }

    /** Mic, do not disturb, hands and volume from the backend; greyed when it isn't running. */
    private void showService() {
        if (mic == null) return;
        QuickSettings q = QuickSettings.Holder.get();
        boolean up = q != null;
        mic.setEnabled(up);
        dnd.setEnabled(up);
        hands.setEnabled(up);
        volume.setEnabled(up);
        if (!up) return;
        boolean muted = q.micMuted();
        mic.setOn(muted);
        mic.icon.set(muted ? QsWidgets.Glyph.MIC_OFF : QsWidgets.Glyph.MIC, theme.text);
        mic.setContentDescription(QsRules.micTooltip(muted));
        dnd.setOn(q.doNotDisturb());
        hands.setOn(q.handTracking());
        volume.setValue(q.volume());
    }

    private void showDate() {
        if (date == null) return;
        Locale locale = Locale.getDefault();
        if (dateFormat == null || !locale.equals(dateLocale)) {
            dateLocale = locale;
            dateFormat = new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, QsRules.DATE_SKELETON), locale);
        }
        date.setText(dateFormat.format(new Date()));
    }

    private Locale dateLocale;

    private void showBattery(Intent intent) {
        int percent = QsRules.batteryPercent(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
        if (percent < 0) {
            headsetBattery.setText("");
            return;
        }
        headsetBattery.setText(QsRules.percent(percent));
        headsetBatteryIcon.setLevel(percent / 100f);
        headsetBatteryIcon.setColor(QsRules.batteryColor(QsRules.batteryLevel(percent, true), theme.text));
    }

    /** Reads the helper-backed state in one helper start, off the main thread. */
    private void readHelper() {
        if (context == null) return;
        Context app = context.getApplicationContext();
        new Thread(() -> {
            String[] a = Helper.requestAll(app, HELPER_READS);
            boolean connected = wifiConnected();
            main.post(() -> showHelper(a, connected));
        }, "quicksettings-helper").start();
    }

    private void showHelper(String[] a, boolean wifiConnected) {
        if (wifi == null) return;
        boolean up = a != null;
        Boolean wifiOn = up && ok(a[0]) ? on(a[0]) : null;
        wifi.subtitle.setText(QsRules.wifiSubtitle(wifiOn, wifiConnected));
        bluetooth.setEnabled(up && ok(a[1]));
        bluetooth.setOn(up && on(a[1]));
        adb.setEnabled(up && ok(a[2]));
        adb.setOn(up && on(a[2]));
        night.setEnabled(up && ok(a[3]));
        night.setOn(up && ok(a[3]) && "1".equals(value(a[3])));
        if (up && ok(a[4])) {
            try {
                brightness.setValue(QsRules.brightnessFromAndroid(Integer.parseInt(value(a[4]))));
                brightness.setEnabled(true);
            } catch (NumberFormatException e) {
                brightness.setEnabled(false);
            }
        } else brightness.setEnabled(false);
        Playspace.Status play = up && a[5] != null && a[5].startsWith("ok ")
                ? Playspace.parse(a[5].substring(3).replace('|', '\n')) : null;
        guardian.subtitle.setText(QsRules.guardianLabel(play));
    }

    private void flipRadio(QsWidgets.Toggle t, String name) {
        boolean next = !t.isOn();
        t.setOn(next);
        Context app = context.getApplicationContext();
        new Thread(() -> {
            Helper.request(app, name + (next ? " on" : " off"));
            main.post(this::readHelper);
        }, "quicksettings-radio").start();
    }

    private void helper(String line) {
        Context app = context.getApplicationContext();
        new Thread(() -> Helper.request(app, line), "quicksettings-helper").start();
    }

    private static boolean ok(String answer) { return answer != null && answer.startsWith("ok"); }

    private static String value(String answer) { return answer.length() > 3 ? answer.substring(3).trim() : ""; }

    private static boolean on(String answer) {
        return answer != null && (answer.equals("ok on") || answer.startsWith("ok on "));
    }

    private boolean wifiConnected() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        for (Network network : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        }
        return false;
    }
}
