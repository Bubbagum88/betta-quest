package io.github.bubbagum88.questshell;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import io.github.bubbagum88.questshell.core.MetaShell;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellDestination;
import io.github.bubbagum88.questshell.core.ShellNav;
import io.github.bubbagum88.questshell.core.SystemDialog;

/**
 * The Android executor side of routing: turns a {@link ShellNav} call (made by
 * {@link io.github.bubbagum88.questshell.core.ShellDispatcher} from a routing
 * decision) into something that happens on the headset. The routing decision
 * itself is pure and lives in {@code core}; this is the thin Android glue that
 * a host wires up with its own contexts:
 *
 * <pre>
 *   new ShellDispatcher(new ShellNavHost(ui, launcher, panelTargets)).dispatch(link);
 * </pre>
 *
 * <p>Two contexts, as elsewhere in Betta ({@link ShellScreen}): {@code ui} is
 * where a view or dialog would live, {@code launcher} starts activities so
 * apps open on the headset's main display, not inside a panel's private one.
 *
 * <p>Opening a Betta screen is flavour-specific — in the SystemUX flavour each
 * screen is its own VrShell panel service, in a plain app they are features on
 * one screen — so the host supplies a {@link PanelTargets} that names the
 * panel for a screen (or returns null when this host shows it another way).
 */
public final class ShellNavHost implements ShellNav {
    private static final String TAG = "Betta/ShellNav";

    /**
     * Resolves a Betta screen to the panel service that shows it, for this
     * host's flavour. Returns null when the host has no panel for the screen
     * (then the route falls back to Meta's shell).
     */
    public interface PanelTargets {
        /** Fully-qualified panel service class name for this screen, or null. */
        String panelService(ShellDestination destination);
    }

    private final Context ui;
    private final Context launcher;
    private final PanelTargets panels;

    /**
     * @param panels may be null — then no screen is opened as a panel and
     *               every {@link #openScreen} falls back to {@link #handToMeta}.
     */
    public ShellNavHost(Context ui, Context launcher, PanelTargets panels) {
        this.ui = ui;
        this.launcher = launcher;
        this.panels = panels;
    }

    @Override
    public void openScreen(ShellDestination destination, Route route) {
        String cls = panels != null ? panels.panelService(destination) : null;
        if (cls == null) {
            // This host doesn't show this screen as a panel; let Meta take it.
            handToMeta(route);
            return;
        }
        // Ask VrShell to open our own panel service — the LAUNCH broadcast
        // VrShell accepts by hand (spec 17/44): PKG/CLS as the data URI, to
        // ShellControlBroadcastReceiver. Our package provides the panel, so
        // the package is ours (com.oculus.systemux in the SystemUX flavour).
        Intent launch = new Intent(PanelActivity.VRSHELL_LAUNCH)
                .setComponent(new ComponentName(PanelActivity.VRSHELL, PanelActivity.VRSHELL_RECEIVER))
                .setData(Uri.parse(launcher.getPackageName() + "/" + cls));
        Log.i(TAG, "open " + destination + " -> " + launch.getData());
        try {
            launcher.sendBroadcast(launch);
        } catch (RuntimeException e) {
            Log.w(TAG, "couldn't ask VrShell to open " + destination, e);
        }
    }

    @Override
    public void showDialog(SystemDialog dialog) {
        // Betta has no dialog host of its own yet; record the request rather
        // than drop it silently. A Betta dialog layer replaces this.
        Log.i(TAG, "dialog requested, no Betta dialog host yet: " + dialog);
    }

    @Override
    public void launchApp(Route route) {
        if (route == null) return;
        String pkg = route.destination();
        String activity = route.path();
        Intent intent;
        if (activity != null && !activity.isEmpty()) {
            // A fully-named launch (e.g. vrdesktop://PKG/.Activity).
            String cls = activity.startsWith(".") ? pkg + activity : activity;
            intent = new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(pkg, cls));
        } else {
            // Just a package: open its default launch activity.
            intent = launcher.getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent == null) {
                Log.w(TAG, "no launch intent for " + pkg);
                return;
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            launcher.startActivity(intent);
        } catch (RuntimeException e) {
            Log.w(TAG, "couldn't launch " + pkg, e);
        }
    }

    @Override
    public void handToMeta(Route route) {
        if (route == null) return;
        if (!MetaShell.open(ui, route.raw())) {
            Log.i(TAG, "nowhere to hand this route: " + route.raw());
        }
    }
}
