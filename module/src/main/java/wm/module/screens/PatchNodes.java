package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.worldwalkergames.legacy.ui.menu.PatchNotesDialog;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.module.Game;

/**
 * The game's change log, drawn a version at a time as one block of text: here a
 * line for the version, then one for each note. Each version is a region, so
 * the region keys go from one to the next.
 */
final class PatchNodes {
    private PatchNodes() {
    }

    /** The page the notes are on, or null while they are being read from disk. */
    static Actor page(PatchNotesDialog p) {
        ScrollPane scroll = IntervalNodes.find(p.getDisplay(), ScrollPane.class);
        return scroll == null ? null : scroll.getActor();
    }

    static void emit(GraphBuilder b, PatchNotesDialog p, Actor page) {
        PatchNotesDialog.PatchInfo[] patches = Game.field(p, PatchNotesDialog.class, "allPatchInfo");
        int at = -1;
        String heading = null;
        for (Actor a : ((Group) page).getChildren().toArray()) {
            String raw = a instanceof Label ? ((Label) a).getText().toString() : null;
            if (raw == null) {
                continue;
            }
            if (patches != null && at + 1 < patches.length && raw.equals(patches[at + 1].name)) {
                at++;
                heading = raw;
            } else if (heading != null && raw.equals(patches[at].content)) {
                b.setRegion("patch" + at);
                line(b, "patch" + at, heading);
                List<String> notes = notes(raw);
                for (int i = 0; i < notes.size(); i++) {
                    line(b, "patch" + at + "." + i, notes.get(i));
                }
                heading = null;
            } else if (heading != null) {
                heading = Actors.join(Arrays.asList(heading, raw)); // "Unread"
            } else {
                b.setRegion(null);
                line(b, "after", raw);
            }
        }
        b.setRegion(null);
    }

    // The log is wrapped by hand: a line that goes on from the one above is indented.
    private static List<String> notes(String text) {
        List<String> out = new ArrayList<String>();
        for (String line : text.split("\n")) {
            String words = line.trim();
            if (words.isEmpty()) {
                continue;
            }
            if (!out.isEmpty() && Character.isWhitespace(line.charAt(0))) {
                out.set(out.size() - 1, out.get(out.size() - 1) + " " + words);
            } else {
                out.add(words);
            }
        }
        return out;
    }

    private static void line(GraphBuilder b, String key, String text) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TEXT;
        vt.announcements = Arrays.asList(ActorNodes.part(text, AnnouncementKinds.LABEL));
        b.addItem(ControlId.structural(CompositeKey.of("patch", key)), vt);
    }
}
