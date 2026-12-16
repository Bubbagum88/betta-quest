package io.github.bubbagum88.questshell.quicksettings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.bubbagum88.questshell.core.Playspace;

import org.junit.Test;

/** Expected values are stock's (SystemUX 455910822 quick settings), not derived from QsRules. */
public class QsRulesTest {
    @Test public void batteryColourBandsMatchStock() {
        assertEquals(QsRules.Level.CRITICAL, QsRules.batteryLevel(10, true));
        assertEquals(QsRules.Level.LOW, QsRules.batteryLevel(11, true));
        assertEquals(QsRules.Level.LOW, QsRules.batteryLevel(20, true));
        assertEquals(QsRules.Level.NORMAL, QsRules.batteryLevel(21, true));
        assertEquals(QsRules.Level.DISCONNECTED, QsRules.batteryLevel(90, false));
    }

    @Test public void percentHasNoSpace() {
        assertEquals("80%", QsRules.percent(80));
    }

    @Test public void volumeWriteRoundsReadTruncates() {
        // 15-step stream: 128/255*15 = 7.53 -> 8; 8/15*255 = 136. Read truncates: 7/16*255 = 111.56 -> 111.
        assertEquals(8, QsRules.volumeIndex(128, 15));
        assertEquals(136, QsRules.volumeSlider(8, 15));
        assertEquals(111, QsRules.volumeSlider(7, 16));
        assertEquals(15, QsRules.volumeIndex(255, 15));
        assertEquals(255, QsRules.volumeSlider(15, 15));
        assertEquals(0, QsRules.volumeSlider(3, 0));
    }

    @Test public void brightnessEndsMapToAndroidRange() {
        assertEquals(3, QsRules.brightnessToAndroid(0));      // (0+1)/100*255 = 2.55
        assertEquals(255, QsRules.brightnessToAndroid(99));
        assertEquals(99, QsRules.brightnessFromAndroid(255));
        assertEquals(0, QsRules.brightnessFromAndroid(1));
    }

    @Test public void nightShiftDropsTapsUnder250ms() {
        QsRules.NightShiftGate g = new QsRules.NightShiftGate();
        assertTrue(g.tap(1000));
        assertFalse(g.tap(1200));     // 200 ms after
        assertFalse(g.tap(1450));     // 250 ms after the dropped tap: not over 250
        assertTrue(g.tap(1701));      // 251 ms after
    }

    @Test public void guardianLabelsByBoundType() {
        assertEquals("Off", QsRules.guardianLabel(false, 2));
        assertEquals("Stationary", QsRules.guardianLabel(true, 2));
        assertEquals("Desk", QsRules.guardianLabel(true, 4));
        assertEquals("Couch", QsRules.guardianLabel(true, 5));
        assertEquals("Roomscale", QsRules.guardianLabel(true, 0));
    }

    @Test public void guardianFromMonadoPlayspace() {
        assertEquals("Off", QsRules.guardianLabel((Playspace.Status) null));
        Playspace.Status s = new Playspace.Status();
        assertEquals("Off", QsRules.guardianLabel(s));
        s.floorSet = true;
        assertEquals("Stationary", QsRules.guardianLabel(s));
        s.boundaryX = new float[] {0, 1, 1};
        s.boundaryZ = new float[] {0, 0, 1};
        assertEquals("Roomscale", QsRules.guardianLabel(s));
    }

    @Test public void guardianTileRoutesLikeStock() {
        assertEquals("systemux://dialog/tracking-off", QsRules.guardianRoute(true));
        assertEquals("systemux://dialog/guardian-adjust", QsRules.guardianRoute(false));
    }
}
