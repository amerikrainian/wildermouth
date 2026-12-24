package wm.module.sound;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.worldwalkergames.legacy.context.AudioManager;
import com.worldwalkergames.legacy.context.LegacyViewDependencies;
import org.fmod.jni.FMOD;
import org.fmod.jni.FMODConstants;
import org.fmod.jni.FMOD_RESULT;
import org.fmod.jni.SWIGTYPE_p_FMOD_CHANNEL;
import org.fmod.jni.SWIGTYPE_p_FMOD_CHANNELGROUP;
import org.fmod.jni.SWIGTYPE_p_FMOD_SOUND;
import org.fmod.jni.SWIGTYPE_p_FMOD_SYSTEM;
import org.fmod.jni.SWIGTYPE_p_p_FMOD_CHANNEL;
import org.fmod.jni.SWIGTYPE_p_p_FMOD_CHANNELGROUP;
import org.fmod.jni.SWIGTYPE_p_p_FMOD_SOUND;
import org.fmod.studio.FmodStudioSystem;

import wm.contracts.WmLog;
import wm.core.sound.Cue;
import wm.core.sound.Muffle;
import wm.module.Game;

/**
 * Plays the mod's own files through the game's FMOD, whose events play only
 * the game's banks: in a channel group of ours, at the loudness of the game's
 * master and effects sliders. FMOD reads files, so the jar's are written out,
 * beside a muffled copy of each; one of the same name in {@link #OWN} is
 * played in its place. Sounds and group are native and are released with the
 * module.
 */
final class SoundPlayer {
    private static final File MOD = new File("mods", "wildermouth");
    private static final File SHIPPED = new File(MOD, "sounds");
    private static final File MUFFLED = new File(MOD, "sounds-muffled");
    private static final File OWN = new File(MOD, "sounds-custom");
    private static final int KEPT = 40;

    // Null where loading failed, which is said once.
    private final Map<String, SWIGTYPE_p_FMOD_SOUND> sounds = new HashMap<String, SWIGTYPE_p_FMOD_SOUND>();
    private final Set<String> told = new HashSet<String>();
    private final Deque<String> played = new ArrayDeque<String>();
    private SWIGTYPE_p_FMOD_SYSTEM system;
    private SWIGTYPE_p_FMOD_CHANNELGROUP group;

    /** gain is 1 for the sound as it was made, and may be more. */
    void play(Cue cue, float gain, float pan, boolean muffled) {
        if (!start()) {
            return;
        }
        float level = gain * gameVolume();
        SWIGTYPE_p_FMOD_SOUND sound = level <= 0 ? null : sound(cue, muffled);
        if (sound != null) {
            SWIGTYPE_p_p_FMOD_CHANNEL out = FMOD.new_FMOD_CHANNEL_p_p();
            try {
                // Paused until its volume and side are set.
                if (ok(FMOD.FMOD_System_PlaySound(system, sound, group, 1, out), "playing " + cue.id)) {
                    SWIGTYPE_p_FMOD_CHANNEL channel = FMOD.FMOD_CHANNEL_p_p_value(out);
                    ok(FMOD.FMOD_Channel_SetVolume(channel, level), "volume");
                    ok(FMOD.FMOD_Channel_SetPan(channel, pan), "pan");
                    ok(FMOD.FMOD_Channel_SetPaused(channel, 0), "starting " + cue.id);
                    int[] on = new int[1];
                    FMOD.FMOD_Channel_IsPlaying(channel, on);
                    keep(cue.id + " volume " + level + " pan " + pan + (muffled ? " muffled" : "")
                            + (on[0] != 0 ? "" : " NOT PLAYING"));
                }
            } finally {
                FMOD.delete_FMOD_CHANNEL_p_p(out);
            }
        }
    }

    /** Whatever the last tile still plays. */
    void stop() {
        if (group != null) {
            ok(FMOD.FMOD_ChannelGroup_Stop(group), "stopping");
        }
    }

    // The game opens FMOD on a thread of its own while it loads, and goes without where it cannot.
    private boolean start() {
        if (group != null) {
            return true;
        }
        AudioManager audio = audio();
        if (audio == null || !Boolean.TRUE.equals(Game.<Boolean>field(audio, AudioManager.class, "fmodAvailable"))) {
            tell("the game has no sound; the board's stay silent");
            return false;
        }
        FmodStudioSystem studio = Game.field(audio, AudioManager.class, "studioSystem");
        system = studio.getLowLevelSystem().getPointer();
        SWIGTYPE_p_p_FMOD_CHANNELGROUP out = FMOD.new_FMOD_CHANNELGROUP_p_p();
        try {
            if (ok(FMOD.FMOD_System_CreateChannelGroup(system, "Wildermouth", out), "making a channel group")) {
                group = FMOD.FMOD_CHANNELGROUP_p_p_value(out);
            }
        } finally {
            FMOD.delete_FMOD_CHANNELGROUP_p_p(out);
        }
        return group != null;
    }

