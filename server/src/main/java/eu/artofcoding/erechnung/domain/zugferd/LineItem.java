package eu.artofcoding.erechnung.domain.zugferd;

import java.math.BigDecimal;

record LineItem(
        BigDecimal quantity,
        String name,
        String description,
        BigDecimal unitPrice,
        BigDecimal vatPercent,
        boolean exempt) {

    static LineItem of(
            BigDecimal quantity,
            String name,
            String description,
            BigDecimal unitPrice,
            BigDecimal vatPercent,
            boolean exempt) {
        return new LineItem(quantity, name, description, unitPrice, vatPercent, exempt);
    }
}
