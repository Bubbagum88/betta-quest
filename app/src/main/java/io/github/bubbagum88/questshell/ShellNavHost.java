package io.github.bubbagum88.questshell;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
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
 * itself is pure and lives in {@code core}; this is the thin Android glue.
 *
 * <p>Two contexts, as elsewhere in Betta: {@code ui} is where a view or
 * dialog would live, {@code launcher} starts activities.
 *
 * <p>On Lineage there is no VrShell to open a panel for a Betta screen, so a
 * host that shows screens itself (Betta Home) intercepts {@link #openScreen}
 * before it gets here; anything that reaches this class goes to Meta's shell
 * if one is installed.
 */
public final class ShellNavHost implements ShellNav {
    private static final String TAG = "Betta/ShellNav";

    private final Context ui;
    private final Context launcher;

    public ShellNavHost(Context ui, Context launcher) {
        this.ui = ui;
        this.launcher = launcher;
    }

    /** A router for {@code ShellScreen.setRouter}: {@code ui} shows, {@code launcher} starts. */
    public static java.util.function.Consumer<String> router(Context ui, Context launcher) {
        return new io.github.bubbagum88.questshell.core.ShellDispatcher(new ShellNavHost(ui, launcher))::dispatch;
    }

    @Override
    public void openScreen(ShellDestination destination, Route route) {
        handToMeta(route);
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
