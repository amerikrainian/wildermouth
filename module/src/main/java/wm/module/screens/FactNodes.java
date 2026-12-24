package wm.module.screens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import wm.contracts.WmLog;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.settings.Announcements;
import wm.module.settings.ModSettings;

/** A node that speaks named facts, as the page of its readout arranges them. */
final class FactNodes {
    private FactNodes() {
    }

    /** Facts worded as a readout has them. */
    interface Facts {
        Map<String, String> of(String id);
    }

    /**
     * readout: its full id; live: those of its parts that are said again, together, when one changes, or null;
     * buffer: its page of the control buffer, or null.
     */
    static void give(final NodeVtable vt, final String readout, final Facts facts, List<String> live, String buffer) {
        vt.readout = readout;
        vt.announcements = new ArrayList<NodeAnnouncement>();
        for (final String part : ModSettings.get().announcements.parts(readout)) {
            if (wm.core.graph.AnnouncementKinds.POSITION.equals(part)) {
                continue; // the navigator's to count
            }
            NodeAnnouncement said = new NodeAnnouncement(new Supplier<String>() {
                @Override
                public String get() {
                    return kept(vt, facts, readout).get(part);
                }
            }, live != null && live.contains(part), part);
            said.liveGroup = said.live ? "facts" : null;
            vt.announcements.add(said);
        }
        vt.buffer = buffer;
        if (buffer != null) {
            final String page = Announcements.BUFFERS + "." + buffer;
            vt.head = new Supplier<Map<String, String>>() {
                @Override
                public Map<String, String> get() {
                    return new HashMap<String, String>(facts.of(page));
                }
            };
        }
    }

    // Each part asks for them all: they are looked up once a frame.
    private static NodeVtable keptFor;
    private static long keptAt;
    private static Map<String, String> kept;

    private static Map<String, String> kept(NodeVtable vt, Facts facts, String readout) {
        long now = wm.contracts.Dispatcher.frameCount();
        if (keptFor != vt || keptAt != now) {
            try {
                kept = facts.of(readout);
            } catch (RuntimeException e) {
                WmLog.error("the facts of a " + readout + " failed", e);
                kept = new HashMap<String, String>();
            }
            keptFor = vt;
            keptAt = now;
        }
        return kept;
    }
}
