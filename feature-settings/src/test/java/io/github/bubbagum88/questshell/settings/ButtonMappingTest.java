package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ButtonMappingTest {
    @Test
    public void stickClicksOnlySwapWithEachOther() {
        assertTrue(ButtonMapping.allowed(0, 9));        // A -> Oculus
        assertTrue(ButtonMapping.allowed(10, 11));      // left click -> right click
        assertFalse(ButtonMapping.allowed(10, 0));
        assertFalse(ButtonMapping.allowed(0, 11));
        assertFalse(ButtonMapping.allowed(0, 12));
        assertArrayEquals(new int[] {10, 11}, ButtonMapping.choices(11));
        assertEquals(10, ButtonMapping.choices(3).length);
    }

    @Test
    public void jsonHoldsOnlyChangedButtonsAndReadsBack() {
        ButtonMapping m = new ButtonMapping();
        assertEquals("{}", m.toJson());
        assertTrue(m.isDefault());
        m.set(0, 1);
        m.set(1, 0);
        assertEquals("{\"0\":1,\"1\":0}", m.toJson());
        ButtonMapping back = ButtonMapping.parse(m.toJson());
        assertEquals(1, back.target(0));
        assertEquals(0, back.target(1));
        assertEquals(2, back.target(2));
    }

    @Test
    public void parseSkipsDisallowedAndJunk() {
        ButtonMapping m = ButtonMapping.parse("{\"10\":0,\"3\":\"4\",\"99\":1,\"x\":2}");
        assertEquals(10, m.target(10));     // a stick click can't be A
        assertEquals(4, m.target(3));       // Y -> left trigger, quoted value read
        assertTrue(ButtonMapping.parse(null).isDefault());
        assertTrue(ButtonMapping.parse("garbage").isDefault());
    }

    @Test
    public void noTriggerLeftIsRefused() {
        ButtonMapping m = new ButtonMapping();
        assertNull(m.problem());
        m.set(4, 0);
        assertNull(m.problem());            // right trigger still a trigger
        m.set(5, 1);
        assertNotNull(m.problem());
        m.set(6, 4);                        // left grip takes the trigger's job
        assertNull(m.problem());
    }
}
