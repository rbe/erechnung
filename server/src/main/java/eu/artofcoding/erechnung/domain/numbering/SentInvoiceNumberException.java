package eu.artofcoding.erechnung.domain.numbering;

import eu.artofcoding.erechnung.domain.InvoiceException;

/** The invoice was sent, so its number is final and cannot be deleted. */
public class SentInvoiceNumberException extends InvoiceException {

    private static final long serialVersionUID = 1L;

    public SentInvoiceNumberException(InvoiceNumber number) {
        super("The invoice " + number + " was sent. Its number is final.");
    }
}
