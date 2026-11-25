package eu.artofcoding.erechnung;

// id: ADR-0003

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BUNDESLAND;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.EINZELPREIS;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KUNDENR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.MWST;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PLZ;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.RECHNUNGSDATUM;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.USTID;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.CUSTOMERS;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.customerData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.invoiceData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.lineItemsData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.tenantData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import eu.artofcoding.erechnung.application.Main;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class MainTest {

    @Test
    @DisplayName("Lookups match the id column exactly and keep numbers without a trailing .0")
    void should_read_ids_dates_and_postcodes_from_the_workbook() {
        var kunde = customerData("1");
        assertEquals("1", kunde.get(KUNDENR));
        assertEquals("23456", kunde.get(PLZ));

        var mandant = tenantData("1");
        assertEquals("12345", mandant.get(PLZ));
        assertEquals("DE12345678", mandant.get(USTID));
        assertEquals("BE", mandant.get(BUNDESLAND));

        var rechnung = invoiceData("567");
        assertEquals("2025-02-09", rechnung.get(RECHNUNGSDATUM));

        var position = lineItemsData("567").getFirst();
        assertEquals(0, new BigDecimal("19").compareTo(new BigDecimal(position.get(MWST))));
        assertEquals(0, new BigDecimal("132").compareTo(new BigDecimal(position.get(EINZELPREIS))));

        assertEquals("142", numberRange(CUSTOMERS, "1"));
        assertEquals("152", numberRange(INVOICES, "1"));
    }

    @Test
    @DisplayName("A value from another column is not an invoice id")
    void should_reject_a_lookup_that_only_matches_another_column() {
        assertThrows(IllegalArgumentException.class, () -> invoiceData("1"));
        assertThrows(IllegalArgumentException.class, () -> customerData("Kunde GmbH"));
        assertThrows(IllegalArgumentException.class, () -> lineItemsData("19"));
    }

    @Test
    @DisplayName("The CLI fails when no operation is selected or when a check is invalid")
    void should_return_nonzero_when_the_command_cannot_succeed() {
        assertEquals(2, new CommandLine(new Main()).execute());
        assertEquals(
                1,
                new CommandLine(new Main())
                        .execute("-k", "server/src/test/resources/EmptyPDF.pdf"));
    }
}
