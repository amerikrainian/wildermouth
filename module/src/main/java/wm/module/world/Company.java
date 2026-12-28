package wm.module.world;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.EntitiesCollection;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.control.AccountClient;
import com.worldwalkergames.legacy.control.ClientContext;
import com.worldwalkergames.legacy.control.HostInfo;
import com.worldwalkergames.legacy.control.IAccountClient;
import com.worldwalkergames.legacy.game.PlayerPresenceDTO;
import com.worldwalkergames.legacy.game.campaign.model.CampaignTime;
import com.worldwalkergames.legacy.game.campaign.model.Hero;
import com.worldwalkergames.legacy.game.campaign.ui.CalamitiesPopup;
import com.worldwalkergames.legacy.game.common.RemotePlayerPresence;
import com.worldwalkergames.legacy.game.mission.data.LocalPlayer;
import com.worldwalkergames.legacy.game.mission.model.Participant;
import com.worldwalkergames.legacy.game.model.Attachments;
import com.worldwalkergames.legacy.game.model.Controlled;
import com.worldwalkergames.legacy.game.model.player.PlayerModel;
import com.worldwalkergames.legacy.game.world.model.OverlandTile;
import com.worldwalkergames.legacy.server.ServerContext.PublicServerParticipant;
import com.worldwalkergames.legacy.ui.credits.GameResultsDisplay;
import com.worldwalkergames.legacy.ui.credits.GameResultsScreen;
import com.worldwalkergames.legacy.ui.titlescreen.NewHostDialog;
import com.worldwalkergames.legacy.server.IConnectionToServer.ConnectionStatus;
import com.worldwalkergames.legacy.ui.menu.RootMenuScreen;
import com.worldwalkergames.legacy.ui.component.FancyLabel;
import com.worldwalkergames.ui.NiceLabel;

import wm.core.buffers.EventLog;
import wm.core.graph.ControlId;
import wm.core.loc.Loc;
import wm.core.nav.GraphNavigator;
import wm.module.Game;
import wm.module.screens.Actors;
import wm.module.screens.Choices;
import wm.module.screens.EventParts;
import wm.module.screens.OverlandScreen;

/**
 * The other players of a shared game: who comes and goes, how the connection
 * stands, who is being waited for, and what the host sets up while a guest
 * looks on. The game draws all of it and logs next to none.
 */
public final class Company {
    private static final int LOOK_EVERY = 10; // frames between looks for a wait drawn somewhere on the screen

    private final EventLog events;
    private int frames;

    public Company(EventLog events) {
        this.events = events;
    }

    /** Whether others are, or may be, at the table. */
    public static boolean shared() {
        LegacyViewDependencies d = Game.root();
        return d != null && d.context != null && d.context.isPotentiallyMultiplayer();
    }

    public void tick() {
        LegacyViewDependencies d = Game.root();
        ClientContext context = d == null ? null : d.context;
        if (context == null || !context.isPotentiallyMultiplayer()) {
            here = null;
            status = null;
            waiting = null;
            return;
        }
        connection(context);
        roster(context);
        choices();
        if (++frames % LOOK_EVERY == 0) {
            waits(d);
        }
    }

    // ---- the connection, as the title screen's panel words it ----

    private String status;

    private void connection(ClientContext context) {
        HostInfo host = context.getSelectedHost();
        if (host == null) {
            return;
        }
        if (host.local) {
            // Setting up, then hosting: a lobby takes its time, and may not come to be.
            told(host, context.getConnectionStatus() == ConnectionStatus.FAILED ? "mainMenu.connectionFailed"
                    : context.account.getLoginState() == IAccountClient.LoginState.LOGGED_IN ? "mainMenu.hostingLabel"
                            : "mainMenu.hostingSetup");
            return;
        }
        boolean in = context.account.getLoginState() == IAccountClient.LoginState.LOGGED_IN;
        String key;
        switch (context.getConnectionStatus()) {
            case CONNECTING:
                key = "mainMenu.connecting";
                break;
            case CONNECTED:
                key = in ? "mainMenu.loggedIn"
                        : context.account.getLoginState() == IAccountClient.LoginState.LOGGING_IN ? "mainMenu.loggingIn"
                                : "mainMenu.notConnected";
                break;
            case FAILED:
                key = "mainMenu.connectionFailed";
                break;
            default:
                key = "mainMenu.noConnection";
        }
        told(host, key);
    }

