package io.github.bubbagum88.questshell.core;

/**
 * The system surfaces a layout arranges (decomp specs 01-16, see docs/SPEC-PARITY.md).
 * A feature says which surface it is; a layout decides where that surface goes.
 */
public enum Slot {
    /** Toasts: a transient strip, never a page of its own. */
    TOAST,
    /** The bar (dock): status, pins, recents, shortcuts. Specs 02, 07, 12. */
    BAR,
    QUICK_SETTINGS,
    SETTINGS,
    NOTIFICATIONS,
    PROFILE,
    LIBRARY,
    /** Files, sharing and anything else that is a destination. */
    CONTENT
}
