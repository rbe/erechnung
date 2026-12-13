package eu.artofcoding.erechnung.application;

// id: ADR-0011

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.application.http.DataFolder;
import eu.artofcoding.erechnung.application.http.InvoiceHttpServer;
import eu.artofcoding.erechnung.application.http.TestTls;
import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;

class EmbedZugferdXmlTest {

    @TempDir Path tempDir;

    private final TemplateInvoiceService service =
            new TemplateInvoiceService((odt, pdf) -> {
                throw new IllegalStateException("LibreOffice must not run");
            });

    @Test
    @DisplayName("adds the XML of the invoice JSON to a PDF/A-3 file without LibreOffice")
    void should_write_a_validated_zugferd_pdf_when_the_pdf_is_pdfa3() throws Exception {
        var pdf = pdfA3();
        var output = tempDir.resolve("out/invoice.pdf");

        service.embedValidatedZugferdXml(InvoiceJsonTest.sample(), pdf, output);

        try (var input = Files.newInputStream(output)) {
            var importer = new ZUGFeRDImporter(input);
            assertTrue(importer.canParse());
            assertTrue(new String(importer.getRawXML(), StandardCharsets.UTF_8).contains("RE-100"));
        }
    }

    @Test
    @DisplayName("refuses a PDF that is not PDF/A-3 and keeps an existing output file")
    void should_refuse_the_pdf_and_keep_the_output_when_the_pdf_is_not_pdfa3() throws Exception {
        var plain = emptyPdf();
        var output = tempDir.resolve("invoice.pdf");
        Files.writeString(output, "keep");

        var failure =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                service.embedValidatedZugferdXml(
                                        InvoiceJsonTest.sample(), plain, output));

        assertTrue(failure.getMessage().contains("PDF/A-3"));
        assertEquals("keep", Files.readString(output));
    }

    @Test
    @DisplayName("refuses a missing PDF")
    void should_refuse_the_request_when_the_pdf_is_missing() {
        assertThrows(
                InvoiceException.class,
                () ->
                        service.embedValidatedZugferdXml(
                                InvoiceJsonTest.sample(),
                                tempDir.resolve("missing.pdf"),
                                tempDir.resolve("invoice.pdf")));
    }

    @Test
    @DisplayName("POST /invoices/embed takes paths in the data folder and answers the output path")
    void should_answer_the_relative_output_when_embed_is_posted_in_subsystem_mode()
            throws Exception {
        var invoices = Files.createDirectories(tempDir.resolve("invoices"));
        Files.copy(InvoiceJsonTest.sample(), invoices.resolve("1010001.json"));
        pdfA3();
        var options =
                new InvoiceHttpServer.Options(DataFolder.of(tempDir, null), null, TestTls.server());
        try (var server = InvoiceHttpServer.start("127.0.0.1", 0, options)) {
            var request =
                    HttpRequest.newBuilder(
                                    URI.create(
                                            "https://127.0.0.1:"
                                                    + server.port()
                                                    + "/invoices/embed"))
                            .header("Content-Type", "application/json")
                            .POST(
                                    HttpRequest.BodyPublishers.ofString(
                                            "{\"json\": \"invoices/1010001.json\","
                                                    + " \"pdf\": \"odisee.pdf\","
                                                    + " \"output\": \"invoices/1010001.pdf\"}"))
                            .build();
            var response = TestTls.client().send(request, HttpResponse.BodyHandlers.ofString());

            assertEquals(200, response.statusCode(), response.body());
            assertEquals("{\"output\":\"invoices/1010001.pdf\"}", response.body());
            assertTrue(Files.isRegularFile(invoices.resolve("1010001.pdf")));
        }
    }

    private Path pdfA3() throws Exception {
        var target = tempDir.resolve("odisee.pdf");
        PdfUtils.convertToPdfA(emptyPdf(), target);
        return target;
    }

    private Path emptyPdf() throws Exception {
        return Path.of(getClass().getResource("/EmptyPDF.pdf").toURI());
    }
}
