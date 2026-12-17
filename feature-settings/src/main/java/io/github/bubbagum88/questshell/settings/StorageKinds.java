package io.github.bubbagum88.questshell.settings;

/**
 * What the storage page's "Show" choice lists, after the stock storage page's filter (port
 * map settings-classes.md, storage rows; v50): apps by default, or videos, pictures and
 * downloads from the media index. Stock's environments, unavailable apps and sideloaded
 * entries come from Meta's library and have no Lineage source, so they are left out.
 * Apps are uninstalled, files deleted. Pure, tested without a headset.
 */
final class StorageKinds {
    enum Kind {
        APPS("Apps", "Uninstall", "No apps you installed."),
        VIDEOS("Videos", "Delete", "No videos."),
        PICTURES("Pictures", "Delete", "No pictures."),
        DOWNLOADS("Downloads", "Delete", "No downloads.");

        final String label, action, empty;

        Kind(String label, String action, String empty) {
            this.label = label;
            this.action = action;
            this.empty = empty;
        }

        static Kind of(String name) {
            for (Kind k : values()) if (k.name().equals(name)) return k;
            return APPS;
        }
    }

    static final Kind DEFAULT = Kind.APPS;

    private StorageKinds() {}

    /** The in-place question before removing {@code count} items. */
    static String confirm(Kind kind, int count) {
        if (kind == Kind.APPS) {
            return "Uninstall " + count + (count == 1 ? " app" : " apps")
                    + "? Its saved data and games on this headset may be lost for good.";
        }
        return "Delete " + count + (count == 1 ? " file" : " files") + "? This can't be undone.";
    }

    /** The media index keeps modification times in seconds. */
    static long modifiedMillis(long seconds) {
        return seconds * 1000L;
    }
}
