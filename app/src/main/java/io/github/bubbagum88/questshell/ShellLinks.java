package io.github.bubbagum88.questshell;

import android.os.Handler;
import android.os.Looper;

import java.util.function.Consumer;

/**
 * Where a link that arrives from outside Home (the shell launch broadcast,
 * {@link ShellLaunchReceiver}) is handed to Home's router. Home sets the
 * router while it runs; with no Home running a link has nowhere to go and is
 * dropped (the receiver says so in the log).
 */
final class ShellLinks {
    private static volatile Consumer<String> router;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ShellLinks() { }

    static void setRouter(Consumer<String> r) { router = r; }

    /** Runs the link on the main thread. Returns false when Home has no router yet. */
    static boolean open(String link) {
        Consumer<String> r = router;
        if (r == null) return false;
        MAIN.post(() -> r.accept(link));
        return true;
    }
}
