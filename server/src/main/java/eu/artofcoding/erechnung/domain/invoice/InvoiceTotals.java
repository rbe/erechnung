package eu.artofcoding.erechnung.domain.invoice;

import eu.artofcoding.erechnung.domain.InvoiceException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Header totals. Tax is rounded per VAT rate on the summed net, then added up.
 */
public record InvoiceTotals(BigDecimal net, BigDecimal tax, BigDecimal gross) {

    public InvoiceTotals {
        net = money(net);
        tax = money(tax);
        gross = money(gross);
        if (net.signum() < 0 || tax.signum() < 0 || gross.signum() < 0) {
            throw new InvoiceException("Invoice totals must not be negative");
        }
    }

    /**
     * Totals that the ZUGFeRD document will carry for these lines.
     */
    public static InvoiceTotals calculate(Seller seller, List<InvoiceLine> lines) {
        var netByRate = new LinkedHashMap<BigDecimal, BigDecimal>();
        var net = money(BigDecimal.ZERO);
        for (var line : lines) {
            var lineNet = line.netAmount();
            net = net.add(lineNet);
            var rateKey = line.vatApplied(seller.smallBusiness()).setScale(4, RoundingMode.HALF_UP);
            netByRate.merge(rateKey, lineNet, BigDecimal::add);
        }
        var tax = money(BigDecimal.ZERO);
        for (var entry : netByRate.entrySet()) {
            var rate = entry.getKey().divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
            tax = tax.add(money(entry.getValue().multiply(rate)));
        }
        return new InvoiceTotals(net, tax, net.add(tax));
    }

    public boolean matches(InvoiceTotals other) {
        return net.compareTo(other.net) == 0
                && tax.compareTo(other.tax) == 0
                && gross.compareTo(other.gross) == 0;
    }

    static BigDecimal money(BigDecimal value) {
        if (value == null) {
            throw new InvoiceException("Invoice totals must include net, tax, and gross");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

}
