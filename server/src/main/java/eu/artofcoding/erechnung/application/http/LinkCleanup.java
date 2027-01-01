package eu.artofcoding.erechnung.application.http;

import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import java.io.IOException;

/**
 * Removes the link of a buyer when a change takes the buyer out of its last invoice. The customer
 * number can then go to another customer, who must not get the link (docs/adr/ADR-2027-01-01-swc.md
 * rule 7).
 */
final class LinkCleanup {

  /** A change of a stored invoice. */
  @FunctionalInterface
  interface Change {
    void run() throws IOException;
  }

  private final StoredInvoiceJson invoices;

  private final PersonLinkStore links;

  LinkCleanup(StoredInvoiceJson invoices, PersonLinkStore links) {
    this.invoices = invoices;
    this.links = links;
  }

  /** Runs {@code change}, which writes or deletes the invoice JSON of {@code number}. */
  void after(InvoiceNumber number, Change change) throws IOException {
    var buyer = invoices.buyerOf(number);
    if (buyer == null || !links.links().containsKey(buyer)) {
      change.run();
      return;
    }
    // A damaged file fails here, before the change, and not between the change and the cleanup.
    invoices.buyers();
    change.run();
    if (invoices.buyers().stream().noneMatch(stored -> stored.key().equals(buyer))) {
      links.unlink(buyer);
    }
  }
}
