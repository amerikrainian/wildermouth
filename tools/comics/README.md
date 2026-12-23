# Captions for wordless comic panels

Wildermyth's comics are put together live from data, with the player's own heroes. Where a panel has no words, the mod speaks a caption written in advance.

## 1. How the mod finds a caption

1. `wm.core.comics.PanelKey` digests what a panel draws, as its author wrote it: the background and every actor's role, art, expression and place. The same drawing has the same key in any comic, campaign or mod.
2. `module/src/main/resources/locale/en/comics.json` holds caption by key. A translation is the same file under another language.
3. `wm.core.comics.Caption` puts the heroes in. `{leader}` is whoever plays that role, `{party.1}` the second of several. `{leader:face}` is the word for how they look in this telling, for faces a line of dialogue can change. Someone who is not in this telling is left out of a list of three or more, or their sentence is dropped when it is not the first.
4. With no caption, or when the first sentence cannot stand, the panel is read as who it shows and how they look: "Ana grim, Bram scared". The log says which key had none.

## 2. Adding comics

For a game update, a new campaign or a mod: put it in `game/sandbox`, then, with the sandbox running (`.\run-dev.ps1 -NoSpeech`):

```
uv run --no-project --with pillow python tools/comics/comics.py add SOURCE
```

`SOURCE` is `base`, or a folder name from `mods/builtIn` or `mods/user`. This finds the silent panels, draws them and lays out packets of those without a caption; what is captioned already is skipped. Then:

1. Write `captions.json` in each packet under `game/captions/SOURCE/packets`, by `GUIDE.md`. An agent can do a packet on its own: "Follow tools/comics/AGENT.md. SOURCE x, PACKET nn."
2. `comics.py check SOURCE PACKET` lists captions that break a rule.
3. `comics.py take SOURCE` brings them into `captions/SOURCE.json`, and `comics.py publish` into the mod.
4. `gradle build`, and reload.

`comics.py status` counts what there is. A panel's caption is rewritten by editing `captions/SOURCE.json` and publishing.

## 3. Panels that are silent only in some tellings

Lines are templates, `<leader.mf:his/her>`, and some come to nothing for some heroes. Such panels are found, drawn silent and captioned like the rest; the caption is spoken only when the panel really has no words. Where a template can change a hero's face even so, the packet says "(varies)".

Events also change heroes' bodies. The planner reads those changes from the event, the stand-in is drawn with them, and the packet says what is new.

## 4. Review by a sighted reader

```
uv run --no-project --with pillow python tools/comics/review.py pack SOURCE OUT.zip doubts
uv run --no-project python tools/comics/review.py merge SOURCE ANSWERS.json
```

The zip is one page with its pictures. Answers with a note, a doubt or a changed set of heroes are held for a decision; the rest are applied. Publish afterwards.

## 5. Files

- `comics.py`: finding, drawing, packets, checks, publishing.
- `review.py`: the reviewer's page.
- `GUIDE.md`: how a caption is written. `AGENT.md`: what an agent doing a packet is told.
- `captions/SOURCE.json`: the captions, with where each comes from, its status and any doubt. The source of `comics.json`.
- `devrepl/src/main/java/wm/devrepl/ComicRender.java`: the drawing, by the game's own comic editor.
