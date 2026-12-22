package wm.module;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;

import wm.core.input.InputAction;
import wm.core.input.InputRegistry;
import wm.core.nav.GraphNavigator;
import wm.core.nav.ScreenManager;
import wm.core.text.TextEcho;
import wm.core.text.CaretMove;
import wm.module.screens.HelpScreen;

/**
 * The mod's InputProcessor, kept at the HEAD of the game's InputMultiplexer
 * (reasserted every frame by the module tick, since the game's screens add and
 * remove processors of their own). A press resolves through the key table
 * ({@link WmKeys}): navigator keys route to the navigator while an access
 * screen is attached, handler keys (the key help, the glances) run where
 * they apply, and everything unmatched or unconsumed falls through to the
 * game — its own hotkeys ({@code Keymap.Actions}) keep
 * working. Escape is claimed only by a live search or a screen that takes it
 * ({@code AccessScreen.onCancel}).
 */
final class WmInput implements InputProcessor {
    private final ScreenManager screens;
    private final GraphNavigator nav;
    private final HelpScreen help;
    private final InputRegistry keys;

    WmInput(ScreenManager screens, GraphNavigator nav, HelpScreen help, InputRegistry keys) {
        this.screens = screens;
        this.nav = nav;
        this.help = help;
        this.keys = keys;
    }

    // While the game's own text input holds stage keyboard focus, every key
    // belongs to the field (typing, caret keys, Enter submit, Escape cancel)
    // — the navigator steps aside, and reads the field as it changes. A word
    // jump is the field's own.
    private boolean textEntryActive() {
        return focusedField() != null && nav.focusedTextField();
    }

    private static com.badlogic.gdx.scenes.scene2d.ui.TextField focusedField() {
        return wm.module.screens.Actors.focusedField();
    }

    // The field that held the keyboard when the current press went down.
    // The backend follows Enter's keyDown with a newline keyTyped (Backspace,
    // Tab and Delete with theirs, and a held key repeats only the keyTyped):
    // a field that press opened would take it, and Enter submits it empty.
    private Object fieldAtPress;

    void pressStarts() {
        fieldAtPress = focusedField();
    }

    @Override
    public boolean keyDown(int keycode) {
        pressStarts();
        boolean shift = Gdx.input.isKeyPressed(59) || Gdx.input.isKeyPressed(60);
        boolean ctrl = Gdx.input.isKeyPressed(129) || Gdx.input.isKeyPressed(130);
        boolean alt = Gdx.input.isKeyPressed(57) || Gdx.input.isKeyPressed(58);
        return key(keycode, shift, ctrl, alt);
    }

    /** A key press with its modifier state given (the dev driver fakes held modifiers here). */
    boolean key(int keycode, boolean shift, boolean ctrl, boolean alt) {
        // Up, Down, Tab and Enter leave the field (and Escape the dialog) as on any control;
        // everything else is the field's.
        boolean leaves = keycode == 19 || keycode == 20 || keycode == 61 || keycode == 111;
        if (focusedField() != null && nav.focusedTextField()) {
            if (keycode == 66 || keycode == 160) {
                return false; // the game's: many dialogs confirm on it
            }
            if (!leaves) {
                nav.caretKey(caretMove(keycode, ctrl));
                if (keycode == 22 && ctrl && !alt && focusedField() instanceof TextField) {
                    toNextWord((TextField) focusedField(), shift);
                    return true;
                }
                return false;
            }
        }
        // A letter is type-ahead's where the screen has it, and must not fire a hotkey of the game's as well.
        if (!ctrl && !alt && keycode >= 29 && keycode <= 54 && screens.ownsKeyboard()
                && screens.current().allowsTypeahead()) {
            help.keyPressed();
            return true;
        }
        int digit = digitOf(keycode);
        return run(keys.match(keycode, digit, shift, ctrl, alt), digit);
    }

    // The caret on to the next word's first letter, and the selection with it. The fields are set as the game's own
    // keys set them: its setSelection would turn a selection made leftwards about.
    private static void toNextWord(TextField field, boolean select) {
        int from = field.getCursorPosition();
        // Where a hidden password has its breaks is not to be heard.
        int to = field.isPasswordMode() ? field.getText().length() : TextEcho.nextWord(field.getText(), from);
        if (select) {
            if (!Boolean.TRUE.equals(Game.<Boolean>field(field, TextField.class, "hasSelection"))) {
                Game.set(field, TextField.class, "selectionStart", from);
                Game.set(field, TextField.class, "hasSelection", true);
            }
            Game.set(field, TextField.class, "cursor", to);
            if (field.getSelectionStart() == to) {
                field.clearSelection();
            }
        } else {
            field.setCursorPosition(to); // which drops the selection
        }
    }

    private static CaretMove caretMove(int keycode, boolean ctrl) {
        switch (keycode) {
            case 21:
            case 22:
                return ctrl ? CaretMove.WORD : CaretMove.CHAR;
            case 3:
            case 123:
                return CaretMove.CHAR;
            default:
                return CaretMove.NONE;
        }
    }

    /**
     * The press of whichever chord is bound to this action, by the action's
     * id (the dev driver: no modifiers to fake). Null = no such action.
     */
    Boolean act(String id) {
        InputAction action = keys.find(id);
        if (action == null) {
            return null;
        }
        return !textEntryActive() && run(action, -1);
    }

    // One resolved press; action is null when no chord of ours matched.
    private boolean run(InputAction action, int digit) {
        help.keyPressed();
        if (screens.holding()) {
            return true; // meant for the story that has just closed, not the game beneath
        }
        boolean owns = screens.ownsKeyboard();
        // An overlay of the mod's own keeps every key from the game beneath.
        boolean exclusive = owns && screens.current().exclusive();
        if (action != null && action.elsewhere() != null && !action.isAvailable()) {
            action = keys.find("nav." + action.elsewhere().name());
        }
        if (action == null) {
            return exclusive;
        }
        if (action.nav != null) {
            return owns && (nav.onAction(action.nav) || exclusive);
        }
        if (exclusive && !action.worksOverOverlay()) {
            return true;
        }
        if (!action.isAvailable()) {
            // Does nothing where it does not apply, and stays ours: fallen
            // through, Ctrl+1 is the game's 1. A key the game binds where
            // ours does not apply is the game's there.
            return !action.isYieldingToGame();
        }
        action.perform(digit);
        return true;
    }

    // NUM_1.. and NUMPAD_1.. are digit 0..
    private static int digitOf(int keycode) {
        if (keycode >= 8 && keycode <= 16) {
            return keycode - 8;
        }
        if (keycode >= 145 && keycode <= 153) {
            return keycode - 145;
        }
        return -1;
    }

    @Override
    public boolean keyTyped(char character) {
        Object field = focusedField();
        if (field != null && nav.focusedTextField()) {
            // Typed into the field, unless the press that opened it typed it.
            return field != fieldAtPress;
        }
        if (screens.holding()) {
            return true;
        }
        if (!screens.ownsKeyboard()) {
            return false;
        }
        boolean wasActive = nav.searchActive();
        nav.typeChar(character);
        return wasActive || nav.searchActive() || screens.current().exclusive();
    }

    @Override
    public boolean keyUp(int keycode) {
        return false;
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        return false;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return false;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        return false;
    }
}
