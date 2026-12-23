package eu.artofcoding.erechnung.application;

// id: ADR-0007
// id: ADR-2026-12-23-fj8

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.application.http.TestTls;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

class ServePortTest {

  @TempDir Path folder;

  @Test
  @DisplayName("--serve listens on 8449 by default, so host ports 8080 and 8443 stay free")
  void should_default_to_port_8449_when_serve_has_no_port() {
    var out = new StringWriter();
    var command = new CommandLine(new Main());
    command.setOut(new PrintWriter(out, true));

    var code = command.execute("--help");

    assertEquals(0, code);
    var help = out.toString();
    assertTrue(help.contains("HTTPS port (default 8449)"), help);
    assertFalse(help.contains("default 8080"), help);
    assertFalse(help.contains("default 8443"), help);
    assertTrue(help.contains("Bind address (default 127.0.0.1)"), help);
  }

  @Test
  @DisplayName("--serve stops with one message when the address of Odisee is not HTTPS")
  void should_report_the_address_when_odisee_url_is_not_https() throws Exception {
    TestTls.copyInto(folder.resolve("tls"));
    var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    var classPath = System.getProperty("java.class.path");
    var builder =
        new ProcessBuilder(java, "-cp", classPath, Main.class.getName(), "--serve", "--port", "0")
            .directory(folder.toFile())
            .redirectErrorStream(true);
    builder.environment().keySet().removeIf(name -> name.startsWith("ORGME_"));
    builder.environment().put("ODISEE_URL", "http://127.0.0.1:8080/odisee");
    builder.environment().put("ODISEE_DIR", folder.toString());

    var process = builder.start();
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

    assertEquals(1, process.waitFor(), output);
    assertTrue(output.contains("\nThe address of Odisee must start with https://"), output);
  }
}
