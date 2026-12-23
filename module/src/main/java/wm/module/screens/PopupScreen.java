package wm.module.screens;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.model.CampaignResources;
import com.worldwalkergames.legacy.game.campaign.model.ExperienceCeremony;
import com.worldwalkergames.legacy.game.campaign.model.RewardCeremony;
import com.worldwalkergames.legacy.game.campaign.model.event.Event;
import com.worldwalkergames.legacy.game.campaign.ui.ExperienceCeremonyPopup;
import com.worldwalkergames.legacy.game.campaign.ui.LaborsScreenPopup;
import com.worldwalkergames.legacy.game.campaign.ui.RecruitChoicePopup;
import com.worldwalkergames.legacy.game.campaign.ui.RewardCeremonyPopup;
import com.worldwalkergames.legacy.game.campaign.ui.SlotsDialog;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.game.model.Faction.FactionStatus;
import com.worldwalkergames.legacy.game.model.item.Item;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.ui.MessageBoxDialog;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.PopUpAllowMenuInteractions;
import com.worldwalkergames.legacy.ui.interval.IntervalLaborsPanel;
import com.worldwalkergames.legacy.ui.menu.AchievementsDialog;
import com.worldwalkergames.legacy.ui.menu.OptionsDialog;
import com.worldwalkergames.legacy.ui.menu.PatchNotesDialog;
import com.worldwalkergames.legacy.ui.menu.SaveLoadDialog;
import com.worldwalkergames.legacy.ui.titlescreen.NewHostDialog;
import com.worldwalkergames.legacy.ui.menu.DungeonModeProgressionPopup;
import com.worldwalkergames.legacy.ui.menu.NewGameDialog;
import com.worldwalkergames.legacy.ui.menu.PromotionAbilityChoicePopup;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.contracts.WmLog;
import wm.core.graph.GraphBuilder;
import wm.core.graph.NodeVtable;
import wm.core.loc.Loc;
import wm.core.nav.AccessScreen;
import wm.module.Game;
import wm.module.world.Units;

/**
 * One level of the game's popup stack. Each level is a screen of its own, so
 * closing a popup returns to the place left in the one beneath.
 */
public final class PopupScreen extends AccessScreen {
    public static final int LEVELS = 8;

    private static final Set<String> SEEN = new HashSet<String>();

    private final int level;

    private final wm.core.nav.GraphNavigator nav;
    private final KeysScreen keys;
    private final WorkshopNodes workshop;

    public PopupScreen(int level, wm.core.nav.GraphNavigator nav, KeysScreen keys) {
        this.nav = nav;
        this.keys = keys;
        this.workshop = new WorkshopNodes(nav);
        this.level = level;
    }

    IPopUp popup() {
        List<IPopUp> all = Game.popups();
        return level < all.size() ? all.get(level) : null;
    }

    @Override
    public String key() {
        return "popup" + level;
    }

    @Override
    public boolean isActive() {
        IPopUp p = popup();
        // The map's tips hold input back behind an empty popup for a moment.
        return p != null && p.getDisplay() != null && !p.getClass().getSimpleName().equals("InputBlockPopup");
    }

    /** The popup, and its page where it turns pages: a new page is read from its top. */
    @Override
    public Object occasion() {
        IPopUp p = popup();
        return p instanceof NewGameDialog ? java.util.Arrays.asList(p, NewGameNodes.page((NewGameDialog) p)) : p;
    }

    /** The page of the popup up now, where another player may fill it in as this one looks on; else null. */
    public static Object watched(AccessScreen screen) {
        IPopUp p = screen instanceof PopupScreen ? ((PopupScreen) screen).popup() : null;
        boolean shared = p instanceof NewGameDialog
                ? Boolean.TRUE.equals(Game.<Boolean>field(p, NewGameDialog.class, "isRemote"))
                : p instanceof SlotsDialog || p instanceof com.worldwalkergames.legacy.game.campaign.ui.CalamitiesPopup
                        || p instanceof RecruitChoicePopup;
        return shared ? screen.occasion() : null;
    }

    /** The dialog to join a game in, while it is the popup up and lists the games there are; or null. */
    public static NewHostDialog lobbies(AccessScreen screen) {
        IPopUp p = screen instanceof PopupScreen ? ((PopupScreen) screen).popup() : null;
        return p instanceof NewHostDialog && Game.field(p, NewHostDialog.class, "gameList") != null
                && !Boolean.TRUE.equals(Game.<Boolean>field(p, NewHostDialog.class, "useJoinByIP")) ? (NewHostDialog) p : null;
    }

    // A padlock drawn on a game's button: it asks for a password.
    private static void locks(NewHostDialog p, List<List<Blocks.Item>> rows) {
        Object lock = Game.field(p, NewHostDialog.class, "lockDrawable");
        for (List<Blocks.Item> row : rows) {
            for (Blocks.Item item : row) {
                if (item.control && item.text == null && item.actor instanceof OptionButton
                        && Actors.joined(item.actor) == null) {
                    item.text = Loc.get("ui", "lobby.unnamed"); // Steam lists some that never got a name: a bare button
                }
                if (item.control && item.text == null && draws(item.actor, lock)) {
                    item.text = Actors.join(java.util.Arrays.asList(Actors.joined(item.actor),
                            Actors.clean(Game.ui("newHost.lobbyRequiresPassword"))));
                }
            }
        }
    }

