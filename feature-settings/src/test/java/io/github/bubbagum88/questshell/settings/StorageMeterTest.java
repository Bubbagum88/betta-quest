package io.github.bubbagum88.questshell.settings;

import static io.github.bubbagum88.questshell.settings.StorageMeter.GIB;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class StorageMeterTest {
    @Test public void headsetSizeRoundsUpToTheNextStockSize() {
        assertEquals(64 * GIB, StorageMeter.headsetSize(53 * GIB));
        assertEquals(32 * GIB, StorageMeter.headsetSize(32 * GIB));
        assertEquals(128 * GIB, StorageMeter.headsetSize(64 * GIB + 1));
        assertEquals(300 * GIB, StorageMeter.headsetSize(300 * GIB));
        assertEquals(11 * GIB, StorageMeter.systemBytes(53 * GIB));
    }

    @Test public void partsAreBiggestFirstThenFree() {
        Map<StorageMeter.Kind, Long> counted = new EnumMap<>(StorageMeter.Kind.class);
        counted.put(StorageMeter.Kind.APPS, 20 * GIB);
        counted.put(StorageMeter.Kind.VIDEOS, 2 * GIB);
        counted.put(StorageMeter.Kind.PICTURES, 0L);
        List<StorageMeter.Part> parts = StorageMeter.parts(counted, 53 * GIB, 25 * GIB, false);
        assertEquals("[APPS=" + 20 * GIB + ", SYSTEM=" + 11 * GIB + ", VIDEOS=" + 2 * GIB
                + ", FREE=" + 25 * GIB + "]", parts.toString());
    }

    @Test public void equalSizesSortByName() {
        Map<StorageMeter.Kind, Long> counted = new EnumMap<>(StorageMeter.Kind.class);
        counted.put(StorageMeter.Kind.VIDEOS, GIB);
        counted.put(StorageMeter.Kind.DOWNLOADS, GIB);
        List<StorageMeter.Part> parts = StorageMeter.parts(counted, 32 * GIB, 0, false);
        assertEquals(StorageMeter.Kind.DOWNLOADS, parts.get(0).kind);
        assertEquals(StorageMeter.Kind.VIDEOS, parts.get(1).kind);
        assertEquals(2, parts.size());
    }

    @Test public void otherUsersFillTheRestWhenThereAreSeveral() {
        Map<StorageMeter.Kind, Long> counted = new EnumMap<>(StorageMeter.Kind.class);
        counted.put(StorageMeter.Kind.APPS, 10 * GIB);
        List<StorageMeter.Part> parts = StorageMeter.parts(counted, 53 * GIB, 30 * GIB, true);
        // 64 - 30 free - 10 apps - 11 system = 13
        assertEquals(StorageMeter.Kind.OTHER_USERS, parts.get(2).kind);
        assertEquals(13 * GIB, parts.get(2).bytes);
        assertEquals(StorageMeter.Kind.FREE, parts.get(3).kind);
    }

    @Test public void widthsAreProportionalWithATwoMinimum() {
        List<StorageMeter.Part> parts = java.util.Arrays.asList(
                new StorageMeter.Part(StorageMeter.Kind.APPS, 500),
                new StorageMeter.Part(StorageMeter.Kind.VIDEOS, 1),
                new StorageMeter.Part(StorageMeter.Kind.FREE, 499));
        assertArrayEquals(new int[]{230, 2, 230}, StorageMeter.widths(parts, 460));
    }

    @Test public void emptyTotalGivesMinimumWidths() {
        List<StorageMeter.Part> parts = java.util.Collections.singletonList(
                new StorageMeter.Part(StorageMeter.Kind.APPS, 0));
        assertArrayEquals(new int[]{2}, StorageMeter.widths(parts, 100));
    }
}
