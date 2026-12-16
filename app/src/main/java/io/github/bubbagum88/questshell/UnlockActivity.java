package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * A see-through screen that shows Android's credential check and reports back
 * (spec 57). The action waits in {@link #pending} and runs only on success.
 */
public final class UnlockActivity extends Activity {
    static final String EXTRA_TITLE = "title";
    private static final int REQUEST = 52;
    static volatile Runnable pending;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;   // recreated: the result is still on its way
        KeyguardManager km = getSystemService(KeyguardManager.class);
        Intent check = km == null ? null
                : km.createConfirmDeviceCredentialIntent(getIntent().getStringExtra(EXTRA_TITLE), null);
        if (check == null) {
            pending = null;
            finish();
            return;
        }
        startActivityForResult(check, REQUEST);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        Runnable run = pending;
        pending = null;
        if (request == REQUEST && result == RESULT_OK && run != null) {
            new Handler(Looper.getMainLooper()).post(run);
        }
        finish();
    }
}
