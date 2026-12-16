package io.github.bubbagum88.questshell.service.ime;

import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;

import io.github.bubbagum88.questshell.core.services.Keyboard;

/**
 * Betta's system input method (stream 5, spec 30; docs/SERVICE-IME.md). Like
 * stock's, it draws nothing: when a field asks for input it hands a
 * {@link Keyboard.Request} to the registered keyboard sinks, and types what
 * they {@link Keyboard#submit}. Log tag {@code BettaIme}.
 */
public final class BettaInputMethod extends InputMethodService {
    static final String TAG = "BettaIme";
    /** Apps that draw their own keyboard over the game declare this (stock rule). */
    static final String FEATURE_OVERLAY_KEYBOARD = "oculus.software.overlay_keyboard";

    private int cookie;
    private Keyboard.Request current;

    private final Keyboard.Input input = (action, text) -> {
        InputConnection ic = getCurrentInputConnection();
        Keyboard.Request r = current;
        if (ic == null || r == null) {
            Log.w(TAG, "submit " + action + " " + text + ": no field");
            return false;
        }
        ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
        boolean selection = et != null && et.selectionStart != et.selectionEnd;
        ImeRules.Op[] steps = ImeRules.steps(action, text, r.actionType, selection, overlayKeyboardApp(r.packageName));
        if (steps == null) {
            Log.w(TAG, "unknown command " + text);
            return false;
        }
        for (ImeRules.Op op : steps) {
            switch (op) {
                case COMMIT: ic.commitText(text, 1); break;
                case COMPOSE: ic.setComposingText(text, 1); break;
                case DELETE_SELECTION: ic.commitText("", 1); break;
                case DELETE_BEFORE: ic.deleteSurroundingText(1, 0); break;
                case DELETE_KEY:
                    ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
                    ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL));
                    break;
                case NEWLINE: ic.commitText("\n", 1); break;
                case HIDE: requestHideSelf(0); break;
                case EDITOR_ACTION:
                    ic.performEditorAction(Keyboard.NEXT.equals(text)
                            ? ImeRules.IME_ACTION_NEXT : ImeRules.editorAction(r.actionType));
                    break;
            }
        }
        return true;
    };

    @Override public View onCreateInputView() {
        // Nothing drawn in Android's window: the keyboard is a panel in Home.
        View v = new View(this);
        v.setMinimumHeight(0);
        return v;
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        current = new Keyboard.Request(++cookie, ImeRules.inputType(info.inputType),
                ImeRules.actionType(info.inputType, info.imeOptions),
                ImeRules.typeAheadDisabled(info.inputType), info.packageName);
        Keyboard.setInput(input);
        Log.i(TAG, "open " + current + (Keyboard.hasSink() ? "" : " (no keyboard panel registered)"));
        for (Keyboard.Sink s : Keyboard.sinks()) s.open(current);
    }

    @Override public void onFinishInputView(boolean finishingInput) {
        super.onFinishInputView(finishingInput);
        Keyboard.Request r = current;
        current = null;
        Keyboard.setInput(null);
        if (r == null) return;
        Log.i(TAG, "close Cookie " + r.cookie);
        for (Keyboard.Sink s : Keyboard.sinks()) s.close(r.cookie);
    }

    /** Stock's rule: the app declares the overlay-keyboard feature. */
    private boolean overlayKeyboardApp(String pkg) {
        if (pkg == null) return false;
        try {
            android.content.pm.FeatureInfo[] features = getPackageManager()
                    .getPackageInfo(pkg, PackageManager.GET_CONFIGURATIONS).reqFeatures;
            if (features == null) return false;
            for (android.content.pm.FeatureInfo f : features)
                if (FEATURE_OVERLAY_KEYBOARD.equals(f.name)) return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
        return false;
    }
}
