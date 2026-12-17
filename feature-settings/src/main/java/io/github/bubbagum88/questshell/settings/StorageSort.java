package io.github.bubbagum88.questshell.settings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The storage page's app list orders, as the stock storage page offers them (port map
 * settings-classes.md, storage rows): name A to Z and back, size largest and smallest first,
 * last use newest and oldest first. Largest first is the default. Names compare
 * case-insensitively; equal keys keep the list's order. Pure, tested without a headset.
 */
final class StorageSort {
    enum Order {
        NAME("Name, A to Z"),
        NAME_REVERSED("Name, Z to A"),
        SIZE("Largest first"),
        SIZE_REVERSED("Smallest first"),
        DATE("Used most recently"),
        DATE_REVERSED("Used longest ago");

        final String label;

        Order(String label) { this.label = label; }

        static Order of(String name) {
            for (Order o : values()) if (o.name().equals(name)) return o;
            return SIZE;
        }
    }

    static final Order DEFAULT = Order.SIZE;

    /** One app on the list. {@code lastUsed} is 0 when unknown (no usage access). */
    static final class Item {
        final String packageName, label;
        final long bytes, lastUsed;

        Item(String packageName, String label, long bytes, long lastUsed) {
            this.packageName = packageName;
            this.label = label;
            this.bytes = bytes;
            this.lastUsed = lastUsed;
        }

        @Override public String toString() { return packageName; }
    }

    private StorageSort() {}

    static List<Item> sorted(List<Item> items, Order order, Locale locale) {
        List<Item> out = new ArrayList<>(items);
        out.sort(comparator(order, locale));
        return out;
    }

    static Comparator<Item> comparator(Order order, Locale locale) {
        Comparator<Item> byName = (a, b) -> a.label.toLowerCase(locale).compareTo(b.label.toLowerCase(locale));
        switch (order) {
            case NAME: return byName;
            case NAME_REVERSED: return byName.reversed();
            case SIZE_REVERSED: return Comparator.comparingLong(i -> i.bytes);
            case DATE: return (a, b) -> Long.compare(b.lastUsed, a.lastUsed);
            case DATE_REVERSED: return Comparator.comparingLong(i -> i.lastUsed);
            case SIZE:
            default: return (a, b) -> Long.compare(b.bytes, a.bytes);
        }
    }

    /** The row's second line: "size - date", or just the size when the last use is unknown. */
    static String detail(String size, String date, long lastUsed) {
        return lastUsed > 0 ? size + " - " + date : size;
    }
}
