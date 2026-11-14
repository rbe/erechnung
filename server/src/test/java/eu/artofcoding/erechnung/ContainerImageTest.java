package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerImageTest {

    @Test
    @DisplayName("The image runs the shadow JAR on a Temurin JRE")
    void should_run_the_shadow_jar_on_temurin_when_containerfile_is_read() throws IOException {
        var text = Files.readString(root().resolve("Containerfile"));
        assertTrue(text.contains("FROM docker.io/library/eclipse-temurin:25-jre"));
        assertTrue(text.contains("COPY erechnung.jar /opt/erechnung/erechnung.jar"));
        assertTrue(text.contains("ENTRYPOINT [\"/opt/erechnung/entrypoint.sh\"]"));
        assertTrue(text.contains("CMD [\"--help\"]"));
        assertFalse(text.contains("native-image"));
        assertFalse(text.contains("gradle"));
    }

    @Test
    @DisplayName("The image installs fonts for PDF text")
    void should_install_fonts_when_containerfile_is_read() throws IOException {
        var text = Files.readString(root().resolve("Containerfile"));
        assertTrue(text.contains("fontconfig"));
        assertTrue(text.contains("fonts-dejavu-core"));
    }

    @Test
    @DisplayName("The entrypoint uses a native binary when one is present")
    void should_prefer_a_native_binary_when_entrypoint_is_read() throws IOException {
        var text = Files.readString(root().resolve("scripts/container-entrypoint.sh"));
        assertTrue(text.contains("/opt/erechnung/erechnung"));
        assertTrue(text.contains("java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -jar /opt/erechnung/erechnung.jar"));
        assertTrue(text.indexOf("/opt/erechnung/erechnung") < text.indexOf("java -XX:+UseSerialGC"));
    }

    @Test
    @DisplayName("containerignore keeps instruction files out of the image")
    void should_exclude_instruction_files_when_containerignore_is_read() throws IOException {
        var text = Files.readString(root().resolve(".containerignore"));
        assertTrue(text.contains(".claude"));
        assertTrue(text.contains("AGENTS.md"));
        assertTrue(text.contains("docs"));
    }

    @Test
    @DisplayName("The repository has one Containerfile")
    void should_keep_a_single_containerfile_when_the_repository_root_is_listed() {
        assertTrue(Files.isRegularFile(root().resolve("Containerfile")));
        assertFalse(Files.exists(root().resolve("Dockerfile")));
        assertFalse(Files.exists(root().resolve("Containerfile.dev")));
    }

    @Test
    @DisplayName("publish-container builds with Podman from the existing JAR")
    void should_build_with_podman_from_the_existing_jar_when_publish_script_is_read() throws IOException {
        var script = Files.readString(root().resolve("scripts/publish-container.sh"));
        assertTrue(script.contains("podman"));
        assertTrue(script.contains("Containerfile"));
        assertTrue(script.contains("scripts/shadow-jar-path.sh"));
        assertTrue(script.contains("--push"));
        assertFalse(script.contains("gradlew"));
        assertFalse(script.contains("assemble"));
        assertFalse(script.contains("npm"));
        assertFalse(script.contains("docker"));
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
