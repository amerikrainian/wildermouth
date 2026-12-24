package wm.core.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

class SoundTest {
    @Test
    void aTilePlaysTheFirstOfEachGroup() {
        assertEquals(Arrays.asList(Cue.FLOOR, Cue.INCOMING, Cue.REACH_ONE),
                Cue.played(Arrays.asList(Cue.HARMFUL_GROUND, Cue.REACH_ONE, Cue.FLOOR, Cue.INCOMING, Cue.GOAL)));
        assertEquals("aim/reach-one.wav", Cue.REACH_ONE.file());
    }

    @Test
    void rangesTellWhoComesAndGoes() {
        java.util.List<String> none = Arrays.asList();
        java.util.List<String> raccoon = Arrays.asList("raccoon");
        java.util.List<String> both = Arrays.asList("raccoon", "rager");
        assertEquals(none, Cue.ranges(none, none));
        assertEquals(Arrays.asList(Cue.ENEMY_RANGE, Cue.ENEMY_RANGE_ENTERED), Cue.ranges(none, raccoon));
        assertEquals(Arrays.asList(Cue.ENEMY_RANGE), Cue.ranges(raccoon, raccoon));
        assertEquals(Arrays.asList(Cue.ENEMY_RANGE, Cue.ENEMY_RANGE_ENTERED), Cue.ranges(raccoon, both));
        assertEquals(Arrays.asList(Cue.ENEMY_RANGE, Cue.ENEMY_RANGE_LEFT), Cue.ranges(both, raccoon));
        assertEquals(Arrays.asList(Cue.ENEMY_RANGE_LEFT), Cue.ranges(raccoon, none));
        assertEquals(Arrays.asList(Cue.ENEMY_RANGE, Cue.ENEMY_RANGE_ENTERED, Cue.ENEMY_RANGE_LEFT),
                Cue.ranges(raccoon, Arrays.asList("rager")));
    }

    @Test
    void columnsGiveTheSideAndDistanceTheStrength() {
        Placement own = Placement.heard(0, 0, 100, 50);
        assertEquals(0f, own.pan);
        assertEquals(1f, own.gain);
        Placement right = Placement.heard(3, 4, 100, 50);
        assertEquals(0.5f, right.pan, 1e-6);
        assertEquals(0.5f, right.gain, 1e-6);
        assertEquals(-0.5f, Placement.heard(-3, 4, 100, 50).pan, 1e-6);
        assertEquals(0f, Placement.heard(0, 9, 100, 50).pan);
        assertTrue(Placement.heard(30, 0, 100, 50).pan > Placement.heard(29, 0, 100, 50).pan);
        assertEquals(0f, Placement.heard(9, 0, 0, 50).pan);
        assertEquals(1f, Placement.heard(9, 9, 100, 0).gain);
        assertEquals(0.25f, Placement.heard(40, 40, 100, 100).gain);
    }

    private static byte[] tone(double hz) {
        int n = 4410;
        ByteBuffer b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + n * 2);
        b.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1);
        b.putInt(44100).putInt(88200).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(n * 2);
        for (int i = 0; i < n; i++) {
            b.putShort((short) (8000 * Math.sin(2 * Math.PI * hz * i / 44100)));
        }
        return b.array();
    }

    private static double loudness(byte[] wav) {
        ByteBuffer b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        double sum = 0;
        for (int at = 44; at < wav.length; at += 2) {
            sum += Math.pow(b.getShort(at), 2);
        }
        return Math.sqrt(sum / ((wav.length - 44) / 2));
    }

    @Test
    void mufflingKeepsLowsAndTakesHighs() {
        assertEquals(loudness(tone(200)), loudness(Muffle.wav(tone(200))), 100);
        assertTrue(loudness(Muffle.wav(tone(8000))) < loudness(tone(8000)) / 10);
        assertThrows(IllegalArgumentException.class, () -> Muffle.wav(new byte[100]));
    }
}
