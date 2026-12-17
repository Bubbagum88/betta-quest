package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BarStatusTest {
    @Test
    public void clockDropsTheMeridiem() {
        assertEquals("4:05", BarStatus.clock("4:05 PM", "PM"));
        assertEquals("16:05", BarStatus.clock("16:05", "PM"));
        assertEquals("16:05", BarStatus.clock("16:05", ""));
        // a locale that puts the marker first
        assertEquals("4:05", BarStatus.clock("午後 4:05", "午後"));
        assertEquals("", BarStatus.clock(null, "AM"));
    }

    @Test
    public void batteryStepRoundsUp() {
        assertEquals(0, BarStatus.batteryStep(0f));
        assertEquals(1, BarStatus.batteryStep(0.05f));
        assertEquals(1, BarStatus.batteryStep(0.10f));
        assertEquals(2, BarStatus.batteryStep(0.11f));
        assertEquals(10, BarStatus.batteryStep(0.91f));
        assertEquals(10, BarStatus.batteryStep(1f));
        assertEquals(10, BarStatus.batteryStep(-1f));
    }

    @Test
    public void batteryTintThresholdsIncludeTheEdges() {
        assertEquals(BarStatus.Tint.CRITICAL, BarStatus.batteryTint(0.10f));
        assertEquals(BarStatus.Tint.LOW, BarStatus.batteryTint(0.11f));
        assertEquals(BarStatus.Tint.LOW, BarStatus.batteryTint(0.20f));
        assertEquals(BarStatus.Tint.NORMAL, BarStatus.batteryTint(0.21f));
        assertEquals(BarStatus.Tint.NORMAL, BarStatus.batteryTint(-1f));
    }

    @Test
    public void fractionFromTheBroadcast() {
        assertEquals(0.5f, BarStatus.fraction(50, 100), 0f);
        assertEquals(-1f, BarStatus.fraction(-1, 100), 0f);
        assertEquals(-1f, BarStatus.fraction(50, 0), 0f);
    }

    @Test
    public void wifiGlyph() {
        assertEquals(BarStatus.Wifi.OFF, BarStatus.wifi(false, true, true, 2));
        assertEquals(BarStatus.Wifi.NO_INTERNET, BarStatus.wifi(true, false, false, 0));
        assertEquals(BarStatus.Wifi.NO_INTERNET, BarStatus.wifi(true, true, false, 2));
        assertEquals(BarStatus.Wifi.FULL, BarStatus.wifi(true, true, true, 2));
        assertEquals(BarStatus.Wifi.MID, BarStatus.wifi(true, true, true, 1));
        assertEquals(BarStatus.Wifi.LOW, BarStatus.wifi(true, true, true, 0));
    }
}
