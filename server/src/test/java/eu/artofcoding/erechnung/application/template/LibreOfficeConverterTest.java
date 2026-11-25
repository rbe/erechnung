package eu.artofcoding.erechnung.application.template;

// id: ADR-0009

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

class LibreOfficeConverterTest {

    @TempDir Path tempDir;

    @Test
    @DisplayName("reads the PDF a stand-in converter writes for --outdir")
    void should_write_pdf_when_converter_process_succeeds() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var target = tempDir.resolve("invoice.pdf");
        var args = tempDir.resolve("args.txt");
        var script = tempDir.resolve("soffice-stub.sh");
        var fixture = Path.of(getClass().getResource("/EmptyPDF.pdf").toURI());
        SampleOdt.write(odt);
        Files.writeString(
                script,
                """
                #!/bin/sh
                printf '%%s\\n' "$@" > "%s"
                outdir=
                prev=
                last=
                for arg in "$@"; do
                  if [ "$prev" = "--outdir" ]; then
                    outdir=$arg
                  fi
                  prev=$arg
                  last=$arg
                done
                base=$(basename "$last" .odt)
                cp "%s" "$outdir/$base.pdf"
                exit 0
                """
                        .formatted(args, fixture));
        script.toFile().setExecutable(true);

        new LibreOfficeConverter(script.toString()).convert(odt, target);

        assertEquals(
                "%PDF",
                new String(Files.readAllBytes(target), StandardCharsets.ISO_8859_1)
                        .substring(0, 4));
        var recorded = Files.readString(args);
        assertTrue(recorded.contains("--headless"));
        assertTrue(recorded.contains(LibreOfficeConverter.PDF_A3_FILTER));
        assertTrue(recorded.contains("--outdir"));
    }

    @Test
    @DisplayName("reports a non-zero LibreOffice exit code")
    void should_reject_when_converter_exits_nonzero() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var script = tempDir.resolve("fail.sh");
        SampleOdt.write(odt);
        Files.writeString(script, "#!/bin/sh\nexit 1\n");
        script.toFile().setExecutable(true);

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                new LibreOfficeConverter(script.toString())
                                        .convert(odt, tempDir.resolve("out.pdf")));

        assertTrue(error.getMessage().contains("exit 1"), error.getMessage());
    }

    @Test
    @DisplayName("reports a converter path that is not executable")
    void should_reject_when_converter_executable_is_not_runnable() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var command = tempDir.resolve("soffice-not-executable");
        SampleOdt.write(odt);
        Files.writeString(command, "#!/bin/sh\nexit 0\n");

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                new LibreOfficeConverter(command.toString())
                                        .convert(odt, tempDir.resolve("out.pdf")));

        assertTrue(error.getMessage().contains("LibreOffice executable cannot be run: " + command));
    }

    @Test
    @DisplayName("reports a converter that exits without a PDF")
    void should_reject_when_converter_produces_no_pdf() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var script = tempDir.resolve("empty.sh");
        SampleOdt.write(odt);
        Files.writeString(script, "#!/bin/sh\nexit 0\n");
        script.toFile().setExecutable(true);

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                new LibreOfficeConverter(script.toString())
                                        .convert(odt, tempDir.resolve("out.pdf")));

        assertTrue(error.getMessage().contains("did not produce a PDF"));
    }

    @Test
    @EnabledIf("sofficeInstalled")
    @DisplayName("converts a template with the local soffice binary")
    void should_convert_template_when_soffice_is_installed() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var target = tempDir.resolve("invoice.pdf");
        SampleOdt.write(odt);

        new LibreOfficeConverter().convert(odt, target);

        assertEquals("%PDF", Files.readString(target, StandardCharsets.ISO_8859_1).substring(0, 4));
    }

    @Test
    @DisplayName("a directory is not accepted as the LibreOffice executable")
    void should_reject_when_converter_path_is_a_directory() throws Exception {
        var dir = tempDir.resolve("soffice-dir");
        var odt = tempDir.resolve("invoice.odt");
        Files.createDirectories(dir);
        SampleOdt.write(odt);
        assertTrue(Files.isExecutable(dir));

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                new LibreOfficeConverter(dir.toString())
                                        .convert(odt, tempDir.resolve("out.pdf")));

        assertTrue(error.getMessage().contains("cannot be run"), error.getMessage());
    }

    @Test
    @DisplayName("SOFFICE must be a regular executable file")
    void should_reject_when_soffice_env_is_a_directory() {
        var error =
                assertThrows(
                        InvoiceException.class,
                        () -> LibreOfficeConverter.resolveDefault("/usr/bin", "/usr/bin"));

        assertTrue(error.getMessage().contains("SOFFICE is not an executable"), error.getMessage());
    }

    @Test
    @DisplayName("an empty PATH segment does not select a file in the working directory")
    void should_skip_empty_path_segments_when_resolving_the_executable() throws Exception {
        var probeName = "erechnung-path-probe";
        var cwdProbe = Path.of(probeName);
        Files.writeString(cwdProbe, "#!/bin/sh\nexit 0\n");
        cwdProbe.toFile().setExecutable(true);
        try {
            var bin = tempDir.resolve("bin");
            Files.createDirectories(bin);
            var real = bin.resolve(probeName);
            Files.writeString(real, "#!/bin/sh\nexit 0\n");
            real.toFile().setExecutable(true);

            assertEquals(
                    real.toString(),
                    LibreOfficeConverter.firstOnPath(File.pathSeparator + bin, List.of(probeName)));
            assertNull(LibreOfficeConverter.firstOnPath(File.pathSeparator, List.of(probeName)));
        } finally {
            Files.deleteIfExists(cwdProbe);
        }
    }

    @Test
    @DisplayName("a timed-out conversion waits until the process has exited")
    void should_wait_for_the_process_when_conversion_times_out() throws Exception {
        var pidFile = tempDir.resolve("pid");
        var script = tempDir.resolve("sleep.sh");
        var odt = tempDir.resolve("invoice.odt");
        Files.writeString(
                script,
                """
                #!/bin/sh
                echo $$ > "%s"
                exec sleep 30
                """
                        .formatted(pidFile));
        script.toFile().setExecutable(true);
        SampleOdt.write(odt);

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                new LibreOfficeConverter(script.toString(), Duration.ofSeconds(1))
                                        .convert(odt, tempDir.resolve("out.pdf")));

        assertTrue(error.getMessage().contains("timed out"), error.getMessage());
        assertTrue(Files.isRegularFile(pidFile));
        var pid = Long.parseLong(Files.readString(pidFile).trim());
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    static boolean sofficeInstalled() {
        try {
            LibreOfficeConverter.resolveDefault();
            return true;
        } catch (InvoiceException e) {
            return false;
        }
    }
}
