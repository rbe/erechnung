package eu.artofcoding.erechnung;

// id: ADR-0004

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LoggingJarTest {

    @Test
    @DisplayName("the shadow JAR routes Log4j to SLF4J and leaves out log4j-core")
    void should_omit_log4j_core_when_shadow_jar_is_packed() throws Exception {
        var jar = shadowJar();
        assertTrue(Files.isRegularFile(jar), "shadow JAR is missing; run make build");
        try (var archive = new JarFile(jar.toFile())) {
            var names = archive.stream().map(entry -> entry.getName()).toList();
            assertTrue(
                    names.stream()
                            .noneMatch(name -> name.startsWith("org/apache/logging/log4j/core/")),
                    "log4j-core is still in the JAR");
            assertTrue(
                    names.stream().anyMatch(name -> name.endsWith("SLF4JProvider.class")),
                    "Log4j to SLF4J bridge is missing");
            assertTrue(
                    names.stream().anyMatch(name -> name.startsWith("org/slf4j/simple/")),
                    "slf4j-simple is missing");
        }
    }

    private static Path shadowJar() throws Exception {
        var libs = root().resolve("build/libs");
        try (Stream<Path> files = Files.list(libs)) {
            return files.filter(
                            path -> {
                                var name = path.getFileName().toString();
                                return name.startsWith("erechnung-")
                                        && name.endsWith(".jar")
                                        && !name.contains("-original");
                            })
                    .findFirst()
                    .orElseThrow();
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
