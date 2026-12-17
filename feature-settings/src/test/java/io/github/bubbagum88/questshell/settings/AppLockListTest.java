package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class AppLockListTest {
    private static final List<String> APPS = Arrays.asList("a", "b", "c", "d");
    private static final Set<String> LOCKED = new HashSet<>(Arrays.asList("b", "d"));

    private static Map<String, Long> used() {
        Map<String, Long> m = new HashMap<>();
        m.put("c", 30L);
        m.put("b", 20L);
        m.put("d", 10L);
        return m;
    }

    @Test public void filtersAndMostRecentFirst() {
        assertEquals("[c, b, d, a]", AppLockList.shown(APPS, LOCKED, AppLockList.Filter.ALL, used()).toString());
        assertEquals("[b, d]", AppLockList.shown(APPS, LOCKED, AppLockList.Filter.LOCKED, used()).toString());
        assertEquals("[c, a]", AppLockList.shown(APPS, LOCKED, AppLockList.Filter.UNLOCKED, used()).toString());
    }

    @Test public void unknownUseKeepsListOrder() {
        assertEquals("[a, b, c, d]",
                AppLockList.shown(APPS, LOCKED, AppLockList.Filter.ALL, new HashMap<>()).toString());
    }

    @Test public void selectAllButtonFlipsOnlyWhenEveryShownAppIsSelected() {
        List<String> shown = Arrays.asList("b", "d");
        assertEquals("Select all", AppLockList.selectButton(shown, new HashSet<>(Arrays.asList("b"))));
        assertEquals("Deselect all", AppLockList.selectButton(shown, new HashSet<>(Arrays.asList("b", "d", "x"))));
        assertFalse(AppLockList.allSelected(Arrays.<String>asList(), new HashSet<>()));
        assertTrue(AppLockList.allSelected(shown, new HashSet<>(shown)));
    }

    @Test public void unknownFilterNameIsAll() {
        assertEquals(AppLockList.Filter.ALL, AppLockList.Filter.of(""));
        assertEquals(AppLockList.Filter.LOCKED, AppLockList.Filter.of("LOCKED"));
    }
}
