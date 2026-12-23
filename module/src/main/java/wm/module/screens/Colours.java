package wm.module.screens;

import java.util.ArrayList;
import java.util.List;

import com.worldwalkergames.render.FColor;

import wm.core.loc.Loc;

/**
 * A colour in words. The skin and hair colours the game offers each have a name
 * of their own, as do those of the palette the mod offers where the game has a
 * picker to point at; any other is told by the one of the palette it is nearest.
 */
final class Colours {
    // By hue, each from dark to light.
    private static final String[] PALETTE = {
            "5c1a1a", "8b2323", "b83232", "d95f5f", "c98080",
            "8a3f1a", "c4621f", "e08a3c", "f0b27a",
            "3d2a1e", "6b4a30", "957050", "857763", "c8ad85", "e8dcc0",
            "8a6d1f", "c9a227", "e6cf55", "f3e7a1",
            "55602a", "8c9a45", "1f4428", "3b7a3b", "6fae5f", "a9cf9a", "7f957a",
            "174a4a", "2c7d7a", "63b3ad", "aad9d4",
            "1c2a52", "2f4f96", "5f8bc9", "a9c8e8", "5f7488",
            "35204f", "643a8c", "9270b8", "c9b5df",
            "8c2a5c", "c2448a", "e08ab5", "f2c2d6",
            "1a1a1a", "3f3f3f", "7a7a7a", "b3b3b3", "f2f2f2"
    };
    private static final float[][] SEEN = new float[PALETTE.length][];

    static {
        for (int i = 0; i < PALETTE.length; i++) {
            SEEN[i] = seen(FColor.valueOf(PALETTE[i]));
        }
    }

    private Colours() {
    }

    static List<FColor> palette(float alpha) {
        List<FColor> out = new ArrayList<FColor>();
        for (String code : PALETTE) {
            FColor c = FColor.valueOf(code);
            c.a = alpha;
            out.add(c);
        }
        return out;
    }

    /** Whether they are one colour, but for what rounding does as the game stores it. */
    static boolean same(FColor a, FColor b) {
        float most = 1.5f / 255f;
        return Math.abs(a.r - b.r) < most && Math.abs(a.g - b.g) < most && Math.abs(a.b - b.b) < most;
    }

    /** Its name, "near" the one it is closest to where it has none of its own. */
    static String name(FColor c) {
        return name(c, true);
    }

    /** One word for it in passing, exact or not. */
    static String plain(FColor c) {
        return name(c, false);
    }

    private static String name(FColor c, boolean exact) {
        if (c == null) {
            return null;
        }
        String tone = Loc.getOrDefault("ui", "tone." + String.format("%02x%02x%02x", Math.round(c.r * 255),
                Math.round(c.g * 255), Math.round(c.b * 255)), null);
        if (tone != null) {
            return tone;
        }
        float[] at = seen(c);
        int nearest = 0;
        float least = Float.MAX_VALUE;
        for (int i = 0; i < PALETTE.length; i++) {
            float l = at[0] - SEEN[i][0];
            float a = at[1] - SEEN[i][1];
            float b = at[2] - SEEN[i][2];
            float far = l * l + a * a + b * b;
            if (far < least) {
                least = far;
                nearest = i;
            }
        }
        String word = Loc.get("ui", "palette." + PALETTE[nearest]);
        return !exact || same(c, FColor.valueOf(PALETTE[nearest])) ? word : Loc.get("ui", "colour.near", "colour", word);
    }

    // CIE Lab, in which colours as far apart look as different.
    private static float[] seen(FColor c) {
        double r = linear(c.r);
        double g = linear(c.g);
        double b = linear(c.b);
        double x = curve((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.9505);
        double y = curve(0.2126 * r + 0.7152 * g + 0.0722 * b);
        double z = curve((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.089);
        return new float[] {(float) (116 * y - 16), (float) (500 * (x - y)), (float) (200 * (y - z))};
    }

    private static double linear(float v) {
        return v <= 0.04045f ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static double curve(double v) {
        return v > 0.008856 ? Math.cbrt(v) : 7.787 * v + 16.0 / 116.0;
    }
}
