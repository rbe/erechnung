package eu.artofcoding.erechnung.domain.numbering;

import eu.artofcoding.erechnung.domain.InvoiceException;

/** A text or a value that is not a valid invoice number, tenant, or number range. */
public class InvoiceNumberException extends InvoiceException {

    private static final long serialVersionUID = 1L;

    public InvoiceNumberException(String message) {
        super(message);
    }
}
