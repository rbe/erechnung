package eu.artofcoding.erechnung;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static eu.artofcoding.erechnung.data.ExcelLookup.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MainTest {

    @Test
    void test() {
        var kunde = customerData("Kunde GmbH");
        assertEquals("1", kunde.get("KUNDENR"));
        var rechnung = invoiceData("567");
        var rechnungspositionen = lineItemsData("567");
    }

}