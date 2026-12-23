package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.ui.menu.DungeonAchievementsDialog;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.module.Game;

/**
 * The Omenroad's hall of fame, all of it pictures: a frame for each title,
 * with the hero who holds it once one has earned it; a shelf of what the
 * bosses beaten left; and a book for every few levels of peril. A frame is a
 * button only where there is a hero to choose for it.
 */
final class FameNodes {
    private FameNodes() {
    }

    static void emit(GraphBuilder b, DungeonAchievementsDialog p) {
        Object hall = Game.field(p, DungeonAchievementsDialog.class, "rewards");
        if (hall == null) {
            return;
        }
        Array<?> frames = Game.field(hall, hall.getClass(), "pictureFrames");
        for (int i = 0; i < frames.size; i++) {
            Actor frame = (Actor) frames.get(i);
            Array<?> earned = Game.field(frame, frame.getClass(), "possibleLegacyEntities");
            boolean held = Game.field(frame, frame.getClass(), "legacyEntity") != null;
            // Its tip: the title, who holds it, and what they did for it, or what it takes.
            List<String> tip = Actors.tooltip(frame);
            int named = Math.min(tip.size(), held ? 2 : 1);
            List<String> said = new ArrayList<String>(tip.subList(0, named));
            // The number on the frame, drawn where there is a choice.
            if (earned.size >= 2 || earned.size == 1 && !held) {
                said.add(Actors.clean(earned.size == 1 ? Game.ui("dungeonModeAchievements.heroesQualifiedSingular")
                        : Game.ui("dungeonModeAchievements.heroesQualified", String.valueOf(earned.size))));
            }
            NodeVtable vt = node(said, tip.subList(named, tip.size()), earned.size > 0 ? frame : null);
            vt.subject = Game.field(frame, frame.getClass(), "legacyEntity");
            b.addItem(id("frame", i), vt);
        }
        Array<?> trophies = Game.field(hall, hall.getClass(), "bossTrinkets");
        for (int i = 0; i < trophies.size; i++) {
            Actor trophy = (Actor) trophies.get(i);
            if (trophy.isVisible()) {
                NodeVtable vt = node(Actors.tooltip(trophy), new ArrayList<String>(), null);
                Object what = Game.field(trophy, trophy.getClass(), "bossTrinket");
                String item = what == null ? null : Game.<String>field(what, what.getClass(), "itemId");
                vt.subject = item == null ? null : new Looks.Kind(item, null);
                b.addItem(id("trophy", i), vt);
            }
        }
        for (int peril : new int[] {1, 5, 10, 15, 20}) {
            Actor book = Game.field(hall, hall.getClass(), "book" + peril);
            if (book != null && book.isVisible()) {
                b.addItem(id("book", peril), node(Arrays.asList(Loc.get("ui", "fame.peril", "n", peril)),
                        new ArrayList<String>(), null));
            }
        }
        new ActorNodes(b, "fame").emit(Blocks.of(p.getDisplay(), Arrays.<Actor>asList((Actor) hall)));
    }

    private static ControlId id(String kind, int n) {
        return ControlId.structural(CompositeKey.of("fame", kind, n));
    }

    private static NodeVtable node(List<String> said, List<String> more, final Actor click) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = click == null ? ControlTypes.TEXT : ControlTypes.BUTTON;
        vt.announcements = Arrays.asList(ActorNodes.part(Actors.join(said), AnnouncementKinds.LABEL));
        final List<String> details = new ArrayList<String>(more);
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return new ArrayList<String>(details);
            }
        };
        vt.onActivate = click == null ? null : new Runnable() {
            @Override
            public void run() {
                Actors.click(click);
            }
        };
        return vt;
    }
}