    private static boolean draws(Actor a, Object drawable) {
        if (a instanceof com.badlogic.gdx.scenes.scene2d.ui.Image) {
            return ((com.badlogic.gdx.scenes.scene2d.ui.Image) a).getDrawable() == drawable;
        }
        if (a instanceof com.badlogic.gdx.scenes.scene2d.Group) {
            for (Actor child : ((com.badlogic.gdx.scenes.scene2d.Group) a).getChildren().toArray()) {
                if (draws(child, drawable)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Victory, then a new ability, then what was found: each opens once the game has worked through the last. */
    @Override
    public boolean moreToCome() {
        return working(null);
    }

    /**
     * Whether something follows on the game's own account: it is waiting or
     * has an event to open, or the mission on screen is decided and about to be
     * left. otherwise: whose word to take on a screen that keeps no
     * dependencies of its own.
     */
    static boolean working(LegacyViewDependencies otherwise) {
        Object content = Game.content();
        LegacyViewDependencies d = !(content instanceof com.worldwalkergames.legacy.ui.Screen) ? otherwise
                : Game.<LegacyViewDependencies>field(content, com.worldwalkergames.legacy.ui.Screen.class,
                        "dependencies");
        if (d == null || d.api == null || d.entities == null) {
            return false;
        }
        UISelectionState s = UISelectionState.any(d.entities);
        return d.api.isWaiting() || s != null && opening(Event.byId(d.entities, s.selectedEntity()))
                || s != null && s.missionOutcome != null && s.missionOutcome != FactionStatus.ACTIVE;
    }

    // The game selects an event some frames before it opens its dialog.
    private static boolean opening(Event event) {
        return event != null && event.blocking && !event.hasShown;
    }

    /** At a list's end an arrow does nothing: the game's own would turn the page (How to Play's next topic). */
    @Override
    public boolean keepsArrows() {
        return true;
    }

    /** Escape stays the game's, once what its Cancel would leave changed is put back. */
    @Override
    public boolean onCancel() {
        if (popup() instanceof OptionsDialog) {
            OptionKeys.giveUp();
        }
        return false;
    }

    /** The game slips some popups in beneath the open one, which is then a place further up. */
    @Override
    public boolean takesOver(AccessScreen from, Object occasion) {
        return from instanceof PopupScreen && occasion != null && occasion.equals(occasion());
    }

    @Override
    public int layer() {
        return 10 + level;
    }

    @Override
    public String screenName() {
        IPopUp p = popup();
        if (p == null) {
            return null;
        }
        // A message box's question is its first line, where focus lands: it is not said twice.
        if (p instanceof MessageBoxDialog) {
            return null;
        }
        if (p instanceof ExperienceCeremonyPopup || p instanceof RewardCeremonyPopup) {
            return null; // its one line takes the focus and says it all
        }
        if (p instanceof AchievementsDialog) {
            // No title is drawn: its first tab has the name.
            Actor tab = Game.field(p, AchievementsDialog.class, "achievementsBtn");
            return tab == null ? null : Actors.joined(tab);
        }
        if (p instanceof com.worldwalkergames.legacy.ui.menu.LegacyPromoteDialog) {
            return LegacyNodes.header((com.worldwalkergames.legacy.ui.menu.LegacyPromoteDialog) p, 0);
        }
        if (p instanceof com.worldwalkergames.legacy.ui.menu.LegacyViewDialog) {
            return LegacyNodes.title(Game.<LegacyViewDependencies>field(p, PopUp.class, "dependencies"));
        }
        if (p instanceof LaborsScreenPopup) {
            LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
            return Actors.clean(d.gameStrings.ui("intervalLabors.craftButton"));
        }
        if (p instanceof NewGameDialog) {
            // With other players in, the title's row of the party page holds more than the title.
            LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
            String title = StoryScreen.title(p.getDisplay(),
                    d.skin.get("dialogTitle", com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle.class));
            if (title != null) {
                return title;
            }
        }
        for (List<Blocks.Item> row : rows(p)) {
            if (!row.get(0).control && row.get(0).text != null) {
                return row.get(0).text;
            }
        }
        if (p instanceof PopUpAllowMenuInteractions) {
            return null; // nothing but its bar and log yet: it is named once it is filled in
        }
        List<String> texts = Actors.texts(p.getDisplay());
        return texts.isEmpty() ? null : texts.get(0);
    }

    // Some dialogs draw the screen's top bar and log again over themselves: the bar is a stop of its own,
    // the log is the event buffer.
    private static List<List<Blocks.Item>> rows(IPopUp p) {
        if (p instanceof DungeonModeProgressionPopup) {
            return Blocks.of(p.getDisplay(), OdeNodes.pieces((DungeonModeProgressionPopup) p));
        }
        if (p instanceof NewGameDialog && NewGameNodes.odes((NewGameDialog) p) != null) {
            return Blocks.of(p.getDisplay(), java.util.Collections.singletonList(NewGameNodes.odes((NewGameDialog) p)));
        }
        if (p instanceof AchievementsDialog) {
            Actor grid = ElementNodes.grid((AchievementsDialog) p);
            List<List<Blocks.Item>> rows = grid == null ? Blocks.of(p.getDisplay())
                    : Blocks.of(p.getDisplay(), java.util.Collections.singletonList(grid));
            // Done is drawn in the frame behind the page, and reads after it.
            for (int i = 0; i < rows.size(); i++) {
                Blocks.Item first = rows.get(i).get(0);
                if (first.actor instanceof OptionButton && !ActorNodes.isTab(first.actor)) {
                    rows.add(rows.remove(i));
                    break;
                }
            }
            return rows;
        }
        if (!(p instanceof PopUpAllowMenuInteractions)) {
            Actor strokes = p instanceof OptionsDialog ? OptionKeys.table((OptionsDialog) p) : null;
            List<List<Blocks.Item>> rows = strokes == null ? Blocks.of(p.getDisplay())
                    : Blocks.of(p.getDisplay(), java.util.Collections.singletonList(strokes));
            if (p instanceof NewHostDialog) {
                locks((NewHostDialog) p, rows);
            }
            return rows;
        }
        List<Actor> without = new ArrayList<Actor>();
        for (String field : new String[] {"menuButtons", "gameConsoleTable"}) {
            Actor bar = Game.field(p, PopUpAllowMenuInteractions.class, field);
            if (bar != null) {
                without.add(bar);
            }
        }
        if (p instanceof SlotsDialog) {
            without.addAll(PartyNodes.pieces((SlotsDialog) p));
        }
        List<List<Blocks.Item>> rows = Blocks.of(p.getDisplay(), without);
        return p instanceof RecruitChoicePopup ? recruit((RecruitChoicePopup) p, rows) : rows;
    }

    // The question stands beside the list of who is to play the recruit, there with other players only; the
    // recruit is a picture with nothing said in it.
    private static List<List<Blocks.Item>> recruit(RecruitChoicePopup p, List<List<Blocks.Item>> rows) {
        LegacyViewDependencies d = Game.field(p, RecruitChoicePopup.class, "childDependencies");
        Entity who = Game.field(p, RecruitChoicePopup.class, "recruit");
        List<List<Blocks.Item>> out = new ArrayList<List<Blocks.Item>>();
        for (List<Blocks.Item> row : rows) {
            Blocks.Item first = row.get(0);
            if (first.actor instanceof com.worldwalkergames.ui.Dropdown && first.text != null) {
                out.add(new ArrayList<Blocks.Item>(java.util.Collections.singletonList(
                        new Blocks.Item(first.actor.getParent(), false, first.text))));
                first.text = Loc.get("ui", "newgame.player");
            } else if (first.control && who != null
                    && first.actor instanceof com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl) {
                Status status = Status.any(who);
                first.text = Actors.join(java.util.Arrays.asList(Units.name(d, who),
                        Actors.clean(d.gameStrings.occupation(status, false, 0))));
            }
            out.add(row);
        }
        return out;
    }

    // Drawn as portraits and filling bars: who gained what, and who it carries to a new level.
    private static String experience(ExperienceCeremonyPopup p) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        ExperienceCeremony ceremony = Game.field(p, ExperienceCeremonyPopup.class, "experienceCeremony");
        List<String> said = new ArrayList<String>();
        if (ceremony.includeVictoryBanner) {
            said.add(Loc.get("ui", "experience.victory"));
        }
        for (int i = 0; i < ceremony.recipients.size; i++) {
            Entity who = d.entities.entity(ceremony.recipients.get(i).entity.id);
            if (who != null) {
                said.add(Loc.get("ui", "experience.gained", "who",
                        Actors.clean(d.gameStrings.shortName(d.entities, who)), "n",
                        ceremony.recipients.get(i).total));
            }
        }
        return said.isEmpty() ? null : Actors.join(said);
    }

    private static List<Item> found(RewardCeremonyPopup p) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        RewardCeremony ceremony = Game.field(p, RewardCeremonyPopup.class, "rewardCeremony");
        List<Item> out = new ArrayList<Item>();
        for (int i = 0; ceremony.gearIds != null && i < ceremony.gearIds.size; i++) {
            Item item = Item.byId(d.entities, ceremony.gearIds.get(i));
            if (item != null) {
                out.add(item);
            }
        }
        return out;
    }

    // Drawn as a chest bursting open: what was in it, gear by name and tier, materials by amount.
    private static String rewards(RewardCeremonyPopup p) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        RewardCeremony ceremony = Game.field(p, RewardCeremonyPopup.class, "rewardCeremony");
        List<String> said = new ArrayList<String>();
        for (int i = 0; ceremony.gearIds != null && i < ceremony.gearIds.size; i++) {
            Item item = Item.byId(d.entities, ceremony.gearIds.get(i));
            if (item != null) {
                String name = Actors.clean(d.gameStrings.bestName(d.entities, item));
                said.add(item.category.isWeapon || item.category.isArmor
                        ? name + " " + Actors.clean(d.gameStrings.itemTier(item)) : name);
            }
        }
        for (int i = 0; ceremony.resources != null && i < ceremony.resources.size; i++) {
            CampaignResources.Resource r = ceremony.resources.get(i);
            if (r.amount > 0) {
                said.add(r.amount + " " + Actors.clean(d.gameStrings.dynamic(
                        r.amount == 1 ? r.type.singularKey : r.type.pluralKey)));
            }
        }
        return Loc.get("ui", "rewards.found", "what", Actors.join(said));
    }

    // What was found: its name, everything the game tells of it to review, then who could have it.
    private static void gear(GraphBuilder b, IPopUp p, List<List<Blocks.Item>> rows) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        String heading = Actors.clean(d.gameStrings.ui("gearChoice.youCouldGiveItTo"));
        int to = -1;
        for (int i = 0; i < rows.size() && to < 0; i++) {
            if (!holdsControl(rows.get(i)) && heading != null && heading.equals(text(rows.get(i)))) {
                to = i;
            }
        }
        if (to < 2 || text(rows.get(0)) == null) {
            WmLog.info("gear choice: no item before \"" + heading + "\"; read as laid out");
            return;
        }
        final List<String> lines = new ArrayList<String>();
        Set<String> meanings = new java.util.LinkedHashSet<String>();
        for (List<Blocks.Item> row : rows.subList(1, to)) {
            if (text(row) != null) {
                lines.add(text(row));
            }
            for (Blocks.Item item : row) {
                meanings.addAll(Actors.definitions(item.actor));
            }
        }
        lines.addAll(meanings);
        String name = text(rows.get(0));
        // What a choice turns on: the kind and tier, then the numbers that matter for it.
        List<String> said = new ArrayList<String>();
        said.add(text(rows.get(1)));
        com.worldwalkergames.legacy.game.campaign.model.GearChoice choice = Game.field(p,
                com.worldwalkergames.legacy.game.campaign.ui.GearChoicePopup.class, "gearChoice");
        Item item = choice == null ? null : choice.item(d.entities);
        Set<String> main = new HashSet<String>();
        for (String stat : item != null && item.category.isWeapon
                ? new String[] {"weaponDamage", "spellDamage"} : new String[0]) {
            main.add(Actors.clean(d.gameStrings.aspectName(d.entities, stat)));
        }
        main.add(Actors.clean(d.gameStrings.ui("characterSheet.gearRange")));
        for (List<Blocks.Item> row : rows.subList(2, to)) {
            String line = text(row);
            int comma = line == null ? -1 : line.lastIndexOf(", ");
            boolean number = comma > 0 && line.substring(comma + 2).matches("[-+]?[0-9.]+");
            if (number && (item == null || !item.category.isWeapon || main.contains(line.substring(0, comma)))) {
                said.add(line.substring(0, comma) + " " + line.substring(comma + 2));
            } else if (!number) {
                break; // the numbers come first; prose after
            }
        }
        rows.subList(0, to).clear();
        NodeVtable vt = new NodeVtable();
        vt.controlType = wm.core.graph.ControlTypes.TEXT;
        vt.announcements = java.util.Arrays.asList(ActorNodes.part(name, wm.core.graph.AnnouncementKinds.LABEL),
                ActorNodes.part(Actors.join(said), wm.core.graph.AnnouncementKinds.VALUE));
        vt.details = new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return lines;
            }
        };
        vt.subject = item;
        b.addItem(wm.core.graph.ControlId.structural(wm.core.graph.CompositeKey.of("gear", name)), vt);
    }

    // "Armor: 7.8 to 8.3", in the player's own way of writing numbers.
    private static java.util.regex.Pattern change() {
        return java.util.regex.Pattern.compile(".+: (-?[0-9.,]+) "
                + java.util.regex.Pattern.quote(Loc.get("ui", "label.becomes")) + " (-?[0-9.,]+)");
    }

    // What each slot's tooltip compares: the game builds a table for it anew each time it is asked.
    private static final java.util.Map<Actor, String> CHANGES = new java.util.WeakHashMap<Actor, String>();

    /**
     * Each slot the gear could go in says what would change with it: the
     * numbers that differ, then abilities gained and lost. What stays the same
     * is left for review, with the rest of the comparison.
     */
    private static void changes(List<List<Blocks.Item>> rows) {
        for (List<Blocks.Item> row : rows) {
            for (Blocks.Item item : row) {
                if (!item.control || !(item.actor instanceof com.worldwalkergames.ui.FancyButton)) {
                    continue;
                }
                String said = CHANGES.get(item.actor);
                if (said == null) {
                    List<String> tip = Actors.tooltip(item.actor);
                    String name = ActorNodes.name(item);
                    if (tip.isEmpty() || name == null) {
                        continue;
                    }
                    List<String> parts = new ArrayList<String>();
                    parts.add(name);
                    java.util.regex.Pattern change = change();
                    for (String line : tip) {
                        java.util.regex.Matcher m = change.matcher(line);
                        boolean differs = m.matches() ? !m.group(1).equals(m.group(2))
                                : line.startsWith("+ ") || line.startsWith("- ");
                        if (differs && !name.contains(line)) { // an empty slot may have its one change drawn on it
                            parts.add(line);
                        }
                    }
                    said = Actors.join(parts);
                    CHANGES.put(item.actor, said);
                }
                item.text = said;
            }
        }
    }

    /** The foe cards drawn: each kind of foe once, how many where more than one, then its card; side by side. */
    private static void foes(GraphBuilder b, IPopUp p, List<List<Blocks.Item>> rows) {
        // Read from the cards themselves: laid out side by side, their words come joined into one line.
        List<com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl> cards =
                new ArrayList<com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl>();
        cards(p.getDisplay(), cards);
        java.util.Map<String, List<Actor>> kinds = new java.util.LinkedHashMap<String, List<Actor>>();
        for (com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl card : cards) {
            String line = Comics.line(card.getPanel(),
                    Game.<LegacyViewDependencies>field(card, com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl.class,
                            "dependencies"));
            if (line != null) {
                if (!kinds.containsKey(line)) {
                    kinds.put(line, new ArrayList<Actor>());
                }
                kinds.get(line).add(card);
            }
        }
        if (kinds.isEmpty()) {
            return;
        }
        for (java.util.Iterator<List<Blocks.Item>> it = rows.iterator(); it.hasNext();) {
            List<Blocks.Item> row = it.next();
            for (java.util.Iterator<Blocks.Item> item = row.iterator(); item.hasNext();) {
                if (item.next().actor instanceof com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl) {
                    item.remove();
                }
            }
            if (row.isEmpty()) {
                it.remove();
            }
        }
        b.startRow();
        for (java.util.Map.Entry<String, List<Actor>> kind : kinds.entrySet()) {
            final Actor card = kind.getValue().get(0);
            String line = kind.getKey();
            int comma = line.indexOf(", ");
            String who = comma < 0 ? line : line.substring(0, comma);
            int n = kind.getValue().size();
            String counted = n == 1 ? line
                    : Loc.get("ui", "cards.count", "who", who, "n", n) + (comma < 0 ? "" : line.substring(comma));
            NodeVtable vt = new NodeVtable();
            vt.controlType = wm.core.graph.ControlTypes.TEXT;
            vt.announcements = java.util.Arrays.asList(ActorNodes.part(counted, wm.core.graph.AnnouncementKinds.LABEL));
            vt.details = new Supplier<List<String>>() {
                @Override
                public List<String> get() {
                    return Actors.tooltip(card);
                }
            };
            vt.subject = card;
            b.addItem(wm.core.graph.ControlId.structural(wm.core.graph.CompositeKey.of("foe", line)), vt);
        }
        b.endRow();
    }

    private static void cards(Actor a, List<com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl> out) {
        if (a == null || !Actors.shown(a)) {
            return;
        }
        if (a instanceof com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl) {
            out.add((com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl) a);
        } else if (a instanceof com.badlogic.gdx.scenes.scene2d.Group) {
            for (Actor child : ((com.badlogic.gdx.scenes.scene2d.Group) a).getChildren().toArray()) {
                cards(child, out);
            }
        }
    }

    // "+2, Damage, 6" or "Damage, 6": a number of an item, with what it changes by.
    private static final java.util.regex.Pattern STAT = java.util.regex.Pattern.compile(
            "(?:([-+][0-9.]+), )?(.+), ([-+]?[0-9.]+)");

    private static String stat(String line) {
        java.util.regex.Matcher m = line == null ? null : STAT.matcher(line);
        if (m == null || !m.matches()) {
            return null;
        }
        return m.group(2) + " " + m.group(3) + (m.group(1) == null ? "" : " (" + m.group(1) + ")");
    }

    private static String statName(String line) {
        java.util.regex.Matcher m = STAT.matcher(line);
        return m.matches() ? m.group(2) : null;
    }

    private static Supplier<List<String>> fixed(final List<String> lines) {
        return new Supplier<List<String>>() {
            @Override
            public List<String> get() {
                return lines;
            }
        };
    }

    // The new gear as it is shown: on the one who claims it, in their colours.
    private static Object claimed(IPopUp p) {
        Item item = Game.field(p, p.getClass(), "proposedItem");
        Entity owner = Game.field(p, p.getClass(), "owner");
        return item == null || owner == null ? item : new Looks.Kind(item.itemId, owner);
    }

    private static void line(GraphBuilder b, Object key, String said, List<String> details, Object subject) {
        NodeVtable vt = new NodeVtable();
        vt.controlType = wm.core.graph.ControlTypes.TEXT;
        vt.announcements = java.util.Arrays.asList(ActorNodes.part(said, wm.core.graph.AnnouncementKinds.LABEL));
        vt.details = fixed(details);
        vt.subject = subject;
        b.addItem(wm.core.graph.ControlId.structural(wm.core.graph.CompositeKey.of("claim", key)), vt);
    }

    /**
     * Claiming gear: who, what they have, what they would have, a line each,
     * their numbers and the rest to review; then the name to give it and the
     * answers. A weapon's line says its damage, range and spell damage; other
     * gear all its numbers.
     */
    private static void claim(GraphBuilder b, IPopUp p, List<List<Blocks.Item>> rows) {
        LegacyViewDependencies d = Game.field(p, PopUp.class, "dependencies");
        String current = Actors.clean(d.gameStrings.ui("intervalLabors.current"));
        String fresh = Actors.clean(d.gameStrings.ui("intervalLabors.new"));
        int was = -1;
        int now = -1;
        int controls = rows.size();
        for (int i = 0; i < rows.size(); i++) {
            String t = holdsControl(rows.get(i)) ? null : text(rows.get(i));
            if (holdsControl(rows.get(i)) && controls == rows.size()) {
                controls = i;
            } else if (current != null && current.equals(t) && was < 0) {
                was = i;
            } else if (fresh != null && fresh.equals(t) && now < 0) {
                now = i;
            }
        }
        int top = was >= 0 ? was : now;
        if (now < 0 || top < 1 || controls <= now) {
            WmLog.info("claiming gear: no \"" + fresh + "\" before the answers; read as laid out");
            return;
        }
        // The numbers follow both descriptions, the current item's first: a name met again starts the new one's.
        int stats = -1;
        for (int i = now + 1; i < controls && stats < 0; i++) {
            if (stat(text(rows.get(i))) != null) {
                stats = i;
            }
        }
        List<String> before = new ArrayList<String>();
        List<String> after = new ArrayList<String>();
        int prose = stats < 0 ? controls : stats;
        Set<String> seen = new HashSet<String>();
        for (int i = stats; stats >= 0 && i < controls && stat(text(rows.get(i))) != null; i++) {
            String name = statName(text(rows.get(i)));
            boolean second = was < 0 || !seen.add(name) || !after.isEmpty();
            (second ? after : before).add(stat(text(rows.get(i))));
            prose = i + 1;
        }
        List<String> who = new ArrayList<String>();
        for (List<Blocks.Item> row : rows.subList(0, top)) {
            who.add(text(row));
        }
        line(b, "who", Actors.join(who), new ArrayList<String>(), null);
        if (was >= 0) {
            line(b, "current", described(rows.subList(was, now), before, false), before,
                    Game.field(p, p.getClass(), "oldItem"));
        }
        List<String> rest = new ArrayList<String>(after);
        Set<String> meanings = new java.util.LinkedHashSet<String>();
        for (List<Blocks.Item> row : rows.subList(prose, controls)) {
            if (text(row) != null) {
                rest.add(text(row));
            }
            for (Blocks.Item item : row) {
                meanings.addAll(Actors.definitions(item.actor));
            }
        }
        rest.addAll(meanings);
        List<String> weapon = new ArrayList<String>();
        for (String aspect : new String[] {"weaponDamage", "spellDamage"}) {
            weapon.add(Actors.clean(d.gameStrings.aspectName(d.entities, aspect)));
        }
        weapon.add(Actors.clean(d.gameStrings.ui("characterSheet.gearRange")));
        List<String> said = new ArrayList<String>();
        boolean armed = false;
        for (String line : after) {
            armed |= weapon.contains(line.replaceAll(" [-+]?[0-9.]+( \\(.*\\))?$", ""));
        }
        for (String line : after) {
            if (!armed || weapon.contains(line.replaceAll(" [-+]?[0-9.]+( \\(.*\\))?$", ""))) {
                said.add(line);
            }
        }
        line(b, "new", described(rows.subList(now, stats < 0 ? controls : stats), said, true), rest,
                claimed(p));
        rows.subList(0, controls).clear();
    }

    // "New: Pantherlife's Quill, Two-Handed, (Tier 1)", then the numbers that matter.
    private static String described(List<List<Blocks.Item>> heading, List<String> stats, boolean main) {
        List<String> parts = new ArrayList<String>();
        for (List<Blocks.Item> row : heading) {
            if (text(row) != null) {
                parts.add(text(row));
            }
        }
        if (main) {
            parts.addAll(stats);
        }
        return Actors.join(parts);
    }

    private static String text(List<Blocks.Item> row) {
        List<String> parts = new ArrayList<String>();
        for (Blocks.Item item : row) {
            if (item.text != null) {
                parts.add(item.text);
            }
        }
        return parts.isEmpty() ? null : Actors.join(parts);
    }

    private static boolean holdsControl(List<Blocks.Item> row) {
        for (Blocks.Item item : row) {
            if (item.control) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void build(GraphBuilder b) {
        IPopUp p = popup();
        if (p == null) {
            return; // closed by the very key being handled; the next frame moves on
        }
        if (p instanceof NewGameDialog && NewGameNodes.emit(b, (NewGameDialog) p)) {
            return;
        }
        if (p instanceof com.worldwalkergames.legacy.ui.menu.DungeonAchievementsDialog) {
            FameNodes.emit(b, (com.worldwalkergames.legacy.ui.menu.DungeonAchievementsDialog) p);
            return;
        }
        if (p instanceof ExperienceCeremonyPopup) {
            final String said = experience((ExperienceCeremonyPopup) p);
            b.addLabel(wm.core.graph.ControlId.structural("experience"), new Supplier<String>() {
                @Override
                public String get() {
                    return said;
                }
            });
            return;
        }
        if (p instanceof RewardCeremonyPopup) {
            NodeVtable vt = new NodeVtable();
            vt.controlType = wm.core.graph.ControlTypes.TEXT;
            vt.announcements = java.util.Arrays.asList(ActorNodes.part(rewards((RewardCeremonyPopup) p),
                    wm.core.graph.AnnouncementKinds.LABEL));
            vt.subject = found((RewardCeremonyPopup) p);
            final IPopUp ceremony = p;
            vt.onActivate = new Runnable() {
                @Override
                public void run() {
                    Game.call(ceremony, RewardCeremonyPopup.class, "userConfirm"); // as a click anywhere does
                }
            };
            b.addItem(wm.core.graph.ControlId.structural("rewards"), vt);
            return;
        }
        IntervalLaborsPanel labors = p instanceof LaborsScreenPopup
                ? IntervalNodes.find(p.getDisplay(), IntervalLaborsPanel.class) : null;
        if (labors != null) {
            workshop.emit(b, Game.<LegacyViewDependencies>field(p, PopUp.class, "dependencies"), labors);
            b.beginStop("page");
            new ActorNodes(b, "page").emit(Blocks.of(p.getDisplay(),
                    java.util.Collections.<Actor>singletonList(labors)));
            return;
        }
        if (SEEN.add(p.getClass().getSimpleName())) {
            WmLog.info("popup read from its layout: " + p.getClass().getSimpleName());
        }
        if (p instanceof com.worldwalkergames.legacy.ui.menu.LegacyViewDialog
                && LegacyNodes.emit(b, (com.worldwalkergames.legacy.ui.menu.LegacyViewDialog) p)) {
            return;
        }
        if (p instanceof com.worldwalkergames.legacy.ui.menu.LegacyPromoteDialog
                && LegacyNodes.emit(b, (com.worldwalkergames.legacy.ui.menu.LegacyPromoteDialog) p, nav)) {
            return;
        }
        List<List<Blocks.Item>> rows = rows(p);
        if (p instanceof MessageBoxDialog) {
            List<List<Blocks.Item>> answers = new ArrayList<List<Blocks.Item>>();
            for (List<Blocks.Item> row : rows) {
                if (holdsControl(row)) {
                    answers.add(row);
                }
            }
            if (!answers.isEmpty()) {
                // The question first, whole, where focus lands; the answers under it.
                List<String> question = new ArrayList<String>();
                for (List<Blocks.Item> row : rows) {
                    if (!holdsControl(row) && text(row) != null) {
                        question.add(text(row));
                    }
                }
                if (!question.isEmpty()) {
                    NodeVtable vt = new NodeVtable();
                    vt.controlType = wm.core.graph.ControlTypes.TEXT;
                    vt.announcements = java.util.Arrays.asList(
                            ActorNodes.part(Actors.join(question), wm.core.graph.AnnouncementKinds.LABEL));
                    b.addItem(wm.core.graph.ControlId.structural("question"), vt);
                }
                new ActorNodes(b, "box").emit(answers);
                return;
            }
        }
        if (rows.isEmpty() && p instanceof PopUpAllowMenuInteractions) {
            return; // answered and emptied, about to close: the top bar is no place to land
        }
        // The title is the screen's name, said as it opens.
        String title = screenName();
        // The first line of words, even one sharing its row with a button.
        for (int i = 0; i < rows.size() && rows.size() > 1; i++) {
            List<Blocks.Item> row = rows.get(i);
            if (!row.get(0).control) {
                if (title != null && title.equals(row.get(0).text)) {
                    row.remove(0);
                    if (row.isEmpty()) {
                        rows.remove(i);
                    }
                }
                break;
            }
        }
        Actor notes = p instanceof PatchNotesDialog ? PatchNodes.page((PatchNotesDialog) p) : null;
        if (notes != null) {
            PatchNodes.emit(b, (PatchNotesDialog) p, notes);
            for (List<Blocks.Item> row : Blocks.of(p.getDisplay(), java.util.Collections.singletonList(notes))) {
                if (holdsControl(row)) {
                    new ActorNodes(b, "patchNotes").emit(java.util.Collections.singletonList(row));
                }
            }
            return;
        }
        if (p instanceof SaveLoadDialog) {
            new SaveNodes(nav).emit(b, (SaveLoadDialog) p, title);
            return;
        }
        // The way to the hero's sheet is drawn above the news; it reads after the choices.
        if (p instanceof PromotionAbilityChoicePopup && rows.size() > 1 && holdsControl(rows.get(0))) {
            rows.add(rows.remove(0));
        }
        if (p instanceof SlotsDialog) {
            PartyNodes.emit(b, (SlotsDialog) p);
        }
        if (p instanceof com.worldwalkergames.legacy.game.campaign.ui.GearChoicePopup) {
            gear(b, p, rows);
            changes(rows);
        }
        if (p instanceof com.worldwalkergames.legacy.game.campaign.ui.ReplaceItemPopup) {
            claim(b, p, rows);
        }
        if (p instanceof com.worldwalkergames.legacy.game.mission.MissionCardDrawPopup) {
            foes(b, p, rows);
        }
        if (p instanceof DungeonModeProgressionPopup) {
            OdeNodes.emit(b, (DungeonModeProgressionPopup) p);
        }
        // Tabs are a stop of their own, so the page's arrows stay on the page.
        List<List<Blocks.Item>> tabs = new ArrayList<List<Blocks.Item>>();
        for (List<Blocks.Item> row : rows) {
            boolean all = true;
            for (Blocks.Item item : row) {
                all &= item.control && ActorNodes.isPageTab(item.actor);
            }
            if (all) {
                tabs.add(row);
            }
        }
        if (tabs.size() + (tabs.isEmpty() ? 0 : tabs.get(0).size()) > 2 && tabs.size() < rows.size()) {
            rows.removeAll(tabs);
            b.beginStop("tabs");
            // However the page wraps them, one row here.
            ActorNodes nodes = new ActorNodes(b, "tabs");
            for (List<Blocks.Item> row : tabs) {
                for (Blocks.Item item : row) {
                    nodes.emit(item);
                }
            }
            b.beginStop("page");
        }
        if (p instanceof com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup) {
            SheetNodes.emit(b, (com.worldwalkergames.legacy.ui.detail.CharacterSheetPopup) p, rows);
        }
        // A list whose choice fills a page beside it (How to Play's topics): a stop of its own, Enter on to the page.
        List<List<Blocks.Item>> list = new ArrayList<List<Blocks.Item>>();
        for (List<Blocks.Item> row : rows) {
            boolean all = true;
            for (Blocks.Item item : row) {
                all &= item.control && ActorNodes.isTab(item.actor) && !ActorNodes.isPageTab(item.actor);
            }
            if (all) {
                list.add(row);
            }
        }
        if (list.size() > 2 && list.size() < rows.size()) {
            rows.removeAll(list);
            b.beginStop("list");
            ActorNodes nodes = new ActorNodes(b, "list").thenGo(new Runnable() {
                @Override
                public void run() {
                    nav.forgetStop("page");
                    nav.focusStop("page");
                }
            });
            for (List<Blocks.Item> row : list) {
                for (Blocks.Item item : row) {
                    nodes.emit(item);
                }
            }
            b.beginStop("page");
            // The page opens on its words: buttons drawn above them (a video link) go after.
            int words = 0;
            while (words < rows.size() && holdsControl(rows.get(words)) && text(rows.get(words)) == null) {
                words++;
            }
            if (words < rows.size()) {
                List<List<Blocks.Item>> above = new ArrayList<List<Blocks.Item>>(rows.subList(0, words));
                rows.subList(0, words).clear();
                rows.addAll(above);
            }
        }
        Actor grid = p instanceof AchievementsDialog ? ElementNodes.grid((AchievementsDialog) p) : null;
        if (grid != null) {
            ElementNodes.emit(b, (AchievementsDialog) p, grid);
        }
        if (p instanceof OptionsDialog && OptionKeys.table((OptionsDialog) p) != null) {
            // The controller's settings, the keyboard's in place of their heading, then Cancel and Done.
            int heading = rows.size() - 1;
            while (heading > 0 && holdsControl(rows.get(heading))) {
                heading--;
            }
            new ActorNodes(b, "OptionsDialog").emit(rows.subList(0, heading));
            OptionKeys.emit(b, (OptionsDialog) p, keys);
            b.beginStop("buttons");
            rows = rows.subList(heading + 1, rows.size());
        }
        new ActorNodes(b, p.getClass().getSimpleName()).emit(rows);
        if (p instanceof NewGameDialog && NewGameNodes.odes((NewGameDialog) p) != null) {
            NewGameNodes.chosenOdes(b, (NewGameDialog) p);
        }
        Actor bar = p instanceof PopUpAllowMenuInteractions
                ? Game.<Actor>field(p, PopUpAllowMenuInteractions.class, "menuButtons") : null;
        if (bar != null) {
            b.beginStop("bar");
            new ActorNodes(b, "bar").emit(Blocks.of(bar));
        }
    }
}
