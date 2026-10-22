package eu.artofcoding.erechnung.application.template;

import java.nio.file.Path;

/**
 * Converts a filled Writer document to a PDF. The production implementation
 * shells out to LibreOffice. Tests supply a substitute so they do not need
 * {@code soffice}. {@code targetPdf} may already exist and must be replaced.
 */
@FunctionalInterface
public interface OdtToPdfConverter {

    void convert(Path odt, Path targetPdf);

}
