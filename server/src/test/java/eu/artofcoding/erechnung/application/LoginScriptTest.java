package eu.artofcoding.erechnung.application;

// id: ADR-2026-12-23-fj8

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** scripts/login-service.sh, which make run calls, with a stand-in for podman. */
class LoginScriptTest {

  private static final Path SCRIPT = Path.of("scripts/login-service.sh").toAbsolutePath();

  private static final String PORT = "8449";

  /** Writes one line for each call that starts a container. */
  private static final String FAKE_PODMAN =
      """
      #!/bin/sh
      case "$1 $2" in
        "image exists") test -n "$IMAGE_ID" ;;
        "image inspect") echo "$IMAGE_ID" ;;
        "container inspect") test -n "$RUNNING" && echo "$RUNNING" ;;
        "run -d") echo start >> "$CALLS" ;;
        "run --rm") echo link >> "$CALLS"; echo the-link; exit "${LINK_STATUS:-0}" ;;
      esac
      """;

  @TempDir Path folder;

  private record Outcome(int status, String folder, String link, List<String> calls) {}

  @BeforeEach
  void writePodman() throws Exception {
    writePodman(FAKE_PODMAN);
  }

  @Test
  @DisplayName("the script starts the service and names the folder of E-Rechnung")
  void should_start_the_service_when_its_image_exists() throws Exception {
    var clientFolder = folder.resolve("state/clients/erechnung") + "\n";

    assertEquals(
        new Outcome(0, clientFolder, "the-link\n", List.of("start", "link")), run(PORT, Map.of()));
    assertEquals(
        "rwx------",
        PosixFilePermissions.toString(Files.getPosixFilePermissions(folder.resolve("state"))));
  }

  @Test
  @DisplayName("the script starts the service again only for a newer image")
  void should_keep_the_service_when_it_runs_the_newest_image() throws Exception {
    assertEquals(List.of("link"), run(PORT, Map.of("RUNNING", "running new")).calls());
    assertEquals(List.of("start", "link"), run(PORT, Map.of("RUNNING", "running old")).calls());
  }

  @Test
  @DisplayName("the script starts nothing without the image or on another port")
  void should_start_nothing_when_no_sign_in_is_possible() throws Exception {
    var nothing = new Outcome(0, "", "", List.of());

    assertEquals(nothing, run(PORT, Map.of("IMAGE_ID", "")));
    assertEquals(nothing, run("9449", Map.of()));
  }

  @Test
  @DisplayName("a failure of podman stops make run")
  void should_fail_when_podman_fails() throws Exception {
    var withoutLink = run(PORT, Map.of("LINK_STATUS", "1"));

    assertEquals(1, withoutLink.status());
    assertEquals("", withoutLink.folder());

    writePodman("#!/bin/sh\nexit 125\n");
    assertEquals(125, run(PORT, Map.of()).status());
  }

  private void writePodman(String text) throws Exception {
    var podman = folder.resolve("podman");
    Files.writeString(podman, text);
    Files.setPosixFilePermissions(podman, PosixFilePermissions.fromString("rwxr-xr-x"));
  }

  private Outcome run(String port, Map<String, String> settings) throws Exception {
    var calls = folder.resolve("calls");
    Files.writeString(calls, "");
    var link = folder.resolve("link");
    var command = new ProcessBuilder("sh", SCRIPT.toString(), "erechnung", port, PORT);
    var environment = command.environment();
    environment.put("PATH", folder + ":" + environment.get("PATH"));
    environment.put("CALLS", calls.toString());
    environment.put("LOGIN_IMAGE", "localhost/orgme-login:local");
    environment.put("LOGIN_STATE_DIR", folder.resolve("state").toString());
    environment.put("IMAGE_ID", "new");
    environment.put("RUNNING", "");
    environment.putAll(settings);
    var process = command.redirectError(link.toFile()).start();
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    return new Outcome(
        process.waitFor(), output, Files.readString(link), Files.readAllLines(calls));
  }
}
