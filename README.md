# Wildermouth

Accessibility mod for [Wildermyth](https://store.steampowered.com/app/763890/Wildermyth/): the whole game by keyboard and speech, with support for the Omenroad and Armors and Skins DLC.

## Keys

| Key                    | Action                                                                        |
| ---------------------- | ----------------------------------------------------------------------------- |
| Arrow keys             | Move between controls, board tiles; on the map, to the land north, south, west or east |
| Q W E A D Z X C        | On the map, to the land lying that way: W north, E northeast, and round       |
| Shift+Q W E A D Z X C  | On the map, to the river or mountain range that way                           |
| S                      | On the map, every land around and exactly where it lies; on a mission's board, what stands beside the tile |
| Tab / Shift+Tab        | Next / previous group                                                         |
| Home / End             | First / last control of the group; on a mission's board, first / last column of the row |
| Alt+Up / Alt+Down      | Previous / next section, such as a version in the patch notes                   |
| Ctrl+Home              | In a mission, go to the selected hero; with none selected, the first who can act |
| Enter                  | Activate                                                                      |
| Backspace              | Character sheet of the hero or foe in focus; on the map, back the way you came |
| Ctrl+Up / Ctrl+Down    | Review: further through the buffer / back toward its start                    |
| Ctrl+Left / Ctrl+Right | Review: previous / next buffer                                                |
| ] / [                  | In a mission and on the map, next / previous category of points of interest   |
| Period / Comma         | Next / previous point in the category, nearest first                          |
| Backslash              | Points move you to them (the default), or stay and say where they lie from you |
| Slash                  | Go to the point last heard; Shift+Slash is still the game's character sheets  |
| Shift+arrows           | In a mission, skip past tiles that read the same                              |
| F1                     | Every key that does something right now                                       |
| Ctrl+Shift+M           | Mod menu: settings                                                            |
| Letters                | Type-ahead search in menus; the game's own shortcuts on the map, in missions and in stories |
| Escape                 | The game's own back or close; on the map, back to the land from its actions, heroes or calendar |

Two review buffers: **control** holds the focused thing and its details (tooltips, stats, what surrounds a tile), **log** holds what happened.

Tabs always run left to right, and open as you land on them; Tab goes on to the page.

## Screens

### Missions

Groups: the board, abilities, and the turn (goals, End Turn, menu). Points of interest are targets (while aiming), enemies, heroes, what a mystic is interfused with, goals, escape zones, rewards, hazards, doors and scenery; choosing an ability turns to its targets. An interfusion ability says what it strikes from, which is where its range is counted from; with several to choose between, the source is picked first. Each tile says what stands on it, a unit with its buffs and debuffs, a big one with its size (2x2), what covers its ground (corruption, acid, fire; the control buffer says what that does), what it costs to walk there, and where it is: column from the left, then row from the bottom. Choosing an ability moves you to the board to aim; a target says its chance to hit and its damage before you commit with Enter. Retreat does not end the mission: it opens the escape zone and says which way it lies from the selected hero, and each hero leaves on reaching it.

### Saving and loading

A save is a row: Up and Down go from save to save, Left and Right to what else can be done with it. The save's name is said on entering its row. The game erases at once, without asking.

### Campaign map

Eight keys around S step to the land lying that way, and the opposite key leads back. Where several lands lie one way, a list of them opens. A river or mountain range crossed is said first, and each land ends with the ways on from it. The next group is what can be done there. Then the heroes, and the calendar. Points of interest are goals, threats, the lands on an incursion's route in the order it comes to them, sites, unscouted land and heroes, each read with where it lies and how many lands away it is from where you set out; Backspace goes back.

### Stories

Each panel is spoken as it appears; Enter brings the next. Earlier panels stay above to read again, and choices appear below.

### Between chapters

The workshop, also a town's Craft Item on the map, is a grid, a hero a row and a slot a column. Enter on a slot lists what could fill it; moving through that list shows each item's numbers and cost, with the Legacy Points it takes where materials are short, and Enter makes it.

### The Omenroad

Up and Down go between the stops open from here, and Enter travels to one. Left goes to the stop the party is on, Right on again. A second cursor looks over the whole road and moves nobody, with the review keys while focus is on a stop: Ctrl+Right goes on, Ctrl+Left back, and Ctrl+Up and Ctrl+Down between the branches of a fork, which is said to be a choice. The mod menu can have it follow the road by itself to the next choice. Backspace reads the details of the stop it is on.

Ctrl+Space sums up the ways on from there: the fewest and the most of each kind of stop one way can hold, "Fight 3 to 4, Chest 0 to 2". Points of interest are the stops still in reach, by kind. Slash marks a stop; the stops before it then say which marks lie on the way and which a branch gives up. Ctrl+Shift+Slash clears the marks.

## Settings

Every part of what is spoken can be turned off or reordered in the mod menu. Positions ("2 of 5") are off by default; turn them on there.

## Building

Requirements: JDK 21, Gradle, and the game installed. Its jars are compiled against directly; the path is `gameDir` in `gradle.properties`.

```
gradle build     # all modules and their tests
.\deploy.ps1     # build, then install into the game folder; -Remove undoes it
.\run-dev.ps1    # run the dev copy in game\sandbox with the dev server
```
