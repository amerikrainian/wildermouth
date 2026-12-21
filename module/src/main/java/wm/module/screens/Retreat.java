package wm.module.screens;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.worldwalkergames.communication.observer.signals.Signal2;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;
import com.worldwalkergames.legacy.game.mission.ui.MissionHud;
import com.worldwalkergames.legacy.options.Keymap;

import wm.contracts.WmLog;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.module.Game;
import wm.module.world.Board;
import wm.module.world.Units;

/**
 * The Retreat button ends nothing: it opens the escape zone and turns the
 * camera to it. This says where the zone lies instead. It listens to the
 * button itself, so the game's own shortcut answers too.
 */
final class Retreat {
    // The zone is the server's to open, some frames after the press; past these there is none coming.
    private static final int PATIENCE = 180;

    private final GraphNavigator nav;
    private OptionButton<?> button;
    private long pressedAt = -1;

    Retreat(GraphNavigator nav) {
        this.nav = nav;
    }

    /** Every frame of a mission; the button is a new one whenever the game rebuilds its bar. */
    void tick(LegacyViewDependencies d, MissionHud hud) {
        if (button == null || button.getStage() == null) {
            detach();
            button = find(hud);
            if (button != null) {
                button.clicked.add(this, new Signal2.Listener() {
                    @Override
                    public void fire() {
                        pressedAt = wm.contracts.Dispatcher.frameCount();
                    }
                });
            }
        }
        if (pressedAt < 0) {
            return;
        }
        Board board = Board.of(d);
        List<List<Board.Spot>> exits = board.exits();
        if (!exits.isEmpty()) {
            pressedAt = -1;
            nav.say(where(d, board, exits));
        } else if (wm.contracts.Dispatcher.frameCount() - pressedAt > PATIENCE) {
            pressedAt = -1;
            WmLog.info("retreat pressed, but no escape zone opened");
            nav.say(Loc.get("ui", "battle.no_escape"));
        }
    }

    // The game drops its own reference once it has set the button up, so it is found by its action, beside Undo.
    private static OptionButton<?> find(MissionHud hud) {
        Actor undo = Game.field(hud, MissionHud.class, "undoButton");
        if (undo == null || undo.getParent() == null) {
            return null;
        }
        for (Actor a : undo.getParent().getChildren().toArray()) {
            if (a instanceof OptionButton && Keymap.Actions.mission_showEscape
                    == Game.<Keymap.Actions>field(a, OptionButton.class, "action")) {
                return (OptionButton<?>) a;
            }
        }
        return null;
    }

    /** The game's button must not keep a reference into this module's classloader. */
    void detach() {
        if (button != null) {
            button.clicked.remove(this);
        }
        button = null;
        pressedAt = -1;
    }

    // From the hero in hand, the nearest tile of each exit; with none in hand, only where the exits are.
    private static String where(LegacyViewDependencies d, Board board, List<List<Board.Spot>> exits) {
        UISelectionState selection = UISelectionState.any(d.entities);
        Entity hero = selection == null ? null : d.entities.entity(selection.selectedEntity());
        MapLocation at = hero == null ? null : MapLocation.any(hero);
        Board.Spot from = at == null ? null : board.spot(at);
        List<String> parts = new ArrayList<String>();
        for (List<Board.Spot> exit : exits) {
            Board.Spot to = from == null ? exit.get(0) : Board.nearest(exit, from);
            String coords = board.coords(to.x, to.y);
            parts.add(from == null ? coords
                    : Loc.get("ui", "battle.exit", "way", Board.way(from, to), "where", coords));
        }
        StringBuilder ways = new StringBuilder();
        for (String part : parts) {
            ways.append(ways.length() > 0 ? ". " : "").append(part);
        }
        return from == null ? Loc.get("ui", "battle.escape", "ways", ways)
                : Loc.get("ui", "battle.escape_from", "who", Units.name(d, hero), "ways", ways);
    }
}
