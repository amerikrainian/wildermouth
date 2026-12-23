# Wildermouth

Accessibility mod for [Wildermyth](https://store.steampowered.com/app/763890/Wildermyth/).

## Keys

| Key                    | Action                                                                                                     |
| ---------------------- | ---------------------------------------------------------------------------------------------------------- |
| Arrow keys             | Move between controls, board tiles; on the map, to the land north, south, west or east                     |
| Q W E A D Z X C        | On the map, to the land lying that way: W north, E northeast, and round                                    |
| Shift+Q W E A D Z X C  | On the map, to the river or mountain range that way                                                        |
| S                      | On the map, every land around and exactly where it lies; on a mission's board, what stands beside the tile |
| Tab / Shift+Tab        | Next / previous group                                                                                      |
| Home / End             | First / last control of the group; on a mission's board, first / last column of the row                    |
| Alt+Up / Alt+Down      | Previous / next section, such as a version in the patch notes                                              |
| Ctrl+Home              | In a mission, go to the selected hero; with none selected, the first who can act                           |
| Enter                  | Activate                                                                                                   |
| Backspace              | Character sheet of the hero or foe in focus; on the map, back the way you came                             |
| Ctrl+Up / Ctrl+Down    | Review: further through the buffer / back toward its start                                                 |
| Ctrl+Left / Ctrl+Right | Review: previous / next buffer                                                                             |
| ] / [                  | In a mission and on the map, next / previous point of interest, nearest first                              |
| Shift+] / Shift+[      | In a mission, next / previous kind in the category, such as every barrel                                   |
| Ctrl+] / Ctrl+[        | Next / previous category                                                                                   |
| Comma / Period / Slash | Next hero, enemy, other thing that matters; Shift, the previous. The mod menu changes what each finds      |
| Shift+Backslash        | Points move you to them (the default), or stay and say where they lie from you                             |
| Backslash              | Go to the point last heard.                                                                                |
| Shift+arrows           | In a mission, skip past tiles that read the same                                                           |
| F1                     | Every key that does something right now                                                                    |
| Ctrl+Shift+M           | Mod menu                                                                                                   |
| Escape                 | back or close                                                                                              |

## Building

Requirements: JDK 21, Gradle, and the game installed. Its jars are compiled against directly; the path is `gameDir` in `gradle.properties`.

```
gradle build     # all modules and their tests
.\deploy.ps1     # build, then install into the game folder; -Remove undoes it
.\run-dev.ps1    # run the dev copy in game\sandbox with the dev server
```
