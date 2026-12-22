package wm.module.screens;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup;
import com.worldwalkergames.legacy.ui.detail.DetailsPanel;
import com.worldwalkergames.ui.NiceButtonBase;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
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
        java.util.Set<Actor> traits = new java.util.LinkedHashSet<Actor>();
        for (List<Blocks.Item> row : rows) {
            for (Blocks.Item item : row) {
                if (trait(item.actor, left) != null) {
                    traits.add(trait(item.actor, left));
                }
            }
        }
        java.util.Set<Actor> told = new java.util.HashSet<Actor>();
        for (List<Blocks.Item> row : rows) {
            Actor trait = trait(row.get(0).actor, left);
            if (trait != null) {
                if (told.add(trait)) {
                    trait(b, (Group) trait, told.size(), traits.size());
                }
                continue;
            }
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

    // A row with buttons of its own in it: a trait of character, which can be moved up and down among them.
    private static Actor trait(Actor a, Group left) {
        for (Actor up = a.getParent(); up != null && up != left; up = up.getParent()) {
            if (up instanceof NiceButtonBase) {
                return up;
            }
        }
        return null;
    }

    private static final String[] MOVES = {"trait.top", "trait.up", "trait.down"};

    /** "Hothead, 99", and to its right what moves it; moved, where it is now. */
    private static void trait(GraphBuilder b, final Group row, final int at, final int of) {
        List<Actor> moves = new ArrayList<Actor>();
        List<String> words = new ArrayList<String>();
        parts(row, words, moves);
        String name = words.isEmpty() ? null : words.get(0);
        b.startRow("traits");
        NodeVtable whole = ActorNodes.control(row, words.isEmpty() ? null : Actors.join(words));
        whole.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return ActorNodes.pane(row); // the tips in it are its buttons'
            }
        };
        b.addItem(ControlId.structural(CompositeKey.of("trait", name)), whole);
        for (int i = 0; i < moves.size(); i++) {
            String tip = null;
            for (String line : Actors.tooltip(moves.get(i))) {
                tip = tip == null ? line : tip;
            }
            NodeVtable vt = ActorNodes.control(moves.get(i), moves.size() == MOVES.length ? Loc.get("ui", MOVES[i]) : tip);
            // Live: the game puts them in their new order some frames after the press.
            List<NodeAnnouncement> said = new ArrayList<NodeAnnouncement>(vt.announcements);
            said.add(new NodeAnnouncement(new Supplier<String>() {
                @Override
                public String get() {
                    return Loc.get("ui", "trait.place", "n", at, "of", of);
                }
            }, true, AnnouncementKinds.VALUE));
            vt.announcements = said;
            b.addItem(ControlId.structural(CompositeKey.of("trait", name, i)), vt);
        }
        b.endRow();
    }

    private static void parts(Group in, List<String> words, List<Actor> buttons) {
        for (Actor child : in.getChildren().toArray()) {
            String text = Actors.shown(child) ? Actors.ownText(child) : null;
            if (child instanceof NiceButtonBase) {
                buttons.add(child);
            } else if (text != null) {
                words.add(text);
            } else if (child instanceof Group) {
                parts((Group) child, words, buttons);
            }
        }
    }

    // The game puts each heading in a table of its own, straight in the list.
    private static boolean heading(Actor a, Group left) {
        return a instanceof Label && a.getParent() != null && a.getParent().getParent() == left;
    }
}
