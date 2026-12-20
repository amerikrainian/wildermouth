package wm.contracts.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/** The mod's log on disk, one launch long: the game's own launcher has no console to show it on. */
public final class LogFile {
    private final PrintWriter out;

    public LogFile(File file) throws IOException {
        File dir = file.getAbsoluteFile().getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("no folder for the log: " + dir);
        }
        out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), true);
    }

    /** On disk when this returns: the last line before a crash is the one that matters. */
    public synchronized void add(String line) {
        out.println(line);
    }

    public synchronized void close() {
        out.close();
    }
}
