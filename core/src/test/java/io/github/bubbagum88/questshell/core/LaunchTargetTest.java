package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LaunchTargetTest {
    @Test public void routesPassThrough() {
        assertEquals("systemux://settings", LaunchTarget.link("systemux://settings"));
    }
    @Test public void packageSlashClassIsAnAppWindow() {
        assertEquals("vrdesktop://a.b/a.b.Main", LaunchTarget.link("a.b/a.b.Main"));
    }
    @Test public void barePackageIsMarked() {
        assertEquals("package:a.b", LaunchTarget.link("a.b"));
    }
    @Test public void desktopAndJunkAreDropped() {
        assertNull(LaunchTarget.link(LaunchTarget.DESKTOP));
        assertNull(LaunchTarget.link(""));
        assertNull(LaunchTarget.link(null));
        assertNull(LaunchTarget.link("two words"));
        assertNull(LaunchTarget.link("nodots"));
    }
    @Test public void dataBeatsExtras() {
        assertEquals("d", LaunchTarget.pick("d", "i", "u"));
        assertEquals("i", LaunchTarget.pick(null, "i", "u"));
        assertEquals("u", LaunchTarget.pick("", "", "u"));
        assertNull(LaunchTarget.pick(null, null, null));
    }
}
