# Captioning wordless comic panels

A caption is spoken to a blind player in place of a panel that has no words. It says what a sighted player would take from the picture at a glance.

The examples here are invented, not from the game, so that the guide can be tried on any panel.

## 1. Your packet

A packet is a folder of panels from whole events, in story order.

1. `sheetNN.jpg` holds four panels, each under its number in red, with the panels before and after it small on the right. Caption the numbered one.
2. `look.md` says which hero stands at which x position.
3. `context.md` has the game's labels for the expressions, the art that is drawn, and the dialogue around each panel.
4. `../../panels/NNNN.png` is one panel at full size. Open it for small or dark faces, silhouettes, anything cropped, and when `context.md` lists a `figure:` that you do not see.

Read `look.md` and look at the sheets before opening `context.md`. Labels and dialogue help to understand a picture; they are not a substitute for looking at it.

The heroes are stand-ins, dressed by chance. A stand-in for a role that the story fills as it goes, such as an `npc` or a `monster`, may be quite unlike the real one: another age, another kind of creature. Where `context.md` says a hero has just changed, with wings, a tail or another creature's head, that is the news of the panel: say it the first time it can be seen. A change that only the dialogue tells of, such as a hero made young again, is not drawn on the stand-in but is on the player's hero, so say that too.

## 2. What to say

1. Who is there, what they are doing or feeling, and where, if the place is new or has changed since the panel before.
2. What matters to the story comes first. Leave out lighting, scenery and props that change nothing.
3. One or two short sentences, 220 characters at the very most. Present tense, plain words.
4. A panel that follows another in the same action should say what is different: "The boat drifts closer", not the whole lake again.
5. Alternatives of one panel, where only one is ever shown, keep the same wording but for what differs. The same picture in another comic gets the same caption.
6. With four or more heroes, say what the group does, then single out one or two who differ.
7. Small parties leave roles empty, above all `volunteer2`, `hero3`, `hero4` and their like, and the panel is then drawn without them. Never count heroes: "the heroes", not "the five heroes". Put what matters, and whoever `look.md` puts to the fore, in the first sentence; put the others in a later sentence of their own, or in a list with commas, "{leader}, {hero3} and {hero4}". The mod drops a list entry or a later sentence for someone who is not there.
8. A comic drawn in faded colours is captioned like any other; do not call it a memory.
9. Where `context.md` says the background is only an example, do not name the place or the kind of land: "outdoors", or nothing.
10. If a panel is only scenery, the scenery is the content: say what has changed, such as the time of day.

## 3. People

1. Name a hero by role in braces, exactly as the packet gives it: `{leader}`, `{volunteer2}`. The player's own hero's name goes there.
2. The heroes drawn are stand-ins. Never mention their looks, clothes, weapon, age or gender. Use "they" and "them", or repeat the name.
3. Name only heroes who can be seen. Skip one who is cropped to a sliver.
4. Bystanders, such as `npc` and `folk1`, are named by role when the dialogue around them names them or they speak; `{npc}` becomes whatever the game calls them. A crowd of them is described: "three townsfolk". Never by weapon or clothes: those vary too. In a comic that stands alone, `{npc}` by role is right.
5. The player knows the game's peoples and fights them, so name the kind wherever the art shows it: a Gorgon (`figure:gorgon/...`), a Drauven, a Morthagi, a Thrixl, a Deepist (`figure:cultist/...`). The kind may also show in names like `morthagi_...`, wreckage included. A people met only in one campaign, such as the Enduring, is named once the dialogue has named it. Not even a comic that stands alone needs them described from nothing. A character with a name of their own gets it once the dialogue in the packet has given it; before that, and in comics that stand alone, describe them. For a named character who is not one of the heroes, "he" or "she" is right when the dialogue uses it; the check will flag it, and may be ignored. This never goes for anyone with a marker: an `{npc}` may be a man in one telling and a woman in the next, and a stand-in's pronouns in the dialogue mean nothing. When the dialogue plainly gives a role's holder a fixed name, as with a `legend`, use the name.
6. A `{monster}` or `{attacker}` role can be any creature: say "the monster", without the marker, and nothing about its body.
7. Someone out of the picture is not named, even when it is plain who is being looked at: "at someone out of view".
8. If the game hides who a figure is, as with a silhouette, do not give it away. Do compare its outline with the art listed for the panel: a held weapon can pass for a claw, and a creature's tail end for its head.
9. When a hero is using a weapon, say what they do and not what with: "lunges", "braces to fight".

