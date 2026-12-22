package wm.module.screens;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;
import com.worldwalkergames.legacy.ui.detail.DetailsPanel;
import com.worldwalkergames.ui.NiceButtonBase;

import wm.core.graph.GraphBuilder;
import wm.module.Game;

/**
 * A hero's sheet under its tabs. Most tabs are a list under headings and a
 * pane telling of the row chosen: here the list is one stop, each heading said
 * on coming under it, and the pane is that row's to review. What is left, who
 * the hero is and the buttons, is the other.
 */
final class SheetNodes {
    private SheetNodes() {
    }

    /** Takes from rows what it has read; the rest is for the page. */
    static void emit(GraphBuilder b, CharacterSheetPopup p, List<List<Blocks.Item>> rows) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        String title = Actors.clean(d.gameStrings.ui("characterSheet.combatCharacterSheet"));
        DetailsPanel panel = IntervalNodes.find(p.getDisplay(), DetailsPanel.class);
        Group left = panel == null ? null : Game.<Group>field(panel, DetailsPanel.class, "left");
        Group right = panel == null ? null : Game.<Group>field(panel, DetailsPanel.class, "right");
        List<List<Blocks.Item>> list = left == null || right == null ? Collections.<List<Blocks.Item>>emptyList()
                : Blocks.of(left);
        boolean choices = false;
        boolean shown = false; // the pane tells of a row in the list, so that row has it to review
        for (List<Blocks.Item> row : list) {
            for (Blocks.Item item : row) {
                boolean choice = item.control && ActorNodes.isTab(item.actor) && !ActorNodes.isPageTab(item.actor);
                choices |= choice;
                shown |= choice && ((NiceButtonBase) item.actor).isChecked();
            }
        }
        List<List<Blocks.Item>> words = new ArrayList<List<Blocks.Item>>();
        List<List<Blocks.Item>> buttons = new ArrayList<List<Blocks.Item>>();
        List<List<Blocks.Item>> ofPane = new ArrayList<List<Blocks.Item>>();
        List<List<Blocks.Item>> page = new ArrayList<List<Blocks.Item>>();
        for (List<Blocks.Item> row : rows) {
            // Things drawn in one row stay in one.
            List<Blocks.Item> rowWords = new ArrayList<Blocks.Item>();
            List<Blocks.Item> rowButtons = new ArrayList<Blocks.Item>();
            List<Blocks.Item> rowPane = new ArrayList<Blocks.Item>();
            List<Blocks.Item> rowPage = new ArrayList<Blocks.Item>();
            for (Blocks.Item item : row) {
                boolean inPane = right != null && item.actor.isDescendantOf(right);
                if (choices && item.actor.isDescendantOf(left) || !item.control && title != null
                        && title.equals(item.text) || choices && shown && inPane && !item.control) {
                    continue;
                }
                if (panel != null && item.actor.isDescendantOf(panel)) {
                    (inPane ? rowPane : rowPage).add(item);
                } else {
                    (item.control ? rowButtons : rowWords).add(item);
                }
            }
            keep(words, rowWords);
            keep(buttons, rowButtons);
            keep(ofPane, rowPane);
            keep(page, rowPage);
        }
        rows.clear();
        rows.addAll(words);
        rows.addAll(page);
        rows.addAll(ofPane);
        rows.addAll(buttons);
        if (choices) {
            b.beginStop("list");
            list(b, list, left);
            b.beginStop("page");
        }
    }

    private static void keep(List<List<Blocks.Item>> in, List<Blocks.Item> row) {
        if (!row.isEmpty()) {
            in.add(row);
        }
    }

    private static void list(GraphBuilder b, List<List<Blocks.Item>> rows, Group left) {
        ActorNodes nodes = new ActorNodes(b, "list");
        boolean under = false;
        for (List<Blocks.Item> row : rows) {
            List<Blocks.Item> rest = new ArrayList<Blocks.Item>(row);
            Blocks.Item first = row.get(0);
            if (!first.control && heading(first.actor, left)) {
                if (under) {
                    b.popContext();
                }
                b.pushContext(first.text);
                under = true;
                rest.remove(0);
            }
            if (!rest.isEmpty()) {
                nodes.emit(Collections.singletonList(rest));
            }
        }
        if (under) {
            b.popContext();
        }
    }

    // The game puts each heading in a table of its own, straight in the list.
    private static boolean heading(Actor a, Group left) {
        return a instanceof Label && a.getParent() != null && a.getParent().getParent() == left;
    }
}
