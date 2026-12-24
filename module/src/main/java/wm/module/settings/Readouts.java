package wm.module.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.ControlType;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.settings.Announcements;

/**
 * Every readout the mod speaks, with its parts in their default order: what
 * the menu lets the player reorder and silence. A readout's parts are the
 * kinds of the announcement parts its speakers declare.
 */
final class Readouts {
    private Readouts() {
    }

    static void declare(Announcements a) {
        a.offByDefault(AnnouncementKinds.POSITION); // "1 of 2" is there for who wants it
        for (ControlType type : ControlTypes.ALL) {
            List<String> parts = new ArrayList<String>(Arrays.asList(type.order));
            if (type.common == null) {
                parts.remove(AnnouncementKinds.ROLE); // a type with no role word
            }
            a.readout(Announcements.READOUTS, type.key, parts);
        }
        a.readout(Announcements.READOUTS, GraphBuilder.CONTAINER_READOUT,
                Arrays.asList(AnnouncementKinds.LABEL, AnnouncementKinds.ROLE));
        Parts.declare(a);
        wm.module.screens.EventParts.declare(a);
    }
}
