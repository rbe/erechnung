package eu.artofcoding.erechnung.domain.zugferd;

// id: ADR-0003

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ANSCHRIFT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ANSPRECHPARTNER;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BIC;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BUNDESLAND;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.FIRMA;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.IBAN;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KLEINUNTERNEHMER;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LAND;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ORT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PLZ;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.STEUERNR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.USTID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TenantTest {

    @ParameterizedTest(name = "{0} is required")
    @ValueSource(strings = {FIRMA, ANSCHRIFT, PLZ, ORT, STEUERNR, IBAN, BIC})
    @DisplayName("a blank seller field is rejected")
    void should_reject_when_seller_field_is_blank(String field) {
        var data = row("DE");
        data.put(field, " ");

        var error = assertThrows(IllegalArgumentException.class, () -> Tenant.fromRow("9", data));

        assertTrue(error.getMessage().contains(field + " is empty"), error.getMessage());
    }

    @Test
    @DisplayName("reads the tenant country from LAND")
    void should_read_country_from_land_when_land_is_present() {
        var tenant = Tenant.fromRow("9", row("at"));

        assertEquals("AT", tenant.country());
        assertEquals("AT", ZugferdConverter.tenantAsTradeParty(tenant).getCountry());
    }

    @Test
    @DisplayName("uses DE when the tenant sheet has no LAND value")
    void should_default_country_to_de_when_land_is_absent() {
        var data = row("DE");
        data.remove(LAND);

        assertEquals("DE", Tenant.fromRow("9", data).country());
    }

    @Test
    @DisplayName("rejects a LAND value that is not an ISO country code")
    void should_reject_when_land_is_not_a_country_code() {
        var error =
                assertThrows(
                        IllegalArgumentException.class, () -> Tenant.fromRow("9", row("Germany")));

        assertTrue(error.getMessage().contains("LAND"));
    }

    @Test
    @DisplayName("maps ANSPRECHPARTNER onto the seller contact")
    void should_map_seller_contact_when_ansprechpartner_is_present() {
        var party = ZugferdConverter.tenantAsTradeParty(Tenant.fromRow("9", row("DE")));

        assertEquals("Max Mustermann", party.getContact().getName());
    }

    @Test
    @DisplayName("omits the seller contact when ANSPRECHPARTNER is blank")
    void should_omit_seller_contact_when_ansprechpartner_is_blank() {
        var data = row("DE");
        data.put(ANSPRECHPARTNER, " ");

        assertNull(ZugferdConverter.tenantAsTradeParty(Tenant.fromRow("9", data)).getContact());
    }

    private static Map<String, String> row(String land) {
        var row = new HashMap<String, String>();
        row.put(FIRMA, "Acme Inc.");
        row.put(ANSCHRIFT, "Beispiel-Allee 1");
        row.put(PLZ, "12345");
        row.put(ORT, "Berlin");
        row.put(LAND, land);
        row.put(BUNDESLAND, "BE");
        row.put(ANSPRECHPARTNER, "Max Mustermann");
        row.put(STEUERNR, "12/123/1234");
        row.put(USTID, "DE12345678");
        row.put(IBAN, "DE12345678912345678912");
        row.put(BIC, "HASPDEHHXXX");
        row.put(KLEINUNTERNEHMER, "J");
        return row;
    }
}
