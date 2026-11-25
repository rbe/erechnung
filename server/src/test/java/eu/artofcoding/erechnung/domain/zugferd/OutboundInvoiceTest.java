package eu.artofcoding.erechnung.domain.zugferd;

// id: ADR-0002

import static eu.artofcoding.erechnung.domain.support.PdfUtils.ensurePdfA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.xmlunit.assertj.XmlAssert;

class OutboundInvoiceTest {

    @TempDir Path tempDir;

    @Test
    @DisplayName("The sample workbook becomes an EN 16931 invoice for a small business")
    void should_embed_en16931_small_business_invoice() throws Exception {
        var source = Path.of("server/src/test/resources/invoice-pdfs/152567.pdf");
        var pdfA = ensurePdfA(source);
        var target = tempDir.resolve("152567.zugferd.pdf");
        try {
            new OutboundInvoice("1", "1", "567", pdfA, target).exportZugferdPdf();
            assertTrue(Files.exists(target));
            String xml;
            try (var input = Files.newInputStream(target)) {
                xml = new String(new ZUGFeRDImporter(input).getRawXML(), StandardCharsets.UTF_8);
            }
            var assertion = XmlAssert.assertThat(xml);
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='GuidelineSpecifiedDocumentContextParameter']/*[local-name()='ID'])")
                    .isEqualTo("urn:cen.eu:en16931:2017");
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='ExchangedDocument']/*[local-name()='ID'])")
                    .isEqualTo("152567");
            assertion
                    .valueByXPath(
                            "string((//*[local-name()='SellerTradeParty']//*[local-name()='PostcodeCode'])[1])")
                    .isEqualTo("12345");
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='SellerTradeParty']//*[local-name()='ID'][@schemeID='VA'])")
                    .isEqualTo("DE12345678");
            assertion
                    .valueByXPath(
                            "string((//*[local-name()='ApplicableTradeTax']/*[local-name()='CategoryCode'])[1])")
                    .isEqualTo("E");
            assertion
                    .valueByXPath(
                            "string((//*[local-name()='ApplicableTradeTax']/*[local-name()='RateApplicablePercent'])[1])")
                    .isEqualTo("0.00");
            assertion
                    .valueByXPath("string(//*[local-name()='ExemptionReason'])")
                    .isEqualTo("Gemäß § 19 UStG wird keine Umsatzsteuer berechnet.");
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='DueDateDateTime']//*[local-name()='DateTimeString'])")
                    .isEqualTo("20250219");
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='BuyerTradeParty']/*[local-name()='ID'])")
                    .isEqualTo("1421");
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='SellerTradeParty']//*[local-name()='PersonName'])")
                    .isEqualTo("Max Mustermann");
            assertion
                    .valueByXPath(
                            "string(//*[local-name()='SellerTradeParty']//*[local-name()='CountryID'])")
                    .isEqualTo("DE");

            var outcome = new InboundInvoice(target).checkZugferdInvoice();
            assertTrue(outcome.valid(), outcome.report());
        } finally {
            if (!pdfA.equals(source)) {
                Files.deleteIfExists(pdfA);
            }
        }
    }

    @Test
    @DisplayName("an invoice for a different customer is rejected")
    void should_reject_when_invoice_customer_does_not_match() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                new OutboundInvoice(
                                        "1",
                                        "2",
                                        "567",
                                        Path.of("missing.pdf"),
                                        Path.of("out.pdf")));

        assertTrue(error.getMessage().contains("belongs to customer 1, not 2"), error.getMessage());
    }

    @Test
    @DisplayName("a blank user name falls back to the application creator")
    void should_use_default_creator_when_user_name_is_blank() {
        var previous = System.getProperty("user.name");
        try {
            System.setProperty("user.name", " ");
            assertEquals("erechnung", OutboundInvoice.creatorName());
        } finally {
            if (previous == null) {
                System.clearProperty("user.name");
            } else {
                System.setProperty("user.name", previous);
            }
        }
    }
}
