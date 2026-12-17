package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.os.Bundle;

import io.github.bubbagum88.betta.home.HomeRenderer;
import io.github.bubbagum88.betta.home.PanelContent;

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
        // Stock's arrangement only (decomp shell port map S01/S08/S10): the Library on the
        // main panel, the universal bar its own panel in front of the user, every other
        // screen on a panel of its own (HomeScreens). The old one-panel launcher (every
        // feature stacked on one screen, as the Classic/Navigator layouts drew it) is gone
        // from Home; those layouts stay for the flat app only.
        renderer = new HomeRenderer(this, (ui, activity) -> {
            router(screens.router());
            return homeContent(ui, activity, screens.library(ui));
        });
        screens = new HomeScreens(this, this, renderer);
        renderer.setMainSize(800, 500);   // stock's Library #main (spec 17 capture)
        renderer.setMainTitle("Library");
        renderer.setDock((ui, activity) -> screens.dock(ui));
        // With Android's developer options on, the bar shows stock's debug tab at its left
        // end (spec 60): widen the bar panel by the tab's room on both sides so the bar
        // itself stays centred. Panel pixels are the bar layout's dp (density 1 there).
        if (BarDebugTab.enabled(this)) renderer.setDockExtraWidth(2 * BarDebugTab.ROOM_DP);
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
