package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.model.comics.ComicPanel;
import com.worldwalkergames.legacy.ui.comics.ComicClickthrough;
import com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl;

import wm.contracts.WmLog;
import wm.core.buffers.EventLog;
import wm.core.comics.Caption;
import wm.core.comics.PanelKey;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.core.nav.ReadingOrder;
import wm.module.Game;

/**
 * Comics, read from the panels' own data: a text box knows its words, its
 * style and who speaks it. Shared by every screen that clicks through one.
 */
final class Comics {
    private Comics() {
    }

    /** Where one screen is in the comic it shows: each panel is spoken as it appears and stays to go back over. */
    static final class Reader {
        private final GraphNavigator nav;
        private final EventLog events;
        private Object reading;
        private int spoken;

        Reader(GraphNavigator nav, EventLog events) {
            this.nav = nav;
            this.events = events;
        }

        /** The panels so far, Enter on one bringing the next; true when this comic is new to the reader. */
        boolean emit(GraphBuilder b, ComicClickthrough comic, final LegacyViewDependencies d, final Runnable next) {
            boolean fresh = reading != comic;
            if (fresh) {
                reading = comic;
                spoken = 0;
            }
            List<ComicPanel> panels = shown(comic);
            ControlId last = null;
            for (int i = 0; i < panels.size(); i++) {
                final ComicPanel panel = panels.get(i);
                last = ControlId.referenced(panel, "panel" + i);
                NodeVtable vt = new NodeVtable();
                vt.controlType = ControlTypes.TEXT;
                vt.speaksOwnPosition = true;
                vt.announcements = Arrays.asList(ActorNodes.part(line(panel, d), AnnouncementKinds.LABEL));
                vt.details = new Supplier<List<String>>() {
                    @Override
                    public List<String> get() {
                        return lines(panel, d);
                    }
                };
                vt.onActivate = next;
                b.addItem(last, vt);
            }
            for (; spoken < panels.size(); spoken++) {
                boolean moved = last != null && !last.equals(nav.focusedId());
                events.say(EventParts.STORY, line(panels.get(spoken), d), moved && spoken > 0);
                nav.focusNode(last, false);
            }
            return fresh;
        }
    }

    /** Every panel shown so far, in reading order; all of them for a choice. */
    static List<ComicPanel> shown(ComicClickthrough c) {
        List<ComicPanel> out = new ArrayList<ComicPanel>();
        Array<ComicClickthrough.Row> rows = Game.field(c, ComicClickthrough.class, "rows");
        for (int r = 0; r < rows.size && r <= c.getRowIndex(); r++) {
            Array<ComicClickthrough.RowPanel> panels = Game.field(rows.get(r), ComicClickthrough.Row.class, "panels");
            int end = r < c.getRowIndex() ? panels.size : c.getPanelIndex();
            for (int i = 0; i < end && i < panels.size; i++) {
                com.worldwalkergames.legacy.game.model.comics.PanelDisplay display = Game.field(panels.get(i),
                        ComicClickthrough.RowPanel.class, "display");
                out.add(display.getPanel());
            }
        }
        return out;
    }

    // How far apart two boxes' tops are, as a part of the panel, for one to be clearly the higher.
    private static final float LEVEL = 0.1f;

