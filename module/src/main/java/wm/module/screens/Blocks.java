package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.SnapshotArray;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.ui.EntityCoin;
import com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl;
import com.worldwalkergames.legacy.ui.component.ColorPickerDropdown;
import com.worldwalkergames.legacy.ui.component.ExactSlider;
import com.worldwalkergames.legacy.ui.component.FilteredDropdown;
import com.worldwalkergames.legacy.ui.component.SwatchGridDropdown;
import com.worldwalkergames.legacy.ui.menu.AbilitySelectionTable.SlotStack;
import com.worldwalkergames.legacy.ui.console.Console;
import com.worldwalkergames.legacy.ui.menu.DungeonResultsDialog;
import com.worldwalkergames.ui.Dropdown;
import com.worldwalkergames.ui.NiceButtonBase;

import wm.core.loc.Loc;
import wm.module.Game;

/**
 * What a piece of the game's UI holds, as rows of items, read from its
 * layout: the cells of one table row that hold one item each are one row,
 * texts side by side are one line, and a text beside a control that draws no
 * words of its own is that control's label. Everything else stacks.
 */
final class Blocks {
    private Blocks() {
    }

    static final class Item {
        final Actor actor;
        final boolean control;
        /** The text of a line; for a control, the text beside it that names it. */
        String text;

        Item(Actor actor, boolean control, String text) {
            this.actor = actor;
            this.control = control;
            this.text = text;
        }
    }

    // Pieces of the tree being read that someone else reads; only the game thread walks.
    private static List<Actor> leftOut = Collections.emptyList();

    /** The rows of a piece of UI, without the given pieces of it. */
    static List<List<Item>> of(Actor root, List<Actor> without) {
        leftOut = without;
        try {
            return of(root);
        } finally {
            leftOut = Collections.emptyList();
        }
    }

    static List<List<Item>> of(Actor root) {
        List<List<Item>> rows = new ArrayList<List<Item>>();
        // The piece asked about is read whatever its own fade: a dialog opens from transparent.
        if (root.isVisible() && !Actors.shown(root)) {
            inside(root, rows);
        } else {
            walk(root, rows);
        }
        return captioned(rows);
    }

    private static boolean allControls(List<Item> row) {
        for (Item item : row) {
            if (!item.control) {
                return false;
            }
        }
        return true;
    }

    // A line standing over a lone control (or one heading a row of them) that draws no name of its own
    // is that control's caption.
    private static List<List<Item>> captioned(List<List<Item>> rows) {
        List<List<Item>> out = new ArrayList<List<Item>>();
        for (List<Item> row : rows) {
            // A portrait beside its name is one thing: the way to that hero's sheet.
            Item portrait = out.isEmpty() || out.get(out.size() - 1).size() != 1 ? null
                    : out.get(out.size() - 1).get(0);
            if (portrait != null && portrait.actor instanceof EntityCoin && row.size() == 1 && !row.get(0).control
                    && row.get(0).text.equals(ActorNodes.portrait((EntityCoin) portrait.actor))) {
                continue;
            }
            Item only = row.size() == 1 || allControls(row) ? row.get(0) : null;
            List<Item> above = out.isEmpty() ? null : out.get(out.size() - 1);
            // A slider named by nothing but its own number takes the line above as any nameless control does.
            if (only != null && numbered(only) && above != null && above.size() == 1 && !above.get(0).control) {
                only.text = null;
            }
            if (only != null && only.control && only.text == null && valued(only.actor) && above != null && above.size() == 1
                    && !above.get(0).control && above.get(0).text.indexOf('\n') < 0) {
                only.text = above.get(0).text;
                out.set(out.size() - 1, row);
            } else {
                out.add(row);
            }
        }
        return out;
    }

    /** The texts alone, a line per row. */
    static List<String> lines(Actor root) {
        return lines(root, Collections.<Actor>emptyList());
    }

