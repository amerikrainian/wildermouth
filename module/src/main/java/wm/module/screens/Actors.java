package wm.module.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Disableable;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.ui.OptionButton;
import com.worldwalkergames.legacy.controller.ControllerInputHint;
import com.worldwalkergames.legacy.game.common.ui.KeystrokeHint;
import com.worldwalkergames.legacy.ui.component.FancyText;
import com.worldwalkergames.ui.NiceButtonBase;
import com.worldwalkergames.ui.NiceLabel;
import com.worldwalkergames.ui.tooltips.TooltipManager;

import wm.contracts.WmLog;
import wm.contracts.speech.TextFilter;
import wm.core.loc.Loc;
import wm.module.Game;

/** Reading and driving the game's scene2d actors through their own listeners. */
public final class Actors {
    private Actors() {
    }

    // TooltipManager.TooltipEntry, which is protected.
    private static final Class<?> ENTRY = entryClass();

    private static Class<?> entryClass() {
        try {
            return Class.forName(TooltipManager.class.getName() + "$TooltipEntry", false,
                    TooltipManager.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Drawn: visible, and not faded out. */
    public static boolean shown(Actor a) {
        // The key a button answers to is drawn on it; the mod's key help and the game's options name them.
        return !(a instanceof KeystrokeHint) && !(a instanceof ControllerInputHint) && a.isVisible() && a.getColor().a > 0.01f;
    }

    // Drawn between a value and what it becomes.
    private static final String ARROW = "\u2192";

    // Drawn after an amount: by that much more, or less.
    private static final String MORE = "\u2191";
    private static final String LESS = "\u2193";

    /** Keep an arrow drawn between two values for the join that follows. */
    static String carry(String text, String next) {
        return ARROW.equals(next) ? text + ARROW : null;
    }

    private static String arrow(Actor a) {
        LegacyViewDependencies d = Game.root();
        if (!(a instanceof Image) || ((Image) a).getDrawable() == null || d == null) {
            return null;
        }
        Object drawn = ((Image) a).getDrawable();
        com.badlogic.gdx.scenes.scene2d.ui.Skin scale = d.dataContext.getSkin(
                com.worldwalkergames.legacy.context.ClientDataContext.Skins.SCALE);
        return drawn == d.skin.getDrawable("nextArrow") ? ARROW : drawn == scale.getDrawable("arrowGreenUp") ? MORE
                : drawn == scale.getDrawable("arrowRedDown") ? LESS : null;
    }

    /** The text one actor draws itself, cleaned; null for none. */
    public static String ownText(Actor a) {
        String raw = null;
        if (a instanceof Label) {
            raw = ((Label) a).getText().toString();
        } else if (a instanceof NiceLabel) {
            raw = ((NiceLabel) a).getText().toString();
        } else if (a instanceof FancyText) {
            raw = ((FancyText) a).getText();
        } else if (a instanceof com.worldwalkergames.legacy.game.common.RemotePlayerPresence.RemotePlayerCoin) {
            return wm.module.world.Company.coin(
                    (com.worldwalkergames.legacy.game.common.RemotePlayerPresence.RemotePlayerCoin) a);
        } else if (arrow(a) != null) {
            return arrow(a);
        }
        return clean(raw);
    }

    public static String clean(String raw) {
        if (raw == null) {
            return null;
        }
        String text = TextFilter.clean(raw).trim();
        return text.isEmpty() ? null : text;
    }

    /** Every text drawn under an actor, in order. */
    public static List<String> texts(Actor a) {
        List<String> out = new ArrayList<String>();
        if (a instanceof Group && a.isVisible() && !shown(a)) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                collect(child, out); // fading in: its own transparency is no part of what it says
            }
        } else {
            collect(a, out);
        }
        return out;
    }

    private static void collect(Actor a, List<String> out) {
        if (!shown(a)) {
            return;
        }
        String own = ownText(a);
        if (own != null) {
            out.add(own);
        } else if (a instanceof Group) {
            com.badlogic.gdx.utils.SnapshotArray<Actor> children = ((Group) a).getChildren();
            for (int i = 0; i < children.size; i++) {
                collect(children.get(i), out);
            }
        }
    }

    public static String joined(Actor a) {
        List<String> texts = texts(a);
        return texts.isEmpty() ? null : join(texts);
    }

    private static final java.util.regex.Pattern AMOUNT = java.util.regex.Pattern.compile("[-+]?[0-9.]+");

    /**
     * Parts as one line: a comma between two, unless the first ends in its own
     * punctuation, or the line opens with an amount: "2 Hides".
     */
    public static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        boolean becomes = false;
        for (int i = 0; i < parts.size(); i++) {
            String p = parts.get(i);
            String next = i + 1 < parts.size() ? parts.get(i + 1) : null;
            if (MORE.equals(next) || LESS.equals(next)) {
                p = (MORE.equals(next) ? "+" : "-") + p;
                i++;
            }
            if (p.equals(ARROW)) {
                becomes = sb.length() > 0;
                continue;
            }
            // A row's pieces are joined two at a time: an arrow met on the way stays on the end of what it follows.
            boolean then = p.length() > 1 && p.endsWith(ARROW);
            if (then) {
                p = p.substring(0, p.length() - 1).trim();
            }
            if (becomes) {
                sb.append(' ').append(Loc.get("ui", "label.becomes")).append(' ');
                becomes = false;
            } else if (AMOUNT.matcher(sb).matches() && !p.isEmpty() && Character.isLetter(p.charAt(0))) {
                sb.append(' ');
            } else if (sb.length() > 0) {
                sb.append(":.!?,".indexOf(sb.charAt(sb.length() - 1)) >= 0 ? " " : ", ");
            }
            sb.append(p);
            becomes |= then;
        }
        return sb.toString();
    }

