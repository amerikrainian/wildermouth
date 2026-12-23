package wm.devrepl;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.editor.ComicEditorCanvas;
import com.worldwalkergames.legacy.editor.ContentEditor;
import com.worldwalkergames.legacy.game.action.Action.ActionTarget;
import com.worldwalkergames.legacy.game.action.RoleMap;
import com.worldwalkergames.legacy.game.mechanics.FakeEntityManager;
import com.worldwalkergames.legacy.game.mission.InputActionBus;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.comics.ComicNode;
import com.worldwalkergames.legacy.game.model.comics.ComicPanel;
import com.worldwalkergames.legacy.game.model.effect.AbilityTarget;
import com.worldwalkergames.legacy.game.model.effect.Effect;
import com.worldwalkergames.legacy.game.model.effect.Role;
import com.worldwalkergames.legacy.game.model.legacy.LegacyEntityFactory;
import com.worldwalkergames.legacy.game.model.legacy.LegacyQuery;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.render.SimpleFrameBuffer;
import com.worldwalkergames.legacy.ui.comics.ComicBuilder;

/**
 * Draws authored comic panels to PNG, for captions to be written and checked
 * against. The heroes are the game's own comic editor's stand-ins, each named
 * for the role it plays, so name tags and dialogue say who is who.
 *
 * The plan is a line per panel, "id TAB effect id TAB path" and more, the path as
 * tools/comics/comics.py writes it: /outcomes[0]/script[8]/splitBranches[1][0].
 * Writes ID.png, ID_prev.png, ID_next.png and ID.json for each.
 */
public final class ComicRender {
    private static final int BEFORE = 4;
    private static final int AFTER = 2;
    // Twice the page the editor lays out. Enlarging the camera instead clips every figure to a quarter.
    private static final float PAGE = 1440.0F;
    private static final Pattern STEP = Pattern.compile("/(\\w+)((?:\\[\\d+\\])*)");
    private static final Pattern INDEX = Pattern.compile("\\[(\\d+)\\]");

    private final LegacyViewDependencies outer;
    private final File out;
    private final ComicEditorCanvas canvas;
    private final LegacyViewDependencies deps;
    private final ComicBuilder builder;
    private final RoleMap roles;
    private final FakeEntityManager fakes;
    private final Map<Object, String> names = new LinkedHashMap<>();
    private final java.util.Set<Role> dressed = new java.util.HashSet<>();
    private final Method keyOf;

    private ComicRender(LegacyViewDependencies d, File out) throws Exception {
        this.outer = d;
        this.out = out;
        d.dataContext.getAspectIndex().loadThemes(d.dataContext);
        InputActionBus bus = newBus(d);
        canvas = new ComicEditorCanvas(d, bus, new ContentEditor(d.dataContext, d.gameStrings));
        deps = (LegacyViewDependencies) get(canvas, "dependencies");
        roles = (RoleMap) get(canvas, "roles");
        fakes = (FakeEntityManager) get(canvas, "fakeEntityManager");
        builder = new ComicBuilder(deps, null);
        // The mod's own, so that what is drawn here is found there.
        keyOf = wm.contracts.Dispatcher.current().getClass().getClassLoader().loadClass("wm.core.comics.PanelKey")
                .getMethod("of", Object.class);
    }

