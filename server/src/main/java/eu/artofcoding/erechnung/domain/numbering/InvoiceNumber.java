package eu.artofcoding.erechnung.domain.numbering;

import java.util.regex.Pattern;

/**
 * An invoice number {@code MNNZZZZ}: tenant {@code M}, number range {@code NN}, and running number
 * {@code ZZZZ} with at least four digits (docs/adr/ADR-0011.md rule 1).
 */
public record InvoiceNumber(int tenant, int range, long running) {

    private static final Pattern FORM = Pattern.compile("[1-9][0-9]{2}[0-9]{4,18}");

    private static final int RUNNING_DIGITS = 4;

    public InvoiceNumber {
        NumberRangeKey.check(tenant, range);
        if (running < 1) {
            throw new InvoiceNumberException("The running number starts at 1.");
        }
    }

    /** Reads the text form. A text that is not the canonical form is refused. */
    public static InvoiceNumber parse(String text) {
        if (text == null || !FORM.matcher(text).matches()) {
            throw new InvoiceNumberException("The invoice number must have the form MNNZZZZ.");
        }
        var number =
                new InvoiceNumber(
                        text.charAt(0) - '0',
                        Integer.parseInt(text.substring(1, 3)),
                        Long.parseLong(text.substring(3)));
        if (!number.toString().equals(text)) {
            throw new InvoiceNumberException("The invoice number must have the form MNNZZZZ.");
        }
        return number;
    }

    public NumberRangeKey key() {
        return new NumberRangeKey(tenant, range);
    }

    @Override
    public String toString() {
        var digits = Long.toString(running);
        return key() + "0".repeat(Math.max(0, RUNNING_DIGITS - digits.length())) + digits;
    }
}
