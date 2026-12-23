package wm.devrepl;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Array;
import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.editor.ComicEditorCanvas;
import com.worldwalkergames.legacy.editor.ContentEditor;
import com.worldwalkergames.legacy.game.mechanics.FakeEntityManager;
import com.worldwalkergames.legacy.game.model.Attachments;
import com.worldwalkergames.legacy.game.model.Individual;
import com.worldwalkergames.legacy.game.model.SkinLayer;
import com.worldwalkergames.legacy.game.model.item.Item;
import com.worldwalkergames.legacy.game.model.legacy.LegacyEntityFactory;
import com.worldwalkergames.legacy.game.model.legacy.LegacyQuery;
import com.worldwalkergames.legacy.game.model.status.Aspect;
import com.worldwalkergames.legacy.game.model.status.AspectIndex;
import com.worldwalkergames.legacy.game.model.status.Status;
import com.worldwalkergames.legacy.game.model.theme.Theme;
import com.worldwalkergames.legacy.server.context.ServerDataContext.ItemDTO;
import com.worldwalkergames.legacy.ui.component.PuppetWidget;

/**
 * Draws every item, creature and transformation to PNG, for descriptions to be
 * written from: OUT/KIND/KEY.png, KEY2.png where there is a second view, and
 * KEY.json with the game's words. KEY is what the description is kept under.
 *
 * Items and transformations are drawn twice, on a man dyed red and blue (the
 * hero's first and second colour) and on a woman dyed green and magenta: what
 * differs is what takes the hero's colours. A creature is drawn once for each
 * art it can come in, kept under the art's name. One put together from parts
 * at random (the drauven) is drawn with what all of them have, then with each
 * other part in turn.
 */
public final class LooksRender {
    private static final String[] DYES = {"d01010|1030e0", "10b010|e010c0"};

    private final LegacyViewDependencies outer;
    private final File out;
    private final ComicEditorCanvas canvas;
    private final LegacyViewDependencies deps;
    private final LegacyEntityFactory factory;
    private final AspectIndex aspects;

    private LooksRender(LegacyViewDependencies d, File out) throws Exception {
        this.outer = d;
        this.out = out;
        aspects = d.dataContext.getAspectIndex();
        aspects.loadThemes(d.dataContext);
        canvas = new ComicEditorCanvas(d, ComicRender.newBus(d), new ContentEditor(d.dataContext, d.gameStrings));
        deps = (LegacyViewDependencies) ComicRender.get(canvas, "dependencies");
        ((Random) ComicRender.get(canvas, "random")).setSeed(7);
        factory = (LegacyEntityFactory) ComicRender.get((FakeEntityManager) ComicRender.get(canvas, "fakeEntityManager"),
                "entityFactory");
        com.worldwalkergames.legacy.game.campaign.model.GameSettings settings =
                com.worldwalkergames.legacy.game.campaign.model.GameSettings.in(deps.entities);
        settings.isDLCInstalledOmenroad = true;
        settings.isDLCInstalledArmorsAndSkins = true;
    }

    private final java.util.Map<String, Family> families = new java.util.TreeMap<>();
    private List<Job> jobs;
    private final java.util.Map<String, java.util.Set<String>> creatures = new java.util.HashMap<>();

    /** Which of the hero's own colours these layers take. */
    private static void dyed(Iterable<SkinLayer> layers, java.util.Set<String> to) {
        for (SkinLayer l : layers == null ? new Array<SkinLayer>() : layers) {
            if (l.tint != null && l.tint != SkinLayer.Tint.none) {
                to.add(l.tint.name());
            }
        }
    }

    private interface Job {
        String run() throws Exception;
    }

    /** Draws them all, a few a frame, with these campaigns and mods loaded (commas between); logs to OUT/draw.log, DONE last. */
    public static String start(LegacyViewDependencies d, String mods, String outDir) throws Exception {
        final File out = new File(outDir);
        out.mkdirs();
        final File log = new File(out, "draw.log");
        Files.write(log.toPath(), new byte[0]);
        final List<Job> jobs = new ArrayList<>();
        Gdx.app.postRunnable(new Runnable() {
            private boolean begun;

            @Override
            public void run() {
                try {
                    if (!begun) {
                        begun = true;
                        Array<String> all = new Array<>();
                        for (String mod : mods.isEmpty() ? new String[0] : mods.split(",")) {
                            all.add(mod);
                        }
                        d.dataContext.applyMenuModsString(all, null);
                        new LooksRender(d, out).plan(jobs);
                        ComicRender.say(log, jobs.size() + " to draw\n");
                    }
                } catch (Throwable t) {
                    ComicRender.say(log, "FAILED: " + ComicRender.trace(t) + "\n");
                    jobs.clear();
                }
                StringBuilder said = new StringBuilder();
                for (int i = 0; i < 24 && !jobs.isEmpty(); i++) {
                    try {
                        said.append(jobs.remove(0).run()).append('\n');
                    } catch (Throwable t) {
                        said.append("FAILED ").append(ComicRender.trace(t)).append('\n');
                    }
                }
                ComicRender.say(log, said + (jobs.isEmpty() ? "DONE\n" : ""));
                if (!jobs.isEmpty()) {
                    Gdx.app.postRunnable(this);
                }
            }
        });
        return "drawing";
    }

