package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppCommandsTest {
    @Test
    public void buildsTheLines() {
        assertEquals("app stop org.example.game", AppCommands.stop("org.example.game"));
        assertEquals("app clear org.example.game", AppCommands.clear("org.example.game"));
        assertEquals("app uninstall org.example.game", AppCommands.uninstall("org.example.game"));
        assertEquals("perm grant org.example.game android.permission.CAMERA",
                AppCommands.permission("org.example.game", "android.permission.CAMERA", true));
        assertEquals("perm revoke org.example.game android.permission.RECORD_AUDIO",
                AppCommands.permission("org.example.game", "android.permission.RECORD_AUDIO", false));
    }

    @Test
    public void refusesTheSystemsAndBettasOwnPackages() {
        for (String pkg : new String[] {"android", "com.android.settings", "com.android.systemui",
                "org.lineageos.updater", "com.oculus.vrshell", "io.github.bubbagum88.betta"}) {
            assertNotNull(pkg, AppCommands.check(pkg));
            assertTrue(pkg, AppCommands.isProtected(pkg));
        }
        assertNull(AppCommands.check("com.example.app"));
        assertNull(AppCommands.check("org.khronos.hello_xr"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesAnythingThatIsNotAPlainPackage() {
        AppCommands.stop("org.example.game; reboot");
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesAPermissionNotOnTheList() {
        AppCommands.permission("org.example.game", "android.permission.WRITE_SECURE_SETTINGS", true);
    }

    @Test
    public void packageNamesNeedADot() {
        assertNotNull(AppCommands.check("single"));
        assertNotNull(AppCommands.check(""));
        assertNotNull(AppCommands.check(null));
        assertFalse(AppCommands.permissionAllowed("android.permission.CAMERA ; x"));
    }
}
