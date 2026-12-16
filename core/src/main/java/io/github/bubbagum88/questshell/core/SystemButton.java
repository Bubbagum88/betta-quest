package io.github.bubbagum88.questshell.core;

/**
 * The runtime's system-button request (quest1-DECOMP spec 35): a command
 * word ({@code start_shell}, {@code start_aui}, {@code confirmQuit}) and an
 * input word ({@code controllers} or {@code hands}). Spec 35 does not say
 * which intent field carries each word (read from the runtime, not from the
 * shell), so {@link #parse} takes every string the broadcast carried and finds
 * the words in any of them. The routes are Betta's choice, not Meta's.
 *
 * <p>Pure logic, no Android, unit-tested ({@code SystemButtonTest}).
 */
public final class SystemButton {
    public enum Command { START_SHELL, START_AUI, CONFIRM_QUIT, NONE }
    public enum Input { CONTROLLERS, HANDS, UNKNOWN }

    public final Command command;
    public final Input input;

    private SystemButton(Command command, Input input) {
        this.command = command;
        this.input = input;
    }

    /** Finds the command and input words among the given strings (nulls skipped). */
    public static SystemButton parse(String... values) {
        Command cmd = Command.NONE;
        Input in = Input.UNKNOWN;
        if (values != null) {
            for (String v : values) {
                if (v == null) continue;
                String s = v.trim();
                if (s.equals("start_shell") && cmd == Command.NONE) cmd = Command.START_SHELL;
                else if (s.equals("start_aui") && cmd != Command.CONFIRM_QUIT) cmd = Command.START_AUI;
                else if (s.equals("confirmQuit")) cmd = Command.CONFIRM_QUIT;
                else if (s.equals("controllers")) in = Input.CONTROLLERS;
                else if (s.equals("hands")) in = Input.HANDS;
            }
        }
        return new SystemButton(cmd, in);
    }

    /**
     * The link Betta routes for this request, or null for none. Home for
     * {@code start_shell}; the quick menu for {@code start_aui} and
     * {@code confirmQuit} (inferred: spec 35 names the quick menu only as
     * "Anytime UI"; the quit confirmation has no Betta screen yet).
     */
    public String link() {
        switch (command) {
            case START_SHELL: return "systemux://home";
            case START_AUI:
            case CONFIRM_QUIT: return "systemux://quick_settings";
            default: return null;
        }
    }

    @Override public String toString() { return command + "/" + input; }
}
