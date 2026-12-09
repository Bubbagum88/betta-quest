package io.github.bubbagum88.questshell.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.WindowManager;

/** Shows an AlertDialog from either an Activity or a Presentation on a VirtualDisplay. */
public final class Dialogs {
    private Dialogs() {}

    public static AlertDialog show(Context context, AlertDialog dialog) {
        if (!(context instanceof Activity) && dialog.getWindow() != null) {
            dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_PRIVATE_PRESENTATION);
        }
        dialog.show();
        return dialog;
    }

    public static AlertDialog show(Context context, AlertDialog.Builder builder) {
        return show(context, builder.create());
    }
}
