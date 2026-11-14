package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainCommandTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("help lists the Writer template command and the Excel command")
    void should_list_writer_command_when_help_requested() {
        var out = new StringWriter();
        var command = new CommandLine(new Main());
        command.setOut(new PrintWriter(out, true));

        var code = command.execute("--help");

        assertEquals(0, code);
        var help = out.toString();
        assertTrue(help.contains("--writer"));
        assertTrue(help.contains("--json"));
        assertTrue(help.contains("--odt"));
        assertTrue(help.contains("--output"));
        assertTrue(help.contains("--tenant"));
    }

    @Test
    @DisplayName("rejects the Writer command when --json is missing")
    void should_reject_when_writer_json_is_missing() {
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setErr(new PrintWriter(err, true));

        var code = command.execute("-w", "-d", "template.odt", "-u", "out.pdf");

        assertEquals(2, code);
    }

    @Test
    @DisplayName("still accepts the Excel create options on their own")
    void should_keep_excel_options_when_writer_flags_are_absent() {
        assertDoesNotThrow(() -> new CommandLine(new Main()).parseArgs("-p", "-t", "1", "-c", "1", "-i", "567"));
    }

    @Test
    @DisplayName("fails the Writer command when the template file is missing")
    void should_fail_when_template_file_is_missing() throws Exception {
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setErr(new PrintWriter(err, true));
        var output = tempDir.resolve("invoice.pdf");

        var code = command.execute("-w", "-j", InvoiceJsonTest.sample().toString(),
                "-d", tempDir.resolve("missing.odt").toString(), "-u", output.toString());

        assertEquals(1, code);
        assertFalse(Files.exists(output));
        assertTrue(err.toString().contains("Writer template not found") || err.toString().contains("InvoiceException"));
    }

    @Test
    @DisplayName("rejects an invocation that combines two operations")
    void should_reject_when_two_operations_are_combined() {
        var err = new java.io.ByteArrayOutputStream();
        var previous = System.err;
        System.setErr(new java.io.PrintStream(err, true));
        int code;
        try {
            code = new CommandLine(new Main()).execute(
                    "-w", "-j", "invoice.json", "-d", "template.odt", "-u", "out.pdf", "-k", "other.pdf");
        } finally {
            System.setErr(previous);
        }

        assertEquals(2, code);
        assertTrue(err.toString().contains("Choose one operation"));
    }

    @Test
    @DisplayName("help lists the local HTTP server")
    void should_list_the_http_server_when_help_is_requested() {
        var out = new StringWriter();
        var command = new CommandLine(new Main());
        command.setOut(new PrintWriter(out, true));

        var code = command.execute("--help");

        assertEquals(0, code);
        assertTrue(out.toString().contains("--serve"));
    }

    @Test
    @DisplayName("rejects serve combined with another operation")
    void should_reject_when_serve_is_combined_with_check() {
        var err = new java.io.ByteArrayOutputStream();
        var previous = System.err;
        System.setErr(new java.io.PrintStream(err, true));
        int code;
        try {
            code = new CommandLine(new Main()).execute("--serve", "-k", "invoice.pdf");
        } finally {
            System.setErr(previous);
        }

        assertEquals(2, code);
        assertTrue(err.toString().contains("Choose one operation"));
    }

}
