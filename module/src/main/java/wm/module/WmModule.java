package wm.module;

import java.util.function.Consumer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.InputProcessor;

import wm.contracts.HostServices;
import wm.contracts.ModModule;
import wm.contracts.WmLog;
import wm.core.buffers.EventLog;
import wm.core.input.InputRegistry;
import wm.core.input.KeyBindings;
import wm.core.input.KeyNames;
import wm.core.loc.Loc;
import wm.core.nav.GraphDefaults;
import wm.core.nav.GraphNavigator;
import wm.core.nav.NavAction;
import wm.core.nav.ScreenManager;
import wm.module.screens.BattleScreen;
import wm.module.screens.DropdownScreen;
import wm.module.screens.EventParts;
import wm.module.screens.HelpScreen;
import wm.module.screens.IntervalNodes;
import wm.module.screens.KeysScreen;
import wm.module.screens.ListsScreen;
import wm.module.screens.ModMenuScreen;
import wm.module.screens.OverlandScreen;
import wm.module.screens.PopupScreen;
import wm.module.screens.RoadScreen;
import wm.module.screens.RootMenuNodes;
import wm.module.screens.StageScreen;
import wm.module.screens.StoryScreen;
import wm.module.settings.ModSettings;
import wm.module.sound.BoardSounds;
import wm.module.world.Company;
import wm.module.world.Narrator;
import wm.module.world.VirtualPad;

/**
 * The reloadable module: day-to-day work goes here. Wires the graph
 * navigator, the screen stack and the input processor over the game. The
 * class name is a fixed contract with the host's ModuleLoader.
 */
public class WmModule implements ModModule {
    private static final boolean DEV = "1".equals(System.getProperty("wm.dev"));

    private HostServices host;
    private GraphNavigator nav;
    private ScreenManager screens;
    private WmInput input;
    private HelpScreen help;
    private DropdownScreen dropdown;
    private Buffers buffers;
    private GameKeyScheme gameKeys;
    private EventLog events;
    private final VirtualPad pad = new VirtualPad();
    private BattleScreen battle;
    private OverlandScreen overland;
    private Narrator narrator;
    private Company company;
    private BoardSounds sounds;
    private boolean greeted;
    private UpdateChecker updates; // null after the one check has been answered, or without one

    @Override
    public void load(HostServices h) {
        this.host = h;
        // A core resolved from a permanent loader would shadow every rebuilt one.
        if (GraphNavigator.class.getClassLoader() != WmModule.class.getClassLoader()) {
            throw new IllegalStateException("wm.core resolved from " + GraphNavigator.class.getClassLoader()
                    + ", not the module loader: core must ship in the module jar only");
        }
        GraphDefaults.install();
        Locales.load(); // before anything speaks
        ModSettings settings = ModSettings.load();
        nav = new GraphNavigator(h.speech());
        screens = new ScreenManager(nav, h.speech());
        events = new EventLog(h.speech(), settings.announcements);
        events.setOthers(new java.util.function.LongSupplier() {
            @Override
            public long getAsLong() {
                return nav.spoken();
            }
        });
        screens.register(new StageScreen());
        screens.register(new RootMenuNodes());
        sounds = new BoardSounds(settings.sounds);
        Lists lists = new Lists(settings.lists, nav);
        battle = new BattleScreen(nav, pad, lists.lists(), sounds);
        screens.register(battle);
        overland = new OverlandScreen(nav, pad, lists.lists(), sounds);
        screens.register(overland);
        screens.register(new IntervalNodes(nav, events));
        RoadScreen road = new RoadScreen(nav);
        screens.register(road);
        KeysScreen keysMenu = new KeysScreen(h, nav);
        for (int level = 0; level < PopupScreen.LEVELS; level++) {
            screens.register(new PopupScreen(level, nav, keysMenu));
        }
        screens.register(new StoryScreen(nav, events));
        screens.register(keysMenu);
        ListsScreen listsMenu = new ListsScreen(h, nav, keysMenu, lists);
        screens.register(listsMenu);
        ModMenuScreen menu = new ModMenuScreen(h, nav, keysMenu, listsMenu, sounds);
        screens.register(menu);
        dropdown = new DropdownScreen(h, nav);
        screens.register(dropdown);
        help = new HelpScreen(h, nav);
        screens.register(help);
        narrator = new Narrator(events);
        company = new Company(events);
        buffers = new Buffers(nav, events, h.speech());
        InputRegistry keys = WmKeys.build(help, menu, nav, buffers, battle, overland, road);
        help.setKeys(keys);
        overland.setKeys(keys);
        KeyNames.setLayout(GameKeys.LAYOUT);
        KeyBindings bindings = new KeyBindings(keys, settings.keys.get(), new Consumer<String>() {
            @Override
            public void accept(String changed) {
                ModSettings.get().keys.set(changed);
            }
        });
        keysMenu.setKeys(bindings);
        lists.setKeys(keys, bindings);
        input = new WmInput(screens, nav, help, keysMenu, keys);
        GameKeys.setInput(keys, input);
        gameKeys = new GameKeyScheme(settings.gameKeys);
        WmLog.info("module generation " + h.generation() + " loaded, version " + ModVersion.current());
        if (h.generation() == 1) {
            // One request per launch: a reload does not ask, or say, again.
            if (settings.checkUpdates.get()) {
                updates = new UpdateChecker();
                updates.start(ModVersion.current());
            } else {
                WmLog.info("[update] check skipped: turned off in the settings");
            }
        } else {
            greeted = true;
            h.speech().speak(Loc.get("ui", "module_reloaded", "generation", h.generation()), true);
        }
    }

