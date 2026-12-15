package io.github.bubbagum88.betta.systemhooks;

import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Lets a Betta-signed APK install over Meta's system com.oculus.systemux,
 * whose signing cert differs. Scoped to that one package.
 *
 * <p>On Android 10, replacing an existing package (a system app included) with
 * one signed by a different cert is refused in
 * {@code com.android.server.pm.PackageManagerServiceUtils.verifySignatures},
 * which throws {@code PackageManagerException} with
 * {@code INSTALL_FAILED_UPDATE_INCOMPATIBLE}. This check runs both at
 * {@code adb install -r} time and when system_server re-scans the updated
 * system app at every boot, so the hook must survive the boot re-scan, not only
 * the first install — that is the thing the headset test has to prove.
 *
 * <p>The hook watches that method (and, as a fallback, the integer
 * {@code compareSignatures}) and only acts when an argument identifies
 * com.oculus.systemux: then it swallows the signature-mismatch result. Every
 * other package keeps the stock check. Everything is logged.
 */
final class InstallSignatureBypassHook {

    // PackageManager.SIGNATURE_MATCH
    private static final int SIGNATURE_MATCH = 0;

    private InstallSignatureBypassHook() {}

    static void install(ClassLoader cl) {
        hookVerifySignatures(cl);
        // compareSignatures(Signature[], Signature[]) is the other place a
        // signature mismatch is decided, but it carries no package name, so it
        // can't be scoped to com.oculus.systemux without risking a blanket
        // match. verifySignatures is the decisive gate for a system-app update,
        // so only it is hooked; if a headset test shows the update is refused
        // before verifySignatures runs, scope compareSignatures by the live
        // systemux cert vs the incoming cert here.
    }

    private static void hookVerifySignatures(ClassLoader cl) {
        Class<?> utils = XposedHelpers.findClassIfExists(
                "com.android.server.pm.PackageManagerServiceUtils", cl);
        if (utils == null) {
            BettaSystemHooks.log("InstallBypass: PackageManagerServiceUtils not found");
            return;
        }
        XposedBridge.hookAllMethods(utils, "verifySignatures", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (!param.hasThrowable()) {
                        return;                        // install allowed; nothing to do
                    }
                    if (!argsMentionTarget(param.args)) {
                        return;                        // not our package; keep the failure
                    }
                    BettaSystemHooks.log("InstallBypass: allowing signature change for "
                            + BettaSystemHooks.TARGET + " (verifySignatures "
                            + "threw " + param.getThrowable().getClass().getSimpleName() + ")");
                    param.setThrowable(null);
                    // verifySignatures returns boolean on some builds (whether
                    // to clear app data). false = keep data.
                    if (isBooleanReturn(param)) {
                        param.setResult(Boolean.FALSE);
                    }
                } catch (Throwable t) {
                    BettaSystemHooks.log("InstallBypass.verifySignatures handler failed", t);
                }
            }
        });
        BettaSystemHooks.log("InstallBypass: hooked PackageManagerServiceUtils.verifySignatures");
    }

    private static boolean argsMentionTarget(Object[] args) {
        if (args == null) {
            return false;
        }
        for (Object a : args) {
            if (a == null) {
                continue;
            }
            if (a instanceof String && BettaSystemHooks.TARGET.equals(a)) {
                return true;
            }
            String name = readName(a);
            if (BettaSystemHooks.TARGET.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Reads a package name off a PackageSetting / parsed-package-like object. */
    private static String readName(Object o) {
        for (String field : new String[]{"name", "packageName", "mName", "mPackageName"}) {
            try {
                Field f = findField(o.getClass(), field);
                if (f != null) {
                    f.setAccessible(true);
                    Object v = f.get(o);
                    if (v instanceof String) {
                        return (String) v;
                    }
                }
            } catch (Throwable ignore) {
                // try the next candidate
            }
        }
        return null;
    }

    private static Field findField(Class<?> c, String name) {
        while (c != null && c != Object.class) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static boolean isBooleanReturn(XC_MethodHook.MethodHookParam param) {
        try {
            Class<?> ret = ((java.lang.reflect.Method) param.method).getReturnType();
            return ret == boolean.class || ret == Boolean.class;
        } catch (Throwable t) {
            return false;
        }
    }
}
