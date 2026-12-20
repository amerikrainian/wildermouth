package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.ui.menu.DungeonModeProgressionPopup;
import com.worldwalkergames.legacy.ui.menu.DungeonModeProgressionPopup.ProgressionButton;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.module.Game;

/** The Omenroad's odes: one line each, its level turned up and down by Left and Right as its plus and minus do. */
final class OdeNodes {
    private OdeNodes() {
    }

    private static <T> T of(ProgressionButton ode, String name) {
        return Game.<T>field(ode, ProgressionButton.class, name);
    }

    /** The lines read here, for the layout reader to leave. */
    static List<Actor> pieces(DungeonModeProgressionPopup p) {
        List<Actor> out = new ArrayList<Actor>();
        Array<ProgressionButton> odes = Game.field(p, DungeonModeProgressionPopup.class, "progressionButtons");
        for (int i = 0; i < odes.size; i++) {
            out.add(odes.get(i));
        }
        return out;
    }

    static void emit(GraphBuilder b, DungeonModeProgressionPopup p) {
        for (Actor ode : pieces(p)) {
            b.addItem(ControlId.structural(CompositeKey.of("ode", OdeNodes.<String>of((ProgressionButton) ode,
                    "aspectId"))), line(p, (ProgressionButton) ode));
        }
    }

    private static int level(DungeonModeProgressionPopup p, ProgressionButton ode) {
        java.util.HashMap<String, Integer> levels = Game.field(p, DungeonModeProgressionPopup.class,
                "dungeonModeProgression");
        Integer n = levels.get(OdeNodes.<String>of(ode, "aspectId"));
        return n == null ? 0 : n;
    }

    private static NodeVtable line(final DungeonModeProgressionPopup p, final ProgressionButton ode) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.SLIDER;
        final Supplier<String> state = new Supplier<String>() {
            @Override
            public String get() {
                int level = level(p, ode);
                int max = OdeNodes.<Integer>of(ode, "maxStacks");
                List<String> said = new ArrayList<String>();
                said.add(Loc.get("ui", "ode.level", "n", level, "max", max));
                Actor effect = of(ode, "buffLabel");
                if (effect != null) {
                    said.add(Actors.ownText(effect));
                }
                if (level < max) {
                    said.add(Loc.get("ui", "ode.cost", "n", OdeNodes.<Integer>of(ode, "cost")));
                }
                while (said.remove(null)) {
                    continue;
                }
                return Actors.join(said);
            }
        };
        vt.announcements = Arrays.asList(
                NodeAnnouncement.kinded(new Supplier<String>() {
                    @Override
                    public String get() {
                        return Actors.ownText(OdeNodes.<Actor>of(ode, "label"));
                    }
                }, AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(state, AnnouncementKinds.VALUE));
        vt.stateText = state;
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return Actors.tooltip(ode);
            }
        };
        vt.onAdjust = new NodeVtable.Adjust() {
            @Override
            public void adjust(int sign, boolean large) {
                Game.call(ode, ProgressionButton.class, sign > 0 ? "tryClick" : "tryClickSubtract");
            }
        };
        return vt;
    }
}
