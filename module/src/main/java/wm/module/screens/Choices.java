package wm.module.screens;

import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.EntitiesCollection;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.campaign.ui.GearChoicePopup;
import com.worldwalkergames.legacy.game.model.comics.ComicPanel;
import com.worldwalkergames.legacy.game.ui.StoryDialog;
import com.worldwalkergames.legacy.ui.PopUp;
import com.worldwalkergames.legacy.ui.menu.PromotionAbilityChoicePopup;
import com.worldwalkergames.ui.popup.IPopUp;

import wm.module.Game;
import wm.module.world.Units;

/**
 * The choices any player at the table may make for all: a story's, an
 * ability's, who gets what was found. The game shows the one made by lighting
 * it up as its popup closes.
 */
public final class Choices {
    private Choices() {
    }

    private static PopUp mine; // where this player's own answer was the last

    /** This player answers the popup on top now. */
    static void answer() {
        java.util.List<IPopUp> all = Game.popups();
        IPopUp top = all.isEmpty() ? null : all.get(all.size() - 1);
        mine = top instanceof PopUp ? (PopUp) top : null;
    }

    /** The popup up now whose choice another player has made; null for none. */
    public static Object decided() {
        for (IPopUp p : Game.popups()) {
            if (p != mine && made(p) != null) {
                return p;
            }
        }
        return null;
    }

    /** What was chosen in a popup, in words; null while nothing is. */
    public static String made(Object p) {
        if (p instanceof StoryDialog) {
            ComicPanel panel = Game.field(p, StoryDialog.class, "selectedPanel");
            return panel == null ? null : Comics.line(panel, dependencies(p));
        }
        if (p instanceof PromotionAbilityChoicePopup) {
            String ability = Game.field(p, PromotionAbilityChoicePopup.class, "selectedAbility");
            LegacyViewDependencies d = dependencies(p);
            return ability == null ? null : Actors.clean(d.gameStrings.aspectName(d.entities, ability));
        }
        if (p instanceof GearChoicePopup
                && !Boolean.TRUE.equals(Game.<Boolean>field(p, GearChoicePopup.class, "thisPlayerChoseGear"))) {
            Object card = Game.field(p, GearChoicePopup.class, "chosenHeroCard");
            if (card != null) {
                EntitiesCollection heroes = Game.field(p, GearChoicePopup.class, "heroEntities");
                return Units.name(dependencies(p), heroes.entity(Game.<EID>field(card, card.getClass(), "hero")));
            }
            Integer slot = Game.field(p, GearChoicePopup.class, "chosenSlot");
            return slot == null || slot < 0 ? null : Actors.clean(Game.ui("getGear.salvage"));
        }
        return null;
    }

    private static LegacyViewDependencies dependencies(Object p) {
        return Game.field(p, PopUp.class, "dependencies");
    }
}