    private void told(HostInfo host, String key) {
        if (!key.equals(status)) {
            status = key;
            events.say(EventParts.PLAYERS, Actors.join(java.util.Arrays.asList(host.name, Actors.clean(Game.ui(key)))),
                    false);
        }
    }

    // ---- a choice another player made for all ----

    private Object decided;

    private void choices() {
        Object now = Choices.decided();
        if (now != null && now != decided) {
            events.say(EventParts.PLAYERS, Loc.get("ui", "player.chosen", "what", Choices.made(now)), false);
        }
        decided = now;
    }

    // ---- the games there are to join, which come in some time after they are asked for ----

    private static final int COMPLETE = 60; // frames without another
    private Object looking;
    private int games;
    private int still;

    /** dialog: the one to join a game in, up now with its list; or null. */
    public void lobbies(NewHostDialog dialog) {
        if (dialog == null) {
            looking = null;
            return;
        }
        Object list = Game.field(dialog, NewHostDialog.class, "gameList");
        com.badlogic.gdx.utils.Array<?> friends = Game.field(dialog, NewHostDialog.class, "friendLobbies");
        com.badlogic.gdx.utils.Array<?> others = Game.field(dialog, NewHostDialog.class, "publicLobbies");
        int now = friends.size + others.size;
        // Asking again keeps the list and what was in it is taken out; looking is the list as it stood.
        if (looking != list || now != games) {
            looking = list;
            games = now;
            still = 0;
        } else if (++still == COMPLETE) {
            events.say(EventParts.PLAYERS, now == 0 ? Actors.clean(Game.ui("newHost.noLobbiesFound"))
                    : now == 1 ? Loc.get("ui", "lobby.one") : Loc.get("ui", "lobby.many", "n", now), false);
        }
    }

    // ---- who is here ----

    private Map<EID, String> here;

    private void roster(ClientContext context) {
        if (!(context.account instanceof AccountClient)
                || context.account.getLoginState() != IAccountClient.LoginState.LOGGED_IN) {
            here = null;
            return;
        }
        Map<EID, String> now = new LinkedHashMap<EID, String>();
        com.badlogic.gdx.utils.Array<PublicServerParticipant> all = ((AccountClient) context.account).playerCredentials;
        for (int i = 0; i < all.size; i++) {
            now.put(all.get(i).player.id, all.get(i).player.name);
        }
        if (now.isEmpty()) {
            return; // not told yet
        }
        // Within a story the game's own log tells of players joining it and dropping out.
        if (here != null && Game.content() instanceof RootMenuScreen) {
            for (Map.Entry<EID, String> one : now.entrySet()) {
                if (!here.containsKey(one.getKey())) {
                    events.say(EventParts.PLAYERS, Loc.get("ui", "player.joined", "who", one.getValue()), false);
                }
            }
            for (Map.Entry<EID, String> one : here.entrySet()) {
                if (!now.containsKey(one.getKey())) {
                    events.say(EventParts.PLAYERS, Loc.get("ui", "player.left", "who", one.getValue()), false);
                }
            }
        }
        here = now;
    }

    // ---- who is waited for: a line the game draws over the players' coins ----

    private static final int LASTING = 5; // looks: a page that is still being laid out draws it for a moment
    private String seen;
    private int looks;
    private String waiting;
    private boolean reading;

