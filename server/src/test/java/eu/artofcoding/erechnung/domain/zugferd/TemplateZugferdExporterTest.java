package eu.artofcoding.erechnung.domain.zugferd;

// id: ADR-0002
// id: ADR-0009

import static eu.artofcoding.erechnung.domain.data.Constants.SMALL_BUSINESS_EXEMPTION;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.xmlunit.assertj.XmlAssert;

class TemplateZugferdExporterTest {

    @TempDir Path tempDir;

    @Test
    @DisplayName("writes EN 16931 XML for the invoice number, parties, and totals")
    void should_write_facturx_xml_when_invoice_is_complete() throws Exception {
        var xml =
                new String(
                        TemplateZugferdExporter.xml(InvoiceJson.read(InvoiceJsonTest.sample())),
                        StandardCharsets.UTF_8);

        XmlAssert.assertThat(xml)
                .valueByXPath("string(//*[local-name()='ExchangedDocument']/*[local-name()='ID'])")
                .isEqualTo("RE-100");
        XmlAssert.assertThat(xml)
                .valueByXPath("string(//*[local-name()='SellerTradeParty']/*[local-name()='Name'])")
                .isEqualTo("Muster GmbH");
        XmlAssert.assertThat(xml)
                .valueByXPath("string(//*[local-name()='BuyerTradeParty']/*[local-name()='Name'])")
                .isEqualTo("Kunde GmbH");
        XmlAssert.assertThat(xml)
                .valueByXPath(
                        "string(//*[local-name()='SpecifiedTradeSettlementHeaderMonetarySummation']/*[local-name()='GrandTotalAmount'])")
                .isEqualTo("238.00");
        XmlAssert.assertThat(xml)
                .valueByXPath(
                        "string(//*[local-name()='ApplicableTradeTax']/*[local-name()='CategoryCode'])")
                .isEqualTo("S");
    }

    @Test
    @DisplayName("embeds the invoice XML into a PDF/A-3 file")
    void should_embed_xml_when_visual_pdf_is_pdfa() throws Exception {
        var source = PdfUtils.ensurePdfA(Path.of(getClass().getResource("/EmptyPDF.pdf").toURI()));
        var target = tempDir.resolve("embedded.pdf");

        TemplateZugferdExporter.export(InvoiceJson.read(InvoiceJsonTest.sample()), source, target);

        try (var input = Files.newInputStream(target)) {
            var importer = new ZUGFeRDImporter(input);
            assertTrue(importer.canParse());
            assertTrue(new String(importer.getRawXML(), StandardCharsets.UTF_8).contains("RE-100"));
        }
    }

    @Test
    @DisplayName("rejects a visual PDF that is not PDF/A")
    void should_reject_when_source_pdf_is_not_pdfa() throws Exception {
        var source = Path.of(getClass().getResource("/EmptyPDF.pdf").toURI());
        var target = tempDir.resolve("rejected.pdf");

        var error =
                assertThrows(
                        InvoiceException.class,
                        () ->
                                TemplateZugferdExporter.export(
                                        InvoiceJson.read(InvoiceJsonTest.sample()),
                                        source,
                                        target));

        assertTrue(error.getMessage().contains("Failed to embed"), error.getMessage());
    }

    @Test
    @DisplayName("omits the VAT id when a small business has only a tax id")
    void should_omit_vat_id_when_small_business_has_only_tax_id() throws Exception {
        var json =
                Files.readString(InvoiceJsonTest.sample())
                        .replace("\"smallBusiness\": false", "\"smallBusiness\": true")
                        .replace("\"vatId\": \"DE136695976\",", "")
                        .replace("\"tax\": 38.00", "\"tax\": 0.00")
                        .replace("\"gross\": 238.00", "\"gross\": 200.00");
        var description = InvoiceJson.read(json);
        var xmlBytes = TemplateZugferdExporter.xml(description);
        var xml = new String(xmlBytes, StandardCharsets.UTF_8);
        var xmlFile = tempDir.resolve("small-business.xml");
        Files.write(xmlFile, xmlBytes);
        ZugferdValidation.assertValid(xmlFile);

        assertTrue(xml.contains("12/345/67890"), xml);
        assertFalse(xml.contains("DE136695976"), xml);
        assertTrue(xml.contains(SMALL_BUSINESS_EXEMPTION), xml);
    }
}
