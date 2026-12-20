package wm.module.screens;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.model.comics.ComicPanel;
import com.worldwalkergames.legacy.ui.comics.ComicClickthrough;

import wm.core.loc.Loc;
import wm.module.Game;

/**
 * Comics, read from the panels' own data: a text box knows its words, its
 * style and who speaks it. Shared by every screen that clicks through one.
 */
final class Comics {
    private Comics() {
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

    /** "Speaker: words" for each of its boxes, a line each. */
    static List<String> lines(ComicPanel panel, LegacyViewDependencies d) {
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < panel.textSlots.size; i++) {
            ComicPanel.TextBox box = panel.textSlots.get(i);
            String text = box == null ? null : Actors.clean(box.text);
            if (text == null) {
                continue;
            }
            text = text.replace('\n', ' ');
            String who = speaker(panel, box, d);
            out.add(who == null ? text : Loc.get("ui", "comic.says", "who", who, "text", text));
        }
        return out;
    }

    /** One line; a panel without words names who it shows. */
    static String line(ComicPanel panel, LegacyViewDependencies d) {
        List<String> lines = lines(panel, d);
        if (!lines.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String l : lines) {
                sb.append(sb.length() > 0 ? " " : "").append(l);
            }
            return sb.toString();
        }
        List<String> who = new ArrayList<String>();
        for (int i = 0; i < panel.actorSlots.size; i++) {
            ComicPanel.ActorSlot slot = panel.actorSlots.get(i);
            String name = slot == null ? null : name(slot, d);
            if (name != null && !who.contains(name)) {
                who.add(name);
            }
        }
        return who.isEmpty() ? Loc.get("ui", "comic.wordless")
                : Loc.get("ui", "comic.wordless_with", "who", Actors.join(who));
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
