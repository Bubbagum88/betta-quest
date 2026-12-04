package io.github.bubbagum88.questshell.notifications;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Betta's own notification listener (spec 13, our changes: Betta reads
 * notifications itself rather than through VrShell). Android calls it on the
 * main thread; it hands everything to {@link NotificationHub}.
 */
public final class BettaNotificationListener extends NotificationListenerService {
    @Override
    public void onListenerConnected() {
        NotificationHub.connected(this);
    }

    @Override
    public void onListenerDisconnected() {
        NotificationHub.disconnected(this);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        NotificationHub.posted(this, sbn, rankingMap);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn, RankingMap rankingMap) {
        NotificationHub.removed(sbn.getKey());
    }

    @Override
    public void onInterruptionFilterChanged(int interruptionFilter) {
        NotificationHub.changed();
    }
}
