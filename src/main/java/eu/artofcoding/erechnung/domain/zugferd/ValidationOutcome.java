package eu.artofcoding.erechnung.domain.zugferd;

/**
 * Result of a ZUGFeRD check. {@code valid} is true only when both PDF/A-3 and the
 * EN 16931 schematron accept the file.
 */
public record ValidationOutcome(boolean valid, String report) {
}