    /**
     * Its boxes in reading order. The panel lists them as they were written,
     * now and then an answer before its question; where they are drawn is what
     * a reader goes by. As listed until the panel is laid out.
     */
    private static List<ComicPanel.TextBox> boxes(ComicPanel panel) {
        List<ComicPanel.TextBox> listed = new ArrayList<ComicPanel.TextBox>();
        if (panel.display instanceof PanelDisplayImpl) {
            // The boxes drawn, those with words alone; the name tags among them have no label.
            Array<?> drawn = Game.field(panel.display, PanelDisplayImpl.class, "textboxes");
            List<Float> tops = new ArrayList<Float>();
            for (int i = 0; drawn != null && i < drawn.size; i++) {
                Object info = drawn.get(i);
                Actor label = Game.field(info, info.getClass(), "label");
                if (label != null) {
                    listed.add(panel.textSlots.get(Game.<Integer>field(info, info.getClass(), "textBoxIndex")));
                    tops.add(label.getY() + label.getHeight());
                }
            }
            float[] heights = new float[tops.size()];
            for (int i = 0; i < heights.length; i++) {
                heights[i] = tops.get(i);
            }
            List<ComicPanel.TextBox> out = new ArrayList<ComicPanel.TextBox>();
            for (int i : ReadingOrder.of(heights, LEVEL * ((Actor) panel.display).getHeight())) {
                out.add(listed.get(i));
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        for (int i = 0; i < panel.textSlots.size; i++) {
            listed.add(panel.textSlots.get(i));
        }
        return listed;
    }

    /** "Speaker: words" for each of its boxes, a line each; what it shows, when it has no words. */
    static List<String> lines(ComicPanel panel, LegacyViewDependencies d) {
        List<String> words = words(panel, d);
        return words.isEmpty() ? new ArrayList<String>(Arrays.asList(shows(panel, d))) : words;
    }

    private static List<String> words(ComicPanel panel, LegacyViewDependencies d) {
        List<String> out = new ArrayList<String>();
        for (ComicPanel.TextBox box : boxes(panel)) {
            String text = box == null ? null : Actors.clean(box.text);
            if (text == null) {
                continue;
            }
            text = text.replace('\n', ' ');
            String who = speaker(panel, box, d);
            if (who == null && text.matches("[+-]\\d.*")) {
                who = tagged(panel, d); // a change to someone's numbers: the name tag on the panel says whose
            }
            out.add(who == null ? text : Loc.get("ui", "comic.says", "who", who, "text", text));
        }
        return out;
    }

    /** One line; a panel without words is described. */
    static String line(ComicPanel panel, LegacyViewDependencies d) {
        return Actors.join(lines(panel, d));
    }

    // A comic drawn anew each frame is asked for its key as often.
    private static final Map<ComicPanel, String> KEYS = new WeakHashMap<ComicPanel, String>();
    private static final Set<String> UNCAPTIONED = new HashSet<String>();

    /** Its caption, with the heroes who play in it named; without one, who it shows and how they look. */
    private static String shows(final ComicPanel panel, final LegacyViewDependencies d) {
        String key = KEYS.get(panel);
        if (key == null) {
            try {
                key = PanelKey.of(panel);
            } catch (ReflectiveOperationException e) {
                WmLog.error("comic panel has no key: the game's fields have changed", e);
                key = "";
            }
            KEYS.put(panel, key);
        }
        String template = Loc.getOrDefault("comics", key, null);
        String caption = Caption.fill(template, new Function<String, String>() {
            @Override
            public String apply(String role) {
                return playing(panel, role, d);
            }
        });
        if (caption != null) {
            return caption;
        }
        if (UNCAPTIONED.add(key)) {
            WmLog.info(template == null ? "comic panel without a caption: " + key
                    : "comic caption " + key + " speaks of someone not in this telling: " + template);
        }
        return faces(panel, d);
    }

    /** The name of who plays a role in the panel, "party.1" the second of several, or with ":face" their look; null when it draws nobody for it. */
    private static String playing(ComicPanel panel, String role, LegacyViewDependencies d) {
        boolean face = role.endsWith(FACE);
        if (face) {
            role = role.substring(0, role.length() - FACE.length());
        }
        int dot = role.indexOf('.');
        int index = dot < 0 ? 0 : Integer.parseInt(role.substring(dot + 1));
        String wanted = dot < 0 ? role : role.substring(0, dot);
        for (int i = 0; i < panel.actorSlots.size; i++) {
            ComicPanel.ActorSlot slot = panel.actorSlots.get(i);
            if (slot != null && slot.assetSpec == null && slot.role != null && slot.roleIndex == index
                    && slot.role.name().equals(wanted) && slot.entityId != null) {
                return !face ? name(slot, d) : face(slot) != null ? face(slot) : Loc.get("ui", "comic.face.default");
            }
        }
        return null;
    }

    private static final String FACE = ":face";

    /** The word for the look an actor is drawn with; null for a face at rest. */
    private static String face(ComicPanel.ActorSlot slot) {
        String form = slot.overrideForm != null ? slot.overrideForm : slot.form;
        return form == null || !form.startsWith("frame-") || form.equals("frame-default") ? null
                : Loc.getOrDefault("ui", "comic.face." + form.substring("frame-".length()), null);
    }

    private static String faces(ComicPanel panel, LegacyViewDependencies d) {
        List<String> who = new ArrayList<String>();
        boolean plain = true;
        for (int i = 0; i < panel.actorSlots.size; i++) {
            ComicPanel.ActorSlot slot = panel.actorSlots.get(i);
            String name = slot == null ? null : name(slot, d);
            if (name == null) {
                continue;
            }
            String face = face(slot);
            String shown = face == null ? name : Loc.get("ui", "comic.face", "who", name, "face", face);
            if (!who.contains(shown)) {
                who.add(shown);
                plain &= face == null;
            }
        }
        return who.isEmpty() ? Loc.get("ui", "comic.wordless") : !plain ? Actors.join(who)
                : Loc.get("ui", "comic.wordless_with", "who", Actors.join(who));
    }

    private static String tagged(ComicPanel panel, LegacyViewDependencies d) {
        for (int i = 0; panel.showNameTags && i < panel.actorSlots.size; i++) {
            ComicPanel.ActorSlot slot = panel.actorSlots.get(i);
            if (slot != null && slot.nameTag != null && slot.nameTag != ComicPanel.Corner.none) {
                String name = name(slot, d);
                if (name != null) {
                    return name;
                }
            }
        }
        return null;
    }

    // Narration and sound effects have no speaker, even where the panel points one out for its layout.
    private static String speaker(ComicPanel panel, ComicPanel.TextBox box, LegacyViewDependencies d) {
        if (box.style != ComicPanel.TextBoxStyle.speech && box.style != ComicPanel.TextBoxStyle.thought) {
            return null;
        }
        for (int i = 0; i < panel.actorSlots.size; i++) {
            ComicPanel.ActorSlot slot = panel.actorSlots.get(i);
            if (slot == null || slot.entityId == null) {
                continue;
            }
            boolean owns = box.speaker != null ? slot.entityId.equals(box.speaker.id)
                    : box.pointerOwner != null ? slot.role == box.pointerOwner : i == box.fallbackSlotOwner;
            if (owns) {
                return name(slot, d);
            }
        }
        return box.speaker == null ? null : Actors.clean(d.gameStrings.shortName(d.entities, box.speaker));
    }

    private static String name(ComicPanel.ActorSlot slot, LegacyViewDependencies d) {
        // An override counts only where it is drawn: undrawn ones hold leftovers of the author's.
        if (slot.nameTag != null && slot.nameTag != ComicPanel.Corner.none
                && Actors.clean(slot.overrideNameTag) != null) {
            return Actors.clean(slot.overrideNameTag);
        }
        // Named even where the panel draws no tag: the bubble points at a face the reader knows.
        Entity entity = slot.entityId == null || d.entities == null ? null : d.entities.entity(slot.entityId);
        return entity == null || !entity.contains(com.worldwalkergames.legacy.game.model.Individual.class) ? null
                : Actors.clean(d.gameStrings.shortName(d.entities, entity));
    }
}
