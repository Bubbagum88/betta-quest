package io.github.bubbagum88.questshell;

import android.content.Context;

import java.util.function.Consumer;

/**
 * Left only for HomeActivity's one-panel branch, which PR 199 removes; delete
 * this file with it. Betta has no VrShell panel services on Lineage, so the
 * router is plain {@link ShellNavHost}.
 */
final class BettaPanels {
    private BettaPanels() {}

    static Consumer<String> router(Context ui, Context launcher) {
        return ShellNavHost.router(ui, launcher);
    }
}
