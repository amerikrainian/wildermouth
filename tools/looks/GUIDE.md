# How to describe a look

A player who cannot see presses a key on a thing and hears what it looks like: a weapon in the workshop, a beast on the board, a hero's changed arm. They already know its name, its kind and its numbers. Tell them what a sighted player sees and they do not.

## 1. What you are given

A packet has `looks.md`, a line for each thing with its key, sheet, full picture and what the game calls it; and `sheetNN.jpg`, the pictures under their keys. A full picture is at `game/looks/` plus the path in the line.

Items and transformations are drawn twice:

- on the left, on a man whose own two colors are **red** (primary) and **blue** (secondary)
- on the right, on a woman whose own two are **green** (primary) and **magenta** (secondary)

What is red on the left and green on the right takes the hero's first color: write `{primary}`. Blue and magenta: `{secondary}`. What looks the same in both has its own color: name it. `looks.md` says which of the two a thing takes, if any; a thin layer of dye may be hard to see. Color over dark or shaded parts still counts: deep red against deep green is `{primary}`.

## 2. Every description

- **The picture, not the name.** The name and the game's words help you recognise what you see; do not repeat them, and do not claim what they say and the picture does not show.
- **What stands out first.** Shape and material, then color, then one or two telling details. Nobody wants an inventory: it is heard, not skimmed, and a hero's gear is heard all at once. The lengths below are ceilings. Most weapons and trinkets do well with 60 to 100 characters, armor with 100 to 150, creatures with 120 to 200.
- **What tells it from its neighbours.** Tiers of one weapon come together: each must stand by itself, and say what is new about it: longer, barbed, glowing. Never "like the last one" or "now with".
- **Plain words.** No praise ("beautiful", "impressive"), no guessing at history or powers, no "appears to be". If you cannot tell what a detail is, say its shape and color, or leave it out.
- **Not the picture itself**: no poses, angles, left or right of the frame, "drawn", "shown". Do not mention the stand-in who wears it.
- A lit part "glows" only if it is drawn giving off light.

## 3. By kind

**Weapons and off-hand things** (`weapon`), **trinkets** (`augment`): one phrase that could follow "carries" or "wears". Small first letter, no full stop, under 150 characters (trinkets 130). Start with a, an, two, or the material.

- `a crossbow of pale ice, its limbs jagged like frost, on a deep blue stock`
- `a short sword with a plain steel blade, the grip wrapped in {primary} cord`

Say what kind of thing it is, more exactly than the game does where you can: a cleaver, a war fan, a hatchet.

**Armor** (`armor`): one phrase that could follow "wears", under 220 characters. It is told of men and women alike: cover what both pictures share, and where they differ (a skirt for trousers) leave it out or say the wider word. The main garment first, then its trim, then arms and legs if they are telling. Where `looks.md` says `trim silver,gold`, the player chooses the metal: the left picture has silver, the right gold. Write `{trim}` for it, as in `{trim} pauldrons`.

- `a knee-length brown leather tunic over a {secondary} shirt, with {primary} trim and tall buckled boots`

**Creatures** (`creature`): one or two sentences, under 260 characters, starting with a capital. What sort of body, how it stands if that is its nature (on four legs, hunched), then its most striking features and colors. Say size only if the picture shows it against something.

- `A hulking blue-gray figure with a single long horn, a blindfold over the eyes and a rust-colored mantle. It swings a club made from a beast's skull.`

**Parts of a creature** (`part`): drauven are put together at random from a body and parts. The body, a `creature`, is described with what every one of them has. A part is one small phrase to follow "with", under 90 characters: `two long curved horns`, `a striped feather crest`. The picture has the whole body with the part on it: compare it with the body's own, `game/looks/creature/NAME_body.png`, and describe only what the part adds.

**Transformations** (`theme`): what has become of that part of a hero, one or two sentences, under 170 characters, starting with a capital. Where `looks.md` names the hero's `hair` or `skin` among the colors it takes, use `{hair}` or `{skin}`. Anything left, an arm, a leg, an eye, stands for the right one too: write `{side}`, as in `The {side} arm`. Do not write "their", "his" or "her": "The head is a crow's, ...".

- `The {side} arm is a bear's, thick with dark brown fur, the paw ending in long pale claws.`

**Other changes to a body** (`body`): the same rules as transformations, for prosthetics, bandages, scars, pets and the like. Some change the whole figure, and the stand-in shows through behind it: describe the new figure only. A pet is an animal at the hero's side or shoulder: say what it is and where.

**Props** (`prop`): things that stand on a mission's board. The player hears the name, "Cabinet", and presses the key to learn what the name leaves out. One phrase, small first letter, no full stop, under 150 characters, no markers.

- Say what makes this one itself: what is on its shelves, what a statue is of, what a shrine is made of, whether a lamp or a forge is lit. `a tall cabinet of curiosities: jars, a skull and a brass scale behind glass`
- **Where the name says it all, give an empty text.** A plain table called "Table", a bucket called "Bucket". Better nothing than a color for its own sake: the key then says there is none.
- One of several under a name must be told from the others: a player who looks at two cabinets should hear two cabinets.
- Lit and unlit, full and empty, whole and broken come as pictures of their own, often next to each other: say which this is.
- Size and shade vary in play: name plain colors, and no sizes but tall, low, broad.
- "Set Piece" is the game's word for a great scene in one picture: say what it shows.

## 4. Color markers

`{primary}`, `{secondary}`, `{hair}`, `{skin}` and `{trim}` become words such as "deep brown", "gold" or "near orange". Always follow one with the thing it colors: `belted in {primary} cloth`, not `belted in {primary}`. `a {primary} stone` is right, and the mod makes the a into an where the color needs it. Put no "light" or "dark" before one, nor join it with a hyphen.

Creatures and their parts take no markers.

Use a marker only for a part big enough to be worth the word. If the dye shows only as a tinge, name what stays the same.

## 5. American spelling

color, gray, armor.

## 6. Nothing to see

Where a thing changes nothing that can be seen, give it an empty text, `""`: it is then passed over in silence. Say in your report which these are: some are drawn only on a hero of another class, and need their art looked up in `assets/figures/images/human`.

## 7. Closing steps

1. Write `descriptions.json` in the packet's folder: one object, key to description, for every key in `looks.md`, keys exactly as there.
2. Run `uv run --no-project python tools/looks/looks.py check PACKET` and deal with each line. A line may be wrong: "names a color the stand-ins are dyed" is only a question.
3. Go through the sheets again with your descriptions beside them. For each, ask: is anything said that is not there? Is a color that changes between the two pictures named as if it were fixed? Would a player tell this one from the next?
