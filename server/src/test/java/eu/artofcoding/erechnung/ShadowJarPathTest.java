package eu.artofcoding.erechnung;

// id: ADR-0008

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShadowJarPathTest {

    @Test
    @DisplayName("build stages the one unclassified JAR")
    void should_stage_the_shadow_jar_when_one_jar_exists(@TempDir Path temp) throws Exception {
        install(temp, "one");

        var result = make(temp);

        assertEquals(0, result.exit(), result.output());
        assertEquals("shadow", Files.readString(temp.resolve("build/dist/erechnung.jar")).trim());
        assertTrue(Files.exists(temp.resolve("build/libs/erechnung-1.0.0-original.jar")));
    }

    @Test
    @DisplayName("build ignores the original classifier")
    void should_ignore_the_original_classifier_when_the_shadow_jar_exists(@TempDir Path temp)
            throws Exception {
        install(temp, "one");

        var result = make(temp);

        assertEquals(0, result.exit(), result.output());
        assertFalse(
                Files.readString(temp.resolve("build/dist/erechnung.jar")).contains("original"));
    }

    @Test
    @DisplayName("build fails when the shadow JAR is missing")
    void should_fail_when_no_shadow_jar_exists(@TempDir Path temp) throws Exception {
        install(temp, "missing");

        var result = make(temp);

        assertTrue(result.exit() != 0, result.output());
        assertFalse(Files.exists(temp.resolve("build/dist/erechnung.jar")));
    }

    @Test
    @DisplayName("build fails when more than one shadow JAR exists")
    void should_fail_when_two_shadow_jars_exist(@TempDir Path temp) throws Exception {
        install(temp, "two");

        var result = make(temp);

        assertTrue(result.exit() != 0, result.output());
        assertFalse(Files.exists(temp.resolve("build/dist/erechnung.jar")));
    }

    private static void install(Path temp, String mode) throws Exception {
        Files.copy(root().resolve("Makefile"), temp.resolve("Makefile"));
        copySkills(temp);
        var gradle = temp.resolve("gradlew");
        Files.writeString(
                gradle,
                """
                #!/bin/sh
                mode=$(cat "$GRADLE_MODE")
                mkdir -p build/libs
                case "$mode" in
                  missing)
                    printf '%s\\n' original > build/libs/erechnung-1.0.0-original.jar
                    ;;
                  two)
                    printf '%s\\n' one > build/libs/erechnung-1.0.0.jar
                    printf '%s\\n' two > build/libs/erechnung-1.0.0-extra.jar
                    ;;
                  *)
                    printf '%s\\n' shadow > build/libs/erechnung-1.0.0.jar
                    printf '%s\\n' original > build/libs/erechnung-1.0.0-original.jar
                    ;;
                esac
                exit 0
                """);
        gradle.toFile().setExecutable(true);
        Files.writeString(temp.resolve("mode"), mode);
    }

    private static Result make(Path temp) throws Exception {
        var builder =
                new ProcessBuilder(
                        "make",
                        "-C",
                        temp.toString(),
                        "--no-print-directory",
                        "GRADLE=./gradlew",
                        "build");
        builder.environment().put("GRADLE_MODE", temp.resolve("mode").toString());
        builder.redirectErrorStream(true);
        var process = builder.start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("make build timed out\n" + output);
        }
        return new Result(process.exitValue(), output);
    }

    private static void copySkills(Path temp) throws IOException {
        var source = root().resolve(".claude/skills");
        try (var paths = Files.walk(source)) {
            for (var path : paths.toList()) {
                var target =
                        temp.resolve(".claude/skills").resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(path, target);
                }
            }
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

    private record Result(int exit, String output) {}
}
