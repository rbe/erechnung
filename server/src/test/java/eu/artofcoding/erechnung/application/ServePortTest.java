package eu.artofcoding.erechnung.application;

// id: ADR-0007

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class ServePortTest {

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
}
