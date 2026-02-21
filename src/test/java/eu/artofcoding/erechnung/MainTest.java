package eu.artofcoding.erechnung;

import eu.artofcoding.erechnung.domain.impl.Domain;
import org.junit.jupiter.api.Test;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MainTest {

    @Test
    void testDomain() {
        new Domain().createZugferdPdf("1", "1", "567");
    }

    @Test
    void testExcelLookup() {
        var kunde = customerData("Kunde GmbH");
        assertEquals("1", kunde.get("KUNDENR"));
        var rechnung = invoiceData("567");
        var rechnungspositionen = lineItemsData("567");
    }

}