    private void plan(List<Job> jobs) throws Exception {
        this.jobs = jobs; // parts are drawn last, once every creature that has them is known
        List<String> items = new ArrayList<>();
        for (Object id : deps.dataContext.getItemData(deps.entities).itemsById.keySet()) {
            items.add((String) id);
        }
        Collections.sort(items);
        for (final String id : items) {
            jobs.add(() -> item(id));
        }
        List<String> monsters = new ArrayList<>();
        for (String id : factory.getMonsterIds()) {
            monsters.add(id);
        }
        Collections.sort(monsters);
        for (final String id : monsters) {
            jobs.add(() -> creature(id));
        }
        for (Aspect mark : marks()) {
            jobs.add(() -> mark(mark));
        }
        List<String> themes = new ArrayList<>(aspects.themesById.keySet());
        Collections.sort(themes);
        for (String id : themes) {
            Theme theme = aspects.themesById.get(id);
            for (Theme.Piece piece : theme.pieces) {
                if (piece.id.startsWith("right") && theme.getPieceById("left" + piece.id.substring(5)) != null) {
                    continue; // the left one's mirror
                }
                jobs.add(() -> theme(theme, piece, null));
                for (Aspect skin : skins(id, "themePiece_" + id + "_" + piece.id)) {
                    jobs.add(() -> theme(theme, piece, skin));
                }
            }
        }
    }

    /** What else changes a body: prosthetics, bandages, scars, pets. A right limb is its left one's mirror. */
    @SuppressWarnings("unchecked")
    private List<Aspect> marks() throws Exception {
        java.util.Map<String, Aspect> all = (java.util.Map<String, Aspect>) ComicRender.get(aspects, "aspects");
        List<Aspect> found = new ArrayList<>();
        for (Aspect a : all.values()) {
            if (a != null && a.skinLayers != null && a.skinLayers.size > 0 && !a.id.startsWith("themeSkin_") && !a.id.startsWith("themePiece_")
                    && !(a.id.contains("Right") && all.containsKey(a.id.replace("Right", "Left")))) {
                found.add(a);
            }
        }
        Collections.sort(found, (a, b) -> a.id.compareTo(b.id));
        return found;
    }

    private String mark(Aspect mark) throws Exception {
        java.util.Set<String> dyes = new java.util.TreeSet<>();
        dyed(mark.skinLayers, dyes);
        for (int view = 0; view < 2; view++) {
            Entity hero = human("hunter", view == 0 ? "male" : "female");
            strip(hero, false);
            Status status = Status.of(hero);
            for (String part : new String[] {"LeftArm", "LeftHand", "LeftLeg", "Head"}) {
                if (mark.id.contains(part) && !mark.id.contains("bandaged")) {
                    status.aspects.remove("humanSkin_natural" + part);
                }
            }
            status.addAspect(mark, 1.0F);
            Individual.of(hero).dataChanged();
            shoot(hero, 512, 1.0F, "body", mark.id.replaceAll("[^\\w.-]", "_") + (view == 0 ? "" : "@2"));
        }
        write("body", mark.id.replaceAll("[^\\w.-]", "_"), "\"name\":" + ComicRender.q(String.valueOf(deps.gameStrings.aspectName(deps.entities, mark.id)))
                + ",\"dyes\":" + ComicRender.q(String.join(",", dyes)));
        return "body " + mark.id;
    }

    /** The other looks a hero can give a transformation, those that change this piece of it. */
    @SuppressWarnings("unchecked")
    private List<Aspect> skins(String theme, String piece) throws Exception {
        List<Aspect> found = new ArrayList<>();
        for (Aspect a : ((java.util.Map<String, Aspect>) ComicRender.get(aspects, "aspects")).values()) {
            if (a == null || a.id == null || !a.id.startsWith("themeSkin_") || !theme.equals(a.themeSkin) || a.skinLayers == null) {
                continue;
            }
            for (SkinLayer l : a.skinLayers) {
                if (piece.equals(l.ifOwnerAspect) || l.ifOwnerAspects != null && java.util.Arrays.asList(l.ifOwnerAspects).contains(piece)) {
                    found.add(a);
                    break;
                }
            }
        }
        Collections.sort(found, (a, b) -> a.id.compareTo(b.id));
        return found;
    }

