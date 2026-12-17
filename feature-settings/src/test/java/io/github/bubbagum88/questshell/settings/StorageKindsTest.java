package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class StorageKindsTest {
    @Test public void appsAreUninstalledFilesDeleted() {
        assertEquals("Uninstall", StorageKinds.Kind.APPS.action);
        assertEquals("Delete", StorageKinds.Kind.VIDEOS.action);
        assertEquals(StorageKinds.Kind.APPS, StorageKinds.DEFAULT);
    }

    @Test public void confirmCountsAndWarns() {
        assertEquals("Uninstall 1 app? Its saved data and games on this headset may be lost for good.",
                StorageKinds.confirm(StorageKinds.Kind.APPS, 1));
        assertEquals("Delete 3 files? This can't be undone.", StorageKinds.confirm(StorageKinds.Kind.PICTURES, 3));
    }

    @Test public void unknownKindIsAppsAndTimesAreMillis() {
        assertEquals(StorageKinds.Kind.APPS, StorageKinds.Kind.of("nope"));
        assertEquals(StorageKinds.Kind.DOWNLOADS, StorageKinds.Kind.of("DOWNLOADS"));
        assertEquals(1_700_000_000_000L, StorageKinds.modifiedMillis(1_700_000_000L));
    }
}
