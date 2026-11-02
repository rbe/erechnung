package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunLoggedTest {

    @Test
    @DisplayName("run-logged returns the command status when the command fails")
    void should_return_the_command_status_when_the_command_fails(@TempDir Path temp) throws Exception {
        var log = temp.resolve("out.log");
        var process = command(log, "sh", "-c", "echo hello; exit 3");
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        assertEquals(3, process.exitValue(), output);
        assertTrue(Files.readString(log).contains("hello"));
    }

    @Test
    @DisplayName("run-logged writes stdout when the command succeeds")
    void should_write_stdout_when_the_command_succeeds(@TempDir Path temp) throws Exception {
        var log = temp.resolve("nested/out.log");
        var process = command(log, "sh", "-c", "echo ready");
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        assertEquals(0, process.exitValue(), output);
        assertEquals("ready", Files.readString(log).trim());
        assertTrue(output.contains("ready"));
    }

    private static Process command(Path log, String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("sh");
        command.add(root().resolve("scripts/run-logged.sh").toString());
        command.add(log.toString());
        command.addAll(java.util.List.of(args));
        return new ProcessBuilder(command).redirectErrorStream(true).start();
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
}
