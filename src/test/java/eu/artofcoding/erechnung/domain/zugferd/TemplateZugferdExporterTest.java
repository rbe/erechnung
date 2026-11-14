package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.domain.support.PdfUtils;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJsonTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.xmlunit.assertj.XmlAssert;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateZugferdExporterTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("writes EN 16931 XML for the invoice number, parties, and totals")
    void should_write_facturx_xml_when_invoice_is_complete() throws Exception {
        var xml = new String(TemplateZugferdExporter.xml(InvoiceJson.read(InvoiceJsonTest.sample())), StandardCharsets.UTF_8);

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
                .valueByXPath("string(//*[local-name()='SpecifiedTradeSettlementHeaderMonetarySummation']/*[local-name()='GrandTotalAmount'])")
                .isEqualTo("238.00");
        XmlAssert.assertThat(xml)
                .valueByXPath("string(//*[local-name()='ApplicableTradeTax']/*[local-name()='CategoryCode'])")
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

}
