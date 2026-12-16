# Stock shell styling values (v50) for Betta's menus and themes

Reference numbers for sizes, corner radii, colours, type and timings, read
from the v50 system shell's resource tables (SystemUX, build
`user-49845030443200410`, decompiled in quest1-DECOMP
`meta-apps/com.oculus.systemux/decompiled/resources/res/values/`:
`dimens.xml`, `colors.xml`, `styles.xml`, `integers.xml`, `anim/`).
Per the project's decomp policy, styling numbers are facts we may reuse. This
page gives only numbers, under Betta's own element names. No Meta art, strings
or class names.

**What was read:** the default `values/` tables only. **What was not read:**
the code that chooses between the two size sets below, the per-density
overrides (`values-hdpi` etc.) and the `values-night` colours. Nothing here
has been compared with a headset capture yet.

## Two size sets

Most components have two values: an older set and a newer "design system"
set, marked **new** below. The shell picks one at run time behind a feature
flag. Which one v50 uses on a Quest 1 is **not confirmed**. Spec 51's tile and
bar numbers (taken from this same table) match the older set, and the
Library tile layout file uses the older names only. Start with **old**, and
check it against a capture.

## Panels

| Element | old | new |
|---|---|---|
| Main panel size | 552 × 340 dp (full width 768 dp) | same |
| Main panel corner | 12 dp | 20 dp |
| Panel gutter (outer margin) | 24 dp | same |
| Panel toolbar height | 52 dp, 24 dp left padding | same |
| Side panel (Home) | 352 × 436 dp, corner 16, padding 20 | same |
| Dialog | 384 dp wide, content 336, padding 24, corner 12 | corner 20 |
| Dialog buttons | 154 dp wide, 12 dp apart | 164 dp wide |
| Panel colour | gray 80 `#2D2D2D` | |
| Dialog/sheet/card colour | gray 70 `#3B3B3B` | |
| Side panel colour | gray 90 `#232323` | |

## Library

| Element | value |
|---|---|
| App tile | 170 × 96 dp |
| Tile corner | 8 dp (new: 12 dp) |
| Tile icon | 48 × 48 dp (49 wide), 13 dp from top |
| Tile name | 113 dp wide box, 24 dp tall line, from 61 dp down |
| Tile footer | 44 dp (grows 4 dp on hover) |
| Tile download bar | 2 dp |
| Card width, two-pane / one-pane | 160 / 171 dp |
| Tile inner padding | 6 dp |
| Header | 64 dp tall, 16 dp from top; title 20 dp top / 33 dp bottom margin |
| Filter dropdown | 182 dp wide, 8 dp side margin |
| Search box | 356 dp wide (190 dp in compact header), corner 20 |
| System-app buttons | 144 × 82 dp |
| Rectangular button | 124 × 40 dp, 24 dp icon |
| Footer card | 90 dp tall, corner 16, 20 dp padding, 24 dp icon |
| Selected-tile outline | blue 50 `#317CF2`; pressed blue 60 `#1364E7` |
| Card hover corner | 20 dp |

## Dock (bar)

| Element | full bar | compact bar (v50 "ia" sizes) |
|---|---|---|
| Bar height | 88 dp | 68 dp |
| App icon | 48 dp, 58 dp slot | 40 dp, 50 dp slot, 48 dp hit area |
| Hover/selected ring | 52 dp, corner 10, 2 dp border | 44 dp |
| Library button slot | 63 dp | 59 dp |
| Icon button | 36 dp | |
| Nav button width | 64 dp | |
| Profile picture | 36 dp; online dot 13 dp with 2 dp border | |
| Status area width | 129 dp | 274 dp |
| Divider | 2 dp wide, 5 dp side margins, 20 dp top/bottom | 4/6 dp sides, 17 dp top/bottom |
| Badge dot | 12 dp | |
| Battery dot | 4 dp | |
| Dev tab | 88 dp wide, 6 dp padding, 21 dp end padding, 36 dp content | 93 dp |
| Dev tab buttons | 27 dp, 16 dp icons | |
| Dev tab slide | 150 ms, slides in from 50 px | |
| Call bar | 68 dp (52 dp detached) | |

## Small controls

