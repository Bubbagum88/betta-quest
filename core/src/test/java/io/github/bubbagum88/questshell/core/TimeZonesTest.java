package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TimeZonesTest {
    @Test
    public void onlyListedIdsAreAllowed() {
        assertTrue(TimeZones.allowed("Europe/Berlin"));
        assertFalse(TimeZones.allowed("Europe/Berlin; reboot"));
        assertFalse(TimeZones.allowed("Nowhere/Land"));
        assertFalse(TimeZones.allowed(""));
    }

    @Test
    public void everyListedIdIsARealJavaZone() {
        java.util.Set<String> real = new java.util.HashSet<>(java.util.Arrays.asList(java.util.TimeZone.getAvailableIDs()));
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] row : TimeZones.ALL) {
            assertTrue(row[1], real.contains(row[1]));
            assertTrue(row[1], seen.add(row[1]));
        }
    }

    @Test
    public void readsAPropertyValue() {
        assertEquals("Asia/Tokyo", TimeZones.normalise("Asia/Tokyo\n"));
        assertNull(TimeZones.normalise("Asia/Kathmandu"));
        assertNull(TimeZones.normalise(null));
    }
}