    /** A panel's words without its buttons', whatever it has faded to: one fading in is already worth hearing. */
    public static List<String> prose(Actor a) {
        List<String> out = new ArrayList<String>();
        prose(a, out);
        return out;
    }

    private static void prose(Actor a, List<String> out) {
        if (!a.isVisible() || a instanceof NiceButtonBase || a instanceof Button) {
            return;
        }
        String own = ownText(a);
        if (own != null) {
            out.add(own);
        } else if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                prose(child, out);
            }
        }
    }

    /**
     * The texts of a panel built off the page, a line per row: a tooltip of
     * the game's made to be read. Then what each status effect it names means,
     * which the game shows on pointing at the word.
     */
    public static List<String> lines(Actor a) {
        List<String> out = Blocks.lines(a);
        out.addAll(definitions(a));
        return out;
    }

    /** The same without the meanings. */
    public static List<String> shownLines(Actor a) {
        return Blocks.lines(a);
    }

    private static final java.util.regex.Pattern EFFECT = java.util.regex.Pattern.compile("\\[:(statusEffect\\.[A-Za-z0-9_]+)\\]");

    /**
     * "Poisoned: Target takes damage every turn.", once for each status effect
     * linked in what the actor draws; then "Shred: How much armor this weapon
     * shreds.", for each word inside it that explains itself on hover.
     */
    public static List<String> definitions(Actor a) {
        java.util.Set<String> linked = new java.util.LinkedHashSet<String>();
        links(a, linked);
        List<String> out = new ArrayList<String>();
        explained(a, a, out);
        out.addAll(meanings(linked));
        return out;
    }

    /** What the status effects linked in a text of the game's mean, "Hobbled: Movement is halved.", a line each. */
    static List<String> meanings(String raw) {
        java.util.Set<String> linked = new java.util.LinkedHashSet<String>();
        java.util.regex.Matcher m = EFFECT.matcher(raw);
        while (m.find()) {
            linked.add(m.group(1));
        }
        return meanings(linked);
    }

    private static List<String> meanings(java.util.Set<String> linked) {
        List<String> out = new ArrayList<String>();
        LegacyViewDependencies d = Game.root();
        for (String effect : linked) {
            String name = d == null ? null : clean(d.gameStrings.dynamicOptional(effect + ".name"));
            String blurb = d == null ? null : clean(d.gameStrings.dynamicOptional(effect + ".blurb"));
            if (name != null && blurb != null) {
                out.add(Loc.get("ui", "comic.says", "who", name, "text", blurb));
            } else if (name != null || blurb != null) {
                out.add(name != null ? name : blurb);
            }
        }
        return out;
    }

    // A word with a plain hover tip of its own: inside the actor, or the actor itself where it is no control.
    private static void explained(Actor root, Actor a, List<String> out) {
        if (!shown(a)) {
            return;
        }
        String own = ownText(a);
        // A control's own tooltip is read as its details already; a word's is its meaning.
        Object e = own == null || a == root && clickable(a) ? null : entry(a);
        if (e != null) {
            try {
                String tip = Game.field(e, ENTRY, "tip");
                TooltipManager.ITip live = Game.field(e, ENTRY, "iTip");
                Actor target = Game.field(e, ENTRY, "target");
                String text = clean(live != null ? live.getValue(target) : tip);
                String line = text == null ? null
                        : Loc.get("ui", "comic.says", "who", own.replaceAll(":$", ""), "text", text.replace('\n', ' '));
                if (line != null && !out.contains(line)) {
                    out.add(line);
                }
            } catch (Throwable t) {
                WmLog.error("hover tip inside " + root.getClass().getName() + " failed", t);
            }
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                explained(root, child, out);
            }
        }
    }

    private static void links(Actor a, java.util.Set<String> linked) {
        if (!a.isVisible()) {
            return;
        }
        String raw = a instanceof Label ? ((Label) a).getText().toString()
                : a instanceof NiceLabel ? ((NiceLabel) a).getText().toString()
                : a instanceof FancyText ? ((FancyText) a).getText() : null;
        if (raw != null) {
            java.util.regex.Matcher m = EFFECT.matcher(raw);
            while (m.find()) {
                linked.add(m.group(1));
            }
        }
        if (a instanceof Group) {
            for (Actor child : ((Group) a).getChildren().toArray()) {
                links(child, linked);
            }
        }
    }

    // ---- tooltips ----

    private static Object entry(Actor a) {
        LegacyViewDependencies d = Game.root();
        if (d == null || d.tooltipManager == null) {
            return null;
        }
        Map<Actor, Object> entries = Game.field(d.tooltipManager, TooltipManager.class,
                "entries");
        return entries == null ? null : entries.get(a);
    }

    /**
     * The game's clearing out of hover tips on what is not on the stage, twice
     * a second. An EntityTooltip sets it off itself while it is made, and so
     * may lose the tips of its own words: held inactive meanwhile.
     */
    public static com.worldwalkergames.util.Iteration sweep(LegacyViewDependencies d) {
        return Game.field(d.tooltipManager, TooltipManager.class, "iteration");
    }

    public static boolean hasTooltip(Actor a) {
        return entry(a) != null;
    }

    /** What hovering the actor shows, a line per text: its own tooltip, else one beneath it, else its parent's. */
    public static List<String> tooltip(Actor a) {
        List<String> out = new ArrayList<String>();
        Object e = entry(a);
        if (e == null && a instanceof Group) {
            e = beneath((Group) a);
        }
        if (e == null && a.getParent() != null) {
            e = entry(a.getParent());
        }
        if (e == null) {
            return out;
        }
        try {
            String tip = Game.field(e, ENTRY, "tip");
            TooltipManager.ITip live = Game.field(e, ENTRY, "iTip");
            TooltipManager.ITooltipProvider provider = Game.field(e, ENTRY,
                    "tooltipProvider");
            Actor target = Game.field(e, ENTRY, "target");
            if (provider != null) {
                Actor shown;
                com.worldwalkergames.util.Iteration sweep = sweep(Game.root());
                boolean was = sweep.active;
                sweep.active = false;
                try {
                    shown = provider.getTooltipForTarget(target);
                } finally {
                    sweep.active = was;
                }
                if (shown != null) {
                    out.addAll(lines(shown));
                }
            } else {
                String text = clean(live != null ? live.getValue(target) : tip);
                if (text != null) {
                    for (String line : text.split("\n")) {
                        if (!line.trim().isEmpty()) {
                            out.add(line.trim());
                        }
                    }
                }
            }
        } catch (Throwable t) {
            WmLog.error("tooltip of " + a.getClass().getName() + " failed", t);
        }
        return out;
    }

    private static Object beneath(Group g) {
        com.badlogic.gdx.utils.SnapshotArray<Actor> children = g.getChildren();
        for (int i = 0; i < children.size; i++) {
            Actor child = children.get(i);
            Object e = entry(child);
            if (e == null && child instanceof Group) {
                e = beneath((Group) child);
            }
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    // ---- controls ----

    public static boolean isDisabled(Actor a) {
        return a instanceof Disableable && ((Disableable) a).isDisabled();
    }

    /** A control by its own listener: something the mouse can click. */
    public static boolean clickable(Actor a) {
        if (a.getTouchable() == Touchable.disabled || a instanceof ScrollPane || a instanceof FancyText) {
            return false;
        }
        if (a instanceof NiceButtonBase || a instanceof Button) {
            return true;
        }
        // A comic panel listens for clicks wherever a gamepad may rest on it; only a story's choice answers one.
        if (a instanceof com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl) {
            return Game.field(a, com.worldwalkergames.legacy.ui.comics.PanelDisplayImpl.class,
                    "panelChoiceListener") != null;
        }
        for (int i = 0; i < a.getListeners().size; i++) {
            EventListener l = a.getListeners().get(i);
            if (l instanceof ClickListener) {
                return true;
            }
        }
        return false;
    }

    /** Click it: press and release in its middle, delivered to its own listeners alone. */
    public static void click(Actor a) {
        if (a instanceof OptionButton && Game.field(a, OptionButton.class, "action")
                == com.worldwalkergames.legacy.options.Keymap.Actions.menu_customCloseDialog) {
            OptionKeys.giveUp();
        }
        reveal(a);
        press(a, InputEvent.Type.touchDown);
        press(a, InputEvent.Type.touchUp);
    }

    private static void press(Actor a, InputEvent.Type type) {
        if (a.getStage() == null) {
            // A press that rebuilt the page takes its own button off the stage.
            if (type == InputEvent.Type.touchDown) {
                WmLog.info("click on an actor off its stage: " + a.getClass().getName());
            }
            return;
        }
        InputEvent e = event(a, type);
        e.setButton(0);
        e.setPointer(0);
        e.setTouchFocus(false);
        e.setBubbles(false); // above it, a popup's own listener takes a press outside its box as "close"
        a.fire(e);
    }

    /** The mouse moving on or off it, as the game's controller mode fires it: hover reads and previews. */
    public static void hover(Actor a, boolean on) {
        if (a.getStage() == null) {
            return;
        }
        InputEvent e = event(a, on ? InputEvent.Type.enter : InputEvent.Type.exit);
        e.setPointer(-1);
        e.setButton(-1);
        a.fire(e);
    }

    private static InputEvent event(Actor a, InputEvent.Type type) {
        InputEvent e = new InputEvent();
        e.setType(type);
        e.setStage(a.getStage());
        Vector2 at = a.localToStageCoordinates(new Vector2(a.getWidth() / 2f, a.getHeight() / 2f));
        e.setStageX(at.x);
        e.setStageY(at.y);
        return e;
    }

    /** Scroll every pane around it so it shows. */
    public static void reveal(Actor a) {
        for (Actor p = a.getParent(); p != null; p = p.getParent()) {
            if (p instanceof ScrollPane) {
                ScrollPane pane = (ScrollPane) p;
                Actor content = pane.getActor();
                if (content != null && a.isDescendantOf(content)) {
                    Vector2 at = a.localToAscendantCoordinates(content, new Vector2(0, 0));
                    pane.scrollTo(at.x, at.y, a.getWidth(), a.getHeight());
                    pane.updateVisualScroll();
                }
            }
        }
    }

    /** The text field taking the keyboard, or null. */
    public static TextField focusedField() {
        if (MenuField.focused() != null) {
            return MenuField.focused();
        }
        LegacyViewDependencies d = Game.root();
        if (d == null || d.popUpManager == null) {
            return null;
        }
        TextField f = field(d.popUpManager.getStage());
        if (f == null) {
            for (Stage s : Game.stages()) {
                f = f == null ? field(s) : f;
            }
        }
        return f;
    }

    private static TextField field(Stage s) {
        Actor focus = s.getKeyboardFocus();
        return focus instanceof TextField && focus.getStage() != null ? (TextField) focus : null;
    }
}
