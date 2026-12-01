package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class StorageTest {
    @Test
    public void normalAppKeepsItsFileNames() {
        assertEquals("pins", Storage.prefsName("io.github.bubbagum88.betta", "pins"));
    }

    @Test
    public void systemuxBuildPrefixesEveryFile() {
        assertEquals("betta_pins", Storage.prefsName("com.oculus.systemux", "pins"));
        assertEquals("betta_dock_style", Storage.prefsName("com.oculus.systemux", "dock_style"));
    }
}
