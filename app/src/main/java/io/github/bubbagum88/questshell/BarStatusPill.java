package io.github.bubbagum88.questshell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.BarGlyph;
import io.github.bubbagum88.questshell.core.BarStatus;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The bar's status pill: Wi-Fi, battery and clock in one row, as stock's
 * status area shows them (quest1-DECOMP spec 60 section 7), drawn with
 * Betta's own glyphs. What each shows is decided by the tested
 * {@link BarStatus}; this class only reads the system broadcasts.
 *
 * <p>Clock: the short time without AM/PM, redone every minute tick and on
 * time or zone changes. Battery: 11 steps, red at or under 10 %, amber at or
 * under 20 %, redone at most every 1500 ms. Wi-Fi: the 3-level scale, a slash
 * when off, not connected or without validated internet.
 */
final class BarStatusPill {
    /** Stock's status buttons are 108 x 40 dp. */
    static final int WIDTH_DP = 108, HEIGHT_DP = 40;
    private static final int GLYPH_DP = 20;
    private static final int WARNING = 0xFFD97706;

    private final Context context;
    private final float dp;
    private final LinearLayout view;
    private final BarGlyph wifi, battery;
    private final TextView clock;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final int ink, inkSecondary, danger;
    private boolean registered;
    private long lastBatteryMs;
    private Runnable batteryLater;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            String a = intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(a)) {
                batteryChanged(intent);
            } else if (Intent.ACTION_TIME_TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
                updateClock();
            } else {
                updateWifi();
            }
        }
    };

    BarStatusPill(Context context) {
        this.context = context;
        this.dp = context.getResources().getDisplayMetrics().density;
        ink = context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_text);
        inkSecondary = context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary);
        danger = context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_btn_danger);

        view = new LinearLayout(context);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER);
        view.setLayoutParams(new LinearLayout.LayoutParams(px(WIDTH_DP), px(HEIGHT_DP)));
        wifi = new BarGlyph(context, BarGlyph.Kind.WIFI, ink);
        battery = new BarGlyph(context, BarGlyph.Kind.BATTERY, ink);
        clock = new TextView(context);
        clock.setTextColor(ink);
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13);
        clock.setSingleLine();
        view.addView(wifi, new LinearLayout.LayoutParams(px(GLYPH_DP), px(GLYPH_DP)));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(px(GLYPH_DP), px(GLYPH_DP));
        bp.leftMargin = px(2);
        view.addView(battery, bp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.leftMargin = px(6);
        view.addView(clock, cp);
        view.setContentDescription("Status");
    }

    View view() { return view; }

    /** Start listening and draw the current values. */
    void resume() {
        if (!registered) {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            f.addAction(WifiManager.RSSI_CHANGED_ACTION);
            f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            f.addAction(Intent.ACTION_BATTERY_CHANGED);
            context.registerReceiver(receiver, f);
            registered = true;
        }
        // the battery broadcast is sticky: read it once now rather than wait for a change
        Intent b = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) applyBattery(b);
        updateClock();
        updateWifi();
    }

    void stop() {
        if (registered) {
            context.unregisterReceiver(receiver);
            registered = false;
        }
        if (batteryLater != null) {
            ui.removeCallbacks(batteryLater);
            batteryLater = null;
        }
    }

    private void updateClock() {
        // the locale's short time, then the AM/PM marker taken out
        String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(),
                DateFormat.is24HourFormat(context) ? "Hm" : "hm");
        Date now = new Date();
        String shortTime = new SimpleDateFormat(pattern, Locale.getDefault()).format(now);
        String meridiem = new SimpleDateFormat("a", Locale.getDefault()).format(now);
        clock.setText(BarStatus.clock(shortTime, meridiem));
    }

    private void updateWifi() {
        WifiManager wm = (WifiManager) context.getApplicationContext()
                .getSystemService(Context.WIFI_SERVICE);
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        boolean on = wm != null && wm.isWifiEnabled();
        boolean connected = false, validated = false;
        int level = 0;
        if (on && cm != null) {
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                connected = true;
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                WifiInfo info = wm.getConnectionInfo();
                if (info != null) {
                    level = WifiManager.calculateSignalLevel(info.getRssi(), BarStatus.WIFI_LEVELS);
                }
            }
        }
        BarStatus.Wifi state = BarStatus.wifi(on, connected, validated, level);
        wifi.setWifi(state);
        wifi.setColor(state == BarStatus.Wifi.OFF ? inkSecondary : ink);
    }

    /** Battery changes are drawn at most every {@link BarStatus#BATTERY_UPDATE_MS}. */
    private void batteryChanged(final Intent intent) {
        long wait = lastBatteryMs + BarStatus.BATTERY_UPDATE_MS - android.os.SystemClock.uptimeMillis();
        if (batteryLater != null) {
            ui.removeCallbacks(batteryLater);
            batteryLater = null;
        }
        if (wait <= 0) {
            applyBattery(intent);
        } else {
            batteryLater = () -> { batteryLater = null; applyBattery(intent); };
            ui.postDelayed(batteryLater, wait);
        }
    }

    private void applyBattery(Intent intent) {
        lastBatteryMs = android.os.SystemClock.uptimeMillis();
        float f = BarStatus.fraction(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        battery.setBattery(BarStatus.batteryStep(f) / 10f, charging);
        switch (BarStatus.batteryTint(f)) {
            case CRITICAL: battery.setColor(danger); break;
            case LOW: battery.setColor(WARNING); break;
            default: battery.setColor(ink); break;
        }
    }

    private int px(int dip) { return Math.round(dip * dp); }
}
