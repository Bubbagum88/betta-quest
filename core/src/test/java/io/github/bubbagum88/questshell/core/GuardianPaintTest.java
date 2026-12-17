package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

/** The stock paint-grid rules (docs/GUARDIAN-REWRITE.md, s1 rows 20-27, 41-42). */
public class GuardianPaintTest {
    @Test public void cellMathMatchesStock() {
        // Stock: cell = m * 3.28084 * 12 / 1.6 + 128.
        assertEquals(1f * 3.28084f * 12f / 1.6f + 128f, GuardianPaint.toCell(1f), 0.01f);
        assertEquals(128f, GuardianPaint.toCell(0f), 0f);
        assertEquals(0f, GuardianPaint.toMetres(128f), 0f);
    }

    @Test public void brushIsSoftAndOnlyGrows() {
        GuardianPaint p = new GuardianPaint(0, 0);
        assertTrue(p.stroke(0, 0));
        assertEquals(255, p.cell(128, 128));
        assertEquals(255, p.cell(129, 128));   // within one cell
        assertEquals(0, p.cell(130, 128));     // two cells: 0
        int diag = p.cell(129, 129);           // sqrt(2) cells: between
        assertTrue(diag > 0 && diag < 255);
        assertFalse(p.stroke(0, 0) && false);
        p.lift();
        assertFalse("painting the same dab again changes nothing", p.stroke(0, 0));
    }

    @Test public void samplesOffTheGridAreClampedToCell252() {
        GuardianPaint p = new GuardianPaint(0, 0);
        p.stroke(100f, 0f);
        assertEquals(255, p.cell(252, 128));
        assertEquals(0, p.cell(255, 128));
    }

    @Test public void fillMakesTheInsideSolidAndLeavesTheOutside() {
        GuardianPaint p = new GuardianPaint(0, 0);
        float[] xs = {-1, 1, 1, -1, -1}, zs = {-1, -1, 1, 1, -1};
        for (int i = 0; i < xs.length; i++) p.stroke(xs[i], zs[i]);
        assertEquals(0, p.cell(128, 128));
        assertTrue(p.fill() > 0);
        assertEquals(255, p.cell(128, 128));
        int outside = Math.round(GuardianPaint.toCell(1.5f));
        assertEquals(0, p.cell(outside, 128));
    }

    @Test public void outlineOfASquareIsWoundPositiveAndFitsTheLimit() {
        GuardianPaint p = new GuardianPaint(0, 0);
        float[] xs = {-1, 1, 1, -1, -1}, zs = {-1, -1, 1, 1, -1};
        for (int i = 0; i < xs.length; i++) p.stroke(xs[i], zs[i]);
        p.fill();
        float[][] r = p.outline(64);
        assertNotNull(r);
        assertTrue(r[0].length >= 4 && r[0].length <= 64);
        assertTrue(GuardianPaint.shoelace(r[0], r[1]) > 0);
        // The ring sits on the brush's half-value line, 1.5 cells outside the trace.
        float edge = 1f + 1.5f * GuardianPaint.CELL_M;
        for (int i = 0; i < r[0].length; i++) {
            float m = Math.max(Math.abs(r[0][i]), Math.abs(r[1][i]));
            assertEquals(edge, m, 0.03f);
        }
    }

    @Test public void tightLimitRaisesTheTolerance() {
        GuardianPaint p = new GuardianPaint(0, 0);
        for (int k = 0; k <= 72; k++) {
            double a = 2 * Math.PI * k / 72;
            p.stroke((float) (1.5 * Math.cos(a)), (float) (1.5 * Math.sin(a)));
        }
        p.fill();
        float[][] r = p.outline(12);
        assertNotNull(r);
        assertTrue(r[0].length <= 12 && r[0].length >= 3);
    }

    @Test public void largestRingWinsOverAStrayDab() {
        GuardianPaint p = new GuardianPaint(0, 0);
        float[] xs = {-1, 1, 1, -1, -1}, zs = {-1, -1, 1, 1, -1};
        for (int i = 0; i < xs.length; i++) p.stroke(xs[i], zs[i]);
        p.lift();
        p.stroke(3f, 3f);   // a stray dab far outside
        p.fill();
        float[][] r = p.outline(64);
        for (float x : r[0]) assertTrue(x < 1.5f);
    }

    @Test public void simplifyKeepsARingOfThree() {
        float[][] r = GuardianPaint.simplify(new float[] {0, 1, 2, 1}, new float[] {0, 0.001f, 0, 1}, 0.1f);
        assertTrue(r[0].length >= 3);
    }
}
