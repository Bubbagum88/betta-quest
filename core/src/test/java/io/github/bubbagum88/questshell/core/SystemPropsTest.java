package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SystemPropsTest {
    @Test
    public void buildsALineForAListedProperty() {
        assertEquals("prop ro.build.display.id", SystemProps.command("ro.build.display.id"));
        assertTrue(SystemProps.allowed("ro.lineage.version"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void refusesAnythingElse() {
        SystemProps.command("persist.adb.tcp.port; reboot");
    }

    @Test
    public void everyAboutRowIsAllowed() {
        for (String[] row : SystemProps.ABOUT) assertTrue(row[1], SystemProps.allowed(row[1]));
        assertFalse(SystemProps.allowed("ro.serialno"));
    }
}
