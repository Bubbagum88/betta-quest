package io.github.bubbagum88.questshell.core.services;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The contract between Betta's input method (service-ime, stream 5; spec 30)
 * and whatever draws the keyboard (Home's keyboard panel). Shaped like stock's
 * keyboard: the input method draws nothing; it asks a sink to open a keyboard
 * for a field, and the keyboard types back through {@link #submit}, with
 * stock's three actions. Plain Java.
 */
public final class Keyboard {
    /** Stock's submitInput actions. */
    public enum Action {
        /** Commit the text. */
        TEXT,
        /** Set the text as the composing (underlined) text. */
        COMPOSE,
        /** The text is a key name: BACKSPACE, ACTION_KEY or NEXT. */
        COMMAND
    }

    /** Stock's command names. */
    public static final String BACKSPACE = "BACKSPACE", ACTION_KEY = "ACTION_KEY", NEXT = "NEXT";

    /** A field asking for the keyboard, with stock's environment names and values. */
    public static final class Request {
        public final int cookie;
        /** TEXT_DEFAULT, EMAIL_DEFAULT, PASSWORD, NUMBER_DEFAULT or PHONE_DEFAULT. */
        public final String inputType;
        /** GO, SEARCH, SEND, NEXT, DONE or NEWLINE. */
        public final String actionType;
        public final boolean typeAheadDisabled;
        public final String packageName;

        public Request(int cookie, String inputType, String actionType, boolean typeAheadDisabled,
                       String packageName) {
            this.cookie = cookie;
            this.inputType = inputType;
            this.actionType = actionType;
            this.typeAheadDisabled = typeAheadDisabled;
            this.packageName = packageName;
        }

        @Override public String toString() {
            return "Cookie " + cookie + " InputType " + inputType + " ActionType " + actionType
                    + " KeyboardTypeAheadDisabled " + typeAheadDisabled + " app " + packageName;
        }
    }

    /** Draws the keyboard. Called on the main thread. */
    public interface Sink {
        void open(Request request);
        void close(int cookie);
    }

    /** The input method's side: types what the keyboard sends. */
    public interface Input {
        /** False when no field is connected or the command is unknown. */
        boolean submit(Action action, String text);
    }

    private static final CopyOnWriteArrayList<Sink> SINKS = new CopyOnWriteArrayList<>();
    private static volatile Input input;

    private Keyboard() {}

    public static void addSink(Sink s) { SINKS.addIfAbsent(s); }
    public static void removeSink(Sink s) { SINKS.remove(s); }
    public static Iterable<Sink> sinks() { return SINKS; }
    public static boolean hasSink() { return !SINKS.isEmpty(); }

    /** Set by the input method while it is bound to a field (null otherwise). */
    public static void setInput(Input i) { input = i; }

    /** The keyboard types: stock's {@code submitInput(action, text)}. */
    public static boolean submit(Action action, String text) {
        Input i = input;
        return i != null && i.submit(action, text);
    }
}
