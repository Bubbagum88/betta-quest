package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class HomeEnvironmentsTest {
    private static final String DOME = HomeEnvironments.QUEST1_FALLBACK;

    @Test public void uriRoundTrips() {
        assertEquals("apk://com.x.home/assets/scene.zip", HomeEnvironments.uri("com.x.home"));
        assertEquals("com.x.home", HomeEnvironments.packageOf("apk://com.x.home/assets/scene.zip"));
    }

    @Test public void packageOfHandlesSpecialValues() {
        assertNull(HomeEnvironments.packageOf(null));
        assertNull(HomeEnvironments.packageOf(""));
        assertNull(HomeEnvironments.packageOf("default"));
        assertNull(HomeEnvironments.packageOf("apk://a.b/other.zip"));
        assertNull(HomeEnvironments.packageOf("apk://bad name/assets/scene.zip"));
        assertEquals("passthrough", HomeEnvironments.packageOf("system:///passthrough/"));
    }

    @Test public void activeFollowsSelectedThenDefaultThenFallback() {
        String sel = "apk://a.sel/assets/scene.zip", def = "apk://a.def/assets/scene.zip";
        assertEquals("a.sel", HomeEnvironments.active(sel, def, DOME));
        assertEquals("a.def", HomeEnvironments.active("default", def, DOME));
        assertEquals("a.def", HomeEnvironments.active("", def, DOME));
        assertEquals(DOME, HomeEnvironments.active("", "", DOME));
    }

    @Test public void listRule() {
        List<HomeEnvironments.Candidate> in = Arrays.asList(
                new HomeEnvironments.Candidate("com.fan.home", 1, true),
                new HomeEnvironments.Candidate("com.fan.old", 0, true),
                new HomeEnvironments.Candidate(DOME, 0, true),
                new HomeEnvironments.Candidate("com.oculus.environment.prod.empty", 0, false),
                new HomeEnvironments.Candidate("com.meta.environment.prod.vista", 0, true),
                new HomeEnvironments.Candidate("not a package", 2, true));
        List<HomeEnvironments.Home> out = HomeEnvironments.list(in);
        assertEquals(3, out.size());
        assertEquals("com.fan.home", out.get(0).packageName);
        assertFalse(out.get(0).stock);
        assertEquals(DOME, out.get(1).packageName);
        assertTrue(out.get(1).stock);
        assertEquals("com.meta.environment.prod.vista", out.get(2).packageName);
    }

    @Test public void applyAndResetCommands() {
        assertEquals("oculuspreferences --setc environment_selected 'apk://com.x.home/assets/scene.zip'",
                HomeEnvironments.applyCommand("com.x.home"));
        assertEquals("oculuspreferences --reset environment_selected", HomeEnvironments.resetCommand());
    }

    @Test(expected = IllegalArgumentException.class)
    public void applyRejectsShellText() {
        HomeEnvironments.applyCommand("a.b'; reboot; '");
    }

    @Test public void uninstallSwitchesAwayFirst() {
        String sel = HomeEnvironments.uri("com.x.home");
        assertEquals(Arrays.asList("oculuspreferences --reset environment_selected",
                "pm uninstall com.x.home"),
                HomeEnvironments.uninstallCommands("com.x.home", sel, "", DOME));
        assertEquals(Arrays.asList("pm uninstall com.x.home"),
                HomeEnvironments.uninstallCommands("com.x.home", "", "", DOME));
    }

    @Test public void uninstallNeverRemovesFallbackOrDefault() {
        assertTrue(HomeEnvironments.uninstallCommands(DOME, "", "", DOME).isEmpty());
        assertTrue(HomeEnvironments.uninstallCommands("a.def", "", HomeEnvironments.uri("a.def"), DOME).isEmpty());
    }
}
