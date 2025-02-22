package eu.artofcoding.erechnung.domain.zugferd;

import java.math.BigDecimal;

record LineItem(double anzahl, String name, String description, double einzelpreis, BigDecimal vat) {

    static LineItem of(double anzahl, String bezeichnung, String beschreibung, double einzelpreis, BigDecimal mwst) {
        return new LineItem(anzahl, bezeichnung, beschreibung, einzelpreis, mwst);
    }

}