    /**
     * Draws the plan, one event a frame so that the game stays alive, and logs to OUT/draw.log as it
     * goes; the last line is DONE. JShell evaluates on a thread of its own, which has no GL, so the
     * work is posted to the render thread. The mod is a campaign's folder name, empty for the base game.
     */
    public static String start(LegacyViewDependencies d, String mod, String plan, String outDir) throws Exception {
        final File out = new File(outDir);
        out.mkdirs();
        final File log = new File(out, "draw.log");
        Files.write(log.toPath(), new byte[0]);
        final Map<String, List<String[]>> byEffect = new LinkedHashMap<>();
        for (String line : Files.readAllLines(new File(plan).toPath(), StandardCharsets.UTF_8)) {
            String[] f = line.split("\t");
            if (f.length >= 3) {
                byEffect.computeIfAbsent(f[1], k -> new ArrayList<>()).add(f);
            }
        }
        final java.util.Iterator<Map.Entry<String, List<String[]>>> todo = byEffect.entrySet().iterator();
        Gdx.app.postRunnable(new Runnable() {
            private ComicRender render;

            @Override
            public void run() {
                try {
                    if (render == null) {
                        // A campaign's events are loaded only while it is being played.
                        d.dataContext.applyMenuModsString(mod.isEmpty() ? new Array<String>() : Array.with(mod), null);
                        render = new ComicRender(d, out);
                    }
                    if (todo.hasNext()) {
                        Map.Entry<String, List<String[]>> e = todo.next();
                        say(log, render.event(e.getKey(), e.getValue()));
                        Gdx.app.postRunnable(this);
                        return;
                    }
                } catch (Throwable t) {
                    say(log, "FAILED: " + trace(t) + "\n");
                }
                if (render != null) {
                    render.builder.dispose();
                    render.canvas.dispose();
                }
                say(log, "DONE\n");
            }
        });
        return "drawing " + byEffect.size() + " events";
    }

    static void say(File log, String text) {
        Gdx.files.absolute(log.getAbsolutePath()).writeString(text, true, "UTF-8");
    }

    static String trace(Throwable t) {
        java.io.StringWriter w = new java.io.StringWriter();
        t.printStackTrace(new java.io.PrintWriter(w));
        return w.toString();
    }

    private String event(String id, List<String[]> panels) {
        StringBuilder said = new StringBuilder();
        try {
            Effect effect = outer.dataContext.getAspectIndex().effect(id);
            if (effect == null) {
                return "FAILED " + id + ": the game has not loaded this event\n";
            }
            cast(effect);
            boolean changed = false;
            for (String[] f : panels) {
                try {
                    String change = f.length > 6 ? f[6] : "";
                    if (changed || !change.isEmpty()) {
                        cast(effect);
                    }
                    changed = !change.isEmpty();
                    changeBodies(change);
                    said.append(f[0]).append(' ').append(panel(effect, f[0], f[2])).append('\n');
                } catch (Throwable t) {
                    said.append("FAILED ").append(f[0]).append(": ").append(trace(t)).append('\n');
                }
            }
        } catch (Throwable t) {
            said.append("FAILED ").append(id).append(": ").append(trace(t)).append('\n');
        }
        return said.toString();
    }

    /** What the editor's showEffect does, with the same cast every time and none of its panels. */
    private void cast(Effect effect) throws Exception {
        long seed = effect.id.hashCode();
        ((Random) get(canvas, "random")).setSeed(seed);
        builder.clearCache();
        ComicBuilder.clearStoredBG();
        fakes.clear();
        fakes.setSeed(seed);
        roles.clear();
        dressed.clear();
        roles.setEffectId(effect.id);
        // Kept only while the effect stays the same, so that is said first.
        set(fakes, "prevEffect", effect);
        fakes.numberToCreate = new HashMap<>();
        fakes.aspectsToAdd = new HashMap<>();
        for (Role role : new Role[] {Role.warrior, Role.hunter, Role.mystic}) {
            fakes.aspectsToAdd.put(role, Array.with(role.name()));
        }
        fakes.aspectsToAdd.put(Role.npc, Array.with("farmer"));
        for (AbilityTarget target : effect.targets) {
            fakes.buildForTarget(effect, target, roles);
        }
        if (effect.implications != null) {
            try {
                fakes.executeImplications(effect, roles);
            } catch (RuntimeException e) {
                System.err.println("[wildermouth] " + effect.id + ": implications failed, stand-ins fill in: " + e);
            }
        }
        Method boost = ComicEditorCanvas.class.getDeclaredMethod("boostRelationships");
        boost.setAccessible(true);
        boost.invoke(canvas);
        name();
    }

