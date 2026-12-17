package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public class RecentOrderTest {
    @Test public void touchMovesToFrontWithoutDuplicates() {
        assertEquals(Arrays.asList("c", "a", "b"), RecentOrder.touch(Arrays.asList("a", "b", "c"), "c"));
        assertEquals(Arrays.asList("d", "a"), RecentOrder.touch(Arrays.asList("a"), "d"));
    }

    @Test public void keepsAtMostTen() {
        List<String> list = new ArrayList<>();
        for (int i = 0; i < 15; i++) list = RecentOrder.touch(list, "p" + i);
        assertEquals(10, list.size());
        assertEquals("p14", list.get(0));
        assertEquals("p5", list.get(9));
    }

    @Test public void touchAllPutsTheNewestFirst() {
        assertEquals(Arrays.asList("z", "y", "a"),
                RecentOrder.touchAll(Arrays.asList("a", "y"), Arrays.asList("y", "z")));
    }

    @Test public void visibleSkipsPinnedAndUninstalledAndHonoursSlots() {
        List<String> recents = Arrays.asList("a", "b", "gone", "c", "d");
        Set<String> installed = new HashSet<>(Arrays.asList("a", "b", "c", "d"));
        assertEquals(Arrays.asList("a", "c"), RecentOrder.visible(recents, Arrays.asList("b"), installed, 2));
        assertEquals(Arrays.asList(), RecentOrder.visible(recents, Arrays.asList(), installed, 0));
    }

    @Test public void removeTakesOnlyThatApp() {
        assertEquals(Arrays.asList("a", "c"), RecentOrder.remove(Arrays.asList("a", "b", "c"), "b"));
    }

    @Test public void anAppAlreadyInTheVisibleSlotsStaysPut() {
        List<String> none = Arrays.asList();
        // slots 3: "b" is second, so opening it changes nothing; "d" is fourth and moves up.
        List<String> list = Arrays.asList("a", "b", "c", "d");
        assertEquals(list, RecentOrder.touch(list, "b", none, 3));
        assertEquals(Arrays.asList("d", "a", "b", "c"), RecentOrder.touch(list, "d", none, 3));
        assertEquals(Arrays.asList("e", "a", "b", "c", "d"), RecentOrder.touch(list, "e", none, 3));
    }

    @Test public void aPinnedAppNeverEntersTheList() {
        List<String> list = Arrays.asList("a");
        assertEquals(list, RecentOrder.touch(list, "p", Arrays.asList("p"), 4));
        assertEquals(list, RecentOrder.touch(list, "", Arrays.asList(), 4));
    }

    @Test public void usageSyncFollowsTheSameRule() {
        // y is already in the first two, z is new: only z moves.
        assertEquals(Arrays.asList("z", "a", "y"),
                RecentOrder.touchAll(Arrays.asList("a", "y"), Arrays.asList("y", "z"), Arrays.asList(), 2));
    }
}
