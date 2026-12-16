package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.os.Bundle;

import io.github.bubbagum88.betta.home.HomeRenderer;
import io.github.bubbagum88.betta.home.PanelContent;
import io.github.bubbagum88.questshell.core.ShellScreen;

/**
 * Betta Home (VrShell rewrite, step 2): Betta's screen on a panel in Betta's
 * own OpenXR room, instead of in VrShell's. An ordinary VR activity, so
 * Meta's home is untouched: Exit or the Oculus button goes back to it.
 * Experimental.
 */
public class HomeActivity extends Activity {
    private HomeRenderer renderer;
    private volatile HomeContent home;
    private HomeScreens screens;

    /** The default layout is stock Betta's: Library, dock and screens on separate panels. */
    private static boolean split(android.content.Context ui) {
        return io.github.bubbagum88.questshell.core.Layouts.DEFAULT_ID.equals(
                io.github.bubbagum88.questshell.core.Layouts.current(ui).id());
    }

    private void router(java.util.function.Consumer<String> router) {
        ShellLinks.setRouter(router);   // the shell launch broadcast lands here
    }

    private HomeContent homeContent(android.content.Context ui, Activity activity, PanelContent betta) {
        HomeContent content = new HomeContent(ui, activity, betta);
        home = content;
        if (getIntent().getBooleanExtra(ControllerTestContent.EXTRA, false)) content.showTest(true);
        return content;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        renderer = new HomeRenderer(this, (ui, activity) -> {
            if (split(ui)) {
                // Stock Betta's arrangement: the Library here, the dock and the
                // other screens on panels of their own (HomeScreens).
                router(screens.router());
                return homeContent(ui, activity, screens.library(ui));
            }
            // ui as the launcher too: its startActivity opens apps in
            // windows inside Home when it can (see LaunchContext).
            ShellScreen screen = new ShellScreen(ui, ui, Features.create());
            java.util.function.Consumer<String> router = BettaPanels.router(ui, ui);
            screen.setRouter(router);
            ShellLinks.setRouter(router);   // the shell launch broadcast lands here
            // Every surface is on this one screen: the dock gear's settings link selects Settings here.
            screen.setOpensInPlace(true);
            // Reset view: there is no VrShell here to send the command to, so Home recenters itself.
            screen.setCommandSender(commands -> {
                for (String command : commands) {
                    if ("resetShellCenter".equals(command) && renderer != null) renderer.recenter();
                }
            });
            PanelContent betta = new PanelContent() {
                @Override public android.view.View view() { return screen.view(); }
                @Override public void onShow() { screen.onShow(); }
                @Override public void onHide() { screen.onHide(); }
                @Override public void destroy() { screen.destroy(); }
            };
            HomeContent content = new HomeContent(ui, activity, betta);
            home = content;
            if (getIntent().getBooleanExtra(ControllerTestContent.EXTRA, false)) content.showTest(true);
            return content;
        });
        screens = new HomeScreens(this, this, renderer);
        if (split(this)) {
            // Stock's arrangement (decomp-vs-lineage section 3): the Library is an
            // 800 x 500 panel named on its control bar, the dock its own bar below.
            renderer.setMainSize(800, 500);
            renderer.setMainTitle("Library");
            renderer.setDock((ui, activity) -> screens.dock(ui));
        }
        // No OpenXR runtime (or no panel): open Betta's flat screen, so
        // Home as the HOME app never leaves the headset without a launcher.
        renderer.setOnSetupFailed(() -> startActivity(
                new android.content.Intent(this, MainActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)));
        renderer.start();
    }

    /** Started again with the controller test extra: switch the panel to it, no rebuild. */
    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        boolean test = intent.getBooleanExtra(ControllerTestContent.EXTRA, false);
        android.util.Log.i("ControllerTest", "onNewIntent, controller_test=" + test
                + ", panel ready=" + (home != null));
        if (test && home != null) home.showTest(true);
        // Not ready yet: the extra stays in getIntent() and the panel reads it when it is made.
    }

    /** Another app came in front: stop the app windows drawing until Home is back. */
    @Override
    protected void onPause() {
        super.onPause();
        if (renderer != null) renderer.setWindowsPaused(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (renderer != null) renderer.setWindowsPaused(false);
    }

    /**
     * Home is the HOME app: BACK must not finish it, or the system falls
     * through to the next home (Trebuchet on Lineage) and Home's OpenXR
     * session is torn down. The pointer's own Back (the panel) is separate.
     */
    @Override
    public void onBackPressed() { }

    @Override
    protected void onDestroy() {
        ShellLinks.setRouter(null);
        if (renderer != null) renderer.stopAndJoin();
        super.onDestroy();
    }
}
