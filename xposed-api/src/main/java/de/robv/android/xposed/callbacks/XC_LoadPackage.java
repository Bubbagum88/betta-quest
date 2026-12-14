package de.robv.android.xposed.callbacks;

/** Compile-only stub (see XposedBridge). */
public final class XC_LoadPackage {
    private XC_LoadPackage() {}

    public static final class LoadPackageParam {
        public String packageName;
        public String processName;
        public ClassLoader classLoader;
    }
}