    private String item(String id) throws Exception {
        ItemDTO kind = (ItemDTO) deps.dataContext.getItemData(deps.entities).itemsById.get(id);
        String cls = kind.category == null ? "warrior" : kind.category.isArmor ? kind.category.name().replaceAll("Armor|Clothes", "")
                : "warrior";
        List<String> trims = new ArrayList<>();
        java.util.Set<String> dyes = new java.util.TreeSet<>();
        String name = null;
        for (int view = 0; view < 2; view++) {
            Entity hero = human(cls, view == 0 ? "male" : "female");
            Item item = factory.itemById(id);
            name = deps.gameStrings.bestName(deps.entities, item);
            if (item.customizationAspects != null) {
                trims.clear();
                for (Aspect a : item.customizationAspects) {
                    trims.add(a.id);
                }
                item.selectedCustomizationAspectIndex = view;
            }
            strip(hero, true);
            if (item.getParentEntity().parentCollection == null) {
                deps.entities.add(item.getParentEntity());
            }
            Attachments.of(hero).add(item);
            Individual body = Individual.of(hero);
            body.showBody = kind.category != null && kind.category.isArmor;
            body.dataChanged();
            shoot(hero, 512, 1.0F, "item", id + (view == 0 ? "" : "@2"));
            if (view == 0) {
                dyed(item.layers, dyes);
            }
        }
        write("item", id, "\"name\":" + ComicRender.q(name) + ",\"category\":" + ComicRender.q(String.valueOf(kind.category))
                + ",\"sub\":" + ComicRender.q(String.valueOf(kind.subCategory)) + ",\"element\":" + ComicRender.q(String.valueOf(kind.element))
                + ",\"tier\":" + kind.tier + ",\"trims\":" + ComicRender.q(String.join(",", trims))
                + ",\"dyes\":" + ComicRender.q(String.join(",", dyes)));
        return "item " + id;
    }

