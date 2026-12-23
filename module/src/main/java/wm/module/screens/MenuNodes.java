package wm.module.screens;

import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;

/** The controls of the mod's own menus. On each, Backspace goes back a page, as Escape does. */
final class MenuNodes {
    private final GraphBuilder b;
    private final Runnable back;

    MenuNodes(GraphBuilder b, Runnable back) {
        this.b = b;
        this.back = back;
    }

    void button(ControlId id, String label, Runnable run) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        vt.announcements = Arrays.asList(NodeAnnouncement.kinded(text(label), AnnouncementKinds.LABEL));
        vt.onActivate = run;
        add(id, vt);
    }

    void toggle(ControlId id, String label, final BooleanSupplier on, Runnable flip) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.TOGGLE;
        Supplier<String> value = new Supplier<String>() {
            @Override
            public String get() {
                return Loc.get("ui", on.getAsBoolean() ? "state.checked" : "state.unchecked");
            }
        };
        vt.announcements = Arrays.asList(NodeAnnouncement.kinded(text(label), AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(value, AnnouncementKinds.VALUE));
        vt.stateText = value;
        vt.onActivate = flip;
        add(id, vt);
    }

    void field(ControlId id, String label, com.badlogic.gdx.scenes.scene2d.ui.TextField f) {
        NodeVtable vt = new NodeVtable();
        Supplier<String> value = ActorNodes.field(vt, f);
        vt.announcements = Arrays.asList(NodeAnnouncement.kinded(text(label), AnnouncementKinds.LABEL),
                NodeAnnouncement.kinded(value, AnnouncementKinds.VALUE));
        add(id, vt);
    }

    void add(ControlId id, NodeVtable vt) {
        vt.onSecondary = back;
        b.addItem(id, vt);
    }

    static Supplier<String> text(final String said) {
        return new Supplier<String>() {
            @Override
            public String get() {
                return said;
            }
        };
    }
}
