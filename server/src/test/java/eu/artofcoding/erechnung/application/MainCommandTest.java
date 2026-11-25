package eu.artofcoding.erechnung.application;

// id: ADR-0001

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

class MainCommandTest {

    @TempDir Path tempDir;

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
        assertDoesNotThrow(() ->
                new CommandLine(new Main()).parseArgs("-p", "-t", "1", "-c", "1", "-i", "567"));
    }

    @Test
    @DisplayName("fails the Writer command when the template file is missing")
    void should_fail_when_template_file_is_missing() throws Exception {
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setErr(new PrintWriter(err, true));
        var output = tempDir.resolve("invoice.pdf");

        var code =
                command.execute(
                        "-w",
                        "-j",
                        InvoiceJsonTest.sample().toString(),
                        "-d",
                        tempDir.resolve("missing.odt").toString(),
                        "-u",
                        output.toString());

        assertEquals(1, code);
        assertFalse(Files.exists(output));
        assertTrue(
                err.toString().contains("Writer template not found")
                        || err.toString().contains("InvoiceException"));
    }

    @Test
    @DisplayName("rejects an invocation that combines two operations")
    void should_reject_when_two_operations_are_combined() {
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setErr(new PrintWriter(err, true));

        var code =
                command.execute(
                        "-w",
                        "-j",
                        "invoice.json",
                        "-d",
                        "template.odt",
                        "-u",
                        "out.pdf",
                        "-k",
                        "other.pdf");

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
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setErr(new PrintWriter(err, true));

        var code = command.execute("--serve", "-k", "invoice.pdf");

        assertEquals(2, code);
        assertTrue(err.toString().contains("Choose one operation"));
    }

    @Test
    @DisplayName("a bare run exits 2 and does not print help")
    void should_exit_2_without_help_when_no_operation_is_selected() {
        var out = new StringWriter();
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setOut(new PrintWriter(out, true));
        command.setErr(new PrintWriter(err, true));

        var code = command.execute();

        assertEquals(2, code);
        assertTrue(err.toString().contains("No operation selected"));
        assertFalse(out.toString().contains("Usage"));
        assertFalse(err.toString().contains("Usage"));
    }

    @Test
    @DisplayName("a missing template is reported without a stack trace")
    void should_print_the_message_without_a_stack_when_the_template_is_missing() throws Exception {
        var err = new StringWriter();
        var command = new CommandLine(new Main());
        command.setErr(new PrintWriter(err, true));

        var code =
                command.execute(
                        "-w",
                        "-j",
                        InvoiceJsonTest.sample().toString(),
                        "-d",
                        tempDir.resolve("missing.odt").toString(),
                        "-u",
                        tempDir.resolve("invoice.pdf").toString());

        assertEquals(1, code);
        assertTrue(err.toString().contains("Writer template not found"));
        assertFalse(err.toString().contains("\tat "));
    }
}
