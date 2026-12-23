package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.GameStrings;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.platform.model.ScenarioInfo;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.menu.NewGameDialog;
import com.worldwalkergames.legacy.ui.menu.NewGameDialogData;
import com.worldwalkergames.legacy.ui.menu.RecruitSlot;

import wm.core.graph.AnnouncementKinds;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeAnnouncement;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.module.Game;

/**
 * The new story dialog. Its story list is one control per story, with why it
 * is locked in place of "unavailable" and its blurb to review, then the chosen
 * story's blurb; its party page one row per recruit. The options page between them is plain widgets.
 */
final class NewGameNodes {
    private NewGameNodes() {
    }

    /** Which of its pages the dialog is on: the stories, the options or the party. */
    static Object page(NewGameDialog dialog) {
        return Game.<NewGameDialogData>field(dialog, NewGameDialog.class, "data").getCurrentStep();
    }

    /** False for a page the generic reader reads. */
    static boolean emit(GraphBuilder b, NewGameDialog dialog) {
        NewGameDialogData data = Game.field(dialog, NewGameDialog.class, "data");
        LegacyViewDependencies d = Game.field(dialog, PopUp.class, "dependencies");
        if (data.getCurrentStep() == NewGameDialogData.Step.scenario) {
            stories(b, dialog, data, d);
        } else if (data.getCurrentStep() == NewGameDialogData.Step.party) {
            if (!party(b, dialog, d)) {
                return true;
            }
        } else {
            return false;
        }
        buttons(b, dialog);
        return true;
    }