    static List<String> lines(Actor root, List<Actor> without) {
        List<String> out = new ArrayList<String>();
        for (List<Item> row : of(root, without)) {
            List<String> parts = new ArrayList<String>();
            for (Item item : row) {
                if (item.text != null) {
                    parts.add(item.text);
                }
                String drawn = item.control ? Actors.joined(item.actor) : null;
                if (drawn != null) {
                    parts.add(drawn);
                }
            }
            for (String line : Actors.join(parts).split("\n")) {
                if (!line.trim().isEmpty()) {
                    out.add(line.trim());
                }
            }
        }
        return out;
    }

    // A slider whose one label is the number it stands at: that is its value, not its name.
    private static boolean numbered(Item item) {
        return (item.actor instanceof Slider || item.actor instanceof ExactSlider) && item.text != null
                && item.text.matches("-?[\\d.,]+%?");
    }

    /** A control that draws its value, or nothing, rather than its name. */
    private static boolean nameless(Actor a) {
        return valued(a) || (a instanceof Button && Actors.joined(a) == null);
    }

    private static boolean valued(Actor a) {
        return a instanceof Slider || a instanceof ExactSlider || a instanceof Dropdown
                || a instanceof FilteredDropdown || a instanceof TextField || a instanceof SwatchGridDropdown
                || a instanceof ColorPickerDropdown;
    }

    static boolean isControl(Actor a) {
        return valued(a) || Actors.clickable(a);
    }

    private static void walk(Actor a, List<List<Item>> out) {
        if (!Actors.shown(a) || leftOut.contains(a)) {
            return;
        }
        // The game's log is the event buffer; what is left of its console is the chat, and who is in it.
        if (a instanceof Console) {
            Item chat = chat((Console) a);
            if (chat != null) {
                single(out, chat);
            }
            walk(Game.<Actor>field(a, Console.class, "peopleScroll"), out);
            return;
        }
        // A hero's card is its picture to click, named; the game's own, if it may be played, beside it.
        if (a instanceof SlotStack && LegacyNodes.face((SlotStack) a) != null) {
            SlotStack card = (SlotStack) a;
            List<Item> row = new ArrayList<Item>();
            row.add(new Item(LegacyNodes.face(card), true, LegacyNodes.name(card.entity)));
            if (card.playableCheckBox != null) {
                row.add(new Item(card.playableCheckBox, true, null));
            }
            out.add(row);
            return;
        }
        // A clickable panel with controls inside is a panel.
        if (isControl(a) && (!(a instanceof Group) || a instanceof Button || !holdsControl((Group) a, a instanceof NiceButtonBase))) {
            single(out, new Item(a, true, null));
            return;
        }
        inside(a, out);
    }

    /** The line to write to the other players in; null where there are none to write to. */
    static Item chat(Console console) {
        Actor field = Game.field(console, Console.class, "textEntry");
        return field == null || field.getStage() == null ? null : new Item(field, true, Loc.get("ui", "chat.field"));
    }

    // Inside the Omenroad's results, whose tables are headed by pictures that only explain themselves.
    private static boolean counting;

    private static void inside(Actor a, List<List<Item>> out) {
        if (a instanceof DungeonResultsDialog && !counting) {
            counting = true;
            try {
                inside(a, out);
            } finally {
                counting = false;
            }
            return;
        }
        if (a instanceof PanelDisplayImpl) {
            single(out, new Item(a, false, Comics.line(((PanelDisplayImpl) a).getPanel(),
                    Game.<LegacyViewDependencies>field(a, PanelDisplayImpl.class, "dependencies"))));
            return;
        }
        String text = Actors.ownText(a);
        if (text != null) {
            single(out, new Item(a, false, text));
        } else if (a instanceof Table) {
            table((Table) a, out);
        } else if (a instanceof Group) {
            SnapshotArray<Actor> children = ((Group) a).getChildren();
            for (int i = 0; i < children.size; i++) {
                walk(children.get(i), out);
            }
        } else if (Actors.hasTooltip(a)) {
            // A picture that explains itself on hover.
            List<String> tip = Actors.tooltip(a);
            if (!tip.isEmpty()) {
                single(out, new Item(a, false, tip.get(0)));
            }
        }
    }

