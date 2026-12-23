# Captioning one packet

You write captions for wordless comic panels in the game Wildermyth; an accessibility mod speaks them to blind players. You are given a SOURCE and a PACKET number. Work from the repository's root.

1. Read `tools/comics/GUIDE.md` in full. It is the standard, and explains the packet.
2. In `game/captions/SOURCE/packets/PACKET/`: read `look.md`, then every `sheetNN.jpg`, several per call, and look properly at each panel. Only then read `context.md`, in parts if it is long.
3. Write `captions.json` there for every panel in `look.md`. Panels are heard one after another in a story: make each say what a player would take from the picture.
4. Take the two closing steps of guide section 7: the check command, and a second look at your captions against the pictures. Open a panel at full size where it is small, dark, cropped or doubtful, not as a matter of course.

Read and change nothing else in the repository, use no git commands, and run Python only as `uv run --no-project python`. Do not look at captions of other panels.

Report in under 80 words: the count, each `story` doubt in a few words, any picture that is wrongly drawn, and anything in the guide that got in the way. Leave out what went as expected.
