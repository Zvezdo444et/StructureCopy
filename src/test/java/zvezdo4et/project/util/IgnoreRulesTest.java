package zvezdo4et.project.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IgnoreRulesTest {

    @Test
    void extensionsWorkWithOrWithoutLeadingDotAndAnyCase() {
        IgnoreRules rules = IgnoreRules.fromEntries(List.of(".exe", " .JAR ", "tar.gz"));

        assertTrue(rules.matchesName("Program.exe"));
        assertTrue(rules.matchesName("program.EXE"));
        assertTrue(rules.matchesName("app.jar"));
        assertTrue(rules.matchesName("backup.tar.gz"));
        assertTrue(rules.matchesName("ARCHIVE.TAR.GZ"));

        assertFalse(rules.matchesName("notes.txt"));
        assertFalse(rules.matchesName("Program.exe.bak"));
    }

    @Test
    void namesAreCaseInsensitiveAndDotFilesAreMatched() {
        IgnoreRules rules = IgnoreRules.fromEntries(List.of("README.md", ".gitignore", "Target"));

        assertTrue(rules.matchesName("readme.MD"));
        assertTrue(rules.matchesName(".gitignore"));
        assertTrue(rules.matchesName("target"));
        assertFalse(rules.matchesName("readme"));
    }

    @Test
    void xmlReadsBothItemAndExtTags(@TempDir Path tempDir) throws Exception {
        Path config = tempDir.resolve("ignore_config.xml");
        Files.writeString(config, "<ignore>"
                + "<item>.git</item>"
                + "<item>README.md</item>"
                + "<ext>.exe</ext>"
                + "<ext>tar.gz</ext>"
                + "</ignore>");

        IgnoreRules rules = IgnoreRules.fromFile(config.toFile());

        assertTrue(rules.matchesName(".git"));
        assertTrue(rules.matchesName("readme.md"));
        assertTrue(rules.matchesName("setup.EXE"));
        assertTrue(rules.matchesName("a.tar.gz"));
        assertFalse(rules.matchesName("Main.java"));
    }

    @Test
    void entriesForFileDependsOnMode(@TempDir Path tempDir) throws Exception {
        Path targetDir = Files.createDirectories(tempDir.resolve("target/sub"));
        Files.createFile(tempDir.resolve("target/out.class"));
        Files.createFile(targetDir.resolve("a.txt"));
        java.io.File folder = tempDir.resolve("target").toFile();
        java.io.File main = Files.createFile(tempDir.resolve("Main.java")).toFile();
        java.io.File archive = Files.createFile(tempDir.resolve("backup.tar.gz")).toFile();

        // Папка в режиме SMART: сама папка (путь от родителя базы, минимум два
        // сегмента) + конкретные файлы внутри неё путями, без расширений
        String rootName = tempDir.getFileName().toString();
        assertEquals(List.of(rootName + "/target", "target/out.class", "target/sub/a.txt"),
                IgnoreRules.entriesForFile(folder, IgnoreRules.AddMode.SMART));
        assertEquals(List.of(rootName + "/target", "target/out.class", "target/sub/a.txt"),
                IgnoreRules.entriesForFile(folder, IgnoreRules.AddMode.SMART, tempDir.toFile()));
        // Режим «только папка»: только путь самой папки, файлы внутри не перечисляются
        assertEquals(List.of(rootName + "/target"),
                IgnoreRules.entriesForFile(folder, IgnoreRules.AddMode.FOLDER_PATH, tempDir.toFile()));
        assertEquals(List.of("target"),
                IgnoreRules.entriesForFile(folder, IgnoreRules.AddMode.NAME));
        assertEquals(List.of(),
                IgnoreRules.entriesForFile(folder, IgnoreRules.AddMode.EXTENSION));

        assertEquals(List.of("Main.java", "java"),
                IgnoreRules.entriesForFile(main, IgnoreRules.AddMode.SMART));
        assertEquals(List.of("Main.java"),
                IgnoreRules.entriesForFile(main, IgnoreRules.AddMode.NAME));
        assertEquals(List.of("java"),
                IgnoreRules.entriesForFile(main, IgnoreRules.AddMode.EXTENSION));
        assertEquals(List.of("Main.java"),
                IgnoreRules.entriesForFile(main, IgnoreRules.AddMode.FOLDER_PATH, tempDir.toFile()));

        // Составное расширение добавляется отдельно от последнего
        assertEquals(List.of("gz", "tar.gz"),
                IgnoreRules.entriesForFile(archive, IgnoreRules.AddMode.EXTENSION));
    }

    @Test
    void parseEntriesSplitsNormalizesAndDeduplicates() {
        assertEquals(List.of("exe", "target", "tar.gz", "log"),
                IgnoreRules.parseEntries(" .EXE, target; tar.gz\nexe,, .log "));
        assertEquals(List.of(), IgnoreRules.parseEntries(null));
        assertEquals(List.of(), IgnoreRules.parseEntries(" , ; \n "));
        // Пути нормализуются к прямым слэшам и нижнему регистру
        assertEquals(List.of("target/out.class", "exe"),
                IgnoreRules.parseEntries("Target\\Out.Class, exe"));
    }

    @Test
    void pathEntriesMatchOnlyConcretePaths(@TempDir Path tempDir) throws Exception {
        java.io.File inside = Files.createFile(
                Files.createDirectories(tempDir.resolve("target")).resolve("out.class")).toFile();
        java.io.File elsewhere = Files.createFile(
                Files.createDirectories(tempDir.resolve("other")).resolve("out.class")).toFile();

        IgnoreRules rules = IgnoreRules.fromEntries(List.of("target/out.class"));

        assertTrue(rules.matches(inside));
        assertFalse(rules.matches(elsewhere));
        assertFalse(rules.matchesName("out.class"));
        assertFalse(rules.matchesName("target"));

        // Сама папка как запись-путь: совпадает она и всё её содержимое,
        // но не одноимённые папки в других местах
        IgnoreRules folderRules = IgnoreRules.fromEntries(List.of("src/target"));
        assertTrue(folderRules.matches(new java.io.File(tempDir.toFile(), "src/target")));
        assertTrue(folderRules.matches(new java.io.File(tempDir.toFile(), "src/target/sub/a.txt")));
        assertTrue(folderRules.matches(new java.io.File(tempDir.toFile(), "src/target/out.class")));
        assertFalse(folderRules.matches(elsewhere));
    }

    @Test
    void missingFileMeansNoRules() throws Exception {
        assertTrue(IgnoreRules.fromFile(null).isEmpty());
        assertTrue(IgnoreRules.fromFile(new java.io.File("no-such-config.xml")).isEmpty());
        assertFalse(IgnoreRules.empty().matchesName("anything.exe"));
    }
}
