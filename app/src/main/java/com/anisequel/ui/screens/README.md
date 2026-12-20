# `ui/screens/` — one directory per destination

A *destination* is a place a reader can be sent and come back from: the dashboard, a
profile, a studio, a settings tab, a tier board. Each gets a directory holding its
screen file **and everything only that screen draws**.

The rule that decides placement: **would this file move if the destination moved?** If
yes, it belongs in the destination's directory. If it would be dragged along no matter
where you go, it is shared and belongs in `ui/components/`.

## Where things go

| Path | Holds |
|---|---|
| `screens/dashboard/` | `DashboardScreen.kt` and the files only it draws (header, arriving card/section/layout, state views). |
| `screens/library/` | `LibraryScreen.kt` plus the Nova library screen, cards, badges, chrome, filter sheet and skeleton. |
| `screens/login/` | `LoginScreen.kt`, the hero, OAuth and username cards, dialogs and first-run setup. |
| `screens/nextup/` | The Next Up deck, picker, collections, filter sheet, swipe and ViewModel. |
| `screens/notifications/` | Notification centre, activity/media/thread screens, cards, rows, skeleton and unread pill. |
| `screens/nova/` | Nova home, search, schedule and Other screens with their pieces, skeletons and shortcuts. |
| `screens/profile/` | `UserProfileScreen.kt`, its four tabs (Home, Activity, Stats, Social) plus the borrowed List tab on other profiles, activity/comments sheets, messages and chart components. |
| `screens/recommend/` | Recommendation screen, preference/narrowing panels, cards, media sheet and ViewModels. |
| `screens/settings/` | `SettingsScreen.kt`, the hub shelf, search, section cards/pages and settings tabs. |
| `screens/studio/` | `StudioScreen.kt` and its header, shelves and title cards. |
| `screens/tier/` | The tier list, the board, the library and the placement sheets. |

## Rules

- **The screen file lives with its parts.** `profile/`, `studio/`, `tier/` and the
  other destination directories all keep their screen file inside the directory. A screen file at
  `screens/` root with its components in a subdirectory is the one arrangement to
  avoid — it reads as though the screen belongs to no destination.
- **A screen holds no `NavController`.** Every "go somewhere" is a callback the caller
  supplies. `ProfileDestination`, `StudioScreen` and `DashboardScreen` all work this
  way, and it is why the same screen can be reached from three different routes.
- **A `ModalBottomSheet` drawn by a tab is a bug.** `AnimatedContent` disposes the
  outgoing tab when its transition ends, and a sheet is its own window — so it is torn
  down with the tab, mid-sentence, draft included. Both sheets on the profile are
  therefore drawn by `UserProfileScreen`, as siblings of the tab content.
- **Hoist anything that must survive a tab switch.** Scroll states, sheet state, and
  which sub-section is open all die with the tab otherwise.