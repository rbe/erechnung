package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import java.io.IOException;
import java.nio.file.Files;
import java.text.Collator;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** Reads the invoice JSON of the given numbers, and the buyers that it names. */
final class StoredInvoiceJson {

  private final InvoiceNumberStore store;

  StoredInvoiceJson(InvoiceNumberStore store) {
    this.store = store;
  }

  /** The invoice JSON, or {@code null} when the file is missing or damaged. */
  JsonNode of(InvoiceNumber number) throws IOException {
    var file = store.invoiceJson(number);
    if (!Files.isRegularFile(file)) {
      return null;
    }
    try {
      var json = Replies.MAPPER.readTree(file.toFile());
      return json.isObject() ? json : null;
    } catch (JsonProcessingException e) {
      return null;
    }
  }

  /** The buyer of {@code number}, or {@code null} without a readable customer number. */
  BuyerKey buyerOf(InvoiceNumber number) throws IOException {
    return key(number, of(number));
  }

  /** Each buyer of the stored invoices once, ordered by name. */
  List<StoredBuyer> buyers() throws IOException {
    var found = new HashMap<BuyerKey, StoredBuyer>();
    for (var range : store.ranges()) {
      for (var number : range.issued()) {
        var json = of(number);
        var key = key(number, json);
        if (key != null) {
          var first = new StoredBuyer(key, name(json, key), 1);
          found.merge(key, first, (buyer, next) -> buyer.withInvoice(next.name()));
        }
      }
    }
    return found.values().stream().sorted(byName()).toList();
  }

  private static Comparator<StoredBuyer> byName() {
    return Comparator.comparing(StoredBuyer::name, Collator.getInstance(Locale.GERMAN))
        .thenComparing(buyer -> buyer.key().tenant())
        .thenComparing(buyer -> buyer.key().id());
  }

  private static BuyerKey key(InvoiceNumber number, JsonNode json) {
    var id = json == null ? "" : json.path("buyer").path("id").asText().trim();
    return id.isEmpty() ? null : new BuyerKey(number.key().tenant(), id);
  }

  private static String name(JsonNode json, BuyerKey key) {
    var name = json.path("buyer").path("name").asText().trim();
    return name.isEmpty() ? key.id() : name;
  }
}
