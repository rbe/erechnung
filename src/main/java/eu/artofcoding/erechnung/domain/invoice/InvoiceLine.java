package eu.artofcoding.erechnung.domain.invoice;

import eu.artofcoding.erechnung.domain.InvoiceException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One invoice line (Excel: Rechnungsposition). Amounts use cent rounding.
 */
public record InvoiceLine(BigDecimal quantity, String name, String description, BigDecimal unitPrice,
                          BigDecimal vatPercent) {

    public InvoiceLine {
        if (quantity == null || quantity.signum() <= 0) {
            throw new InvoiceException("Invoice field '" + TemplateFields.QUANTITY + "' must be greater than zero");
        }
        name = requireText(name, TemplateFields.NAME);
        description = description == null ? "" : description.trim();
        if (unitPrice == null || unitPrice.signum() < 0) {
            throw new InvoiceException("Invoice field '" + TemplateFields.UNIT_PRICE + "' must not be negative");
        }
        unitPrice = InvoiceTotals.money(unitPrice);
        if (vatPercent == null || vatPercent.signum() < 0 || vatPercent.compareTo(new BigDecimal("100")) > 0) {
            throw new InvoiceException("Invoice field '" + TemplateFields.VAT_PERCENT + "' must be between 0 and 100");
        }
    }

    /**
     * VAT rate used for totals and ZUGFeRD. Small-business sellers export zero.
     */
    public BigDecimal vatApplied(boolean smallBusiness) {
        if (smallBusiness) {
            return InvoiceTotals.money(BigDecimal.ZERO);
        }
        return vatPercent;
    }

    public BigDecimal netAmount() {
        return InvoiceTotals.money(quantity.multiply(unitPrice));
    }

    public BigDecimal taxAmount(boolean smallBusiness) {
        var rate = vatApplied(smallBusiness).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        return InvoiceTotals.money(netAmount().multiply(rate));
    }

    public BigDecimal grossAmount(boolean smallBusiness) {
        return InvoiceTotals.money(netAmount().add(taxAmount(smallBusiness)));
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new InvoiceException("Invoice field '" + field + "' is required");
        }
        return value.trim();
    }

}
