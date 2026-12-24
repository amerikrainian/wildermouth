package wm.module.sound;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.worldwalkergames.engine.EID;
import com.worldwalkergames.engine.Entity;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import com.worldwalkergames.legacy.game.common.UISelectionState;
import com.worldwalkergames.legacy.game.mission.model.MapLocation;

import wm.core.settings.Setting;
import wm.core.sound.Cue;
import wm.core.sound.Placement;
import wm.module.screens.BattleScreen;
import wm.module.settings.SoundSettings;
import wm.module.world.Board;
import wm.module.world.LandCues;
import wm.module.world.Ranges;
import wm.module.world.TileCues;

/** The sounds of the tile or land the cursor comes to, as the player has set them. */
public final class BoardSounds {
    private final SoundSettings settings;
    private final SoundPlayer player = new SoundPlayer();
    private String last;

    public BoardSounds(SoundSettings settings) {
        this.settings = settings;
    }

    /** Whether a tile's sound can be heard: played, and the game itself not silenced. */
    public static boolean heard(Cue cue) {
        return wm.module.settings.ModSettings.get().sounds.plays(cue) && SoundPlayer.audible();
    }

    /** The cursor has come to a tile. */
    public void tile(LegacyViewDependencies d, int x, int y) {
        if (!settings.enabled.get()) {
            return;
        }
        Board board = Board.of(d);
        if (board == null) {
            return;
        }
        List<Cue> cues = Cue.played(TileCues.of(board, x, y));
        cues.addAll(ranges(d, x, y));
        boolean unseen = board.known(x, y) && !board.seen(x, y);
        Entity subject = board.subject(x, y);
        String now = cues + " " + unseen + " " + (subject == null ? "" : subject.id);
        boolean same = now.equals(last);
        last = now;
        if (same && settings.onChange.get()) {
            return;
        }
        play(cues, SoundSettings.HERO.equals(settings.heardFrom.get()) ? fromHero(d, board, x, y) : Placement.CENTRE, unseen);
    }

    /** The player has come to a stop on the campaign's map: heard from the middle, the map having no listener. */
    public void land(LegacyViewDependencies d, EID id) {
        if (!settings.onMap.get()) {
            return;
        }
        List<Cue> cues = LandCues.of(d, id);
        String now = "land " + cues;
        boolean same = now.equals(last);
        last = now;
        if (!same || !settings.onChange.get()) {
            play(cues, Placement.CENTRE, false);
        }
    }

    // The foes who could come to the tile last heard, and the mission they are of.
    private Set<EID> reaching = new HashSet<EID>();
    private Object reachingIn;

    private List<Cue> ranges(LegacyViewDependencies d, int x, int y) {
        if (reachingIn != d.entities) {
            reachingIn = d.entities;
            reaching.clear();
        }
        Set<EID> now = new HashSet<EID>();
        for (Entity foe : Ranges.over(d, x, y)) {
            now.add(foe.id);
        }
        // One fallen or out of sight has not been stepped away from.
        Set<EID> shown = new HashSet<EID>();
        for (Entity foe : BattleScreen.shown(d, false)) {
            shown.add(foe.id);
        }
        reaching.retainAll(shown);
        List<Cue> out = Cue.ranges(reaching, now);
        reaching = now;
        return out;
    }

    // With no hero in hand there is nobody to hear it from.
    private Placement fromHero(LegacyViewDependencies d, Board board, int x, int y) {
        UISelectionState selection = UISelectionState.any(d.entities);
        Entity hero = selection == null ? null : d.entities.entity(selection.selectedEntity());
        MapLocation at = hero == null ? null : MapLocation.any(hero);
        if (at == null) {
            return Placement.CENTRE;
        }
        Board.Spot ear = board.spot(at);
        return place(ear.x - x, y - ear.y); // the map's x runs leftwards
    }

    private Placement place(int columnsRight, int rows) {
        return Placement.heard(columnsRight, rows, settings.width.get(), settings.fade.get());
    }

    private void play(List<Cue> cues, Placement from, boolean unseen) {
        player.stop();
        for (Cue cue : cues) {
            float gain = settings.volume(cue).get() / 100f * from.gain * (unseen ? settings.unseen.get() / 100f : 1f);
            player.play(cue, gain, from.pan, unseen);
        }
    }

    /** What Enter plays on one of the sliders; null for one that is none of the sounds'. */
    public Runnable preview(final Setting s) {
        final Cue cue = settings.cue(s);
        if (cue == null && s != settings.master && s != settings.width && s != settings.fade && s != settings.unseen) {
            return null;
        }
        return new Runnable() {
            @Override
            public void run() {
                List<Cue> one = new ArrayList<Cue>();
                one.add(cue != null ? cue : Cue.ENEMY);
                // An enemy four columns to the right, for what is heard only from afar.
                play(one, s == settings.width || s == settings.fade ? place(4, 0) : Placement.CENTRE, s == settings.unseen);
            }
        };
    }

    public void dispose() {
        player.dispose();
    }

    public String devDump() {
        return player.devDump();
    }
}
