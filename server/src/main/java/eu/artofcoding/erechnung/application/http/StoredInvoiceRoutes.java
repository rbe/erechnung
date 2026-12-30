package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.sun.net.httpserver.HttpExchange;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * {@code GET /invoices}, {@code GET /invoices/{number}}, and {@code GET /pdfs} of subsystem mode,
 * for the assistant of OrgMe (docs/adr/ADR-2026-12-30-7fx.md). They read the number state, the
 * invoice JSON of each number, and the names of the other PDF files, and change nothing.
 */
final class StoredInvoiceRoutes {

  static final String LIST = "/invoices";

  static final String INVOICE = "/invoices/{number}";

  static final String PDFS = "/pdfs";

  /** Data of the seller that no question about an invoice needs. The model does not get it. */
  private static final List<String> PRIVATE_SELLER_FIELDS =
      List.of("iban", "bic", "taxId", "vatId");

  /** OrgMe passes at most 20,000 characters of an answer to the model. */
  static final int MAX_PAGE_CHARS = 18_000;

  private static final Pattern INVOICE_PATH = Pattern.compile("/invoices/([0-9]+)");

  private static final Pattern OFFSET = Pattern.compile("[0-9]{1,6}");

  private final InvoiceNumberStore store;

  private final OpenApiValidator validator;

  /** A given number with its sent mark and its invoice JSON, which can be missing. */
  private record StoredInvoice(InvoiceNumber number, boolean sent, JsonNode json) {}

  private final DataFolder folder;

  StoredInvoiceRoutes(DataFolder folder, InvoiceNumberStore store, OpenApiValidator validator) {
    this.folder = folder;
    this.store = store;
    this.validator = validator;
  }

  static boolean matches(String path) {
    return LIST.equals(path) || PDFS.equals(path) || INVOICE_PATH.matcher(path).matches();
  }

  void handle(HttpExchange exchange, String path) throws IOException {
    var invoice = INVOICE_PATH.matcher(path);
    if (invoice.matches()) {
      reply(exchange, INVOICE, read(InvoiceNumber.parse(invoice.group(1))));
      return;
    }
    var query = exchange.getRequestURI().getRawQuery();
    if (PDFS.equals(path)) {
      reply(exchange, PDFS, page("pdfs", otherPdfs(), offset(query)));
    } else {
      var summaries = matching(parameter(query, "text", "")).stream().map(this::summary).toList();
      reply(exchange, LIST, page("invoices", summaries, offset(query)));
    }
  }

  /** The names of the PDF files that are not in the folder of the outgoing invoices. */
  private List<JsonNode> otherPdfs() throws IOException {
    return folder.files().stream()
        .map(folder::relative)
        .filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".pdf"))
        .filter(name -> !name.startsWith(InvoiceNumberStore.INVOICE_FOLDER + "/"))
        .<JsonNode>map(TextNode::valueOf)
        .toList();
  }

  private ObjectNode read(InvoiceNumber number) throws IOException {
    var range = store.range(number.key());
    var json = range.issued().contains(number) ? invoiceJson(number) : null;
    if (json == null) {
      throw new RequestFailure(404, "The invoice " + number + " does not exist.");
    }
    var body = Replies.MAPPER.createObjectNode();
    body.put("number", number.toString()).put("sent", range.isSent(number));
    if (hasCurrentPdf(number)) {
      body.put("pdf", InvoiceNumberStore.INVOICE_FOLDER + "/" + number + ".pdf");
    }
    if (json.path("seller") instanceof ObjectNode seller) {
      seller.remove(PRIVATE_SELLER_FIELDS);
    }
    body.set("invoice", json);
    return body;
  }

  /** False also for a PDF that is older than the invoice JSON: a change was not rendered. */
  private boolean hasCurrentPdf(InvoiceNumber number) throws IOException {
    var pdf = store.invoicePdf(number);
    return Files.isRegularFile(pdf)
        && Files.getLastModifiedTime(pdf)
                .compareTo(Files.getLastModifiedTime(store.invoiceJson(number)))
            >= 0;
  }

  /** The invoices that hold {@code text}, newest number first. */
  private List<StoredInvoice> matching(String text) throws IOException {
    var found = new ArrayList<StoredInvoice>();
    for (var range : store.ranges()) {
      for (var number : range.issued()) {
        var invoice = new StoredInvoice(number, range.isSent(number), invoiceJson(number));
        if (holds(invoice, text.toLowerCase(Locale.ROOT))) {
          found.add(invoice);
        }
      }
    }
    Collections.reverse(found);
    return found;
  }

  /** The invoice JSON, or {@code null} when the file is missing or damaged. */
  private JsonNode invoiceJson(InvoiceNumber number) throws IOException {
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

  private static boolean holds(StoredInvoice invoice, String text) {
    return invoice.number().toString().contains(text)
        || invoice.json() != null
            && (valueHolds(invoice.json().path("buyer"), text)
                || valueHolds(invoice.json().path("lines"), text));
  }

  private static boolean valueHolds(JsonNode node, String text) {
    if (node.isValueNode()) {
      return node.asText().toLowerCase(Locale.ROOT).contains(text);
    }
    for (var child : node) {
      if (valueHolds(child, text)) {
        return true;
      }
    }
    return false;
  }

  /** The entries from {@code offset} on that fit one answer, at least one. */
  private static ObjectNode page(String key, List<? extends JsonNode> entries, int offset) {
    var body = Replies.MAPPER.createObjectNode().put("total", entries.size());
    var page = Replies.MAPPER.createArrayNode();
    var size = 0;
    var next = offset;
    while (next < entries.size()) {
      var entry = entries.get(next);
      size += entry.toString().length() + 1;
      if (!page.isEmpty() && size > MAX_PAGE_CHARS) {
        body.put("next", next);
        break;
      }
      page.add(entry);
      next++;
    }
    body.set(key, page);
    return body;
  }

  private ObjectNode summary(StoredInvoice invoice) {
    var summary = Replies.MAPPER.createObjectNode();
    summary.put("number", invoice.number().toString()).put("sent", invoice.sent());
    if (invoice.json() == null) {
      return summary;
    }
    putText(summary, "buyer", invoice.json().path("buyer").path("name"));
    for (var field : List.of("issueDate", "dueDate", "currency")) {
      putText(summary, field, invoice.json().path(field));
    }
    var gross = invoice.json().path("totals").path("gross");
    if (gross.isNumber()) {
      summary.set("gross", gross);
    }
    return summary;
  }

  private static void putText(ObjectNode target, String field, JsonNode value) {
    if (value.isTextual()) {
      target.set(field, value);
    }
  }

  private static int offset(String query) {
    var text = parameter(query, "offset", "0");
    if (!OFFSET.matcher(text).matches()) {
      throw new RequestFailure(400, "offset must be a whole number from 0.");
    }
    return Integer.parseInt(text);
  }

  private static String parameter(String query, String name, String fallback) {
    if (query == null) {
      return fallback;
    }
    for (var pair : query.split("&")) {
      if (pair.startsWith(name + "=")) {
        return URLDecoder.decode(pair.substring(name.length() + 1), StandardCharsets.UTF_8);
      }
    }
    return fallback;
  }

  private void reply(HttpExchange exchange, String path, ObjectNode body) throws IOException {
    var failures = validator.responseFailures(path, "get", 200, body);
    if (!failures.isEmpty()) {
      throw new IllegalStateException(
          "Response for " + path + " does not match the contract: " + failures);
    }
    Replies.json(exchange, 200, body);
  }
}
