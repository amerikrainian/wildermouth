package wm.core.buffers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import wm.contracts.WmLog;
import wm.contracts.speech.TextFilter;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.GraphAnnouncer;
import wm.core.graph.GraphNode;
import wm.core.graph.NodeAnnouncement;

/**
 * The control buffer's lines for a focused node: its head line (the state,
 * label, value parts of its readout, never the role word or the "n of m"
 * position), then one line per description part
 * ({@link AnnouncementKinds#TOOLTIP}), then the vtable's
 * {@link wm.core.graph.NodeVtable#details}, one line each. A detail that
 * only repeats the head line, a head part or a comma-separated piece of one
 * (an item tooltip whose title is the item's name, through markup or not) or
 * an earlier detail is folded; blank lines are dropped. Read live on every
 * buffer keypress. A node with a buffer page ({@link NodeVtable#buffer}) has
 * what the player set there instead, in their order. What is silenced in
 * speech is among them either way.
 */
public final class NodeLines {
    private NodeLines() {
    }

    /** The player's settings of the control buffer, installed by the module. */
    public interface Policy {
        /** The parts a buffer page shows, in order, or null for a page there is none of. */
        List<String> shown(String buffer);

        /** Whether part runs on from the one before it, with nothing between. */
        boolean joins(String part);
    }

    /** Null (tests, boot) = every node has all its lines. */
    public static volatile Policy policy;

    private static List<String> arranged(GraphNode node, List<String> shown) {
        Map<String, String> head = new HashMap<String, String>();
        Map<String, List<String>> sections = new HashMap<String, List<String>>();
        try {
            if (node.vtable.head != null) {
                head.putAll(node.vtable.head.get());
            } else {
                for (NodeAnnouncement part : GraphAnnouncer.announcements(node)) {
                    String text = part == null || part.kind == null || part.text == null ? null : part.text.get();
                    if (text != null && !text.trim().isEmpty()) {
                        String before = head.get(part.kind);
                        head.put(part.kind, before == null ? text : before + ", " + text);
                    }
                }
            }
            if (node.vtable.sections != null) {
                sections.putAll(node.vtable.sections.get());
            }
        } catch (Throwable t) {
            WmLog.error("buffer lines: a node's parts failed", t);
        }
        List<String> out = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();
        StringBuilder line = new StringBuilder();
        for (String part : shown) {
            String text = head.get(part);
            if (text != null && !text.trim().isEmpty()) {
                line.append(line.length() == 0 ? "" : policy.joins(part) ? " " : ", ").append(text);
                String clean = TextFilter.clean(text);
                seen.add(clean);
                for (String piece : clean.split(",")) {
                    seen.add(piece.trim());
                }
            }
            List<String> section = sections.get(part);
            if (section == null) {
                continue;
            }
            seen.add(TextFilter.clean(line.toString()));
            split(line.toString(), out);
            line.setLength(0);
            List<String> single = new ArrayList<String>();
            for (String one : section) {
                split(one, single);
            }
            for (String one : single) {
                String clean = TextFilter.clean(one);
                if (!clean.isEmpty() && seen.add(clean)) {
                    out.add(one);
                }
            }
        }
        split(line.toString(), out);
        return out;
    }

    public static List<String> lines(GraphNode node) {
        List<String> out = new ArrayList<String>();
        if (node == null) {
            return out;
        }
        List<String> shown = node.vtable.buffer == null || policy == null ? null : policy.shown(node.vtable.buffer);
        if (shown != null) {
            return arranged(node, shown);
        }
        List<String> head = new ArrayList<String>();
        List<String> details = new ArrayList<String>();
        for (NodeAnnouncement part : GraphAnnouncer.announcements(node)) {
            if (part == null || part.text == null || AnnouncementKinds.ROLE.equals(part.kind)
                    || AnnouncementKinds.POSITION.equals(part.kind)
                    || AnnouncementKinds.EXPANDED.equals(part.kind)) {
                continue;
            }
            String text = null;
            try {
                text = part.text.get();
            } catch (Throwable t) {
                WmLog.error("buffer lines: a part failed", t);
            }
            if (text == null || text.trim().isEmpty()) {
                continue;
            }
            (part.ownLine || AnnouncementKinds.TOOLTIP.equals(part.kind) ? details : head).add(text);
        }

        Set<String> seen = new HashSet<String>();
        if (!head.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String h : head) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(h);
                // Said already: the part, and each piece of a part that joins
                // several ("First Boss, achieved" has said "First Boss").
                String clean = TextFilter.clean(h);
                seen.add(clean);
                for (String piece : clean.split(",")) {
                    seen.add(piece.trim());
                }
            }
            // And the whole line: a card's title line is its name and tier.
            seen.add(TextFilter.clean(sb.toString()));
            split(sb.toString(), out);
        }

        if (node.vtable.details != null) {
            try {
                List<String> own = node.vtable.details.get();
                if (own != null) {
                    details.addAll(own);
                }
            } catch (Throwable t) {
                WmLog.error("buffer lines: details failed", t);
            }
        }
        // A detail repeating a head part, or an earlier detail (the same
        // tooltip reached twice), is folded: the reader steps through new
        // information only.
        List<String> single = new ArrayList<String>();
        for (String detail : details) {
            split(detail, single);
        }
        for (String line : single) {
            String clean = TextFilter.clean(line);
            if (!clean.isEmpty() && seen.add(clean)) {
                out.add(line);
            }
        }
        return out;
    }

    // A text the game breaks into lines is stepped through by them.
    private static void split(String text, List<String> out) {
        if (text == null) {
            return;
        }
        for (String line : text.split("\n")) {
            if (!line.trim().isEmpty()) {
                out.add(line.trim());
            }
        }
    }
}