    /** Whether the game has sound, and its master and effects sliders are up. */
    static boolean audible() {
        AudioManager audio = audio();
        return audio != null && Boolean.TRUE.equals(Game.<Boolean>field(audio, AudioManager.class, "fmodAvailable"))
                && gameVolume() > 0;
    }

    private static AudioManager audio() {
        LegacyViewDependencies d = Game.root();
        return d == null ? null : d.audioManager;
    }

    // Our group hangs under none of the game's buses, so what it last set them to is read. Its own
    // Bus.getVolume throws: it hands FMOD no place for one of the two answers.
    private static float gameVolume() {
        float[] mix = Game.field(audio(), AudioManager.class, "mixVolumes");
        return mix == null ? 1f : mix[AudioManager.Category.master.ordinal()] * mix[AudioManager.Category.sfx.ordinal()];
    }

    // ---- files ----

    private SWIGTYPE_p_FMOD_SOUND sound(Cue cue, boolean muffled) {
        String key = cue.id + (muffled ? " muffled" : "");
        if (!sounds.containsKey(key)) {
            sounds.put(key, load(cue, muffled));
        }
        return sounds.get(key);
    }

    private SWIGTYPE_p_FMOD_SOUND load(Cue cue, boolean muffled) {
        File file;
        try {
            file = file(cue, muffled);
        } catch (IOException e) {
            WmLog.error("sound: no file for " + cue.id, e);
            return null;
        }
        SWIGTYPE_p_p_FMOD_SOUND out = FMOD.new_FMOD_SOUND_p_p();
        try {
            // Whole in memory, so the file is free again at once.
            long mode = FMODConstants.FMOD_LOOP_OFF | FMODConstants.FMOD_2D | FMODConstants.FMOD_CREATESAMPLE;
            return ok(FMOD.FMOD_System_CreateSound(system, file.getPath(), mode, null, out), "loading " + file)
                    ? FMOD.FMOD_SOUND_p_p_value(out) : null;
        } finally {
            FMOD.delete_FMOD_SOUND_p_p(out);
        }
    }

    private File file(Cue cue, boolean muffled) throws IOException {
        File own = new File(OWN, cue.file());
        File plain = own.isFile() ? own : new File(SHIPPED, cue.file());
        byte[] bytes;
        if (own.isFile()) {
            bytes = Files.readAllBytes(own.toPath());
        } else {
            bytes = shipped(cue);
            write(plain, bytes);
        }
        if (!muffled) {
            return plain;
        }
        try {
            File far = new File(MUFFLED, cue.file());
            write(far, Muffle.wav(bytes));
            return far;
        } catch (IllegalArgumentException e) {
            WmLog.error("sound: " + plain + " cannot be muffled (" + e.getMessage() + "); played as it is", null);
            return plain;
        }
    }

    private static byte[] shipped(Cue cue) throws IOException {
        InputStream in = SoundPlayer.class.getResourceAsStream("/sounds/" + cue.file());
        if (in == null) {
            throw new IOException("not in the module jar: " + cue.file());
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[8192];
            for (int n = in.read(part); n >= 0; n = in.read(part)) {
                out.write(part, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void write(File file, byte[] bytes) throws IOException {
        if (file.isFile() && Arrays.equals(Files.readAllBytes(file.toPath()), bytes)) {
            return;
        }
        Files.createDirectories(file.getParentFile().toPath());
        Files.write(file.toPath(), bytes);
    }

    // ---- errors and the end ----

    private boolean ok(FMOD_RESULT result, String doing) {
        if (FMOD_RESULT.FMOD_OK.equals(result)) {
            return true;
        }
        tell("sound: " + doing + " failed: " + result);
        return false;
    }

    private void tell(String what) {
        if (told.add(what)) {
            WmLog.error(what, null);
        }
    }

    private void keep(String line) {
        played.addLast(line);
        if (played.size() > KEPT) {
            played.removeFirst();
        }
    }

    /** What played since the last call. */
    String devDump() {
        StringBuilder out = new StringBuilder();
        for (String line : played) {
            out.append(line).append('\n');
        }
        played.clear();
        return out.length() == 0 ? "no sounds" : out.toString();
    }

    void dispose() {
        stop();
        for (SWIGTYPE_p_FMOD_SOUND sound : sounds.values()) {
            if (sound != null) {
                ok(FMOD.FMOD_Sound_Release(sound), "releasing a sound");
            }
        }
        sounds.clear();
        if (group != null) {
            ok(FMOD.FMOD_ChannelGroup_Release(group), "releasing the channel group");
            group = null;
        }
    }
}
