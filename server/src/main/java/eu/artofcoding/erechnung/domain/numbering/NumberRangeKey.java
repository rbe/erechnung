package eu.artofcoding.erechnung.domain.numbering;

/** The tenant {@code M} (1 to 9) and the number range {@code NN} (0 to 99) of an invoice number. */
public record NumberRangeKey(int tenant, int range) {

    public NumberRangeKey {
        check(tenant, range);
    }

    static void check(int tenant, int range) {
        if (tenant < 1 || tenant > 9) {
            throw new InvoiceNumberException("The tenant must be a digit from 1 to 9.");
        }
        if (range < 0 || range > 99) {
            throw new InvoiceNumberException("The number range must be from 0 to 99.");
        }
    }

    /** The prefix {@code MNN} of each number of this tenant and range. */
    @Override
    public String toString() {
        return tenant + (range < 10 ? "0" : "") + range;
    }
}
