package io.github.bubbagum88.questshell.service.ime;

import io.github.bubbagum88.questshell.core.services.Keyboard;

/**
 * Stock's input-method rules (spec 30), pure: what a field is called in the
 * keyboard's terms, and what each submitted key does. Android's EditorInfo
 * and InputType values are copied as numbers so this runs on a plain JVM.
 */
final class ImeRules {
    // android.text.InputType
    static final int TYPE_MASK_CLASS = 0x0f, TYPE_MASK_VARIATION = 0xff0;
    static final int TYPE_CLASS_TEXT = 1, TYPE_CLASS_NUMBER = 2, TYPE_CLASS_PHONE = 3;
    static final int TYPE_TEXT_VARIATION_EMAIL_ADDRESS = 0x20, TYPE_TEXT_VARIATION_PASSWORD = 0x80,
            TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 0x90, TYPE_TEXT_VARIATION_WEB_PASSWORD = 0xe0,
            TYPE_NUMBER_VARIATION_PASSWORD = 0x10;
    static final int TYPE_TEXT_FLAG_MULTI_LINE = 0x20000, TYPE_TEXT_FLAG_NO_SUGGESTIONS = 0x80000;
    // android.view.inputmethod.EditorInfo
    static final int IME_MASK_ACTION = 0xff;
    static final int IME_ACTION_UNSPECIFIED = 0, IME_ACTION_NONE = 1, IME_ACTION_GO = 2,
            IME_ACTION_SEARCH = 3, IME_ACTION_SEND = 4, IME_ACTION_NEXT = 5, IME_ACTION_DONE = 6;

    private ImeRules() {}

    /** Stock's InputType names (spec 30): both password variations are PASSWORD. */
    static String inputType(int type) {
        int cls = type & TYPE_MASK_CLASS, var = type & TYPE_MASK_VARIATION;
        if (cls == TYPE_CLASS_NUMBER)
            return var == TYPE_NUMBER_VARIATION_PASSWORD ? "PASSWORD" : "NUMBER_DEFAULT";
        if (cls == TYPE_CLASS_PHONE) return "PHONE_DEFAULT";
        if (cls == TYPE_CLASS_TEXT) {
            if (var == TYPE_TEXT_VARIATION_PASSWORD || var == TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || var == TYPE_TEXT_VARIATION_WEB_PASSWORD) return "PASSWORD";
            if (var == TYPE_TEXT_VARIATION_EMAIL_ADDRESS) return "EMAIL_DEFAULT";
        }
        return "TEXT_DEFAULT";
    }

    /** Stock's ActionType: the field's action, default DONE; multi-line text NEWLINE. */
    static String actionType(int type, int imeOptions) {
        boolean multiLine = (type & TYPE_MASK_CLASS) == TYPE_CLASS_TEXT && (type & TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        if (multiLine) return "NEWLINE";
        switch (imeOptions & IME_MASK_ACTION) {
            case IME_ACTION_GO: return "GO";
            case IME_ACTION_SEARCH: return "SEARCH";
            case IME_ACTION_SEND: return "SEND";
            case IME_ACTION_NEXT: return "NEXT";
            default: return "DONE";
        }
    }

    static boolean typeAheadDisabled(int type) {
        return (type & TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0 || "PASSWORD".equals(inputType(type));
    }

    static int editorAction(String actionType) {
        switch (actionType) {
            case "GO": return IME_ACTION_GO;
            case "SEARCH": return IME_ACTION_SEARCH;
            case "SEND": return IME_ACTION_SEND;
            case "NEXT": return IME_ACTION_NEXT;
            default: return IME_ACTION_DONE;
        }
    }

    /** One step to do on the connected field. */
    enum Op { COMMIT, COMPOSE, DELETE_SELECTION, DELETE_BEFORE, DELETE_KEY, NEWLINE, HIDE, EDITOR_ACTION }

    /** What a submitted key does, in order, or null for an unknown command. */
    static Op[] steps(Keyboard.Action action, String text, String actionType, boolean hasSelection,
                      boolean overlayKeyboardApp) {
        switch (action) {
            case TEXT: return new Op[] {Op.COMMIT};
            case COMPOSE: return new Op[] {Op.COMPOSE};
            default: break;
        }
        if (Keyboard.BACKSPACE.equals(text)) {
            if (hasSelection) return new Op[] {Op.DELETE_SELECTION};
            return new Op[] {overlayKeyboardApp ? Op.DELETE_BEFORE : Op.DELETE_KEY};
        }
        if (Keyboard.NEXT.equals(text)) return new Op[] {Op.EDITOR_ACTION};
        if (Keyboard.ACTION_KEY.equals(text)) {
            switch (actionType) {
                case "NEWLINE": return new Op[] {Op.NEWLINE};
                case "NEXT": return new Op[] {};   // stock: no default action for "next" here
                default: return new Op[] {Op.HIDE, Op.EDITOR_ACTION};
            }
        }
        return null;
    }
}
