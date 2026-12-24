package wm.core.sound;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** A sound as through a wall: a copy of a 16-bit WAV with its highs taken off. */
public final class Muffle {
    private static final double CUTOFF = 900;
    // What the filter takes in loudness is given back, up to this: a sound of highs alone stays weak.
    private static final double MAKE_UP = 4;

    private Muffle() {
    }

    /** Throws IllegalArgumentException for a file that is no plain 16-bit PCM WAV. */
    public static byte[] wav(byte[] file) {
        ByteBuffer in = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        if (file.length < 44 || !"RIFF".equals(tag(file, 0)) || !"WAVE".equals(tag(file, 8))) {
            throw new IllegalArgumentException("not a WAV file");
        }
        int channels = 0;
        int rate = 0;
        int at = 12;
        while (at + 8 <= file.length) {
            String chunk = tag(file, at);
            int size = in.getInt(at + 4);
            int from = at + 8;
            if (size < 0) {
                break;
            }
            if ("fmt ".equals(chunk) && size >= 16 && from + 16 <= file.length) {
                channels = in.getShort(from + 2);
                rate = in.getInt(from + 4);
                if (in.getShort(from) != 1 || in.getShort(from + 14) != 16 || channels < 1 || rate <= 0) {
                    throw new IllegalArgumentException("not 16-bit PCM");
                }
            } else if ("data".equals(chunk) && channels > 0) {
                byte[] out = file.clone();
                filter(ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN), from,
                        Math.min(size, file.length - from) / 2, channels, rate);
                return out;
            }
            at = from + size + (size & 1);
        }
        throw new IllegalArgumentException("no sound in it");
    }

    private static String tag(byte[] file, int at) {
        return new String(file, at, 4, StandardCharsets.US_ASCII);
    }

    // A second-order Butterworth low pass, each channel by itself.
    private static void filter(ByteBuffer pcm, int from, int samples, int channels, int rate) {
        double w = 2 * Math.PI * Math.min(CUTOFF, rate * 0.45) / rate;
        double alpha = Math.sin(w) / Math.sqrt(2);
        double a0 = 1 + alpha;
        double b = (1 - Math.cos(w)) / 2 / a0;
        double a1 = -2 * Math.cos(w) / a0;
        double a2 = (1 - alpha) / a0;
        double[] out = new double[samples];
        double before = 0;
        double after = 0;
        double peak = 1;
        for (int c = 0; c < channels; c++) {
            double x1 = 0;
            double x2 = 0;
            double y1 = 0;
            double y2 = 0;
            for (int i = c; i < samples; i += channels) {
                double x = pcm.getShort(from + i * 2);
                double y = b * (x + 2 * x1 + x2) - a1 * y1 - a2 * y2;
                x2 = x1;
                x1 = x;
                y2 = y1;
                y1 = y;
                out[i] = y;
                before += x * x;
                after += y * y;
                peak = Math.max(peak, Math.abs(y));
            }
        }
        double gain = after == 0 ? 1 : Math.min(Math.sqrt(before / after), Math.min(MAKE_UP, 30000 / peak));
        for (int i = 0; i < samples; i++) {
            pcm.putShort(from + i * 2, (short) Math.round(out[i] * gain));
        }
    }
}
