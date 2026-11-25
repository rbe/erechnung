package eu.artofcoding.erechnung;

// id: ADR-0008

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackagingTest {

    private static final List<String> INSTRUCTION_PATHS =
            List.of(
                    "/.claude/",
                    "/AGENTS.md",
                    "/CLAUDE.md",
                    "/ANALYSIS.md",
                    "/.cursor/",
                    "/.cursorrules",
                    "/docs/");

    private static final List<String> JAR_EXCLUDES =
            List.of(
                    "docs/**",
                    ".claude/**",
                    "AGENTS.md",
                    "CLAUDE.md",
                    "ANALYSIS.md",
                    ".cursor/**",
                    ".cursorrules");

    private static final List<String> IMAGE_EXCLUDES =
            List.of(
                    ".claude",
                    "AGENTS.md",
                    "CLAUDE.md",
                    "ANALYSIS.md",
                    ".cursor",
                    ".cursorrules",
                    "docs");

    @Test
    @DisplayName("gitignore ignores private files and tracks instruction files")
    void should_track_instruction_files_when_gitignore_is_read() throws IOException {
        var gitignore = Files.readString(root().resolve(".gitignore"));
        assertTrue(gitignore.contains(".env"));
        assertTrue(gitignore.contains(".env.*"));
        assertTrue(gitignore.contains("*.pem"));
        assertTrue(gitignore.contains("data/"));
        assertTrue(gitignore.contains("*.tar"));
        for (var entry : INSTRUCTION_PATHS) {
            assertFalse(gitignore.contains(entry), entry);
        }
    }

    @Test
    @DisplayName("the JAR task excludes docs and instruction files")
    void should_exclude_docs_and_instruction_files_when_jar_task_is_configured()
            throws IOException {
        var gradle = Files.readString(root().resolve("build.gradle.kts"));
        for (var pattern : JAR_EXCLUDES) {
            assertTrue(gradle.contains("\"" + pattern + "\""), pattern);
        }
    }

    @Test
    @DisplayName("containerignore keeps instruction files out of the image")
    void should_exclude_instruction_files_when_containerignore_is_read() throws IOException {
        var text = Files.readString(root().resolve(".containerignore"));
        for (var entry : IMAGE_EXCLUDES) {
            assertTrue(text.contains(entry), entry);
        }
        assertTrue(text.contains("build/"));
        assertTrue(text.contains("data/"));
        assertTrue(text.contains("*.tar"));
        assertFalse(text.lines().anyMatch(line -> line.equals("BUGS.md")));
        assertFalse(text.lines().anyMatch(line -> line.equals("FEATURES.md")));
        assertFalse(text.lines().anyMatch(line -> line.equals("WAVES.md")));
    }

    @Test
    @DisplayName("the shadow JAR omits docs and instruction files")
    void should_omit_docs_and_instruction_files_when_shadow_jar_is_packed() throws IOException {
        var jar = shadowJar();
        assertTrue(Files.isRegularFile(jar), "shadow JAR is missing");
        try (var archive = new JarFile(jar.toFile())) {
            var forbidden =
                    archive.stream()
                            .map(entry -> entry.getName())
                            .filter(PackagingTest::isInstructionOrDocs)
                            .toList();
            assertEquals(List.of(), forbidden);
        }
    }

    @Test
    @DisplayName("docs render to HTML outside the JAR")
    void should_write_html_when_docs_are_rendered(@TempDir Path tempDir) throws Exception {
        var source = tempDir.resolve("docs");
        var output = tempDir.resolve("html");
        Files.createDirectories(source);
        Files.writeString(source.resolve("index.md"), "# Invoice guide\n\n- Check a PDF\n");
        Files.writeString(source.resolve("notes.md"), "A separate page.\n");

        var process =
                new ProcessBuilder(
                                "python3",
                                root().resolve("scripts/render-docs.py").toString(),
                                source.toString(),
                                output.toString())
                        .redirectErrorStream(true)
                        .start();
        var log = new String(process.getInputStream().readAllBytes());
        assertEquals(0, process.waitFor(), log);

        var index = Files.readString(output.resolve("index.html"));
        assertTrue(index.contains("<h1>Invoice guide</h1>"));
        assertTrue(index.contains("<li>Check a PDF</li>"));
        var notes = Files.readString(output.resolve("notes.html"));
        assertTrue(notes.contains("<p>A separate page.</p>"));
        assertFalse(Files.exists(output.resolve("erechnung.jar")));
    }

    private static boolean isInstructionOrDocs(String name) {
        return name.equals("AGENTS.md")
                || name.equals("CLAUDE.md")
                || name.equals("ANALYSIS.md")
                || name.equals(".cursorrules")
                || name.startsWith("docs/")
                || name.startsWith(".claude/")
                || name.startsWith(".cursor/")
                || name.endsWith(".pem")
                || name.endsWith("/.env")
                || name.equals(".env");
    }

    private static Path shadowJar() throws IOException {
        var libs = root().resolve("build/libs");
        if (!Files.isDirectory(libs)) {
            return libs.resolve("erechnung-missing.jar");
        }
        try (Stream<Path> files = Files.list(libs)) {
            return files.filter(
                            path -> {
                                var name = path.getFileName().toString();
                                return name.startsWith("erechnung-")
                                        && name.endsWith(".jar")
                                        && !name.contains("-original");
                            })
                    .findFirst()
                    .orElse(libs.resolve("erechnung-missing.jar"));
        }
    }

    private static Path root() {
        var dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException(
                    "repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }
}
