package de.robv.android.xposed;

import java.lang.reflect.Member;
import java.util.Set;

/**
 * Compile-only stub of the Xposed bridge. The real class is provided by the
 * LSPosed framework at runtime; these stubs exist only so Betta's hooks
 * compile without an external Xposed-API repository. Nothing here is packaged.
 */
public final class XposedBridge {
    private XposedBridge() {}

    public static final class CopyOnWriteSortedSet<E> {}

    public static void log(String text) {}
    public static void log(Throwable t) {}

    public static XC_MethodHook.Unhook hookMethod(Member method, XC_MethodHook callback) { return null; }

    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> clazz, String methodName, XC_MethodHook callback) { return null; }
}