    // A button that shows a hero's portrait is still one button.
    private static boolean holdsControl(Group g, boolean button) {
        SnapshotArray<Actor> children = g.getChildren();
        for (int i = 0; i < children.size; i++) {
            Actor child = children.get(i);
            if (Actors.shown(child) && !(button && child instanceof EntityCoin)
                    && (isControl(child) || (child instanceof Group && holdsControl((Group) child, button)))) {
                return true;
            }
        }
        return false;
    }

    private static void single(List<List<Item>> out, Item item) {
        out.add(new ArrayList<Item>(Arrays.asList(item)));
    }

    @SuppressWarnings("rawtypes")
    private static void table(Table t, List<List<Item>> out) {
        List<Item> row = new ArrayList<Item>();
        List<List<Item>> stacked = new ArrayList<List<Item>>();
        boolean flat = true;
        List<String> headings = null;
        Array<Cell> cells = t.getCells();
        for (int i = 0; i < cells.size; i++) {
            Cell cell = cells.get(i);
            if (cell.getActor() != null) {
                List<List<Item>> inner = new ArrayList<List<Item>>();
                walk(cell.getActor(), inner);
                stacked.addAll(inner);
                if (inner.size() > 1) {
                    flat = false;
                } else if (inner.size() == 1) {
                    row.addAll(inner.get(0));
                }
            }
            if (cell.isEndRow() || i == cells.size - 1) {
                List<String> pictures = counting && flat ? pictures(row) : null;
                if (pictures != null) {
                    headings = pictures;
                } else if (headings != null && flat && counts(row, headings)) {
                    merge(row, out);
                } else if (flat) {
                    merge(row, out);
                } else {
                    out.addAll(stacked);
                }
                row = new ArrayList<Item>();
                stacked = new ArrayList<List<Item>>();
                flat = true;
            }
        }
        // What a table holds outside its cells: overlays, close buttons.
        SnapshotArray<Actor> children = t.getChildren();
        for (int i = 0; i < children.size; i++) {
            if (t.getCell(children.get(i)) == null) {
                walk(children.get(i), out);
            }
        }
    }

    /** The names of a row of pictures, or null where the row holds anything else. */
    private static List<String> pictures(List<Item> row) {
        List<String> out = new ArrayList<String>();
        for (Item item : row) {
            List<String> tip = item.control && Actors.joined(item.actor) == null ? Actors.tooltip(item.actor)
                    : Collections.<String>emptyList();
            if (tip.isEmpty()) {
                return null;
            }
            out.add(tip.get(0));
        }
        return out.size() < 2 ? null : out;
    }

    // Each number under a picture takes the picture's name; a dash is a column this game has not got.
    private static boolean counts(List<Item> row, List<String> headings) {
        int named = row.size() - headings.size();
        if (named < 0 || named > 1) {
            return false;
        }
        for (Item item : row) {
            if (item.control) {
                return false;
            }
        }
        List<Item> kept = new ArrayList<Item>(row.subList(0, named));
        for (int i = 0; i < headings.size(); i++) {
            Item item = row.get(named + i);
            if (!item.text.equals("-")) {
                item.text = headings.get(i) + " " + item.text;
                kept.add(item);
            }
        }
        row.clear();
        row.addAll(kept);
        return true;
    }

    // One row: neighbouring texts are one line, a text before a nameless control its label.
    private static void merge(List<Item> row, List<List<Item>> out) {
        List<Item> merged = new ArrayList<Item>();
        for (Item item : row) {
            Item last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            String carried = last != null && !last.control && !item.control && last.text != null
                    ? Actors.carry(last.text, item.text) : null;
            if (carried != null) {
                last.text = carried;
            } else if (last != null && !last.control && !item.control) {
                last.text = Actors.join(Arrays.asList(last.text, item.text));
            } else if (last != null && !last.control
                    && (numbered(item) || item.text == null && nameless(item.actor))) {
                item.text = last.text;
                merged.set(merged.size() - 1, item);
            } else if (last != null && !item.control && last.text != null
                    && (last.actor instanceof Slider || last.actor instanceof ExactSlider)) {
                last.text = Loc.get("ui", "label.between", "a", last.text, "b", item.text); // a word at each end
            } else {
                merged.add(item);
            }
        }
        if (!merged.isEmpty()) {
            out.add(merged);
        }
    }
}
