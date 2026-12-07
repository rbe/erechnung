package eu.artofcoding.erechnung.domain.numbering;

import eu.artofcoding.erechnung.domain.InvoiceException;

/** The invoice number was not given, or it was deleted. */
public class UnknownInvoiceNumberException extends InvoiceException {

    private static final long serialVersionUID = 1L;

    public UnknownInvoiceNumberException(InvoiceNumber number) {
        super("The invoice number " + number + " was not given or was deleted.");
    }
}