    private void waits(LegacyViewDependencies d) {
        String stillReading = Actors.clean(Game.ui("storyDialog.othersStillReading"));
        String others = Actors.clean(Game.ui("multiplayer.waitingForOtherPlayers"));
        List<Stage> stages = new ArrayList<Stage>(Game.stages());
        stages.add(d.popUpManager.getStage());
        Actor line = null;
        for (Stage stage : stages) {
            Actor found = drawn(stage.getRoot(), stillReading, others);
            line = found != null ? found : line;
        }
        if (line == null) {
            if (waiting != null && reading) {
                events.say(EventParts.PLAYERS, Loc.get("ui", "player.all_ready"), false);
            }
            waiting = null;
            seen = null;
            return;
        }
        List<String> parts = new ArrayList<String>();
        parts.add(Actors.ownText(line));
        boolean stories = parts.get(0).equals(stillReading);
        Group around = line.getParent();
        boolean after = false;
        for (Actor beside : around.getChildren().toArray()) {
            if (after) {
                coins(beside, parts);
            }
            after |= beside == line;
        }
        if (Game.content() instanceof GameResultsScreen) {
            parts = unfinished(); // no coins are drawn at a story's end, and the line itself takes the focus
        }
        String now = Actors.join(parts);
        looks = now.equals(seen) ? looks + 1 : 0;
        seen = now;
        if (looks >= LASTING && !now.equals(waiting)) {
            waiting = now;
            reading = stories;
            events.say(EventParts.PLAYERS, now.isEmpty() ? null : now, false);
        }
    }

    private static List<String> unfinished() {
        List<String> out = new ArrayList<String>();
        Object display = Game.field(Game.content(), GameResultsScreen.class, "creditsDisplay");
        EntitiesCollection entities = display == null ? null
                : Game.<EntitiesCollection>field(display, GameResultsDisplay.class, "entities");
        if (entities != null) {
            for (RemotePlayerPresence other : entities.components(RemotePlayerPresence.class)) {
                Participant p = Participant.byId(entities, other.playerId);
                if (!other.isDonePromoting && p != null && p.isActive && p.playerModel != null) {
                    out.add(p.playerModel.name);
                }
            }
        }
        return out;
    }

    // The battle's wait fades in, so that a passing one is never seen: half way there it is a wait.
    private static Actor drawn(Actor a, String one, String other) {
        if (!a.isVisible() || a.getColor().a < 0.5f) {
            return null;
        }
        if (a instanceof Label || a instanceof NiceLabel || a instanceof FancyLabel) {
            String text = Actors.ownText(a);
            return text != null && (text.equals(one) || text.equals(other)) ? a : null;
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                Actor found = drawn(child, one, other);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void coins(Actor a, List<String> out) {
        if (a instanceof RemotePlayerPresence.RemotePlayerCoin) {
            out.add(name((RemotePlayerPresence.RemotePlayerCoin) a));
        } else if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                coins(child, out);
            }
        }
    }

    private static String name(RemotePlayerPresence.RemotePlayerCoin coin) {
        return Game.<PlayerModel>field(coin, RemotePlayerPresence.RemotePlayerCoin.class, "playerModel").name;
    }

    /** A player's coin, which draws two letters of the name: all of it, and how far they are where it shows that. */
    public static String coin(RemotePlayerPresence.RemotePlayerCoin coin) {
        switch (coin.currentStatus) {
            case done:
                return Loc.get("ui", "player.done", "who", name(coin));
            case readingAlong:
                return Loc.get("ui", "player.along", "who", name(coin));
            default:
                return name(coin);
        }
    }

    // ---- what another player changes on a page both have open ----

    private static final long OWN_NANOS = 1500000000L; // so long after a key of this player's, a change is theirs

    private static final int SETTLED = 30; // frames in which a page just opened still fills in
    private int settled;
    private Object followed;
    private Map<ControlId, String> before;

    /** page: what the players share, its lines compared from one frame to the next; null for nothing. */
    public void follow(Object page, GraphNavigator nav) {
        if (page == null) {
            followed = null;
            before = null;
            return;
        }
        Map<ControlId, String> now = nav.lines();
        if (now.isEmpty()) {
            return; // between two builds
        }
        settled = page.equals(followed) ? settled + 1 : 0;
        if (settled > SETTLED && nav.sinceActivated() > OWN_NANOS) {
            String over = null;
            for (Map.Entry<ControlId, String> line : now.entrySet()) {
                String was = before.get(line.getKey());
                boolean landed = was == null && line.getKey().equals(nav.focusedId()); // its landing says it
                if (!line.getValue().isEmpty() && !line.getValue().equals(was) && !landed) {
                    // A calamity stands over the box that cancels it.
                    boolean box = page instanceof CalamitiesPopup && was != null && over != null;
                    events.say(EventParts.PLAYERS, box ? Actors.join(java.util.Arrays.asList(over, line.getValue()))
                            : line.getValue(), false);
                }
                over = line.getValue();
            }
        }
        followed = page;
        before = now;
    }

