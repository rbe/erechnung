package eu.artofcoding.erechnung.application.template;

import java.nio.file.Path;

/**
 * Converts a filled Writer document to a PDF. {@link PdfConverters} chooses LibreOffice or Odisee.
 * Tests supply a substitute so they need neither of them. {@code targetPdf} may already exist and
 * must be replaced.
 */
@FunctionalInterface
public interface OdtToPdfConverter {

  void convert(Path odt, Path targetPdf);
}
