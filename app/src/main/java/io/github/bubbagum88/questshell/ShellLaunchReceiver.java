package io.github.bubbagum88.questshell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import io.github.bubbagum88.questshell.core.LaunchTarget;

/**
 * The shell launch broadcast ({@code com.oculus.vrshell.intent.action.LAUNCH}
 * and {@code OVERLAY}; quest1-DECOMP specs 29 and 46). Stock VrShell is the
 * receiver; on a build without it, apps and system parts that send it reach
 * Betta instead, and the target goes to the same router Home's own links use.
 *
 * <p>Target: the intent's data, else extra {@code intent_data}, else extra
 * {@code uri}. It is a {@code systemux://} route, a package, or
 * {@code package/class}. The 2D desktop target
 * ({@code com.oculus.vrshell.desktop}) is dropped, as spec 29 drops it for an
 * untrusted caller. The manifest restricts senders to holders of
 * INTERNAL_SYSTEM_WINDOW (system, platform-signed, root).
 * Not done: trust handshake extras, {@code intent_cmd}, upgrading a launch to
 * an overlay (spec 29 "Where a launch opens").
 */
public class ShellLaunchReceiver extends BroadcastReceiver {
    private static final String TAG = "BettaShellLaunch";

    @Override
    public void onReceive(Context context, Intent intent) {
        String link = linkFor(context, intent);
        if (link == null) {
            Log.i(TAG, "ignored " + intent.getAction() + " (no usable target)");
            return;
        }
        boolean sent = ShellLinks.open(link);
        Log.i(TAG, intent.getAction() + " -> " + link + (sent ? "" : " (Home is not running: dropped)"));
    }

    /** The link to route for a launch broadcast, or null. */
    static String linkFor(Context context, Intent intent) {
        if (intent == null) return null;
        Uri data = intent.getData();
        String link = LaunchTarget.link(LaunchTarget.pick(data == null ? null : data.toString(),
                intent.getStringExtra("intent_data"), intent.getStringExtra("uri")));
        if (link == null || !link.startsWith(LaunchTarget.PACKAGE)) return link;
        Intent launch = context.getPackageManager()
                .getLaunchIntentForPackage(link.substring(LaunchTarget.PACKAGE.length()));
        if (launch == null || launch.getComponent() == null) return null;
        return "vrdesktop://" + launch.getComponent().flattenToString();
    }
}
