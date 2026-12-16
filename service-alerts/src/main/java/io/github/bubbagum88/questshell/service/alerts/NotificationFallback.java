package io.github.bubbagum88.questshell.service.alerts;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import io.github.bubbagum88.questshell.core.services.Alerts;

/**
 * Shows an alert as a high-importance Android notification when no UI sink is
 * registered, so Betta's toast slot (feature-notifications) carries it until
 * the dialog UI draws alerts itself. Swiping it away counts as a dismiss.
 */
final class NotificationFallback implements AlertArbiter.Screen {
    static final String CHANNEL = "betta_system_alerts";
    static final int ID = 0xA1E7;
    static final String ACTION_DISMISSED = "io.github.bubbagum88.betta.action.ALERT_DISMISSED";

    private final Context context;
    private final NotificationManager nm;

    NotificationFallback(Context context) {
        this.context = context;
        nm = context.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL,
                context.getString(R.string.alerts_channel), NotificationManager.IMPORTANCE_HIGH);
        nm.createNotificationChannel(ch);
    }

    @Override public void show(Alerts.Alert alert) {
        Intent dismissed = new Intent(ACTION_DISMISSED).setPackage(context.getPackageName());
        PendingIntent onDelete = PendingIntent.getBroadcast(context, 0, dismissed,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(context.getString(R.string.alerts_title))
                .setContentText(context.getString(text(alert)))
                .setCategory(Notification.CATEGORY_ERROR)
                .setOngoing(!alert.dismissable)
                .setDeleteIntent(onDelete);
        if (alert.autoCloseMs > 0) b.setTimeoutAfter(alert.autoCloseMs);
        nm.notify(ID, b.build());
    }

    @Override public void hide(Alerts.Alert alert) {
        nm.cancel(ID);
    }

    static int text(Alerts.Alert alert) {
        switch (alert.kind) {
            case CONTROLLER_OVERHEAT:
                return AlertRules.controllerBattery(alert.detail)
                        ? R.string.alert_controller_battery : R.string.alert_controller;
            case FAN_MALFUNCTION: return R.string.alert_fan;
            case EXTERNAL_TEMPERATURE: return R.string.alert_external;
            case BATTERY_TEMPERATURE: return R.string.alert_battery;
            default: return R.string.alert_soc;
        }
    }
}
