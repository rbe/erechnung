package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.util.Set;

/**
 * {@code GET /buyers}, {@code POST /buyers/link}, {@code POST /buyers/unlink}, and {@code GET
 * /persons} of subsystem mode: the link of a buyer to a person of OrgMe
 * (docs/adr/ADR-2027-01-01-swc.md).
 */
final class BuyerRoutes {

  static final String LIST = "/buyers";

  static final String LINK = "/buyers/link";

  static final String UNLINK = "/buyers/unlink";

  static final String PERSONS = "/persons";

  /** Rule 19 of ADR-0001 of rbe/orgme-contract. */
  static final int MAX_PERSON_ID = 200;

  /** Rule 19 of ADR-0001 of rbe/orgme-contract. */
  static final int MAX_LINKED_PERSONS = 200;

  private static final Set<String> READS = Set.of(LIST, PERSONS);

  private static final Set<String> WRITES = Set.of(LINK, UNLINK);

  private final StoredInvoiceJson invoices;

  private final PersonLinkStore links;

  private final OpenApiValidator validator;

  BuyerRoutes(StoredInvoiceJson invoices, PersonLinkStore links, OpenApiValidator validator) {
    this.invoices = invoices;
    this.links = links;
    this.validator = validator;
  }

  static boolean matches(String path, String method) {
    return "GET".equals(method) && READS.contains(path)
        || "POST".equals(method) && WRITES.contains(path);
  }

  void handle(HttpExchange exchange, String path) throws IOException {
    switch (path) {
      case LIST -> reply(exchange, path, buyers());
      case PERSONS -> reply(exchange, path, persons(personId(exchange)));
      case LINK -> reply(exchange, path, link(body(exchange, path)));
      default -> reply(exchange, path, unlink(body(exchange, path)));
    }
  }

  private ObjectNode buyers() throws IOException {
    var linked = links.links();
    var body = Replies.MAPPER.createObjectNode();
    var rows = body.putArray("buyers");
    for (var buyer : invoices.buyers()) {
      rows.add(row(buyer, linked.get(buyer.key())));
    }
    return body;
  }

  private ObjectNode persons(String person) throws IOException {
    var linked = links.links();
    var body = Replies.MAPPER.createObjectNode();
    var rows = body.putArray("persons");
    invoices.buyers().stream()
        .filter(buyer -> person.equals(linked.get(buyer.key())))
        .limit(MAX_LINKED_PERSONS)
        .forEach(buyer ->
            rows.addObject()
                .put("title", buyer.name())
                .put("text", invoicesOf(buyer))
                .put("href", ""));
    return body;
  }

  private static String invoicesOf(StoredBuyer buyer) {
    var count = buyer.invoices() == 1 ? "1 Rechnung" : buyer.invoices() + " Rechnungen";
    return "Käufer, Mandant " + buyer.key().tenant() + ", " + count;
  }

  private ObjectNode link(JsonNode body) throws IOException {
    var person = checkedPerson(body.get("person").asText());
    var buyer = known(body);
    links.link(buyer.key(), person);
    return row(buyer, person);
  }

  private ObjectNode unlink(JsonNode body) throws IOException {
    var buyer = known(body);
    links.unlink(buyer.key());
    return row(buyer, null);
  }

  private StoredBuyer known(JsonNode body) throws IOException {
    if (!body.get("tenant").canConvertToInt()) {
      throw unknownBuyer();
    }
    var key = new BuyerKey(body.get("tenant").asInt(), body.get("buyer").asText().trim());
    return invoices.buyers().stream()
        .filter(buyer -> buyer.key().equals(key))
        .findFirst()
        .orElseThrow(BuyerRoutes::unknownBuyer);
  }

  private static RequestFailure unknownBuyer() {
    return new RequestFailure(404, "No stored invoice names this buyer.");
  }

  private static ObjectNode row(StoredBuyer buyer, String person) {
    var row =
        Replies.MAPPER
            .createObjectNode()
            .put("tenant", buyer.key().tenant())
            .put("buyer", buyer.key().id())
            .put("name", buyer.name())
            .put("invoices", buyer.invoices());
    return person == null ? row : row.put("person", person);
  }

  private static String personId(HttpExchange exchange) {
    return checkedPerson(QueryParameter.of(exchange, "id", ""));
  }

  private static String checkedPerson(String person) {
    if (person.isBlank() || person.codePointCount(0, person.length()) > MAX_PERSON_ID) {
      throw new RequestFailure(
          400, "The id of the person must have 1 to " + MAX_PERSON_ID + " characters.");
    }
    return person;
  }

  private JsonNode body(HttpExchange exchange, String path) throws IOException {
    var body = InvoiceHttpServer.readBody(exchange);
    var failures = validator.requestFailures(path, "post", body);
    if (!failures.isEmpty()) {
      throw new RequestFailure(400, String.join("; ", failures));
    }
    return body;
  }

  private void reply(HttpExchange exchange, String path, ObjectNode body) throws IOException {
    var method = exchange.getRequestMethod().toLowerCase();
    var failures = validator.responseFailures(path, method, 200, body);
    if (!failures.isEmpty()) {
      throw new IllegalStateException(
          "Response for " + path + " does not match the contract: " + failures);
    }
    Replies.json(exchange, 200, body);
  }
}