| Element | old | new |
|---|---|---|
| Button corner | 4 dp | 20 dp (pill) |
| Card corner | 8 dp | 16 dp |
| Context menu | 210 dp wide, item 40 dp (large 48), 4 dp apart, icon 24 (large 36) | corner 16, item corner 12 |
| App menu card | 36 dp tall, corner 4 | |
| Search bar | corner 20 | |
| Text input | corner 4, padding 12 × 10, 2 dp border | corner 8 |
| Toggle switch | 48 × 24, knob 12, corner 12 | 40 wide, knob 20, knob corner 10 |
| Slider (large) | 40 dp tall, corner 20, 40 dp thumb | |
| Slider (small) | 4 dp tall, 16 dp thumb | 24 dp thumb |
| Side nav | 256 dp wide, item padding 8, 4 dp apart, 16 left; title 40 dp | item 40 dp min, corner 12 (single line 20) |
| Settings side nav item | 9 dp vertical padding, corner 8 | 22 dp padding, corner 12 |
| List item | | 64 dp min, 16 start, 12 end |
| Tooltip | corner 8, 288 × 56–140 dp | |
| Notification row corner | 8 dp | 16 dp |
| Quick settings | 26 dp margin, buttons 16 apart, tile 132 dp tall, toggle 112 wide | |
| Generic tile button | 171 × 84 dp, padding 12 | |

## Colour

Base ramps (hex; 8-digit values have alpha first):

- **Gray:** 10 `F0F0F0`, 20 `E0E0E0`, 30 `D2D2D2`, 40 `C7C7C7`, 50 `A5A5A5`, 60 `515151`, 70 `3B3B3B`, 80 `2D2D2D`, 90 `232323`, 100 `151515`
- **Blue:** 10 `D2ECFF`, 20 `ABDBFF`, 30 `76C4FF`, 40 `4F9BFC`, 50 `317CF2`, 60 `1364E7`, 70 `024ABE`, 80 `143698`, 90 `161768`
- **Green:** 40 `6BE467`, 50 `47C242`, 60 `2AA344`, 70 `098044`
- **Red:** 40 `FF5B5B`, 50 `F33939`, 60 `D72222`, 70 `B01717`
- **Orange:** 40 `FF9F67`, 50 `FC851C`
- **White with alpha:** 5 % `0CFFFFFF`, 10 % `19`, 20 % `33`, 30 % `4C`, 60 % `99`, 80 % `CC`
- **Black with alpha:** 10 % `19000000`, 20 % `33`, 50 % `7F`, 60 % `99`

Roles:

| Role | value |
|---|---|
| Panel | gray 80 |
| Card, dialog, sheet, toast, context menu | gray 70 (menu gray 60) |
| Side panel, attention bar | gray 90 |
| Primary text | gray 10 |
| Secondary text, secondary icon | white 60 % |
| Placeholder text | white 30 % |
| Icon | gray 30 |
| Divider, card separator | white 20 % / 10 % |
| Hover overlay | white 20 %; pressed white 10 % |
| Icon backing on hover / press | white 10 % / 5 % |
| Primary button | blue 70; danger red 70; secondary white 10 % (active 20 %) |
| Selected nav item, badge, progress | blue 70 |
| Selected outline, links | blue 50 |
| Search bar | white 10 %, hover 30 %, focus outline blue 60 |
| Switch off / on | white 10 % / blue 70 (hover blue 50) |
| Positive / negative | green 40 / orange 40 |
| Online dot | green 40 |
| Overlay, scrim | black 60 % |
| List row gradient | gray 90 → gray 100 (alt gray 80 → gray 90) |

## Type

| Style | size / line height |
|---|---|
| H1 | 36 / 40 sp |
| H2 | 24 / 28 sp |
| H3 | 20 / 24 sp |
| Body 1 | 14 / 20 sp |
| Body 2 | 11 / 16 sp |

The font file itself was not read. Betta keeps its own font.

## Motion

| Name | ms |
|---|---|
| instant | 0 |
| fast 1 / fast 2 | 100 / 200 |
| medium 1 / medium 2 | 300 / 500 |
| slow 1 / slow 2 | 1000 / 2500 |
| hover fade in / out | 100 / 70 |
| tooltip | 150 |
| dev tab slide | 150 |

## How to use this

- The stock Betta look on main stays the default theme. These numbers go into
  a separate theme option (and into Classic layout sizes) only after the
  current Home port has been checked on the headset.
- A value only counts once it has been compared with a headset capture. Note
  the capture here when you use one.
