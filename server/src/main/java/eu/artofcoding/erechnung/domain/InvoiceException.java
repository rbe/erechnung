package eu.artofcoding.erechnung.domain;

/**
 * Recoverable failure while reading invoice data or building a ZUGFeRD document.
 */
public class InvoiceException extends RuntimeException {

    public InvoiceException(String message) {
        super(message);
    }

    public InvoiceException(String message, Throwable cause) {
        super(message, cause);
    }

}