    /** What the art of a creature is kept under: its pictures' names, as wm.module's Looks makes it. */
    private static String art(Individual body) {
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < body.layers.size; i++) {
            String name = body.layers.get(i).name;
            key.append(i == 0 ? "" : "+").append(name.substring(name.lastIndexOf('/') + 1));
        }
        return key.toString();
    }

    private static String family(Individual body) {
        for (Individual.Layer l : body.monsterLayers) {
            if (l.name.endsWith("_body")) {
                return l.name.substring(l.name.lastIndexOf('/') + 1);
            }
        }
        String first = body.monsterLayers.first().name;
        return first.substring(first.lastIndexOf('/') + 1);
    }

    /** Creatures of one body, and every part any of them had. */
    private static final class Family {
        final Entity one;
        final java.util.Map<String, Individual.Layer> parts = new java.util.TreeMap<>();
        final java.util.Set<String> common = new java.util.HashSet<>();
        final java.util.Set<String> names = new java.util.TreeSet<>();

        Family(Entity one) {
            this.one = one;
        }

        void add(Individual body, String name) {
            java.util.Set<String> has = new java.util.HashSet<>();
            for (Individual.Layer l : body.monsterLayers) {
                has.add(l.name);
                parts.putIfAbsent(l.name, l);
            }
            if (names.isEmpty()) {
                common.addAll(has);
            }
            common.retainAll(has);
            names.add(name);
        }
    }

    private String family(String key) throws Exception {
        Family f = families.get(key);
        Individual body = Individual.of(f.one);
        List<String> each = new ArrayList<>();
        each.add(null);
        for (String part : f.parts.keySet()) {
            if (!f.common.contains(part)) {
                each.add(part);
            }
        }
        for (String part : each) {
            Array<Individual.Layer> wear = new Array<>();
            for (java.util.Map.Entry<String, Individual.Layer> l : f.parts.entrySet()) {
                if (f.common.contains(l.getKey()) || l.getKey().equals(part)) {
                    wear.add(l.getValue());
                }
            }
            wear.sort((a, b) -> Float.compare(a.depth, b.depth));
            body.monsterLayers = wear;
            body.dataChanged();
            String kind = part == null ? "creature" : "part";
            String name = part == null ? key : part.substring(part.lastIndexOf('/') + 1);
            shoot(f.one, 1000, 1.7F, kind, name);
            write(kind, name, "\"name\":" + ComicRender.q(part == null ? String.join(", ", f.names) + "; what all of them have"
                    : "one part, on creature/" + key + ".png"));
        }
        return "creature " + key + " and " + (each.size() - 1) + " parts";
    }

    private String creature(String id) throws Exception {
        StringBuilder done = new StringBuilder("creature ").append(id);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int since = 0; since < 60 && seen.size() < 200; since++) {
            Entity e = factory.individual(LegacyQuery.individual(id)).getParentEntity();
            if (e.parentCollection == null) {
                deps.entities.add(e);
            }
            Individual body = Individual.of(e);
            body.validateSkin(deps.dataContext);
            if (Status.of(e).hasAspect("humanRig")) {
                return done + " is told as a hero is";
            }
            String art = art(body);
            if (!seen.add(art)) {
                continue;
            }
            since = 0;
            String name = deps.gameStrings.bestName(deps.entities, e);
            if (body.monsterLayers != null && body.monsterLayers.size > 1) {
                String family = family(body);
                if (!families.containsKey(family)) {
                    families.put(family, new Family(e));
                    jobs.add(() -> family(family));
                }
                families.get(family).add(body, id + " (" + name + ")");
                continue;
            }
            creatures.computeIfAbsent(art, k -> new java.util.TreeSet<>()).add(id + " (" + name + ")");
            if (creatures.get(art).size() == 1) {
                shoot(e, 1000, 1.7F * Math.max(1.0F, Math.max(body.scale[0], body.scale[1])), "creature", art);
            }
            write("creature", art, "\"name\":" + ComicRender.q(String.join(", ", creatures.get(art))));
            done.append(' ').append(art);
        }
        return done.toString();
    }

    private String theme(Theme theme, Theme.Piece piece, Aspect skin) throws Exception {
        String key = theme.id + "." + piece.id + (skin == null ? "" : "." + skin.id.substring("themeSkin_".length()));
        java.util.Set<String> dyes = new java.util.TreeSet<>();
        dyed(piece.layers == null ? null : java.util.Arrays.asList(piece.layers), dyes);
        if (skin != null) {
            dyed(skin.skinLayers, dyes);
        }
        for (int view = 0; view < 2; view++) {
            Entity hero = human("hunter", view == 0 ? "male" : "female");
            strip(hero, false);
            deps.api.cheatApplyThemePiece(hero.id, theme.id, piece.id);
            if (skin != null) {
                Status.of(hero).addAspect(skin, 1.0F);
            }
            Individual.of(hero).dataChanged();
            shoot(hero, 512, 1.0F, "theme", key + (view == 0 ? "" : "@2"));
        }
        write("theme", key, "\"theme\":" + ComicRender.q(theme.name) + ",\"piece\":" + ComicRender.q(piece.name) + ",\"blurb\":"
                + ComicRender.q(piece.blurb) + ",\"slots\":" + ComicRender.q(java.util.Arrays.toString(piece.slots))
                + ",\"dyes\":" + ComicRender.q(String.join(",", dyes)));
        return "theme " + key;
    }

    private Entity human(String cls, String gender) throws Exception {
        for (int i = 0; i < 40; i++) {
            Entity e = factory.individual(LegacyQuery.individual("human", "young", cls)).getParentEntity();
            if (!Status.of(e).hasAspect(gender)) {
                continue;
            }
            if (e.parentCollection == null) {
                deps.entities.add(e);
            }
            Status status = Status.of(e);
            Aspect old = status.getAnyAspect("humanSkin_colorSelections").aspect;
            String id = "humanSkin_colorSelections|" + old.parameters.get(0).string + "|" + old.parameters.get(1).string + "|" + DYES[gender.equals("male") ? 0 : 1];
            status.aspects.remove(old.id);
            status.addAspect(aspects.aspect(id), 1.0F);
            return e;
        }
        throw new IllegalStateException("no " + gender + " " + cls);
    }

    private void strip(Entity hero, boolean armorToo) {
        Attachments gear = Attachments.of(hero);
        for (EID id : new Array<EID>(gear.carried)) {
            Item item = Item.byId(deps.entities, id);
            if (armorToo || !item.category.isArmor) {
                gear.remove(item);
            }
        }
    }

    private void shoot(Entity e, int size, float scale, String kind, String key) {
        PuppetWidget w = new PuppetWidget(deps, "idle", null);
        w.radius = 0.485F * scale;
        w.setSize(size, size);
        w.setEntity(e);
        File to = new File(new File(out, kind), key + ".png");
        to.getParentFile().mkdirs();
        ComicRender.shoot(outer, w, to);
    }

    private void write(String kind, String key, String fields) throws Exception {
        Files.write(new File(new File(out, kind), key + ".json").toPath(),
                ("{\"key\":" + ComicRender.q(key) + "," + fields + "}").getBytes(StandardCharsets.UTF_8));
    }
}
