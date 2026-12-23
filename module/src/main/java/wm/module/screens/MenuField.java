package wm.module.screens;

import java.util.function.Consumer;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.NiceTextField;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.ui.FancyTextFieldStyle;

import wm.module.Game;

/**
 * The text fields of the mod's own menus: the game's widget, so that they edit,
 * select, copy and paste as its fields do and are read the same way. They
 * stand on a stage of their own, never drawn, which gets its keys from
 * {@link wm.module.WmInput} alone: nothing typed here reaches the game, and no
 * popup of the game's takes the keyboard from them.
 */
public final class MenuField {
    private static final int LONGEST = 80;
    private static Stage stage;

    private MenuField() {
    }

    /** changed: gets the text at every edit; enter: what Enter does, or null for nothing. */
    static TextField make(String text, final Consumer<String> changed, Runnable enter) {
        LegacyViewDependencies d = Game.root();
        if (stage == null) {
            stage = new Stage(new ScreenViewport(), d.spriteBatch);
        }
        final TextField f = new NiceTextField(text, new FancyTextFieldStyle(d.skin));
        f.setMaxLength(LONGEST);
        f.setUserObject(enter);
        f.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                changed.accept(f.getText());
            }
        });
        stage.addActor(f);
        return f;
    }

    /** Done with these. */
    static void clear() {
        if (stage != null) {
            stage.clear();
        }
    }

    /** The one taking the keyboard, or null. */
    static TextField focused() {
        Actor focus = stage == null ? null : stage.getKeyboardFocus();
        return focus instanceof TextField ? (TextField) focus : null;
    }

    public static boolean owns(TextField f) {
        return f != null && stage != null && f.getStage() == stage;
    }

    public static void keyDown(int keycode) {
        stage.keyDown(keycode);
    }

    public static void keyUp(int keycode) {
        stage.keyUp(keycode);
    }

    public static void keyTyped(char character) {
        if (character != '\n' && character != '\r' && character != '\t') {
            stage.keyTyped(character);
        }
    }

    public static void enter(TextField f) {
        if (f.getUserObject() instanceof Runnable) {
            ((Runnable) f.getUserObject()).run();
        }
    }
}
