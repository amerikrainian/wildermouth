package wm.core.sound;

/** Where a tile sounds from, heard by someone standing on another. */
public final class Placement {
    /** In the middle, at full strength. */
    public static final Placement CENTRE = new Placement(0f, 1f);

    private static final double FAINTEST = 0.25;

    /** -1 hard left to 1 hard right. */
    public final float pan;
    /** 1 for the listener's own tile, less with distance. */
    public final float gain;

    private Placement(float pan, float gain) {
        this.pan = pan;
        this.gain = gain;
    }

    /**
     * Columns to the right give the side: near ones are told apart best, and
     * none is so far that the next sounds no further. The distance, rows and
     * all, gives the strength: half of it is gone five tiles off at a fade of 50,
     * and a quarter is left however far, for a tile must not go unheard.
     */
    public static Placement heard(int columnsRight, int rows, int widthPercent, int fadePercent) {
        double side = Math.atan(columnsRight / 3.0) / (Math.PI / 2);
        double far = Math.sqrt((double) columnsRight * columnsRight + (double) rows * rows);
        return new Placement((float) (side * widthPercent / 100), (float) Math.max(FAINTEST, 1 / (1 + far * 0.4 * fadePercent / 100)));
    }
}
