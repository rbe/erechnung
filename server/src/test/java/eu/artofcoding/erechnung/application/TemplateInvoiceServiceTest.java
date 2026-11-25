package eu.artofcoding.erechnung.application;

// id: ADR-0009

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.application.template.SampleOdt;
import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;

class TemplateInvoiceServiceTest {

    @TempDir Path tempDir;

    @Test
    @DisplayName("fills the template, embeds XML, and validates without LibreOffice")
    void should_write_validated_pdf_when_converter_returns_visual_pdf() throws Exception {
        var template = tempDir.resolve("template.odt");
        var output = tempDir.resolve("invoice.pdf");
        var fixture = Path.of(getClass().getResource("/EmptyPDF.pdf").toURI());
        SampleOdt.write(template);

        new TemplateInvoiceService(
                        (odt, pdf) -> {
                            try (var zip = new ZipFile(odt.toFile())) {
                                var content =
                                        new String(
                                                zip.getInputStream(zip.getEntry("content.xml"))
                                                        .readAllBytes(),
                                                StandardCharsets.UTF_8);
                                if (!content.contains("RE-100")) {
                                    throw new IllegalStateException("template was not filled");
                                }
                                Files.copy(
                                        fixture,
                                        pdf,
                                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            } catch (Exception e) {
                                throw new IllegalStateException(e);
                            }
                        })
                .createValidatedZugferdPdf(InvoiceJsonTest.sample(), template, output);

        assertTrue(Files.isRegularFile(output));
        try (var input = Files.newInputStream(output)) {
            var importer = new ZUGFeRDImporter(input);
            assertTrue(importer.canParse());
            assertTrue(new String(importer.getRawXML(), StandardCharsets.UTF_8).contains("RE-100"));
        }
    }

    @Test
    @DisplayName("leaves an existing output file untouched when the JSON is rejected")
    void should_keep_output_when_json_is_invalid() throws Exception {
        var template = tempDir.resolve("template.odt");
        var output = tempDir.resolve("invoice.pdf");
        var json = tempDir.resolve("bad.json");
        SampleOdt.write(template);
        Files.writeString(json, "{");
        Files.writeString(output, "keep");

        assertThrows(
                InvoiceException.class,
                () ->
                        new TemplateInvoiceService(
                                        (odt, pdf) -> {
                                            throw new IllegalStateException(
                                                    "converter should not run");
                                        })
                                .createValidatedZugferdPdf(json, template, output));

        assertEquals("keep", Files.readString(output));
    }
}
