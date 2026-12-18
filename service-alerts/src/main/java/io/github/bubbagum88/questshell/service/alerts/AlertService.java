package io.github.bubbagum88.questshell.service.alerts;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import io.github.bubbagum88.questshell.core.services.Alerts;

/**
 * Betta's system alerts service (stream 5; behaviour of stock's VR alert
 * service, docs/SERVICE-ALERTS.md). Runs in Betta's process from
 * {@link #start}: listens for the four stock alert broadcasts and for
 * Android's own thermal status, decides with {@link AlertRules} and
 * {@link AlertArbiter}, and hands the alert to the registered
 * {@link Alerts.Sink}s, or to {@link NotificationFallback} when there is none.
 *
 * Log tag {@code BettaAlerts}; every decision is logged with its reason.
 */
public final class AlertService {
    static final String TAG = "BettaAlerts";
    /** Root or system only (as Betta's launch receiver): logs the whole state. */
    public static final String ACTION_DUMP = "io.github.bubbagum88.betta.action.ALERTS_DUMP";
    /** Senders of the stock broadcasts must hold this (system and root do). */
    static final String SENDER_PERMISSION = "android.permission.INTERNAL_SYSTEM_WINDOW";

    /** Stock's resource values were not read (docs); these are our defaults. */
    static final AlertRules.Config CONFIG = new AlertRules.Config(true, true);

    private static AlertService instance;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final NotificationFallback fallback;
    private final AlertArbiter arbiter;
    private final FanDebounce fan = new FanDebounce();
    private boolean fanFaulty;
    private int thermalStatus = -1;
    private String lastDecision = "none yet";

    /** Starts the service once per process; later calls do nothing. Main thread. */
    public static synchronized void start(Context context) {
        if (instance != null) return;
        instance = new AlertService(context.getApplicationContext());
        instance.begin();
    }

    /**
     * A fan reading from whatever watches the fan (stream 8's daemon, later):
     * debounced as stock's fan monitor, and on a change handled exactly as
     * stock's fan_malfunction broadcast would be.
     */
    public static void fanReading(boolean faulty) {
        AlertService s = instance;
        if (s == null) return;
        FanDebounce.Report r = s.fan.update(faulty);
        if (r == null) return;
        Log.w(TAG, "fan status: " + (r.malfunctioning ? "malfunction" : "normal") + " warnings:" + r.warnCount);
        Intent i = new Intent(AlertRules.ACTION_FAN_MALFUNCTION)
                .putExtra(AlertRules.EXTRA_MALFUNCTIONING, r.malfunctioning)
                .putExtra(AlertRules.EXTRA_WARN_COUNT, r.warnCount);
        s.main.post(() -> s.handle(i));
    }

    private AlertService(Context context) {
        this.context = context;
        this.fallback = new NotificationFallback(context);
        this.arbiter = new AlertArbiter(new AlertArbiter.Screen() {
            @Override public void show(Alerts.Alert a) { onShow(a); }
            @Override public void hide(Alerts.Alert a) { onHide(a); }
        });
    }

