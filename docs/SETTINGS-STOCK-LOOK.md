# Plan: Betta's Settings panel in the stock layout and look

Status: **step 1 (frame) written**, not yet seen on a headset; steps 2 to 6 not built. Written
2026-12-16. isaac (2026-12-16): don't wait for merges, keep going; each step is still checked on the
headset one at a time.

## Goal

Settings should look and work like the v50 stock Settings panel, so a Quest user feels at home: a
rhyme, not a copy. Betta writes its own code and draws its own art. Per the project's decomp policy
(isaac, 2026-12-16), layout structure and styling numbers read from the decompiled shell are facts
we may reuse. Numbers come from [STYLE-VALUES.md](STYLE-VALUES.md) (PR 170) and, for the few
Settings-only values not in it, from the same v50 SystemUX resource tables. No Meta class names,
strings, icons or images.

## What stock's panel is (read from the v50 layout tables)

- **Frame:** a side navigation column on the left and a content area on the right, with a toolbar
  over the content: back button, page title, and up to two toolbar buttons (40 dp tall). A loading
  spinner covers the content while a page loads.
- **Side nav:** 256 dp wide, items 8 dp padding, 4 dp apart, 16 dp from the left, title row 40 dp;
  a settings nav item has 9 dp vertical padding and corner 8. The selected item is blue 70.
- **Rows:** each setting is a row at least 72 dp tall, 16 dp side padding, 12 dp top and bottom
  padding, an optional 24 dp leading icon, a title and an optional description (Body 1 / Body 2 type,
  primary / secondary text colours), and one action on the right.
- **Row actions (one per row):** toggle (48 × 24, knob 12, corner 12, 36 dp tall hit area; off white
  10 %, on blue 70), navigation arrow (36 dp round button) to a sub-page, dropdown, slider (large 40 dp
  tall, corner 20), button, and a two-button "complex" action.
- **Other blocks:** descriptive text, info box, image, grid of tiles (176 × 100 dp, 16 dp apart, used
  for environments and similar), storage meter bar and category rows, search result rows and a "no
  results" state, null state.
- **Search:** a search bar above the nav (corner 20, white 10 %, focus outline blue 60), 26 dp below
  it in the full layout, 16 dp in compact.
- **Colours and type:** panel gray 80, cards and dialogs gray 70, dividers white 20 % / 10 %; H2/H3
  for page and section titles, Body 1/Body 2 for rows (all in STYLE-VALUES.md).

Not read yet: the code that picks between the old and new size sets, the `values-night` colours,
and which page opens first. These are checked against a headset capture before anything is fixed
in code.

## How Betta's code maps onto it

Betta already has the content: `SettingsPages` (pages and search index), `SettingsSection` (one
block), `SettingCatalogue` / `SettingItem` (data-driven rows), `CatalogueSection`. What changes is
the frame and the row widgets, not the data.

1. **Frame (`feature-settings`), written:** the decompiled panel shows the arrangement is two-level,
   not one nav for everything: the first page is a grid of category tiles (title and a summary line,
   four columns of 176 × 100) under a 368 × 40 search bar; a tile opens its category, whose side nav
   lists that category's sections with a round button back to the grid; the content shows one
   section under a centred toolbar title. Spec 08's fourteen pages became stock's categories
   (`SettingsPages.HOME` / `LEGACY`); old links keep working. Toolbar Back shows only after opening
   a search result, and goes to the grid, as stock does. The one-hour reopen rule is `SettingsReopen`.
2. **Row widgets (`Ui`):** one row view (icon, title, description, action slot) and Betta-drawn
   actions: toggle, arrow, dropdown, slider, button. `Ui.toggle` and `Ui.choice` become rows, so
   every catalogue item gets the stock look without touching the catalogue.
3. **Values in one place:** a `SettingsStyle` class (or theme attributes) holding the numbers above,
   named by Betta's own element names, so themes (Harbor and others) can override colours without
   touching layout.
4. **Hand-written sections** (Manage apps, Storage, About, Export and import) move onto the same row
   widgets one at a time. Storage gets the meter bar.
5. **Behaviour of each setting** follows specs 24-28 and the decompiled panel where a spec is thin,
   noted in `SETTINGS-LINEAGE.md` per item.

## Order (each its own PR into `lineage`, CI green, headset-checked before the next)

1. Frame: side nav, toolbar, content area, on the stock panel size.
2. Row and toggle widgets; catalogue sections switch to them.
3. Dropdown, slider, arrow; sub-pages.
4. Search bar over the nav.
5. Hand-written sections onto rows; Storage meter bar.
6. Capture comparison: screenshot against a stock headset capture, fix differences.

## Checks on the headset for each step

Panel opens from the dock gear on its own panel; nav switches pages; toggles change the setting and
read back after reopening; text readable at panel distance; nothing drops to Android's flat screen.
