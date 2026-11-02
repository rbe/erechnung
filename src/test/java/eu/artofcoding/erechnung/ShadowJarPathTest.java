package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShadowJarPathTest {

    @Test
    @DisplayName("shadow-jar-path prints the one unclassified JAR")
    void should_print_the_shadow_jar_when_one_jar_exists(@TempDir Path temp) throws Exception {
        var jar = temp.resolve("build/libs/erechnung-9.9.9.jar");
        Files.createDirectories(jar.getParent());
        Files.writeString(jar, "shadow");
        var result = run(temp);
        assertEquals(0, result.status(), result.output());
        assertEquals("build/libs/erechnung-9.9.9.jar", result.output().trim());
    }

    @Test
    @DisplayName("shadow-jar-path ignores the original classifier")
    void should_ignore_the_original_classifier_when_the_shadow_jar_exists(@TempDir Path temp) throws Exception {
        var libs = temp.resolve("build/libs");
        Files.createDirectories(libs);
        Files.writeString(libs.resolve("erechnung-9.9.9-original.jar"), "original");
        Files.writeString(libs.resolve("erechnung-9.9.9.jar"), "shadow");
        var result = run(temp);
        assertEquals(0, result.status(), result.output());
        assertEquals("build/libs/erechnung-9.9.9.jar", result.output().trim());
    }

    @Test
    @DisplayName("shadow-jar-path fails when the shadow JAR is missing")
    void should_fail_when_no_shadow_jar_exists(@TempDir Path temp) throws Exception {
        Files.createDirectories(temp.resolve("build/libs"));
        var result = run(temp);
        assertNotEquals(0, result.status());
        assertTrue(result.output().contains("No shadow JAR") || result.output().contains("found 0"));
    }

    private static Result run(Path root) throws Exception {
        var script = repo().resolve("scripts/shadow-jar-path.sh");
        var process = new ProcessBuilder("sh", script.toString(), root.toString())
                .redirectErrorStream(true)
                .start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("shadow-jar-path timed out\n" + output);
        }
        return new Result(process.exitValue(), output);
    }

    private static Path repo() {
        var dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException("repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }

    private record Result(int status, String output) {
    }
}
