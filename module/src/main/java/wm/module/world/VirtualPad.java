package wm.module.world;

import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.controller.NiceController;
import com.worldwalkergames.legacy.game.mission.controls.IWorldInputConsumer;
import com.worldwalkergames.legacy.game.mission.controls.WorldInputManager;

import wm.module.Game;

/**
 * A controller of the mod's own, seen by the game's world input alone. The
 * game steers a mission from a gamepad with a cursor in map tiles; this one's
 * cursor is the mod's focus, so moving, aiming, attacking, selecting and the
 * predictions are all the game's own code, with no mouse position involved.
 *
 * <p>It stands first among the world's input consumers and hands the rest its
 * controller for that pass (the campaign's map has a gamepad cursor of the
 * same kind, a land); the game's own mouse or gamepad mode is left as
 * it is everywhere else.</p>
 */
public final class VirtualPad implements IWorldInputConsumer {
    private static final double FIRST = 1000.0;

    private final Array<NiceController> pads = new Array<NiceController>();
    private final NiceController pad = new NiceController(null);
    private WorldInputManager manager;
    private LegacyViewDependencies d;
    private boolean press;
    private boolean moved;

    public VirtualPad() {
        pads.add(pad);
    }

    /** Join this world's input, leaving the last one's. Null leaves. */
    public void attach(LegacyViewDependencies deps) {
        WorldInputManager next = deps == null ? null : deps.inputManager;
        if (next == manager) {
            return;
        }
        if (manager != null) {
            remove(manager);
        }
        manager = next;
        d = deps;
        press = false;
        pad.missionCursorX = Integer.MIN_VALUE;
        pad.missionCursorY = Integer.MIN_VALUE;
        pad.selectedTileOrBorder = null;
        if (next != null) {
            next.consumers.add(this, FIRST);
        }
    }

    // PriorityList has no removal: take everything out and put the others back, in their order.
    private void remove(WorldInputManager from) {
        java.util.List<IWorldInputConsumer> others = new java.util.ArrayList<IWorldInputConsumer>();
        java.util.List<Double> priorities = new java.util.ArrayList<Double>();
        Object entries = Game.field(from.consumers, from.consumers.getClass(), "entries");
        for (Object node = Game.field(entries, entries.getClass(), "head"); node != null;
                node = Game.field(node, node.getClass(), "next")) {
            Object entry = Game.field(node, node.getClass(), "value");
            IWorldInputConsumer consumer = Game.field(entry, entry.getClass(), "value");
            if (consumer != this) {
                others.add(consumer);
                priorities.add(Game.<Double>field(entry, entry.getClass(), "priority"));
            }
        }
        from.consumers.clear();
        for (int i = 0; i < others.size(); i++) {
            from.consumers.add(others.get(i), priorities.get(i));
        }
    }

    public boolean hasCursor() {
        return pad.missionCursorValid();
    }

    public int x() {
        return pad.missionCursorX;
    }

    public int y() {
        return pad.missionCursorY;
    }

    public void moveTo(int x, int y) {
        if (pad.missionCursorX != x || pad.missionCursorY != y) {
            pad.missionCursorX = x;
            pad.missionCursorY = y;
            moved = true;
        }
    }

    /** The land or border the campaign's gamepad stands on; null before the map has taken its first step. */
    public com.worldwalkergames.engine.EID land() {
        return pad.selectedTileOrBorder;
    }

    public NiceController controller() {
        return pad;
    }

    /** Press the action button on the next pass: what a click on the cursor's tile does. */
    public void press() {
        press = true;
    }

    @Override
    public void update(int dtMs, TouchInstance touch, HoverInstance hover, ScrollInstance scroll,
            ControllerInput controllers) {
        Game.set(pad, NiceController.class, "focusClaimed", false);
        Game.set(pad, NiceController.class, "actionClaimed", false);
        pad.missionCursorMovedThisFrame = moved;
        pad.suppressDefaultCursorCameraMoveThisFrame = false;
        moved = false;
        pad.action.pressedThisFrame = press;
        pad.action.pressed = press;
        press = false;
        // Where the real mouse rests over the HUD must not hold the world's input back; a dialog still does.
        manager.inputOverrides.remove("missionHud");
        manager.inputOverrides.remove("campaignHud");
        manager.updateControllerInput(d.controllers, pads);
    }

    @Override
    public void dispose() {
        manager = null;
    }
}
