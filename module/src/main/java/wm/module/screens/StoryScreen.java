package wm.module.screens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.model.Faction.FactionRole;
import com.worldwalkergames.legacy.game.model.comics.ComicPanel;
import com.worldwalkergames.legacy.game.model.effect.Outcome.Mission.AddCombatModifier.CombatModifier;
import com.worldwalkergames.legacy.game.ui.LightweightStoryDialog;
import com.worldwalkergames.legacy.game.ui.StoryDialog;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.comics.ComicClickthrough;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.core.buffers.EventLog;
import wm.core.graph.AnnouncementKinds;
import wm.core.graph.ControlId;
import wm.core.graph.ControlTypes;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.core.nav.GraphNavigator;
import wm.module.Game;

/**
 * A story told in comic panels: each panel is spoken as it appears and stays
 * in the list to go back over; Enter on one brings the next, as the game's
 * Next does. Where the story asks for a choice, the options follow and take
 * the focus.
 */
public final class StoryScreen extends AccessScreen {
    private final GraphNavigator nav;
    private final Comics.Reader reader;
    private boolean offered;
    private LegacyViewDependencies last;

    public StoryScreen(GraphNavigator nav, EventLog events) {
        this.nav = nav;
        this.reader = new Comics.Reader(nav, events);
    }

    private static int level() {
        List<IPopUp> all = Game.popups();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i) instanceof StoryDialog || all.get(i) instanceof LightweightStoryDialog) {
                return i;
            }
        }
        return -1;
    }

    private static PopUp dialog() {
        int level = level();
        return level < 0 ? null : (PopUp) Game.popups().get(level);
    }

    private static <T> T part(PopUp dialog, String name) {
        return Game.<T>field(dialog, dialog instanceof StoryDialog ? StoryDialog.class : LightweightStoryDialog.class,
                name);
    }

    @Override
    public String key() {
        return "story";
    }

    @Override
    public boolean isActive() {
        PopUp dialog = dialog();
        return dialog != null && part(dialog, "mainClickthrough") != null;
    }

    @Override
    public Object occasion() {
        return dialog();
    }

    @Override
    public int layer() {
        return 10 + level();
    }

    /** A choice closes its dialog, and the outcome opens another once the server has answered. */
    @Override
    public boolean moreToCome() {
        return PopupScreen.working(last);
    }

    /** The story's title, from the label the dialog draws it in. */
    @Override
    public String screenName() {
        PopUp dialog = dialog();
        if (!(dialog instanceof StoryDialog)) {
            return null;
        }
        LegacyViewDependencies d = Game.field(dialog, PopUp.class, "dependencies");
        return title(dialog.getDisplay(), d.skin.get("dialogTitle", Label.LabelStyle.class));
    }

    static String title(Actor a, Label.LabelStyle style) {
        if (a instanceof Label && ((Label) a).getStyle() == style) {
            return Actors.ownText(a);
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                String found = title(child, style);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** The game's own keys work here: F skips, Z goes back, the digits choose. */
    @Override
    public boolean allowsTypeahead() {
        return false;
    }

    @Override
    public void build(GraphBuilder b) {
        final PopUp dialog = dialog();
        final LegacyViewDependencies d = Game.field(dialog, PopUp.class, "dependencies");
        last = d;
        ComicClickthrough comic = part(dialog, "mainClickthrough");
        b.beginStop("comic");
        if (reader.emit(b, comic, d, new Runnable() {
            @Override
            public void run() {
                advance(dialog);
            }
        })) {
            offered = false;
        }

        Boolean done = dialog instanceof StoryDialog ? StoryScreen.<Boolean>part(dialog, "doneReading") : null;
        ComicClickthrough choice = dialog instanceof StoryDialog ? StoryScreen.<ComicClickthrough>part(dialog,
                "currentChoice") : null;
        if (choice != null && done != null && done) {
            List<ComicPanel> options = Comics.shown(choice);
            b.pushContext(Actors.clean(d.gameStrings.ui("comics.chooseNextPanel")));
            for (int i = 0; i < options.size(); i++) {
                ControlId id = ControlId.referenced(options.get(i), "option" + i);
                b.addItem(id, option(options.get(i), d));
                if (i == 0 && !offered) {
                    offered = true;
                    nav.focusNode(id, true);
                }
            }
            b.popContext();
        }

        // Character sheets, Back, Skip; and the closing button once the story is read.
        Table controls = part(dialog, "controls");
        if (controls != null) {
            b.beginStop("controls");
            ActorNodes nodes = new ActorNodes(b, "controls");
            String heading = String.valueOf(Actors.clean(d.gameStrings.ui("comics.chooseNextPanel")));
            for (Actor child : controls.getChildren().toArray()) {
                // "Choose:" heads the options; the one other label says who is still reading.
                if ((!(child instanceof Label) || !heading.equals(Actors.ownText(child))) && (choice == null || !choice.isDescendantOf(child))) {
                    nodes.emit(child);
                }
            }
        }
    }

    private static NodeVtable option(final ComicPanel panel, final LegacyViewDependencies d) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = ControlTypes.BUTTON;
        vt.announcements = Arrays.asList(ActorNodes.part(Comics.line(panel, d), AnnouncementKinds.LABEL));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                List<String> tip = Actors.tooltip(panel.display);
                String own = Actors.clean(panel.panelTooltip);
                if (own != null) {
                    tip.add(0, own);
                }
                tip.addAll(modifiers(Comics.line(panel, d), d));
                return tip;
            }
        };
        vt.onActivate = new Runnable() {
            @Override
            public void run() {
                Choices.answer();
                Actors.click(panel.display);
            }
        };
        return vt;
    }

    /**
     * What a choice promises for the battle to come, "+Intimidation", in the
     * words of the game's own card for it: "Intimidation, All Foes: Take 2
     * damage". Only what the choice itself names. Some reach one hero alone,
     * which the line does not say, so a side is given only for the foes.
     */
    private static List<String> modifiers(String line, LegacyViewDependencies d) {
        List<String> out = new ArrayList<String>();
        for (CombatModifier modifier : line == null ? new CombatModifier[0] : CombatModifier.values()) {
            String name = Actors.clean(d.gameStrings.abilityNameById(modifier.effectId));
            if (name == null || !Pattern.compile("\\+\\s*" + Pattern.quote(name) + "(?!\\p{L})").matcher(line).find()) {
                continue;
            }
            String does = Actors.clean(d.gameStrings.abilityBlurbById(modifier.effectId, d.entities, new RoleMap()));
            String who = modifier.faction == FactionRole.VILLAIN && modifier != CombatModifier.ANTICIPATION
                    ? Actors.join(Arrays.asList(name, Actors.clean(d.gameStrings.ui("CombatModifierCardDrawDialog.allFoes"))))
                    : name;
            out.add(does == null ? who : Loc.get("ui", "comic.says", "who", who, "text", does));
        }
        return out;
    }

    // What the dialog's Next answers; the last panel of a short story closes on the confirm key instead.
    private static void advance(PopUp dialog) {
        com.worldwalkergames.legacy.game.mission.InputActionBus bus = Game.field(dialog, PopUp.class, "actionBus");
        if (!bus.dispatch(com.worldwalkergames.legacy.options.Keymap.Actions.comics_nextPanel)) {
            bus.dispatch(com.worldwalkergames.legacy.options.Keymap.Actions.menu_customConfirmDialog);
        }
    }
}
