package eu.artofcoding.erechnung.application.http;

/**
 * A buyer as the stored invoices name it.
 *
 * @param name the name in the invoice with the highest number
 * @param invoices how many stored invoices name the buyer
 */
record StoredBuyer(BuyerKey key, String name, int invoices) {

  /** This buyer with one more invoice, which has a higher number and so the current name. */
  StoredBuyer withInvoice(String latestName) {
    return new StoredBuyer(key, latestName, invoices + 1);
  }
}
