package io.github.bubbagum88.questshell.core;

/**
 * Runs a call that may throw and hands back what it threw instead (r730: a
 * SecurityException from a hidden-API binder call crashed Betta Home's main
 * thread). Pure Java, so it can be unit tested, unlike
 * ForegroundApp, which references hidden-API classes that are compileOnly and
 * absent from the unit-test classpath.
 */
final class SafeCall {
    /** A call that may throw. */
    interface Call { void run() throws Exception; }

    private SafeCall() {}

    /**
     * Runs {@code call} and returns what it threw (a RemoteException, the
     * SecurityException an app uid gets for a signature-level permission, or
     * anything else the hidden API throws), or null when it worked. Never throws.
     */
    static Throwable tryCall(Call call) {
        try {
            call.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }
}