## 4. Faces

1. Describe the face that is drawn. The label is the game's name for the expression, and a sighted reader never sees it: a face labelled "grim" often reads as angry.
2. Where the face and the label pull apart, use words true of both: "glowers", "stares, wide-eyed". Where no words are true of both, follow the face.
3. Check where the eyes and the head point. Up or down, at whom, or at nothing in view. When two people face each other, say so: "{leader} smiles at {hunter}, who scowls back." The commonest slip is a figure in the background said to watch the one in front, whose head is in fact turned away: check each before writing "looks on" or "the heroes gaze".
4. Where `context.md` gives a hero's label as "(varies)", their face differs from one telling to the next: do not say what feeling you see on that one hero. Say what they do, and where the look matters let the mod say it: `{hook2:face}` becomes the word for the face in this telling, as in "{hook2} looks {hook2:face}." or "{hook2} turns to {hook}, {hook2:face}." It can be any of grim, interested, skeptical, doubtful, angry, happy, playful, sad, scared, surprised and the like, so the sentence must bear them all. Everyone else is as drawn, and is described as usual, without this marker.
5. A face labelled "default" is the stand-in's own resting look, a smirk on one and a frown on another, and the player's hero has a different one: give no feeling for it.
6. "Silent only in some tellings" means the panel has words in others. Write for the silence; never repeat or hint at the words.
7. Do not make a list of who looks at whom. Say what passes between them: "{leader} and {hothead} glare at each other while {healer} stares at the floor", not three sentences of gazes.

## 5. Do not invent

1. A panel is a still. Say that something moves only when the picture shows it: motion lines, a leap, something in mid-air. A figure that is merely there "looms" or "stands"; it does not "turn".
2. Do not explain motives, or tell what happens next.
3. When unsure, say less, and record the doubt. Its kind is `story` if the wrong answer would change what the player thinks is happening: who is there, what a thing is, inside or outside, alive or dead. Otherwise it is `detail`: a shade of feeling, an exact gaze. Most doubts are details. Have none where you have none.

## 6. Examples

- Good: "{leader} kneels at the well, peering down." Poor: "{leader}, a tall woman in a red cloak, looks sad because the well is dry."
- Good: "A lantern swings from the empty boat." Poor: "A beautiful moonlit night scene with a boat, some reeds, two rocks and a lantern."
- Good: "{hothead} and {coward} trade a worried look." Poor: "Two people look at each other."

## 7. What to hand in

`captions.json` in the packet's folder, every panel in `look.md`, by number:

```json
{
 "0012": {"caption": "{leader} kneels at the well, peering down.", "doubt": null},
 "0013": {"caption": "Something pale floats in the water.", "doubt": {"kind": "story", "why": "could be a body or a sack"}}
}
```

Then:

1. Run `uv run --no-project python tools/comics/comics.py check SOURCE PACKET` from the repository's root and mend what it lists.
2. Go over your captions once more against the pictures, asking only: is that where they look, is that what the face shows, is every named hero in the picture?

## 8. Checking

A checker first looks at the pictures without the captions and notes who is there, where they look, what they feel and what moves. Then it reads the captions, by these rules:

1. The checker's own first reading of a face counts. If the caption's feeling differs from it, look again; "grim" against "angry" is a difference.
2. "Looks on" and the like hide where someone looks. Say where, if it matters to the scene.
3. Outlines and held objects are compared with the art listed in `context.md`.
4. Fix what is plainly wrong. Leave wording alone that is merely not what the checker would have written.
