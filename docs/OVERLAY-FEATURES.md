# Over-game overlay: what Betta rebuilds, from the specs

The overlay is a second shell program that draws over a running app (quest1-DECOMP
spec 42). This lists its features, the spec each comes from, what Betta has, and
what blocks it. "Runtime" means it needs the Monado/Lineage compositor to draw
over a game; nothing here has been tried on a headset.

| Feature | Spec | Betta today | Blocker |
| --- | --- | --- | --- |
| Flow state machine (os dialog, exclusive dialog, keyboard, Guardian, desktop, non-modal) | 42 | `OverlayFlowController` (core, merged) | wire to a host |
| Primary package tracking | 42 | in the controller | foreground source |
| Input focus take/release | 42 | in the controller | runtime focus events |
| In-app menu (pause panel: Resume, Quit, shortcuts) | 19, 53 | `DestinationFeature` (panel) | overlay session |
| Universal bar over the app | 12, 40, 51 | dock (panel) | overlay session |
| System dialogs over an app | 18, 44 | `DialogFeature` | overlay session |
| Guardian prompts | 45, 52 | dialog host keeps Guardian dialogs | state read (spec 52 unread) |
| Toasts and notifications over an app | 13 | feature-notifications (panel) | overlay session |
| Keyboard over a game (draggable) | 30, 38, 42 | keyboard panel | overlay session |
| Hands affordance (`OVERLAY_HANDS_AFFORDANCE`) | 42 | none | runtime |
| Recenter on system-button hold | 35 | none | runtime input |
| Shell actions (`closeTopApp`, `toggleTaskBar`, `showDialog`) | 46 | partly via routing core | host |
| Captions, assistant, widgets | 23, 42, 46 | dropped on purpose | n/a |

Order: overlay session host (z-order and focus) first, then pause panel and bar,
then dialogs, toasts and keyboard on top of it.
