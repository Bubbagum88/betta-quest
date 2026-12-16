package io.github.bubbagum88.questshell.service.applock;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Stock's app lock rules (spec 57: SystemUX's Library lock code and the
 * launch check's preference names, v50), pure.
 */
final class AppLockRules {
    // Stock's preference names (interop: VrShell and Settings read these).
    static final String LOCKED_APPS = "vrshell_launch_check_locked_apps";
    static final String ENABLED = "vrshell_launch_check_apps_lock_enabled";
    static final String LAUNCHING = "vrshell_launch_check_launch_locked_app";

    /** Owner name for the keys in the settings store. */
    static final String OWNER = "io.github.bubbagum88.betta";

    private AppLockRules() {}

    /** Stock's three keys: user scope, writable, empty list and switch off by default. */
    static String schema() {
        return "{\"add\":true,\"schemas\":[{\"packageName\":\"" + OWNER + "\",\"contents\":["
                + key(LOCKED_APPS, "string", "") + ","
                + key(ENABLED, "boolean", "false") + ","
                + key(LAUNCHING, "string", "")
                + "]}]}";
    }

    private static String key(String name, String type, String def) {
        return "{\"key\":\"" + name + "\",\"type\":\"" + type + "\",\"default\":\"" + def
                + "\",\"scope\":\"user\",\"hasWritePermission\":true}";
    }

    /** Stock's list format: packages joined by commas, no spaces. Blank parts are dropped. */
    static List<String> parse(String stored) {
        Set<String> out = new LinkedHashSet<>();
        if (stored != null) {
            for (String part : stored.split(",")) {
                String p = part.trim();
                if (!p.isEmpty()) out.add(p);
            }
        }
        return new ArrayList<>(out);
    }

    static String format(List<String> packages) {
        StringBuilder sb = new StringBuilder();
        for (String p : packages) {
            if (p == null || p.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(p.trim());
        }
        return sb.toString();
    }

    /** One app in or out; locking twice keeps one entry and the order. */
    static List<String> with(List<String> list, String pkg, boolean locked) {
        Set<String> set = new LinkedHashSet<>(list);
        if (locked) set.add(pkg); else set.remove(pkg);
        return new ArrayList<>(set);
    }

    /** The switch after a change: locking turns it on; unlocking leaves it as it was. */
    static boolean enabledAfter(boolean enabled, boolean locked) {
        return enabled || locked;
    }

    /** All three must hold, as in stock's check. */
    static boolean isLocked(List<String> list, boolean enabled, boolean deviceLockSet, String pkg) {
        return enabled && deviceLockSet && list.contains(pkg);
    }
}
