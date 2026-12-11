package zvezdo4et.project.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IgnoreConfigStoreTest {

    @Test
    void saveAndLoadRoundTripNormalizesAndDeduplicates(@TempDir Path tempDir) throws Exception {
        File config = tempDir.resolve("ignore_config.xml").toFile();

        IgnoreConfigStore.saveEntries(config, List.of(".EXE", "target", " exe ", "Tar.GZ"));

        assertEquals(List.of("exe", "target", "tar.gz"), IgnoreConfigStore.loadEntries(config));
        assertTrue(IgnoreRules.fromFile(config).matchesName("setup.EXE"));
    }

    @Test
    void addEntriesAppendsOnlyNewOnes(@TempDir Path tempDir) throws Exception {
        File config = tempDir.resolve("nested/ignore_config.xml").toFile();
        IgnoreConfigStore.saveEntries(config, List.of("target"));

        assertEquals(2, IgnoreConfigStore.addEntries(config, List.of(".log", "target", "exe")));
        assertEquals(0, IgnoreConfigStore.addEntries(config, List.of("LOG")));
        assertEquals(List.of("target", "log", "exe"), IgnoreConfigStore.loadEntries(config));
    }

    @Test
    void pathEntriesRoundTripWithSlashNormalization(@TempDir Path tempDir) throws Exception {
        File config = tempDir.resolve("ignore_config.xml").toFile();

        IgnoreConfigStore.saveEntries(config, List.of("Target\\Out.Class", "exe"));

        assertEquals(List.of("target/out.class", "exe"), IgnoreConfigStore.loadEntries(config));
    }

    @Test
    void missingConfigLoadsAsEmpty(@TempDir Path tempDir) throws Exception {
        assertEquals(List.of(), IgnoreConfigStore.loadEntries(tempDir.resolve("nope.xml").toFile()));
        assertEquals(List.of(), IgnoreConfigStore.loadEntries(null));
    }
}
