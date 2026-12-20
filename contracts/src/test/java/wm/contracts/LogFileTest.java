package wm.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import wm.contracts.util.LogFile;

class LogFileTest {
    @Test
    void linesAreOnDiskAtOnceAndEachLaunchStartsOver(@TempDir Path dir) throws Exception {
        File file = dir.resolve("mods/wildermouth/wildermouth.log").toFile();
        LogFile first = new LogFile(file);
        first.add("one");
        first.add("Eluna \u2014 moth");
        assertEquals(Arrays.asList("one", "Eluna \u2014 moth"),
                Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        first.close();

        LogFile second = new LogFile(file);
        second.add("two");
        assertEquals(Arrays.asList("two"), Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        second.close();
    }
}
