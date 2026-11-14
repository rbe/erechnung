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

class SdlcLogTest {

    @Test
    @DisplayName("a failed target keeps its output and records the exit status")
    void should_record_the_exit_status_when_the_target_fails(@TempDir Path temp) throws Exception {
        install(temp, "printf '%s\\n' hello; exit 3");

        var result = make(temp, "setup");

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(Files.readString(temp.resolve("build/logs/setup.log")).contains("hello"));
        assertTrue(Files.readString(temp.resolve("build/summaries/setup.md")).contains("Status: failed"));
        assertTrue(Files.readString(temp.resolve("build/summaries/setup.md")).contains("Exit "));
    }

    @Test
    @DisplayName("a successful target writes its output to the log")
    void should_write_stdout_when_the_target_succeeds(@TempDir Path temp) throws Exception {
        install(temp, "printf '%s\\n' ready");

        var result = make(temp, "setup");

        assertEquals(0, result.exit(), result.output());
        assertEquals("ready", Files.readString(temp.resolve("build/logs/setup.log")).trim());
        assertTrue(result.output().contains("ready"));
    }

    private static void install(Path temp, String body) throws Exception {
        Files.copy(root().resolve("sdlc.mk"), temp.resolve("sdlc.mk"));
        Files.writeString(temp.resolve("Makefile"), """
                include sdlc.mk

                setup:
                \t@$(call SDLC_LOG,setup,_setup)

                _setup:
                \t@%s
                """.formatted(body));
    }

    private static Run make(Path temp, String target) throws Exception {
        var process = new ProcessBuilder("make", "-C", temp.toString(), "--no-print-directory", target)
                .redirectErrorStream(true)
                .start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("make timed out\n" + output);
        }
        return new Run(process.exitValue(), output);
    }

    private static Path root() {
        var dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException("repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }

    private record Run(int exit, String output) {
    }
}