    // ---- what another player makes at the workshop, from stores all share ----

    private Object craftingFor;
    private final java.util.Set<EID> worn = new java.util.HashSet<EID>();

    /** d: the workshop on screen, or null. */
    public void crafts(LegacyViewDependencies d, GraphNavigator nav) {
        if (!shared() || d == null || d.entities == null) {
            craftingFor = null;
            return;
        }
        boolean first = craftingFor != d.entities;
        if (first) {
            worn.clear();
            craftingFor = d.entities;
        }
        for (Hero hero : d.entities.components(Hero.class)) {
            Attachments gear = Attachments.any(hero.getParentEntity());
            for (int i = 0; gear != null && i < gear.equipped.size; i++) {
                Entity item = d.entities.entity(gear.equipped.get(i));
                if (item != null && worn.add(item.id) && !first && nav.sinceActivated() > OWN_NANOS) {
                    events.say(EventParts.PLAYERS, Loc.get("ui", "event.gained", "who",
                            Units.name(d, hero.getParentEntity()), "what", Units.name(d, item)), false);
                }
            }
        }
    }

    // ---- time on the map, which any player may start and stop ----

    private static final int PASSING = 15; // frames: an order carried out at once runs time for fewer
    private int running;
    private boolean theirs;

    /** d: the map on screen. */
    public void time(LegacyViewDependencies d, GraphNavigator nav) {
        CampaignTime time = !shared() || d == null || d.entities == null ? null : CampaignTime.any(d.entities);
        if (time == null) {
            running = 0;
            theirs = false;
            return;
        }
        if (time.isRunning) {
            if (running++ == 0) {
                theirs = nav.sinceActivated() > OWN_NANOS;
            }
            if (running == PASSING && theirs) {
                events.say(EventParts.PLAYERS, Loc.get("ui", "player.time_starts"), false);
            }
        } else {
            if (running >= PASSING && theirs) {
                events.say(EventParts.PLAYERS, Loc.get("ui", "player.time_stops", "when", OverlandScreen.date()), false);
            }
            running = 0;
        }
    }

    // ---- where on the map the others are, which it shows in their colors ----

    /** The other players who have a land or border, or someone or something on it, selected or under their pointer. */
    static List<String> watching(LegacyViewDependencies d, EID land) {
        List<String> out = new ArrayList<String>();
        for (RemotePlayerPresence other : d.entities.components(RemotePlayerPresence.class)) {
            PlayerPresenceDTO.SelectedEntity at = other.getSelectedEntity();
            Participant p = Participant.findPlayer(d.entities, other.playerId);
            if (at != null && p != null && p.isActive && p.playerModel != null
                    && (on(d, at.selected, land) || on(d, at.hovered, land))) {
                out.add(p.playerModel.name);
            }
        }
        return out;
    }

    private static boolean on(LegacyViewDependencies d, EID what, EID land) {
        if (what == null || d.entities.entity(what) == null) {
            return false;
        }
        OverlandTile tile = what.equals(land) ? null : OverlandTile.best(d.entities, what);
        return what.equals(land) || tile != null && tile.id().equals(land);
    }

    // ---- whose hero it is ----

    /** The other player who alone commands it, or null. */
    public static String commander(LegacyViewDependencies d, Entity e) {
        Controlled c = Controlled.any(e);
        LocalPlayer me = LocalPlayer.any(d.entities);
        if (c == null || c.exclusiveControlPlayer == null || me == null || me.player == null
                || c.exclusiveControlPlayer.equals(me.player.id)) {
            return null;
        }
        Participant p = Participant.findPlayer(d.entities, c.exclusiveControlPlayer);
        return p == null || !p.isActive || p.playerModel == null ? null : p.playerModel.name;
    }
}
