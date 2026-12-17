package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class SliderRuleTest {
    @Test
    public void clampsTheStartValueAndDrags() {
        SliderRule r = new SliderRule(10, 20, 50, null, 0);
        assertEquals(20, r.value());
        assertEquals(Integer.valueOf(15), r.drag(5));
        assertEquals(Integer.valueOf(20), r.drag(99));
    }

    @Test
    public void sameValueIsNotReportedTwice() {
        SliderRule r = new SliderRule(0, 100, 40, null, 0);
        assertNull(r.drag(40));
        assertEquals(Integer.valueOf(41), r.drag(41));
        assertNull(r.drag(41));
    }

    @Test
    public void snapsToTheAnchorWithinRange() {
        SliderRule r = new SliderRule(0, 100, 0, 50, 3);
        assertEquals(Integer.valueOf(50), r.drag(48));
        assertNull(r.drag(53));
        assertEquals(Integer.valueOf(54), r.drag(54));
    }

    @Test
    public void releaseCommitsOnlyAChange() {
        SliderRule r = new SliderRule(0, 100, 30, null, 0);
        r.startTouch();
        r.drag(60);
        r.drag(30);
        assertNull(r.release());
        r.startTouch();
        r.drag(70);
        assertEquals(Integer.valueOf(70), r.release());
        assertNull(r.release());
    }

    @Test
    public void progressIsOffsetByMin() {
        assertEquals(5, new SliderRule(-10, 10, -5, null, 0).progress());
    }
}
