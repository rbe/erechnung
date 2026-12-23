package eu.artofcoding.erechnung;

// id: ADR-0010
// id: ADR-2026-12-23-fj8

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContainerEntrypointTest {

  @TempDir Path bin;

  @TempDir Path data;

  @Test
  @DisplayName("in the OrgMe pod the default command of the image serves the API")
  void should_serve_when_the_default_command_runs_with_a_data_folder() throws Exception {
    assertEquals("--serve", lastArgument(data.toString(), "--help"));
  }

  @Test
  @DisplayName("without a data folder the default command stays --help")
  void should_keep_help_when_no_data_folder_is_set() throws Exception {
    assertEquals("--help", lastArgument("", "--help"));
  }

  @Test
  @DisplayName("an explicit command runs unchanged in the pod")
  void should_keep_an_explicit_command_when_a_data_folder_is_set() throws Exception {
    assertEquals("invoice.pdf", lastArgument(data.toString(), "-k", "invoice.pdf"));
  }

  @Test
  @DisplayName("make run sets PORT, and the default command then serves the API on that port")
  void should_serve_on_the_port_when_port_is_set() throws Exception {
    assertEquals("--serve --host 0.0.0.0 --port 8443", arguments(Map.of("PORT", "8443"), "--help"));
  }

  @Test
  @DisplayName("in the OrgMe pod PORT changes nothing")
  void should_keep_the_subsystem_command_when_port_is_set_too() throws Exception {
    assertEquals(
        "--serve",
        arguments(Map.of("PORT", "8443", "ORGME_SUBSYSTEM_DIR", data.toString()), "--help"));
  }

  @Test
  @DisplayName("an explicit command runs unchanged when PORT is set")
  void should_keep_an_explicit_command_when_port_is_set() throws Exception {
    assertEquals("-k invoice.pdf", arguments(Map.of("PORT", "8443"), "-k", "invoice.pdf"));
  }

  private String lastArgument(String dataFolder, String... args) throws Exception {
    var words = arguments(Map.of("ORGME_SUBSYSTEM_DIR", dataFolder), args).split(" ");
    return words[words.length - 1];
  }

  /** Runs the entry point with a stub {@code java} that prints the arguments of the program. */
  private String arguments(Map<String, String> environment, String... args) throws Exception {
    var java = bin.resolve("java");
    Files.writeString(
        java, "#!/bin/sh\nwhile [ \"$1\" != -jar ]; do shift; done\nshift 2\nprintf '%s' \"$*\"\n");
    Files.setPosixFilePermissions(java, PosixFilePermissions.fromString("rwx------"));
    var openssl = bin.resolve("openssl");
    Files.writeString(
        openssl,
        "#!/bin/sh\n[ \"$1\" = x509 ] && exit 1\n"
            + "while [ $# -gt 0 ]; do case \"$1\" in -keyout) key=\"$2\";;"
            + " -out) cert=\"$2\";; esac; shift; done\n"
            + "echo key > \"$key\"; echo cert > \"$cert\"\n");
    Files.setPosixFilePermissions(openssl, PosixFilePermissions.fromString("rwx------"));
    var command = new ArrayList<>(List.of("sh", script().toString()));
    command.addAll(List.of(args));
    var builder = new ProcessBuilder(command);
    builder.environment().put("PATH", bin + ":/usr/bin:/bin");
    builder.directory(data.toFile());
    builder.environment().keySet().removeAll(List.of("PORT", "ORGME_SUBSYSTEM_DIR"));
    builder.environment().putAll(environment);
    var process = builder.start();
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertTrue(process.waitFor() == 0, "entry point exits with 0");
    return output;
  }

  private static Path script() {
    var dir = Path.of("").toAbsolutePath();
    while (!Files.isDirectory(dir.resolve("scripts"))) {
      dir = dir.getParent();
    }
    return dir.resolve("scripts/container-entrypoint.sh");
  }
}