    private void name() {
        names.clear();
        for (Role role : roles.getRoles()) {
            Array<ActionTarget> all = roles.getAll(role);
            for (int i = 0; all != null && i < all.size; i++) {
                Entity e = deps.entities.entity(all.get(i).entityId);
                if (e == null || !e.contains(Individual.class) || names.containsKey(e.id)) {
                    continue;
                }
                String name = Character.toUpperCase(role.name().charAt(0)) + role.name().substring(1)
                        + (all.size > 1 ? "-" + (i + 1) : "");
                Status.of(e).name = name;
                names.put(e.id, name);
            }
        }
    }

    /** What the event does to its heroes on the way to a panel, "leader=hawk/wings,hook=crow/head". */
    private void changeBodies(String change) {
        for (String one : change.isEmpty() ? new String[0] : change.split(",")) {
            String[] who = one.split("=");
            String[] theme = who[1].split("/");
            Array<ActionTarget> all = roles.getAll(Role.valueOf(who[0]));
            for (int i = 0; all != null && i < all.size; i++) {
                deps.api.cheatApplyThemePiece(all.get(i).entityId, theme[0], theme[1]);
            }
        }
    }

    /** Someone for each role these panels draw that the event would only fill as it runs. */
    private void understudies(Effect effect, Array<ComicPanel> panels) throws Exception {
        boolean added = false;
        for (ComicPanel panel : panels) {
            for (ComicPanel.ActorSlot slot : panel.actorSlots) {
                if (slot == null || slot.role == null || slot.assetSpec != null) {
                    continue;
                }
                String role = slot.role.name();
                Array<ActionTarget> all = roles.getAll(slot.role);
                boolean monster = role.matches("(monster|foe|deadFoe|threat).*");
                // Labels drawn as actors have no body: "aspect", "statCharisma".
                if (role.matches("(aspect|stat[A-Z]).*") || all != null && all.size > 0
                        && (!monster || names.isEmpty() || deps.entities.entity(all.get(0).entityId) == null
                                || !names.containsKey(all.get(0).entityId) || dressed.contains(slot.role))) {
                    continue;
                }
                Entity e;
                if (monster) {
                    LegacyEntityFactory factory = (LegacyEntityFactory) get(fakes, "entityFactory");
                    List<String> ids = new ArrayList<>();
                    for (String id : factory.getMonsterIds()) {
                        ids.add(id);
                    }
                    java.util.Collections.sort(ids);
                    e = factory.individual(LegacyQuery.individual(ids.get(Math.abs((effect.id + role).hashCode()) % ids.size())))
                            .getParentEntity();
                    Method hydrate = FakeEntityManager.class.getDeclaredMethod("hydrate", Entity.class);
                    hydrate.setAccessible(true);
                    hydrate.invoke(fakes, e);
                    roles.clear(slot.role);
                } else {
                    AbilityTarget target = new AbilityTarget();
                    target.role = slot.role;
                    target.type = AbilityTarget.TargetType.UNIT;
                    e = fakes.createAndHydrate(effect, target);
                }
                roles.add(slot.role, e);
                dressed.add(slot.role);
                added = true;
            }
        }
        if (added) {
            name();
        }
    }

