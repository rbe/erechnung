package eu.artofcoding.erechnung.application.template;

// id: ADR-2026-12-23-fj8

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PdfConvertersTest {

  @Test
  @DisplayName("LibreOffice of this machine converts when no Odisee is named")
  void should_choose_libreoffice_when_odisee_url_is_not_set() {
    assertInstanceOf(LibreOfficeConverter.class, PdfConverters.from(Map.of()));
    assertInstanceOf(LibreOfficeConverter.class, PdfConverters.from(Map.of("ODISEE_URL", " ")));
  }

  @Test
  @DisplayName("Odisee converts when its address and its folder are named")
  void should_choose_odisee_when_odisee_url_is_set() {
    assertInstanceOf(
        OdiseeConverter.class,
        PdfConverters.from(
            Map.of("ODISEE_URL", "https://127.0.0.1:8080/odisee", "ODISEE_DIR", "/odisee")));
  }

  @Test
  @DisplayName("an address without the folder of the token is refused")
  void should_reject_when_odisee_dir_is_missing() {
    var environment = Map.of("ODISEE_URL", "https://127.0.0.1:8080/odisee");

    assertThrows(InvoiceException.class, () -> PdfConverters.from(environment));
  }
}
