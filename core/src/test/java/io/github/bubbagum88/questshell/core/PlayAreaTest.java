package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class PlayAreaTest {
    /** A traced circle of radius r around (cx, cz), n points. */
    private static float[][] circle(float cx, float cz, float r, int n) {
        float[] x = new float[n], z = new float[n];
        for (int k = 0; k < n; k++) {
            double a = 2 * Math.PI * k / n;
            x[k] = cx + (float) (r * Math.cos(a));
            z[k] = cz + (float) (r * Math.sin(a));
        }
        return new float[][] {x, z};
    }

    @Test public void squareTraceGivesAboutItsArea() {
        // A 2 m x 2 m square traced corner to corner.
        PlayArea a = PlayArea.fromTrace(new float[] {-1, 1, 1, -1}, new float[] {-1, -1, 1, 1});
        assertNotNull(a);
        // Marked edge tiles count as inside, then the corners are smoothed off:
        // within a tile's width of the 4 m2 drawn.
        assertEquals(4.0f, a.area(), 0.6f);
        assertTrue(a.contains(0, 0));
        assertFalse(a.contains(2, 0));
    }

    @Test public void circleDistanceToEdgeFromCentreIsTheRadius() {
        float[][] c = circle(0.5f, -0.3f, 1.5f, 72);
        PlayArea a = PlayArea.fromTrace(c[0], c[1]);
        assertNotNull(a);
        assertEquals(1.5f, a.distanceToEdge(0.5f, -0.3f), 0.15f);
        assertEquals((float) (Math.PI * 1.5 * 1.5), a.area(), 0.8f);
    }

    @Test public void tooSmallTraceIsRefused() {
        float[][] c = circle(0, 0, 0.3f, 24);   // about 0.28 m2
        assertNull(PlayArea.fromTrace(c[0], c[1]));
        assertNull(PlayArea.fromTrace(new float[] {0, 1}, new float[] {0, 1}));
    }

    @Test public void openTraceIsClosedBackToItsStart() {
        // Three sides of a square: the fourth is closed from the last point to the first.
        PlayArea a = PlayArea.fromTrace(new float[] {-1, 1, 1, -1, -1}, new float[] {-1, -1, 1, 1, 0.2f});
        assertNotNull(a);
        assertTrue(a.contains(0, 0));
    }

}
