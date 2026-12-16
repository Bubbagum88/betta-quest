package io.github.bubbagum88.questshell.core.services;

/**
 * The contract for Betta's settings store (service-settingsstore, stream 5),
 * the stand-in for stock's preferences service: typed keys that a package
 * declares in a schema, read and written by name. Values travel as their
 * text form ("true", "42", "1.5"), as stock stores them.
 *
 * Plain Java; a UI module reads {@link #get()} and never depends on the
 * service module. Null until the service has started.
 */
public interface Preferences {
    /** Outcome of a call, in stock's terms. */
    enum Result {
        OK,
        /** No schema declares the key. */
        UNDEFINED,
        /** The caller may not write it. */
        DENIED,
        /** The call's type is not the key's type. */
        WRONG_TYPE,
        /** The value can't be read as the key's type. */
        BAD_VALUE
    }

    /** Stock's types, in stock's order. */
    enum Type { INTEGER, DOUBLE, STRING, LONG, BOOLEAN, FLOAT }

    /** Called with the keys that changed. */
    interface Listener {
        void onChanged(String[] keys);
    }

    /** The user stock calls "current" (Betta: the foreground user). */
    int CURRENT_USER = -2;

    /** Text value of {@code key} for {@code user}, or null when undefined or of another type. */
    String read(String key, Type type, int user);

    Result write(String callerPackage, String key, Type type, String value, int user);

    /** Back to the key's default (the owner, or any package when the key is writable). */
    Result reset(String callerPackage, String key, int user);

    /**
     * Declares keys from a schema list in stock's JSON format
     * ({@code {"schemas":[{"packageName":..,"contents":[{"key","type","default",..}]}]}}).
     * Returns how many keys were taken; a key another package owns is left alone.
     */
    int declare(String schemaListJson);

    /** The key's type, or null when undefined. */
    Type typeOf(String key);

    void listen(Listener listener, String... keys);

    void unlisten(Listener listener);

    /** Where the running store is published. */
    final class Holder {
        private static volatile Preferences instance;

        private Holder() {}

        public static void set(Preferences p) { instance = p; }

        public static Preferences get() { return instance; }
    }
}
