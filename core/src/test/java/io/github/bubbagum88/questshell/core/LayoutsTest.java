package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class LayoutsTest {
    @Test
    public void unknownIdFallsBackToStackedSoNothingChanges() {
        assertEquals("stacked", Layouts.byId(null).id());
        assertEquals("stacked", Layouts.byId("nope").id());
        assertEquals("classic", Layouts.byId("classic").id());
        assertEquals("navigator", Layouts.byId("navigator").id());
    }

    @Test
    public void idsAreUnique() {
        Set<String> ids = new HashSet<>();
        for (ShellLayout l : Layouts.all()) assertTrue(l.id(), ids.add(l.id()));
    }

    @Test
    public void aFeatureIsContentUnlessItSaysOtherwise() {
        ShellFeature f = new ShellFeature() {
            public String title() { return ""; }
            public boolean fillsSpace() { return false; }
            public android.view.View createView(ShellHost h, android.view.ViewGroup p) { return null; }
            public void onAppsChanged(java.util.List<AppEntry> a) {}
        };
        assertEquals(Slot.CONTENT, f.slot());
    }
}
