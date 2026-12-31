package eu.artofcoding.erechnung;

// id: ADR-0008

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarFile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
          ".claude", "AGENTS.md", "CLAUDE.md", "ANALYSIS.md", ".cursor", ".cursorrules", "docs");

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
  void should_exclude_docs_and_instruction_files_when_jar_task_is_configured() throws IOException {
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
  @DisplayName("the JAR for the image has the version of this build")
  void should_hold_current_version_when_jar_is_copied_to_dist() throws IOException {
    try (var archive = new JarFile(shadowJar().toFile());
        var in = archive.getInputStream(archive.getEntry("erechnung-version.properties"))) {
      var properties = new Properties();
      properties.load(in);
      assertEquals(System.getProperty("erechnung.version"), properties.getProperty("version"));
    }
  }

  @Test
  @DisplayName("make build leaves the choice of the JAR to Gradle")
  void should_not_search_build_libs_when_makefile_builds_the_jar() throws IOException {
    // build/libs keeps the JARs of earlier versions, so a search there finds more than one.
    var recipes =
        Files.readAllLines(root().resolve("Makefile")).stream()
            .filter(line -> !line.startsWith("#"))
            .toList();
    assertTrue(recipes.contains("BUILD_CMD = $(GRADLE) assemble"));
    assertEquals(List.of(), recipes.stream().filter(line -> line.contains("build/libs")).toList());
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

  private static Path shadowJar() {
    return root().resolve("build/dist/erechnung.jar");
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
