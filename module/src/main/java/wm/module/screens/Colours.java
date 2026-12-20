package wm.module.screens;

import com.worldwalkergames.render.FColor;

import wm.core.loc.Loc;

/** A colour in words: its hue, how light it is, and its code to tell near ones apart. */
final class Colours {
    private static final String[] HUES = {"red", "orange", "yellow", "green", "cyan", "blue", "purple", "pink"};
    private static final float[] UPTO = {15f, 45f, 70f, 165f, 200f, 260f, 300f, 345f};

    private Colours() {
    }

    static String name(FColor c) {
        if (c == null) {
            return null;
        }
        float max = Math.max(c.r, Math.max(c.g, c.b));
        float min = Math.min(c.r, Math.min(c.g, c.b));
        float light = (max + min) / 2f;
        String hue;
        if (max - min < 0.08f) {
            hue = light > 0.9f ? "white" : light < 0.1f ? "black" : "grey";
        } else {
            float h = max == c.r ? 60f * ((c.g - c.b) / (max - min)) : max == c.g
                    ? 60f * ((c.b - c.r) / (max - min)) + 120f : 60f * ((c.r - c.g) / (max - min)) + 240f;
            h = h < 0 ? h + 360f : h;
            hue = "red";
            for (int i = HUES.length - 1; i >= 0; i--) {
                hue = h < UPTO[i] ? HUES[i] : hue;
            }
            hue = hue.equals("orange") && light < 0.45f ? "brown" : hue;
        }
        String shade = hue.equals("white") || hue.equals("black") ? null
                : light > 0.7f ? "light" : light < 0.3f ? "dark" : null;
        String word = Loc.get("ui", "colour." + hue);
        word = shade == null ? word : Loc.get("ui", "colour." + shade, "colour", word);
        return String.format("%s %02x%02x%02x", word, Math.round(c.r * 255), Math.round(c.g * 255),
                Math.round(c.b * 255));
    }
}
