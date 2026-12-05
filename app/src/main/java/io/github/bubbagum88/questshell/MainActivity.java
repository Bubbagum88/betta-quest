package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.os.Bundle;

import io.github.bubbagum88.questshell.core.ShellScreen;

/**
 * The shell window: Betta's screen ({@link ShellScreen}, the features from
 * {@link Features}) in an activity. On stock Quest firmware it opens as a 2D
 * panel.
 */
public class MainActivity extends Activity {
    private ShellScreen screen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screen = new ShellScreen(this, this, Features.create());
        screen.setRouter(BettaPanels.router(this, this));
        setContentView(screen.view());
    }

    @Override
    protected void onResume() {
        super.onResume();
        screen.onShow();
    }

    @Override
    protected void onPause() {
        screen.onHide();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        screen.destroy();
        super.onDestroy();
    }
}
