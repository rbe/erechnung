package eu.artofcoding.erechnung.application.http;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One buyer of the stored invoices: the tenant of the invoice number and the customer number. Two
 * tenants can give the same customer number to two customers.
 */
record BuyerKey(int tenant, String id) {

  private static final Pattern TEXT = Pattern.compile("([1-9]):(.+)", Pattern.DOTALL);

  /** This key as one text, such as {@code 1:K-1}, for rule 21 of rbe/orgme-contract. */
  String text() {
    return tenant + ":" + id;
  }

  /** The key of a text of {@link #text()}, or nothing for another text. */
  static Optional<BuyerKey> of(String text) {
    var parts = TEXT.matcher(text);
    return parts.matches()
        ? Optional.of(new BuyerKey(Integer.parseInt(parts.group(1)), parts.group(2)))
        : Optional.empty();
  }
}
