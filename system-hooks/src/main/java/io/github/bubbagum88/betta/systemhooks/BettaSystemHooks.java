package io.github.bubbagum88.betta.systemhooks;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Betta's system_server hooks (an LSPosed module, scope "system").
 *
 * <p>Goal: let Betta's build take the {@code com.oculus.systemux} slot without
 * the betta_system Magisk mount. On a rooted Quest 1 with Magisk + Zygisk +
 * LSPosed/Vector, Betta's systemux APK is installed over Meta's system SystemUX
 * with {@code adb install -r}. Two framework checks stand in the way, both in
 * system_server (64-bit, so reachable here; VrShell is 32-bit and is not):
 *
 * <ol>
 *   <li>{@link PanelTrustHook} — VrShell asks PackageManager for the panel
 *       package's signature and only talks to a Meta-trusted cert. The hook
 *       makes PackageManager report a trusted cert for com.oculus.systemux, so
 *       VrShell keeps Betta's panels (dock, dialogs, control bar). This is the
 *       job QuestEnhancer's SystemServerPanelTrust did; written fresh here.</li>
 *   <li>{@link InstallSignatureBypassHook} — installing an APK over a system
 *       app whose signing cert differs is refused. The hook lets that one
 *       update through, for com.oculus.systemux only.</li>
 * </ol>
 *
 * <p>Both are gated by the system property {@code persist.betta.systemux_slot}
 * ({@code 1} = on) so the module does nothing until Betta is deliberately put
 * in that slot, and both are scoped to com.oculus.systemux alone. Everything is
 * logged (one build, not one probe per rebuild).
 *
 * <p>This is experimental and lives on its own branch until a headset test
 * proves the route. The betta_system Magisk module's auto-rollback watcher is
 * kept as the fallback.
 */
public final class BettaSystemHooks implements IXposedHookLoadPackage {

    static final String TAG = "BettaSystemHooks";
    static final String TARGET = "com.oculus.systemux";
    static final String GATE_PROP = "persist.betta.systemux_slot";

    static void log(String msg) {
        XposedBridge.log(TAG + ": " + msg);
    }

    static void log(String msg, Throwable t) {
        XposedBridge.log(TAG + ": " + msg);
        XposedBridge.log(t);
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        // LSPosed loads the "android" package into system_server when the
        // module's scope includes System Framework. Only act there.
        if (!"android".equals(lpparam.packageName)) {
            return;
        }
        if (!gateOn()) {
            log("gate " + GATE_PROP + " not set to 1; hooks idle");
            return;
        }
        log("system_server: installing hooks for " + TARGET);
        try {
            PanelTrustHook.install(lpparam.classLoader);
        } catch (Throwable t) {
            log("PanelTrustHook failed", t);
        }
        try {
            InstallSignatureBypassHook.install(lpparam.classLoader);
        } catch (Throwable t) {
            log("InstallSignatureBypassHook failed", t);
        }
    }

    /** Reads the gate property through SystemProperties, without a hard dep. */
    private static boolean gateOn() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object v = sp.getMethod("get", String.class, String.class)
                    .invoke(null, GATE_PROP, "0");
            return "1".equals(v);
        } catch (Throwable t) {
            log("could not read " + GATE_PROP + "; treating as off", t);
            return false;
        }
    }
}
