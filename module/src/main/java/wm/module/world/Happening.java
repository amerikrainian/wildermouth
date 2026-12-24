package wm.module.world;

import java.util.Arrays;
import java.util.List;

import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;

import wm.module.screens.Actors;

/** Something that befell someone: the event it is, whom and whose, and its line. Two that say the same are one. */
final class Happening {
    final String event;
    final String side;
    final EID who;
    final List<String> names; // what the line may begin with for them
    final String text;

    private Happening(String event, String side, EID who, List<String> names, String text) {
        this.event = event;
        this.side = side;
        this.who = who;
        this.names = names;
        this.text = text;
    }

    /** e: whom it befell, or null for no one. */
    static Happening of(LegacyViewDependencies d, String event, Entity e, String text) {
        return e == null ? new Happening(event, null, null, null, text)
                : new Happening(event, Units.side(d, e), e.id, names(d, e), text);
    }

    static List<String> names(LegacyViewDependencies d, Entity e) {
        return Arrays.asList(Actors.clean(d.gameStrings.shortName(d.entities, e)), Units.name(d, e));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Happening && ((Happening) o).text.equals(text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }
}