    @Override
    public void tick() {
        if (DEV) {
            DevDriver.ensureContinuousRendering();
        }
        if (Game.content() == null) {
            return; // booting, or between two screens
        }
        Locales.tick(); // follow the game's live language option
        if (!greeted) {
            greeted = true;
            host.speech().speak(Loc.get("ui", "greeting", "version", ModVersion.current()), false);
        }
        if (gameKeys.tick()) {
            host.speech().speak(Loc.get("ui", "keys.game_added"), false);
        }
        reassertInput();
        pad.attach(BattleScreen.mission() != null ? BattleScreen.mission() : OverlandScreen.campaign());
        narrator.tick(); // what happened, ahead of the focus it moves
        company.tick();
        screens.tick();
        company.lobbies(PopupScreen.lobbies(screens.current()));
        company.crafts(IntervalNodes.workshop(), nav);
        company.follow(Company.shared() ? PopupScreen.watched(screens.current()) : null, nav);
        if (battle.isActive()) {
            battle.tick();
            narrator.units(BattleScreen.mission());
            narrator.moves(BattleScreen.mission(), BattleScreen.shown(BattleScreen.mission(), false));
            narrator.goals(BattleScreen.mission(), com.worldwalkergames.legacy.game.model.GameType.MISSION);
        } else if (overland.isActive()) {
            overland.tick();
            company.time(OverlandScreen.campaign(), nav);
            narrator.goals(OverlandScreen.campaign(), com.worldwalkergames.legacy.game.model.GameType.CAMPAIGN);
        }
        help.tick();
        dropdown.tick();
        buffers.tick();
        // Last, so that it queues behind what the player is on.
        if (updates != null && updates.newerVersion() != null) {
            events.say(EventParts.UPDATE, Loc.get("ui", "update_available", "version", updates.newerVersion()), false);
            updates = null;
        }
    }

    // The game adds and removes processors as its screens change, so the head slot is checked every frame.
    private void reassertInput() {
        InputProcessor proc = Gdx.input.getInputProcessor();
        if (!(proc instanceof InputMultiplexer)) {
            return;
        }
        InputMultiplexer m = (InputMultiplexer) proc;
        if (m.getProcessors().size == 0 || m.getProcessors().first() != input) {
            m.removeProcessor(input);
            m.addProcessor(0, input);
            WmLog.info("input processor installed at multiplexer head");
        }
    }

    @Override
    public void dispose() {
        pad.attach(null);
        narrator.detach();
        battle.dispose();
        sounds.dispose();
        // The game's multiplexer must not keep a reference into this module's classloader.
        try {
            InputProcessor proc = Gdx.input.getInputProcessor();
            if (proc instanceof InputMultiplexer) {
                ((InputMultiplexer) proc).removeProcessor(input);
            }
        } catch (Throwable t) {
            WmLog.error("failed to remove input processor on dispose", t);
        }
    }

    @Override
    public String devCommand(String command, String arg) {
        if ("input".equals(command) && arg != null) {
            return DevDriver.input(arg, input);
        }
        if ("screenshot".equals(command) && arg != null) {
            return DevDriver.screenshot(arg);
        }
        if ("gui".equals(command)) {
            Object content = Game.content();
            return "game screen: " + (content == null ? "none" : content.getClass().getSimpleName()) + "\npopups: "
                    + DevDriver.popups() + "\n" + nav.devDump();
        }
        if ("actors".equals(command)) {
            return DevDriver.actors();
        }
        if ("buffers".equals(command)) {
            return buffers.devDump();
        }
        if ("events".equals(command)) {
            return events.devDump();
        }
        if ("sounds".equals(command)) {
            return sounds.devDump();
        }
        if ("nav".equals(command) && arg != null) {
            try {
                NavAction action = NavAction.valueOf(arg.trim().toUpperCase());
                return "nav " + action + " consumed=" + nav.onAction(action);
            } catch (IllegalArgumentException e) {
                return "unknown nav action: " + arg;
            }
        }
        return null;
    }
}