    private String panel(Effect effect, String id, String path) throws Exception {
        // Down the path to the script, then on through the splits, each held to the branch named.
        Object at = effect;
        Array<ComicNode> script = null;
        ComicNode node = null;
        Matcher m = STEP.matcher(path);
        while (m.find()) {
            List<Integer> idx = new ArrayList<>();
            Matcher n = INDEX.matcher(m.group(2));
            while (n.find()) {
                idx.add(Integer.parseInt(n.group(1)));
            }
            if ("splitBranches".equals(m.group(1))) {
                ComicNode.Split split = (ComicNode.Split) node;
                split.overrideBranch = idx.get(0);
                node = split.splitBranches.get(idx.get(0)).get(idx.get(1));
                continue;
            }
            Object field = get(at, m.group(1));
            if (!idx.isEmpty() && field instanceof Array && ((Array<?>) field).get(idx.get(0)) instanceof ComicNode) {
                @SuppressWarnings("unchecked")
                Array<ComicNode> found = (Array<ComicNode>) field;
                script = found;
                for (ComicNode c : script) {
                    if (c != null) {
                        c.clearSplitOverrides();
                    }
                }
                node = script.get(idx.get(0));
            } else {
                at = idx.isEmpty() ? field : field instanceof Array ? ((Array<?>) field).get(idx.get(0))
                        : java.lang.reflect.Array.get(field, idx.get(0));
            }
        }
        ComicPanel wanted = ((ComicNode.Panel) node).panel;
        float gap = deps.screenInfo.scale(5.0F);
        // The background the last script left; its textures stay for the event's other panels.
        set(builder, "defaultBg", null);
        builder.computePanelSizes(deps.screenInfo.scale(PAGE), 0.9F, gap, 3);
        builder.setDefaultStyleSpec();
        Array<ComicPanel> panels = builder.resolvePanels(script, roles);
        understudies(effect, panels);
        builder.layoutPanels(panels, roles);
        int here = panels.indexOf(wanted, true);
        if (here < 0) {
            throw new IllegalStateException("the panel is not among those its script comes to");
        }
        String own = dialogue(panels, here, here + 1);
        if (!"[[]]".equals(own)) {
            // Silent only in some tellings: drawn as in those, with the faces their author gave.
            for (ComicPanel.ActorSlot slot : wanted.actorSlots) {
                if (slot != null) {
                    slot.overrideForm = null;
                }
            }
            for (ComicPanel.TextBox box : wanted.textSlots) {
                box.text = null;
            }
            builder.layoutPanel(wanted, roles);
        }
        draw(wanted, id + ".png");
        if (here > 0) {
            draw(panels.get(here - 1), id + "_prev.png");
        }
        if (here + 1 < panels.size) {
            draw(panels.get(here + 1), id + "_next.png");
        }
        StringBuilder j = new StringBuilder("{");
        j.append("\"id\":").append(q(id)).append(",\"key\":").append(q((String) keyOf.invoke(null, wanted))).append(",\"effect\":").append(q(effect.id)).append(",\"path\":").append(q(path));
        j.append(",\"index\":").append(here).append(",\"count\":").append(panels.size);
        j.append(",\"size\":").append(q(String.valueOf(wanted.size))).append(",\"bg\":").append(q(wanted.resolvedBg));
        j.append(",\"hasPrev\":").append(here > 0).append(",\"hasNext\":").append(here + 1 < panels.size);
        j.append(",\"slots\":[");
        String sep = "";
        for (ComicPanel.ActorSlot s : wanted.actorSlots) {
            if (s == null) {
                continue;
            }
            j.append(sep).append("{\"role\":").append(q(s.assetSpec != null || s.role == null ? null : s.role.name()));
            j.append(",\"roleIndex\":").append(s.roleIndex).append(",\"asset\":").append(q(s.assetSpec));
            j.append(",\"who\":").append(q(s.entityId == null ? null : names.get(s.entityId)));
            j.append(",\"form\":").append(q(s.overrideForm != null ? s.overrideForm : s.form));
            j.append(",\"facing\":").append(q(String.valueOf(s.facing)));
            j.append(",\"x\":").append(s.anchor.x).append(",\"y\":").append(s.anchor.y).append(",\"scale\":").append(s.size).append('}');
            sep = ",";
        }
        j.append("],\"before\":").append(dialogue(panels, Math.max(0, here - BEFORE), here));
        j.append(",\"own\":").append(own);
        j.append(",\"after\":").append(dialogue(panels, here + 1, Math.min(panels.size, here + 1 + AFTER))).append('}');
        Files.write(new File(out, id + ".json").toPath(), j.toString().getBytes(StandardCharsets.UTF_8));
        return "ok, panel " + (here + 1) + " of " + panels.size;
    }

