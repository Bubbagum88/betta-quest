package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.os.Bundle;

import io.github.bubbagum88.betta.home.HomeRenderer;
import io.github.bubbagum88.betta.home.PanelContent;

/**
 * Betta Home: the shell on Lineage. Betta's own OpenXR room with the stock
 * shell's panels (Library, bar, screens; HomeScreens), in Android's HOME slot.
 */
public class HomeActivity extends Activity {
    private HomeRenderer renderer;
    private volatile HomeContent home;
    private HomeScreens screens;

    private HomeContent homeContent(android.content.Context ui, Activity activity, PanelContent betta) {
        HomeContent content = new HomeContent(ui, activity, betta);
        home = content;
        if (getIntent().getBooleanExtra(ControllerTestContent.EXTRA, false)) content.showTest(true);
        return content;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // The stock shell's arrangement (decomp-vs-lineage section 3): the Library is an
        // 800 x 500 panel named on its control bar, the bar (dock) its own panel below it,
        // and every other screen on a panel of its own (HomeScreens). This is the only
        // arrangement: the old one-panel launcher (every feature on one ShellScreen) is gone.
        renderer = new HomeRenderer(this, (ui, activity) -> {
            ShellLinks.setRouter(screens.router());   // the shell launch broadcast lands here
            return homeContent(ui, activity, screens.library(ui));
        });
        screens = new HomeScreens(this, this, renderer);
        renderer.setMainSize(800, 500);
        renderer.setMainTitle("Library");
        renderer.setDock((ui, activity) -> screens.dock(ui));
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
