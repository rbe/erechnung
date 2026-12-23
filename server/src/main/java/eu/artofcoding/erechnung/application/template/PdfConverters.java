package eu.artofcoding.erechnung.application.template;

import java.nio.file.Path;
import java.util.Map;

/**
 * Chooses the program that converts a filled Writer document to PDF/A-3. Odisee converts when
 * {@code ODISEE_URL} is set, as {@code make run} does (docs/adr/ADR-2026-12-23-fj8.md). LibreOffice
 * of this machine converts otherwise (docs/adr/ADR-0009.md).
 */
public final class PdfConverters {

  /** The address of Odisee with its context path. */
  static final String ODISEE_URL = "ODISEE_URL";

  /** The folder with the files {@code token} and {@code cert.pem} of Odisee. */
  static final String ODISEE_DIR = "ODISEE_DIR";

  private PdfConverters() {
    throw new AssertionError();
  }

  /** The converter that {@code environment} names. */
  public static OdtToPdfConverter from(Map<String, String> environment) {
    var url = environment.get(ODISEE_URL);
    if (url == null || url.isBlank()) {
      return new LibreOfficeConverter();
    }
    var folder = environment.get(ODISEE_DIR);
    return new OdiseeConverter(
        url.strip(), folder == null || folder.isBlank() ? null : Path.of(folder.strip()));
  }
}