    /** The words of the panels from one to before another, a list for each panel. */
    private String dialogue(Array<ComicPanel> panels, int from, int to) {
        StringBuilder j = new StringBuilder("[");
        for (int i = from; i < to; i++) {
            j.append(i > from ? "," : "").append('[');
            String sep = "";
            for (ComicPanel.TextBox box : panels.get(i).textSlots) {
                String text = box == null || box.text == null ? "" : box.text.replaceAll("\\[[^\\]]*\\]", "").replace('\n', ' ').trim();
                if (text.isEmpty()) {
                    continue;
                }
                String who = null;
                if (box.style == ComicPanel.TextBoxStyle.speech || box.style == ComicPanel.TextBoxStyle.thought) {
                    Object id = box.pointerOwner != null ? roles.getFirstEntity(box.pointerOwner)
                            : box.fallbackSlotOwner >= 0 && box.fallbackSlotOwner < panels.get(i).actorSlots.size
                                    ? panels.get(i).actorSlots.get(box.fallbackSlotOwner).entityId : null;
                    who = id == null ? null : names.get(id);
                }
                j.append(sep).append("{\"style\":").append(q(String.valueOf(box.style))).append(",\"who\":").append(q(who))
                        .append(",\"text\":").append(q(text)).append('}');
                sep = ",";
            }
            j.append(']');
        }
        return j.append(']').toString();
    }

    private void draw(ComicPanel panel, String file) throws Exception {
        Actor display = (Actor) panel.display;
        if (display == null) {
            throw new IllegalStateException("the game could not build " + file);
        }
        shoot(outer, display, new File(out, file));
    }

    /** One actor to a PNG of its own size, on the paper colour comics are drawn on. Render thread. */
    static void shoot(LegacyViewDependencies outer, Actor display, File to) {
        int w = (int) Math.ceil(display.getWidth());
        int h = (int) Math.ceil(display.getHeight());
        Texture tex = new Texture(w, h, Pixmap.Format.RGBA8888);
        SimpleFrameBuffer fb = new SimpleFrameBuffer();
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, w, h);
        Stage stage = new Stage(new ScreenViewport(camera), outer.spriteBatch);
        Pixmap shot = null;
        try {
            stage.getViewport().update(w, h, true);
            display.setPosition(0, 0);
            stage.addActor(display);
            fb.begin(tex);
            Gdx.gl.glDisable(3089);
            Gdx.gl.glDisable(2960);
            Gdx.gl.glDisable(2929);
            Gdx.gl.glDisable(2884);
            Gdx.gl.glEnable(3042);
            Gdx.gl.glClearColor(0.95F, 0.93F, 0.87F, 1.0F);
            Gdx.gl.glClear(16384);
            stage.act(0.1F);
            stage.draw();
            shot = ScreenUtils.getFrameBufferPixmap(0, 0, w, h);
            ByteBuffer px = shot.getPixels();
            for (int i = 3; i < w * h * 4; i += 4) {
                px.put(i, (byte) -1);
            }
            PixmapIO.writePNG(Gdx.files.absolute(to.getAbsolutePath()), shot, 1, true);
        } finally {
            fb.end(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
            display.remove();
            if (shot != null) {
                shot.dispose();
            }
            fb.dispose();
            tex.dispose();
        }
    }

    static InputActionBus newBus(LegacyViewDependencies d) throws Exception {
        for (Constructor<?> c : InputActionBus.class.getDeclaredConstructors()) {
            Class<?>[] types = c.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) {
                for (Field f : LegacyViewDependencies.class.getFields()) {
                    if (types[i].isAssignableFrom(f.getType())) {
                        args[i] = f.get(d);
                    }
                }
            }
            c.setAccessible(true);
            return (InputActionBus) c.newInstance(args);
        }
        throw new IllegalStateException("no way to make an InputActionBus");
    }

    private static Field field(Object target, String name) throws NoSuchFieldException {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                // a superclass's, then
            }
        }
        throw new NoSuchFieldException(target.getClass().getName() + "." + name);
    }

    static Object get(Object target, String name) throws Exception {
        return field(target, name).get(target);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        field(target, name).set(target, value);
    }

    static String q(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') {
                b.append('\\').append(c);
            } else if (c < 0x20) {
                b.append(String.format("\\u%04x", (int) c));
            } else {
                b.append(c);
            }
        }
        return b.append('"').toString();
    }
}
