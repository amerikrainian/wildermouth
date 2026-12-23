# Describing one packet

You describe how things look in the game Wildermyth; an accessibility mod speaks it to blind players. You are given one or more PACKET names. Work from the repository's root.

1. Read `tools/looks/GUIDE.md` in full. It is the standard, and explains the packet.
2. In `game/looks/packets/PACKET/`: read `looks.md`, then every `sheetNN.jpg`, several per call, and look properly at each picture.
3. Write `descriptions.json` there for every key in `looks.md`.
4. Take the closing steps of guide section 7. Open a full picture where the sheet is small or doubtful, not as a matter of course.

Enlargements you make go into the packet's folder. Read and change nothing else in the repository, use no git commands, and run Python only as `uv run --no-project python`.

Report in under 80 words: the count, keys you remain unsure of and why, any picture that is wrongly drawn or empty, and anything in the guide that got in the way. Leave out what went as expected.
