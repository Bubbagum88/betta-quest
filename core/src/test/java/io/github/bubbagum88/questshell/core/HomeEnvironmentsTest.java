package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import org.junit.Test;

import io.github.bubbagum88.questshell.core.HomeEnvironments.Candidate;
import io.github.bubbagum88.questshell.core.HomeEnvironments.Kind;

public class HomeEnvironmentsTest {
    @Test
    public void readsThePackageOutOfStoredValues() {
        assertEquals("a.b", HomeEnvironments.packageOf("apk://a.b/assets/scene.zip"));
        assertEquals("passthrough", HomeEnvironments.packageOf("system:///passthrough/"));
        assertNull(HomeEnvironments.packageOf("default"));
        assertNull(HomeEnvironments.packageOf(""));
        assertNull(HomeEnvironments.packageOf(null));
        assertNull(HomeEnvironments.packageOf("apk://bad name/x"));
    }

    @Test
    public void selectedWinsThenDefault() {
        String sel = "apk://x.one/assets/scene.zip", def = "apk://x.two/assets/scene.zip";
        assertEquals("x.one", HomeEnvironments.activePackage(sel, def));
        assertEquals("x.two", HomeEnvironments.activePackage("default", def));
        assertEquals("x.two", HomeEnvironments.activePackage("", def));
        assertNull(HomeEnvironments.activePackage("", ""));
    }

    @Test
    public void drawsTheBettaDomeUnlessThePackageIsLoadable() {
        String sel = "apk://x.one/assets/scene.zip";
        assertEquals(Kind.BETTA_DOME, HomeEnvironments.kindFor("", "", Collections.<String>emptySet()));
        assertEquals(Kind.BETTA_DOME, HomeEnvironments.kindFor(sel, "", Collections.<String>emptySet()));
        assertEquals(Kind.SCENE, HomeEnvironments.kindFor(sel, "", new HashSet<>(Arrays.asList("x.one"))));
        assertEquals(Kind.PASSTHROUGH, HomeEnvironments.kindFor("system:///passthrough/", "", null));
    }

    @Test
    public void listRuleMatchesSpec50() {
        assertTrue(HomeEnvironments.isHome(new Candidate("a.sideloaded", 1, true)));
        assertTrue(HomeEnvironments.isHome(new Candidate("a.sideloaded", 2, false)));
        assertTrue(HomeEnvironments.isHome(new Candidate("com.oculus.environment.prod.dome", 0, true)));
        assertTrue(HomeEnvironments.isHome(new Candidate("com.meta.environment.prod.x", 0, true)));
        assertFalse(HomeEnvironments.isHome(new Candidate("com.oculus.environment.prod.dome", 0, false)));
        assertFalse(HomeEnvironments.isHome(new Candidate("a.game", 0, true)));
        assertEquals(Arrays.asList("a.sideloaded", "com.oculus.environment.prod.dome"),
                HomeEnvironments.homes(Arrays.asList(
                        new Candidate("com.oculus.environment.prod.dome", 0, true),
                        new Candidate("a.game", 0, true),
                        new Candidate("a.sideloaded", 1, true))));
    }

    @Test
    public void uninstallRules() {
        String def = "apk://x.def/assets/scene.zip";
        assertFalse(HomeEnvironments.canUninstall("com.oculus.environment.prod.dome", ""));
        assertFalse(HomeEnvironments.canUninstall("x.def", def));
        assertTrue(HomeEnvironments.canUninstall("x.other", def));
        assertTrue(HomeEnvironments.mustResetBeforeUninstall("x.other", "apk://x.other/assets/scene.zip"));
        assertFalse(HomeEnvironments.mustResetBeforeUninstall("x.other", "default"));
    }

    @Test
    public void commandsAreBuiltOnlyFromPackageNames() {
        assertEquals("oculuspreferences --setc environment_selected 'apk://a.b/assets/scene.zip'",
                HomeEnvironments.selectCommand("a.b"));
        assertEquals("oculuspreferences --reset environment_selected", HomeEnvironments.resetCommand());
        assertEquals("pm uninstall a.b", HomeEnvironments.uninstallCommand("a.b"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesShellInAPackageName() {
        HomeEnvironments.selectCommand("a.b'; reboot; '");
    }

    @Test
    public void safeUninstallResetsFirstOnlyWhenSelected() {
        String def = "apk://x.def/assets/scene.zip";
        assertEquals("oculuspreferences --reset environment_selected && pm uninstall x.one",
                HomeEnvironments.safeUninstallCommand("x.one", "apk://x.one/assets/scene.zip", def));
        assertEquals("pm uninstall x.one", HomeEnvironments.safeUninstallCommand("x.one", "default", def));
        assertNull(HomeEnvironments.safeUninstallCommand("x.def", "default", def));
        assertNull(HomeEnvironments.safeUninstallCommand("com.oculus.environment.prod.dome", "", ""));
    }
}
