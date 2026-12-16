package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PanelGeometryTest {
    @Test public void propertyFallsBackTo16() {
        assertEquals(16, PanelGeometry.ppdFromProperty(null));
        assertEquals(16, PanelGeometry.ppdFromProperty(""));
        assertEquals(16, PanelGeometry.ppdFromProperty("abc"));
        assertEquals(16, PanelGeometry.ppdFromProperty("0"));
        assertEquals(20, PanelGeometry.ppdFromProperty(" 20 "));
    }

    @Test public void specWorkedExample() {
        // 1024 px at 16 ppd spans 64 degrees whatever the distance.
        assertEquals(64f, PanelGeometry.degrees(1024, 16), 0f);
    }

    @Test public void flatWidthCoversTheSameAngle() {
        // 64 degrees at 1 m: 2 * tan(32 deg)
        assertEquals(2f * (float) Math.tan(Math.toRadians(32)), PanelGeometry.flatWidthM(1024, 16, 1f), 1e-5f);
        // further away: bigger in metres, same angle
        assertEquals(2f * PanelGeometry.flatWidthM(1024, 16, 1f), PanelGeometry.flatWidthM(1024, 16, 2f), 1e-5f);
    }

    @Test public void heightKeepsSquarePixels() {
        assertEquals(0.5f, PanelGeometry.flatHeightM(1000, 500, 1f), 1e-6f);
    }

    @Test public void noLimitsGiveTheFixedWindow() {
        assertArrayEquals(new int[] {320, 1600, 500, 960}, PanelGeometry.resizeLimits(null));
        assertArrayEquals(new int[] {320, 1600, 500, 960}, PanelGeometry.resizeLimits("0,0,0,0"));
    }

    @Test public void storeLimitsSitOnTheCaps() {
        assertArrayEquals(new int[] {800, 1600, 500, 960}, PanelGeometry.resizeLimits("800,1600,500,960"));
    }

    @Test public void limitsAreForcedIntoTheFixedWindow() {
        assertArrayEquals(new int[] {320, 1600, 500, 960}, PanelGeometry.resizeLimits("100,3000,100,3000"));
        assertArrayEquals(new int[] {400, 1200, 520, 900}, PanelGeometry.resizeLimits("400,1200,520,900"));
    }

    @Test public void wrongCountOrNumbersAreIgnored() {
        assertArrayEquals(new int[] {320, 1600, 500, 960}, PanelGeometry.resizeLimits("400,1200,520"));
        assertArrayEquals(new int[] {320, 1600, 500, 960}, PanelGeometry.resizeLimits("a,b,c,d"));
    }

    @Test public void dpRounds() {
        assertEquals(1200, PanelGeometry.dpToPx(1.5f, 800));
        assertEquals(2, PanelGeometry.dpToPx(1.0f, 1.5f));
    }

    @Test public void supersampleIsOneToThree() {
        assertEquals(1, PanelGeometry.ssFromProperty(null));
        assertEquals(1, PanelGeometry.ssFromProperty("x"));
        assertEquals(1, PanelGeometry.ssFromProperty("0"));
        assertEquals(2, PanelGeometry.ssFromProperty(" 2 "));
        assertEquals(3, PanelGeometry.ssFromProperty("9"));
    }

    @Test public void packingPutsWindowsEdgeToEdgeOutwardFromTheAnchor() {
        // Anchor edge at 40 deg, gap 4: a 30 deg window centres at 59, a 20 deg one at 88.
        float[] c = PanelGeometry.packOutward(40f, new float[] {30f, 20f}, 4f);
        assertEquals(59f, c[0], 1e-4);
        assertEquals(88f, c[1], 1e-4);
    }

    @Test public void aWiderWindowPushesTheOnesFurtherOut() {
        float[] before = PanelGeometry.packOutward(40f, new float[] {30f, 20f}, 4f);
        float[] after = PanelGeometry.packOutward(40f, new float[] {50f, 20f}, 4f);
        assertEquals(before[1] + 20f, after[1], 1e-4);
        // Its inner edge stays one gap from the anchor.
        assertEquals(44f, after[0] - 25f, 1e-4);
    }

    @Test public void closingTheInnerWindowPullsTheOuterOneIn() {
        // The 30 deg window closed: the 20 deg one now sits one gap from the anchor.
        float[] c = PanelGeometry.packOutward(40f, new float[] {20f}, 4f);
        assertEquals(54f, c[0], 1e-4);
    }

    @Test public void packingNothingGivesNothing() {
        assertEquals(0, PanelGeometry.packOutward(40f, new float[0], 4f).length);
    }

    @Test public void cornersAreWhereTwoEdgeZonesMeet() {
        assertEquals(-1, PanelGeometry.resizeCorner(10, 10, 800, 500, 24));
        assertEquals(1, PanelGeometry.resizeCorner(790, 490, 800, 500, 24));
        assertEquals(-1, PanelGeometry.resizeCorner(24, 476, 800, 500, 24));
        assertEquals(1, PanelGeometry.resizeCorner(776, 0, 800, 500, 24));
    }

    @Test public void edgesAwayFromACornerAndTheMiddleAreNotHandles() {
        assertEquals(0, PanelGeometry.resizeCorner(10, 250, 800, 500, 24));   // left edge, middle
        assertEquals(0, PanelGeometry.resizeCorner(400, 5, 800, 500, 24));    // top edge, middle
        assertEquals(0, PanelGeometry.resizeCorner(400, 250, 800, 500, 24));
        assertEquals(0, PanelGeometry.resizeCorner(25, 25, 800, 500, 24));
        assertEquals(0, PanelGeometry.resizeCorner(-1, 10, 800, 500, 24));   // off the window
    }
}
