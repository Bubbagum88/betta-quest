package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.Test;

public class StorageSortTest {
    private static final List<StorageSort.Item> ITEMS = Arrays.asList(
            new StorageSort.Item("b", "beat", 300, 20),
            new StorageSort.Item("a", "Alpha", 100, 30),
            new StorageSort.Item("c", "cube", 200, 10));

    private static String order(StorageSort.Order o) {
        return StorageSort.sorted(ITEMS, o, Locale.US).toString();
    }

    @Test public void everyOrder() {
        assertEquals("[a, b, c]", order(StorageSort.Order.NAME));
        assertEquals("[c, b, a]", order(StorageSort.Order.NAME_REVERSED));
        assertEquals("[b, c, a]", order(StorageSort.Order.SIZE));
        assertEquals("[a, c, b]", order(StorageSort.Order.SIZE_REVERSED));
        assertEquals("[a, b, c]", order(StorageSort.Order.DATE));
        assertEquals("[c, b, a]", order(StorageSort.Order.DATE_REVERSED));
    }

    @Test public void equalKeysKeepListOrder() {
        List<StorageSort.Item> same = Arrays.asList(
                new StorageSort.Item("x", "x", 5, 0), new StorageSort.Item("y", "y", 5, 0));
        assertEquals("[x, y]", StorageSort.sorted(same, StorageSort.Order.SIZE, Locale.US).toString());
    }

    @Test public void unknownOrderNameFallsBackToLargestFirst() {
        assertEquals(StorageSort.Order.SIZE, StorageSort.Order.of("nonsense"));
        assertEquals(StorageSort.Order.DATE, StorageSort.Order.of("DATE"));
        assertEquals(StorageSort.DEFAULT, StorageSort.Order.SIZE);
    }

    @Test public void detailLeavesOutAnUnknownDate() {
        assertEquals("2 GB - 2026-12-17", StorageSort.detail("2 GB", "2026-12-17", 5));
        assertEquals("2 GB", StorageSort.detail("2 GB", "1970-01-01", 0));
    }
}
