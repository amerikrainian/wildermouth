package wm.module.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.model.GameType;
import com.worldwalkergames.legacy.game.model.SaveGameData;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.menu.SaveLoadDialog;
import com.worldwalkergames.ui.NiceButton;

import wm.core.graph.CompositeKey;
import wm.core.graph.ControlId;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.module.Game;

/**
 * The saved games, to save over or to load: a save a row, what else can be
 * done with it to its right. The row is named as it is entered, whichever
 * button it is entered at: the game erases a save at a press, without asking.
 */
final class SaveNodes {
    private final GraphNavigator nav;

    SaveNodes(GraphNavigator nav) {
        this.nav = nav;
    }

    // A save as drawn: its own button, then those beside it.
    private static final class Row {
        final List<Actor> buttons = new ArrayList<Actor>();
        String key;
        String name;
    }

    /** title: the dialog's, said as it opens. */
    void emit(GraphBuilder b, SaveLoadDialog p, String title) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        List<Object> all = new ArrayList<Object>(); // a Row, or an Item of its own
        walk(p.getDisplay(), all);
        List<String> heading = new ArrayList<String>();
        boolean headed = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i) instanceof Row) {
                if (!heading.isEmpty()) {
                    // A playthrough's name and company, over its saves.
                    if (headed) {
                        b.popContext();
                    }
                    headed = true;
                    b.pushContext(Actors.join(heading));
                    heading.clear();
                }
                emit(b, d, (Row) all.get(i), neighbour(all, i));
                continue;
            }
            Blocks.Item item = (Blocks.Item) all.get(i);
            if (!item.control) {
                if (!item.text.equals(title)) {
                    heading.add(item.text);
                }
            } else {
                new ActorNodes(b, "saves" + i).emit(item);
            }
        }
        if (headed) {
            b.popContext();
        }
    }

    // Read here, not from the layout: a save to load has a button within its button, and would be taken for a panel.
    private static void walk(Actor a, List<Object> all) {
        if (!a.isVisible()) {
            return;
        }
        String text = a instanceof OptionButton ? null : Actors.ownText(a);
        if (text != null) {
            all.add(new Blocks.Item(a, false, text));
        } else if (a instanceof OptionButton) {
            Row row = row(a);
            Object last = all.isEmpty() ? null : all.get(all.size() - 1);
            if (row != null) {
                all.add(row);
            } else if (last instanceof Row && ((Row) last).buttons.get(0).getParent() == a.getParent()) {
                ((Row) last).buttons.add(a);
            } else {
                all.add(new Blocks.Item(a, true, null));
            }
        } else if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                walk(child, all);
            }
        }
    }

    // The save this button stands for, or null where it is no save's own button.
    private static Row row(Actor button) {
        if (!(button instanceof OptionButton) || !(slot(button, "GameSlotButton") || slot(button, "NewSaveSlotButton"))) {
            return null;
        }
        Row row = new Row();
        row.buttons.add(button);
        Object data = ((OptionButton<?>) button).getUserData();
        SaveGameData save = data == null ? null
                : Game.<SaveGameData>field(data, data.getClass(), "saveGameData");
        row.key = save == null ? "new" : save.internalPath;
        List<String> words = Actors.texts(button);
        if (save != null && save.settings.scenarioInfo.type == GameType.DUNGEON
                && save.settings.scenarioInfo.perilAndOdesEnabled && words.size() > 2) {
            // Two bare numbers, each on a badge.
            words.subList(0, 2).clear();
            words.add(0, Loc.get("ui", "saves.peril", "peril", save.dungeonmodePeril, "odes",
                    save.dungeonmodeProgression));
        }
        row.name = Actors.join(words);
        return row;
    }

    private static boolean slot(Actor a, String kind) {
        if (a.getClass().getSimpleName().equals(kind)) {
            return true;
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                if (slot(child, kind)) {
                    return true;
                }
            }
        }
        return false;
    }

    // Where the focus goes once a save is erased: the next one down, else the one above.
    private static ControlId neighbour(List<Object> all, int of) {
        for (int i = of + 1; i < all.size(); i++) {
            if (all.get(i) instanceof Row) {
                return id((Row) all.get(i), "save");
            }
        }
        for (int i = of - 1; i >= 0; i--) {
            if (all.get(i) instanceof Row) {
                return id((Row) all.get(i), "save");
            }
        }
        return null;
    }

    private static ControlId id(Row row, String what) {
        return ControlId.structural(CompositeKey.of("saved", row.key, what));
    }

    private void emit(GraphBuilder b, LegacyViewDependencies d, final Row row, final ControlId next) {
        b.pushContext(row.key, new Supplier<String>() {
            @Override
            public String get() {
                return row.name;
            }
        });
        b.startRow("saves");
        b.addItem(id(row, "save"), ActorNodes.control(row.buttons.get(0), row.name));
        // Loading, the pencil that names a save is drawn inside the save's own button.
        Actor pencil = IntervalNodes.find(row.buttons.get(0), NiceButton.class);
        if (pencil != null) {
            b.addItem(id(row, "label"), ActorNodes.control(pencil,
                    Actors.clean(d.gameStrings.ui("saveLoadDialog.saveFileCustomText"))));
        }
        for (int i = 1; i < row.buttons.size(); i++) {
            final Actor button = row.buttons.get(i);
            boolean erase = slot(button, "DeleteButton");
            String name = Actors.joined(button);
            if (name == null) {
                List<String> tip = Actors.tooltip(button);
                name = tip.isEmpty() ? null : tip.get(0);
            }
            NodeVtable vt = ActorNodes.control(button, name);
            if (erase) {
                vt.onActivate = new Runnable() {
                    @Override
                    public void run() {
                        if (Actors.isDisabled(button)) {
                            return;
                        }
                        Actors.click(button);
                        if (button.getStage() == null) { // the game takes the row away as it erases
                            nav.say(Loc.get("ui", "saves.erased"));
                            if (next != null) {
                                nav.focusNode(next, true);
                            }
                        }
                    }
                };
            }
            b.addItem(id(row, erase ? "erase" : "beside" + i), vt);
        }
        b.endRow();
        b.popContext();
    }
}
