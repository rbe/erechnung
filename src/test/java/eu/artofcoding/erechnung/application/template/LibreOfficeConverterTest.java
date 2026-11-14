package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LibreOfficeConverterTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("reads the PDF a stand-in converter writes for --outdir")
    void should_write_pdf_when_converter_process_succeeds() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var target = tempDir.resolve("invoice.pdf");
        var args = tempDir.resolve("args.txt");
        var script = tempDir.resolve("soffice-stub.sh");
        var fixture = Path.of(getClass().getResource("/EmptyPDF.pdf").toURI());
        SampleOdt.write(odt);
        Files.writeString(script, """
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
                """.formatted(args, fixture));
        script.toFile().setExecutable(true);

        new LibreOfficeConverter(script.toString()).convert(odt, target);

        assertEquals("%PDF", new String(Files.readAllBytes(target), StandardCharsets.ISO_8859_1).substring(0, 4));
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

        var error = assertThrows(InvoiceException.class,
                () -> new LibreOfficeConverter(script.toString()).convert(odt, tempDir.resolve("out.pdf")));

        assertTrue(error.getMessage().contains("exit 1"), error.getMessage());
    }

    @Test
    @DisplayName("reports a converter path that is not executable")
    void should_reject_when_converter_executable_is_not_runnable() throws Exception {
        var odt = tempDir.resolve("invoice.odt");
        var command = tempDir.resolve("soffice-not-executable");
        SampleOdt.write(odt);
        Files.writeString(command, "#!/bin/sh\nexit 0\n");

        var error = assertThrows(InvoiceException.class,
                () -> new LibreOfficeConverter(command.toString()).convert(odt, tempDir.resolve("out.pdf")));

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

        var error = assertThrows(InvoiceException.class,
                () -> new LibreOfficeConverter(script.toString()).convert(odt, tempDir.resolve("out.pdf")));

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

    static boolean sofficeInstalled() {
        try {
            LibreOfficeConverter.resolveDefault();
            return true;
        } catch (InvoiceException e) {
            return false;
        }
    }

}
