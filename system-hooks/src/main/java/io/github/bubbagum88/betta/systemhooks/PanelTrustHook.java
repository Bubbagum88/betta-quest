package io.github.bubbagum88.betta.systemhooks;

import android.content.pm.PackageInfo;
import android.content.pm.Signature;

import java.lang.reflect.Member;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Makes PackageManager report a Meta-trusted signing cert for
 * com.oculus.systemux, so VrShell's first-party panel check accepts Betta's
 * panels.
 *
 * <p>How VrShell checks (quest1-DECOMP, com.oculus.vrshell securityutil):
 * {@code PanelAppConnection.verifyFirstPartyUID} -> {@code SigCertVerifier}
 * calls {@code PackageManager.getPackageInfo(pkg, GET_SIGNATURES)}, takes
 * {@code signatures[0]}, fingerprints it and checks membership in a hardcoded
 * trusted set. It does NOT re-verify the APK was signed by that key — it trusts
 * whatever signature PackageManager reports. PackageManager runs in
 * system_server, which we are in, so we rewrite only what it reports for one
 * package.
 *
 * <p>The replacement cert is a real Meta first-party cert read at runtime from
 * a donor package that already ships on the headset (preferring
 * com.oculus.vrshell, whose own cert is in VrShell's trusted set). No private
 * key is used or needed: the check only fingerprints the public cert.
 */
final class PanelTrustHook {

    private static final int GET_SIGNATURES = 0x40;              // PackageManager.GET_SIGNATURES
    private static final int GET_SIGNING_CERTIFICATES = 0x8000000;

    private static final String[] DONORS = {
            "com.oculus.vrshell",
            "com.oculus.shellenv",
            "com.oculus.ocms",
            "com.oculus.systemdriver",
    };

    private static volatile Signature sDonor;          // cached trusted cert
    private static final ThreadLocal<Boolean> IN_DONOR_READ = new ThreadLocal<>();

    private PanelTrustHook() {}

    static void install(ClassLoader cl) {
        Class<?> pms = XposedHelpers.findClassIfExists(
                "com.android.server.pm.PackageManagerService", cl);
        if (pms == null) {
            BettaSystemHooks.log("PanelTrustHook: PackageManagerService not found");
            return;
        }
        // getPackageInfo(String packageName, int flags, int userId) on API 29.
        XposedBridge.hookAllMethods(pms, "getPackageInfo", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    rewrite(param);
                } catch (Throwable t) {
                    BettaSystemHooks.log("PanelTrustHook.rewrite failed", t);
                }
            }
        });
        BettaSystemHooks.log("PanelTrustHook: hooked PackageManagerService.getPackageInfo");
    }

    private static void rewrite(XC_MethodHook.MethodHookParam param) {
        if (Boolean.TRUE.equals(IN_DONOR_READ.get())) {
            return;                                    // don't touch our donor read
        }
        Object[] args = param.args;
        if (args == null || args.length < 2 || !(args[0] instanceof String)) {
            return;
        }
        if (!BettaSystemHooks.TARGET.equals(args[0])) {
            return;
        }
        int flags = (args[1] instanceof Integer) ? (Integer) args[1] : 0;
        if ((flags & (GET_SIGNATURES | GET_SIGNING_CERTIFICATES)) == 0) {
            return;                                    // caller didn't ask for signatures
        }
        Object result = param.getResult();
        if (!(result instanceof PackageInfo)) {
            return;
        }
        PackageInfo pi = (PackageInfo) result;
        Signature donor = donorFor(param.thisObject, args);
        if (donor == null) {
            BettaSystemHooks.log("PanelTrustHook: no donor cert available; left untouched");
            return;
        }
        if (pi.signatures != null && pi.signatures.length > 0
                && donor.equals(pi.signatures[0])) {
            return;                                    // already trusted (nothing to do)
        }
        pi.signatures = new Signature[]{ donor };
        // Best effort: keep signingInfo consistent if the caller used the newer flag.
        try {
            Object signingInfo = XposedHelpers.getObjectField(pi, "signingInfo");
            if (signingInfo != null) {
                XposedHelpers.setObjectField(pi, "signingInfo", null);
            }
        } catch (Throwable ignore) {
            // field may not exist on this build
        }
        BettaSystemHooks.log("PanelTrustHook: reported trusted cert for " + BettaSystemHooks.TARGET);
    }

    /** Reads (once) a trusted Meta cert from a donor package via the same PMS. */
    private static Signature donorFor(Object pmsInstance, Object[] originalArgs) {
        Signature cached = sDonor;
        if (cached != null) {
            return cached;
        }
        int userId = 0;
        if (originalArgs.length >= 3 && originalArgs[2] instanceof Integer) {
            userId = (Integer) originalArgs[2];
        }
        IN_DONOR_READ.set(Boolean.TRUE);
        try {
            for (String donorPkg : DONORS) {
                try {
                    Object di = XposedHelpers.callMethod(
                            pmsInstance, "getPackageInfo", donorPkg, GET_SIGNATURES, userId);
                    if (di instanceof PackageInfo) {
                        PackageInfo pi = (PackageInfo) di;
                        if (pi.signatures != null && pi.signatures.length == 1) {
                            sDonor = pi.signatures[0];
                            BettaSystemHooks.log("PanelTrustHook: donor cert from " + donorPkg);
                            return sDonor;
                        }
                    }
                } catch (Throwable ignore) {
                    // donor not installed on this headset; try the next
                }
            }
        } finally {
            IN_DONOR_READ.set(Boolean.FALSE);
        }
        return null;
    }
}