    private void begin() {
        Alerts.setControl(alert -> main.post(() -> {
            boolean cleared = arbiter.clear(alert);
            Log.i(TAG, "dismissed " + alert + (cleared ? ", level back to none" : ", not current"));
        }));

        IntentFilter stock = new IntentFilter();
        stock.addAction(AlertRules.ACTION_BATTERY_OVERHEAT);
        stock.addAction(AlertRules.ACTION_EXTERNAL_TEMP);
        stock.addAction(AlertRules.ACTION_FAN_MALFUNCTION);
        stock.addAction(AlertRules.ACTION_CONTROLLER_THERMAL);
        stock.addAction(ACTION_DUMP);
        Intent sticky = context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { handle(i); }
        }, stock, SENDER_PERMISSION, main);
        // A sticky fan broadcast already out tells the fan state at start.
        if (sticky != null && AlertRules.ACTION_FAN_MALFUNCTION.equals(sticky.getAction()))
            fanFaulty = sticky.getBooleanExtra(AlertRules.EXTRA_MALFUNCTIONING, false);

        // The fallback notification's swipe-away: our own package only.
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                Alerts.Alert shown = arbiter.shown();
                if (shown != null && shown.dismissable) Alerts.dismiss(shown);
            }
        }, new IntentFilter(NotificationFallback.ACTION_DISMISSED), null, main);

        // Android's own thermal status: on Lineage nothing sends stock's
        // broadcasts, so a status change is fed in as stock's external
        // temperature broadcast (the one that carries thermal_status).
        PowerManager pm = context.getSystemService(PowerManager.class);
        if (pm != null) {
            thermalStatus = pm.getCurrentThermalStatus();
            pm.addThermalStatusListener(context.getMainExecutor(), this::thermal);
        }
        Log.i(TAG, "started: " + state());
    }

    private void thermal(int status) {
        if (status == thermalStatus) return;
        Log.i(TAG, "thermal status " + thermalStatus + " -> " + status);
        thermalStatus = status;
        handle(new Intent(AlertRules.ACTION_EXTERNAL_TEMP).putExtra(AlertRules.EXTRA_THERMAL_STATUS, status));
    }

    private void handle(Intent i) {
        String action = i.getAction();
        if (ACTION_DUMP.equals(action)) {
            Log.i(TAG, "dump: " + state());
            return;
        }
        if (AlertRules.ACTION_FAN_MALFUNCTION.equals(action))
            fanFaulty = i.getBooleanExtra(AlertRules.EXTRA_MALFUNCTIONING, false);
        AlertRules.Event e = new AlertRules.Event(action,
                i.getIntExtra(AlertRules.EXTRA_THERMAL_STATUS, 0),
                i.getStringExtra(AlertRules.EXTRA_EVENT),
                i.getBooleanExtra(AlertRules.EXTRA_MALFUNCTIONING, false),
                i.getLongExtra(AlertRules.EXTRA_WARN_COUNT, 1L),
                fanFaulty);
        AlertRules.Decision d = AlertRules.decide(e, CONFIG);
        lastDecision = action + " -> " + d;
        Log.i(TAG, lastDecision);
        if (d.kind == null) return;
        if (d.levelOnly) {
            boolean moved = arbiter.moveTo(d.kind);
            Log.i(TAG, moved ? "level " + d.kind + ", nothing shown (as stock)" : "level held by " + arbiter.level());
            return;
        }
        if (d.closeSystemDialogs) context.sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
        Alerts.Alert alert = AlertRules.alertFor(d);
        if (!arbiter.raise(alert)) {
            Log.i(TAG, "not shown: " + arbiter.level() + " is as or more severe");
            return;
        }
        if (alert.autoCloseMs > 0) main.postDelayed(() -> {
            if (arbiter.clear(alert)) Log.i(TAG, "closed " + alert + " after " + alert.autoCloseMs + " ms");
        }, alert.autoCloseMs);
        if (alert.kind.critical())
            Log.w(TAG, "critical " + alert + ": stock shuts down after " + AlertRules.CRITICAL_SHUTDOWN_MS
                    + " ms; Betta leaves the shutdown to Android's thermal service (docs/SERVICE-ALERTS.md)");
    }

    private void onShow(Alerts.Alert a) {
        Log.i(TAG, "show " + a + " on " + (Alerts.hasSink() ? "UI sinks" : "notification fallback"));
        if (!Alerts.hasSink()) { fallback.show(a); return; }
        for (Alerts.Sink s : Alerts.sinks()) s.show(a);
    }

    private void onHide(Alerts.Alert a) {
        Log.i(TAG, "hide " + a);
        fallback.hide(a);
        for (Alerts.Sink s : Alerts.sinks()) s.hide(a);
    }

    private String state() {
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        String batt = battery == null ? "?" : (battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10f) + " C";
        return "level=" + arbiter.level() + " shown=" + arbiter.shown()
                + " thermalStatus=" + thermalStatus + " battery=" + batt
                + " fanFaulty=" + fanFaulty + " fanWarnings=" + fan.failures()
                + " sinks=" + (Alerts.hasSink() ? "ui" : "fallback")
                + " config(fanCheck=" + CONFIG.checkFanMalfunction + ", warnSevere=" + CONFIG.showOverheatWarning + ")"
                + " last=" + lastDecision;
    }
}
