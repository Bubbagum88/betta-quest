package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.content.Intent;
import android.view.View;

/** What the shell window offers to features. */
public interface ShellHost {
    Context context();

    Pins pins();

    Recents recents();

    /** Hidden apps and the user's names for apps. */
    AppCustom custom();

    /** Opens the app, or shows why it couldn't. */
    void launch(AppEntry app);

    /**
     * Starts a system activity (app info, the uninstall prompt) on the shell's
     * own display, so a feature never calls {@code startActivity} from its own
     * view context. Shows why it couldn't instead of throwing.
     */
    void startSystemActivity(Intent intent);

    /** The shared long-press menu: pin, move, app info, uninstall. */
    void showAppMenu(View anchor, AppEntry app);

    default void showContextMenu(View anchor, ContextMenuHub.Menu menu) {}

    /** Asks every feature to redraw (after a pin change, say). */
    void refresh();

    /**
     * Opens a shell link ({@code systemux://...}): a Betta screen when Betta
     * has one, else Meta's (spec 29). Does nothing in a host with no router.
     */
    void open(String link);

    /**
     * A layout hands over how to bring a surface to the front (select its
     * page). Called once as the screen is built; a host that shows all the
     * surfaces on one screen uses it to open a link in place.
     */
    default void setSlotSelector(java.util.function.Consumer<Slot> selector) {}

    default void sendCommand(String... commands) {}

    default void resetView() {
        sendCommand("resetShellCenter");
    }
}
