# Descriptions of how things look

Ctrl+X says what the thing under the cursor looks like: an item, a creature, a hero, a prop on the board. Items, creatures and what can become of a body are described in advance; a hero is put together from those in play.

## 1. How the mod finds a description

`module/src/main/resources/locale/en/looks.json` holds them by key. A translation is the same file under another language.

- `item.ID`: an item, a phrase that can follow "wears" or "carries".
- `creature.ART`: a creature, by the name of its picture, which several creatures may share.
- `part.ART`: one part of a creature put together at random (the drauven). `creature.NAME_body` has what they all share.
- `theme.THEME.PIECE` and `theme.THEME.PIECE.SKIN`: a transformation, and the other looks a player can choose for it. The left limb's stands for the right one.
- `prop.PICTURE`: what stands on a mission's board, by the picture it has now, so that a lamp lit and put out are two. Props whose name says it all (`PLAIN` in `looks.py`, and those with an empty description) are "unavailable", and the log does not mind.
- `body.ASPECT`: whatever else changes a body: prosthetics, scars, pets.

`wm.core.looks.Look` puts in the colors: `{primary}`, `{secondary}`, `{hair}`, `{skin}`, `{trim}`, `{side}`. `wm.module.screens.Looks` finds what the focused control is about and puts heroes together; heads, faces, hair and beards are the `part.*` strings of `ui.json`. Nothing found is "unavailable", and the log says which key had no description. An empty description means there is nothing to see, and is passed over.

A screen whose control draws no figure and carries no item says what it is about with `vt.subject`.

## 2. Adding to them

For a game update or a mod: put it in `game/sandbox`, then, with the sandbox running (`.\run-dev.ps1 -NoSpeech -Dlc`):

```
uv run --no-project --with pillow python tools/looks/looks.py add [MOD,MOD]
```

The built-in campaigns are always included; name mods from `mods/user`. This draws everything and lays out packets of what has no description yet. Then:

1. Write `descriptions.json` in each packet under `game/looks/packets`, by `GUIDE.md`. An agent can do one on its own: "Follow tools/looks/AGENT.md. PACKET: weapon01."
2. `looks.py check PACKET` lists what breaks a rule.
3. Have creatures, armor, parts and props looked at a second time, by someone else: "Follow tools/looks/CHECK.md. PACKET: creature01." About a third had a detail wrong the first time, and one in seventeen after.
4. `looks.py take` brings them into `descriptions`, and `looks.py publish` into the mod.
5. `gradle build`, and reload.

Props come from the game's own pictures: `looks.py props` and `looks.py packets` lay out new ones with nothing running.

`looks.py status` counts what there is. To reword one, edit it in `descriptions` and publish.
