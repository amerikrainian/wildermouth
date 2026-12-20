package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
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
import com.worldwalkergames.legacy.ui.component.ExactSlider;
import com.worldwalkergames.legacy.ui.component.FilteredDropdown;
import com.worldwalkergames.ui.Dropdown;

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

    static List<List<Item>> of(Actor root) {
        List<List<Item>> rows = new ArrayList<List<Item>>();
        // The piece asked about is read whatever its own fade: a dialog opens from transparent.
        if (root.isVisible() && !Actors.shown(root)) {
            inside(root, rows);
        } else {
            walk(root, rows);
        }
        return rows;
    }

    /** The texts alone, a line per row. */
    static List<String> lines(Actor root) {
        List<String> out = new ArrayList<String>();
        for (List<Item> row : of(root)) {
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

    /** A control that draws its value, or nothing, rather than its name. */
    private static boolean nameless(Actor a) {
        return valued(a) || (a instanceof Button && Actors.joined(a) == null);
    }

    private static boolean valued(Actor a) {
        return a instanceof Slider || a instanceof ExactSlider || a instanceof Dropdown
                || a instanceof FilteredDropdown || a instanceof TextField;
    }

    static boolean isControl(Actor a) {
        return valued(a) || Actors.clickable(a);
    }

    private static void walk(Actor a, List<List<Item>> out) {
        if (!Actors.shown(a)) {
            return;
        }
        // A clickable panel with controls inside is a panel.
        if (isControl(a) && (!(a instanceof Group) || a instanceof Button || !holdsControl((Group) a))) {
            single(out, new Item(a, true, null));
            return;
        }
        inside(a, out);
    }

    private static void inside(Actor a, List<List<Item>> out) {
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

    private static boolean holdsControl(Group g) {
        SnapshotArray<Actor> children = g.getChildren();
        for (int i = 0; i < children.size; i++) {
            Actor child = children.get(i);
            if (Actors.shown(child)
                    && (isControl(child) || (child instanceof Group && holdsControl((Group) child)))) {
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
                if (flat) {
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

    // One row: neighbouring texts are one line, a text before a nameless control its label.
    private static void merge(List<Item> row, List<List<Item>> out) {
        List<Item> merged = new ArrayList<Item>();
        for (Item item : row) {
            Item last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && !last.control && !item.control) {
                last.text = Actors.join(Arrays.asList(last.text, item.text));
            } else if (last != null && !last.control && item.text == null && nameless(item.actor)) {
                item.text = last.text;
                merged.set(merged.size() - 1, item);
            } else {
                merged.add(item);
            }
        }
        if (!merged.isEmpty()) {
            out.add(merged);
        }
    }
}
