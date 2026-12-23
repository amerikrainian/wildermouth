# Checking one packet

You check descriptions of game art in Wildermyth, which an accessibility mod speaks to blind players. About a third of the crowded ones (creatures, armor, parts) and a sixth of the props had a detail wrong before this step. You are given PACKET names. Work from the repository's root.

1. Read `tools/looks/GUIDE.md`, the standard they were written to.
2. In `game/looks/packets/PACKET/` read `looks.md` and `descriptions.json`. Then open the full picture of every key, several per call, at `game/looks/` plus its path in `looks.md`; for armor open the second view too, the same name with `@2` before `.png`.
3. Take each description claim by claim against its picture: every color, count, material, garment, and what is held. What went wrong before:
   - the color of one part given to the whole garment, blade or body
   - a large dyed area left out, or named as a fixed color
   - counts: wings, legs, horns, eyes
   - "spike", "collar", "skull" for shapes that are something else: flared shoulder guards are not a collar
   - skin color, and whether a face is masked, hooded or bare
   - something striking left out, such as gears, bone or metal parts
   - for props: loose plurals ("skulls" for one skull, "dozens" for seventeen), wood for stone or brick for rough rock, a mace for a hammer, eyes or gems that glow called dark, and the largest part of the thing left out for its small ones
4. An empty text means the name says it all: leave it. Correct what is wrong in `descriptions.json`, and nothing else: leave wording that is right as it is, and keep the length down. Then run `uv run --no-project python tools/looks/looks.py check PACKET`.

Change nothing else in the repository, use no git commands, and run Python only as `uv run --no-project python`.

Report in under 80 words: how many checked, how many corrected, and those you remain unsure of.