    private static void stories(GraphBuilder b, final NewGameDialog dialog, final NewGameDialogData data,
            LegacyViewDependencies d) {
        final GameStrings strings = d.gameStrings;
        Array<ScenarioInfo> scenarios = Game.field(dialog, NewGameDialog.class, "scenarios");
        String category = null;
        for (int i = 0; i < scenarios.size; i++) {
            final ScenarioInfo story = scenarios.get(i);
            if (story.category != null && !story.category.equals(category)) {
                if (category != null) {
                    b.popContext();
                }
                category = story.category;
                b.pushContext(Actors.clean(strings.scenarioString("category." + category)));
            }
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.TAB;
            vt.selected = new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                    return same(data.getScenarioInfo(), story);
                }
            };
            vt.announcements = Arrays.asList(
                    ActorNodes.part(Actors.clean(strings.scenarioString(story.nameKey)), AnnouncementKinds.LABEL),
                    ActorNodes.part(!story.locked ? null : story.lockedReason != null
                            ? Actors.clean(story.lockedReason) : Loc.get("ui", "state.locked"),
                            AnnouncementKinds.ENABLED));
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    List<String> out = new ArrayList<String>();
                    out.add(Actors.clean(strings.scenarioString(story.blurbKey)));
                    return out;
                }
            };
            if (!story.locked) {
                vt.onActivate = new Runnable() {
                    @Override
                    public void run() {
                        if (!same(data.getScenarioInfo(), story)) {
                            dialog.setScenarioInfo(story, true, false); // what its tab's click does
                        }
                    }
                };
            }
            b.addItem(ControlId.referenced(story, "story." + story.id), vt);
        }
        if (category != null) {
            b.popContext();
        }
        // The panel beside the list: the chosen story's blurb.
        final ScenarioInfo chosen = data.getScenarioInfo();
        String about = chosen == null ? null : Actors.clean(strings.scenarioString(chosen.blurbKey));
        boolean listed = false;
        for (int i = 0; i < scenarios.size; i++) {
            listed |= same(scenarios.get(i), chosen);
        }
        // A guest has no list, only the story the host is on.
        final String blurb = about == null || listed ? about
                : Loc.get("ui", "comic.says", "who", Actors.clean(strings.scenarioString(chosen.nameKey)), "text", about);
        if (blurb != null && !blurb.isEmpty()) {
            b.addLabel(ControlId.structural("story.blurb"), new Supplier<String>() {
                @Override
                public String get() {
                    return blurb;
                }
            });
        }
    }

    // The party page reads the chosen story from its file again: a new object, told by its id as the game does.
    private static boolean same(ScenarioInfo a, ScenarioInfo b) {
        return a == b || a != null && b != null && Objects.equals(a.id, b.id)
                && Objects.equals(a.sourceMod, b.sourceMod);
    }

    private static boolean party(GraphBuilder b, NewGameDialog dialog, LegacyViewDependencies d) {
        Array<RecruitSlot> slots = Game.field(dialog, NewGameDialog.class, "slotWidgets");
        List<RecruitSlot> all = new ArrayList<RecruitSlot>();
        for (int i = 0; i < slots.size; i++) {
            all.add(slots.get(i));
        }
        if (!all.isEmpty() && all.get(0).getChildren().size == 0) {
            return false; // a guest's page before the host's heroes have come: nothing to land on yet
        }
        for (int i = 0; i < all.size(); i++) {
            slot(b, all.get(i), i, d);
        }
        final Actor calamities = Game.<Actor>field(dialog, NewGameDialog.class, "startingCalamitiesDropdown");
        // The page's other controls: whatever stands outside the slots and the bottom buttons.
        ActorNodes rest = new ActorNodes(b, "party");
        Actor frame = Game.<Actor>field(dialog, NewGameDialog.class, "frame");
        for (List<Blocks.Item> row : Blocks.of(frame)) {
            List<Blocks.Item> kept = new ArrayList<Blocks.Item>();
            for (Blocks.Item item : row) {
                boolean inSlot = item.actor instanceof OptionButton;
                for (RecruitSlot slot : all) {
                    inSlot |= item.actor.isDescendantOf(slot) || item.actor.getParent() == slot.getParent();
                }
                // The page's title is the screen's name; the one other text is the dropdown's label.
                if (!inSlot && item.control) {
                    if (item.actor == calamities) {
                        item.text = Actors.clean(d.gameStrings.ui("newGame.startingCalamities"));
                    }
                    kept.add(item);
                }
            }
            if (!kept.isEmpty()) {
                rest.emit(Arrays.asList(kept));
            }
        }
        return true;
    }

    private static void slot(GraphBuilder b, final RecruitSlot slot, int index, final LegacyViewDependencies d) {
        final Entity hero = Game.field(slot, RecruitSlot.class, "entity");
        b.startRow("recruits");
        if (hero != null && Status.any(hero) != null) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = ControlTypes.BUTTON;
            List<String> parts = new ArrayList<String>();
            parts.add(Actors.clean(d.gameStrings.bestName(d.entities != null ? d.entities : hero.parentCollection,
                    hero)));
            parts.add(Actors.clean(d.gameStrings.occupation(Status.of(hero), false, 0)));
            parts.add(Actors.clean(d.gameStrings.getPersonalitySummary(Status.of(hero), hero.parentCollection,
                    "recruitSlotPersonality")));
            parts.removeAll(java.util.Collections.singleton(null));
            vt.announcements = Arrays.asList(ActorNodes.part(Actors.join(parts), AnnouncementKinds.LABEL));
            vt.subject = hero;
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    slot.userInspectSignal.dispatch(hero);
                }
            };
            b.addItem(ControlId.structural("recruit" + index), vt);
        }
        // Reroll, class, pick from the legacy: the widgets under the portrait.
        ActorNodes nodes = new ActorNodes(b, "recruit" + index).about(hero);
        // Who is to play the hero stands over the portrait, unnamed.
        for (Actor beside : slot.getParent().getChildren().toArray()) {
            if (beside instanceof com.worldwalkergames.ui.Dropdown) {
                nodes.emit(new Blocks.Item(beside, true, hero == null ? Loc.get("ui", "newgame.player")
                        : Loc.get("ui", "newgame.player_for", "who", Actors.clean(d.gameStrings.bestName(
                                d.entities != null ? d.entities : hero.parentCollection, hero)))));
            }
        }
        for (Actor child : slot.getChildren().toArray()) {
            if (child instanceof Table || child instanceof com.worldwalkergames.ui.Dropdown) {
                for (List<Blocks.Item> row : Blocks.of(child)) {
                    for (Blocks.Item item : row) {
                        if (item.control) {
                            if (item.text == null && item.actor instanceof com.worldwalkergames.ui.Dropdown) {
                                item.text = Loc.get("ui", "newgame.class");
                            }
                            nodes.emit(item);
                        }
                    }
                }
            }
        }
        b.endRow();
    }

    /** The Omenroad's odes as its options page draws them, every one whether chosen or not: read as one line. */
    static Actor odes(NewGameDialog dialog) {
        return Game.<Actor>field(dialog, NewGameDialog.class, "odesDisplayTable");
    }

    static void chosenOdes(GraphBuilder b, NewGameDialog dialog) {
        NewGameDialogData data = Game.field(dialog, NewGameDialog.class, "data");
        LegacyViewDependencies d = Game.field(dialog, PopUp.class, "dependencies");
        final List<String> chosen = new ArrayList<String>();
        for (java.util.Map.Entry<String, Integer> ode : data.getDungeonModeProgression().entrySet()) {
            if (ode.getValue() != null && ode.getValue() > 0) {
                chosen.add(Actors.clean(d.gameStrings.aspectName(d.entities, ode.getKey())) + " " + ode.getValue());
            }
        }
        if (!chosen.isEmpty()) {
            b.addLabel(ControlId.structural("odes"), new Supplier<String>() {
                @Override
                public String get() {
                    return Actors.join(chosen);
                }
            });
        }
    }

    private static void buttons(GraphBuilder b, NewGameDialog dialog) {
        ActorNodes nodes = new ActorNodes(b, "buttons");
        List<Blocks.Item> found = new ArrayList<Blocks.Item>();
        for (List<Blocks.Item> row : Blocks.of(Game.<Actor>field(dialog, NewGameDialog.class, "frame"))) {
            for (Blocks.Item item : row) {
                if (item.actor instanceof OptionButton) {
                    found.add(item);
                }
            }
        }
        if (!found.isEmpty()) {
            nodes.emit(Arrays.asList(found));
        }
    }

    static NodeAnnouncement live(Supplier<String> text, String kind) {
        NodeAnnouncement a = NodeAnnouncement.kinded(text, kind);
        a.live = true;
        return a;
    }
}
