package wm.module;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.ui.LegacyUIRoot;
import com.worldwalkergames.legacy.ui.MainScreen;
import com.worldwalkergames.legacy.ui.titlescreen.ITopLevelScreen;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.contracts.Dispatcher;
import wm.contracts.WmLog;

/**
 * The way into the running game: its root, the screen it shows, its popups.
 * Everything is read from the live objects on each call; only reflection
 * handles are kept.
 */
public final class Game {
    private Game() {
    }

    private static final Map<String, Field> FIELDS = new HashMap<String, Field>();
    private static final Map<String, Method> METHODS = new HashMap<String, Method>();
    private static final Set<String> REPORTED = new HashSet<String>();

    /** A field of owner (declared there, whatever its access), or null with one log line. */
    @SuppressWarnings("unchecked")
    public static <T> T field(Object target, Class<?> owner, String name) {
        String key = owner.getName() + "#" + name;
        try {
            Field f = FIELDS.get(key);
            if (f == null) {
                f = owner.getDeclaredField(name);
                f.setAccessible(true);
                FIELDS.put(key, f);
            }
            return (T) f.get(target);
        } catch (ReflectiveOperationException e) {
            report(key, e);
            return null;
        }
    }

    /** Set a field of owner, whatever its access. */
    public static void set(Object target, Class<?> owner, String name, Object value) {
        field(target, owner, name); // resolves and keeps the handle, or reports it
        Field f = FIELDS.get(owner.getName() + "#" + name);
        if (f != null) {
            try {
                f.set(target, value);
            } catch (IllegalAccessException e) {
                report(owner.getName() + "#" + name, e);
            }
        }
    }

    /** Call a method of owner by name and argument count. */
    @SuppressWarnings("unchecked")
    public static <T> T call(Object target, Class<?> owner, String name, Object... args) {
        String key = owner.getName() + "#" + name + "/" + args.length;
        try {
            Method m = METHODS.get(key);
            if (m == null) {
                for (Method candidate : owner.getDeclaredMethods()) {
                    if (candidate.getName().equals(name) && candidate.getParameterTypes().length == args.length
                            && !candidate.isBridge()) {
                        m = candidate;
                        break;
                    }
                }
                if (m == null) {
                    throw new NoSuchMethodException(key);
                }
                m.setAccessible(true);
                METHODS.put(key, m);
            }
            return (T) m.invoke(target, args);
        } catch (ReflectiveOperationException e) {
            report(key, e);
            return null;
        }
    }

    private static void report(String key, Throwable t) {
        if (REPORTED.add(key)) {
            WmLog.error("reflection failed for " + key, t.getCause() != null ? t.getCause() : t);
        }
    }

    public static MainScreen main() {
        Object app = Dispatcher.game();
        return app == null ? null : Game.<MainScreen>field(app, app.getClass(), "ui");
    }

    /** The root's dependencies: popups, tooltips, options. Null while the game boots. */
    public static LegacyViewDependencies root() {
        MainScreen main = main();
        return main == null ? null : Game.<LegacyViewDependencies>field(main, LegacyUIRoot.class, "dependencies");
    }

    public static ITopLevelScreen content() {
        MainScreen main = main();
        return main == null ? null : Game.<ITopLevelScreen>field(main, MainScreen.class, "content");
    }

    /** Those of the game being played, its company in them; the root's where none is. */
    public static LegacyViewDependencies dependencies() {
        ITopLevelScreen content = content();
        LegacyViewDependencies d = !(content instanceof com.worldwalkergames.legacy.ui.Screen) ? null
                : Game.<LegacyViewDependencies>field(content, com.worldwalkergames.legacy.ui.Screen.class, "dependencies");
        return d != null ? d : root();
    }

    /** The open popups, bottom first. */
    public static List<IPopUp> popups() {
        List<IPopUp> out = new ArrayList<IPopUp>();
        LegacyViewDependencies d = root();
        if (d == null || d.popUpManager == null) {
            return out;
        }
        Array<IPopUp> all = d.popUpManager.getPopups();
        for (int i = 0; i < all.size; i++) {
            out.add(all.get(i));
        }
        return out;
    }

    /** The stages taking input, the popups' own left out. */
    public static List<Stage> stages() {
        List<Stage> out = new ArrayList<Stage>();
        LegacyViewDependencies d = root();
        InputProcessor proc = Gdx.input.getInputProcessor();
        if (d == null || d.popUpManager == null || !(proc instanceof InputMultiplexer)) {
            return out;
        }
        Array<InputProcessor> all = ((InputMultiplexer) proc).getProcessors();
        for (int i = 0; i < all.size; i++) {
            if (all.get(i) instanceof Stage && all.get(i) != d.popUpManager.getStage()) {
                out.add((Stage) all.get(i));
            }
        }
        return out;
    }

    /** A string of the game's interface table, in its language. */
    public static String ui(String key, String... params) {
        LegacyViewDependencies d = root();
        return d == null || d.gameStrings == null ? null : d.gameStrings.ui(key, params);
    }
}
