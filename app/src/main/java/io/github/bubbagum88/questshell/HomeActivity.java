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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        renderer = new HomeRenderer(this, (ui, activity) -> {
            // ui as the launcher too: its startActivity opens apps in
            // windows inside Home when it can (see LaunchContext).
            ShellScreen screen = new ShellScreen(ui, ui, Features.create());
            screen.setRouter(BettaPanels.router(ui, ui));
            return new PanelContent() {
                @Override public android.view.View view() { return screen.view(); }
                @Override public void onShow() { screen.onShow(); }
                @Override public void onHide() { screen.onHide(); }
                @Override public void destroy() { screen.destroy(); }
            };
        });
        renderer.start();
    }

    @Override
    protected void onDestroy() {
        if (renderer != null) renderer.stopAndJoin();
        super.onDestroy();
    }
}
