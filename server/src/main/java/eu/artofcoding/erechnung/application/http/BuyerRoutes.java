package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * {@code GET /buyers}, {@code POST /buyers/link}, {@code POST /buyers/unlink}, {@code GET
 * /persons}, and {@code /person-links} of subsystem mode: the link of a buyer to a person of OrgMe
 * (docs/adr/ADR-2027-01-01-swc.md).
 */
final class BuyerRoutes {

  static final String LIST = "/buyers";

  static final String LINK = "/buyers/link";

  static final String UNLINK = "/buyers/unlink";

  static final String PERSONS = "/persons";

  static final String PERSON_LINKS = "/person-links";

  /** Rule 19 of ADR-0001 of rbe/orgme-contract. */
  static final int MAX_PERSON_ID = 200;

  /** The longest key of a person in rule 21 of rbe/orgme-contract. */
  static final int MAX_KEY = 1000;

  /** Rule 19 of ADR-0001 of rbe/orgme-contract. */
  static final int MAX_LINKED_PERSONS = 200;

  private static final Set<String> READS = Set.of(LIST, PERSONS, PERSON_LINKS);

  private static final Set<String> WRITES = Set.of(LINK, UNLINK, PERSON_LINKS);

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
      case PERSON_LINKS -> personLinks(exchange, path);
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
        .forEach(buyer -> shown(rows.addObject(), buyer));
    return body;
  }

  private void personLinks(HttpExchange exchange, String path) throws IOException {
    if ("GET".equals(exchange.getRequestMethod())) {
      reply(exchange, path, allLinks());
      return;
    }
    changeLink(body(exchange, path));
    exchange.sendResponseHeaders(204, -1);
    exchange.close();
    Replies.logAnswer(exchange, 204);
  }

  /** Every link, also of a buyer that no readable invoice names. */
  private ObjectNode allLinks() throws IOException {
    var persons = links.links();
    var linked =
        new ArrayList<>(
            invoices.buyers().stream().filter(buyer -> persons.containsKey(buyer.key())).toList());
    var unused = new HashSet<>(persons.keySet());
    linked.forEach(buyer -> unused.remove(buyer.key()));
    unused.forEach(key -> linked.add(new StoredBuyer(key, key.id(), 0)));

    var body = Replies.MAPPER.createObjectNode();
    var rows = body.putArray("links");
    linked.stream()
        .sorted(StoredInvoiceJson.byName())
        .forEach(buyer -> {
          var row = shown(rows.addObject(), buyer).put("person", persons.get(buyer.key()));
          if (buyer.invoices() == 0) {
            row.put("unused", true);
          }
        });
    return body;
  }

  private void changeLink(JsonNode body) throws IOException {
    // The check of the body lets null pass, and asText() would make it the text "null".
    var person = checkedPerson(body.get("person").asText(""));
    var to = body.has("to") ? checkedPerson(body.get("to").asText("")) : null;
    var key =
        BuyerKey.of(checkedKey(body.get("key").asText(""))).orElseThrow(BuyerRoutes::unknownBuyer);
    if (links.replace(key, person, to)) {
      return;
    }
    if (!links.links().containsKey(key) && find(key).isEmpty()) {
      throw unknownBuyer();
    }
    throw new RequestFailure(
        409, "This buyer has no link to this person any more. Load the page again.");
  }

  private static ObjectNode shown(ObjectNode row, StoredBuyer buyer) {
    return row.put("key", buyer.key().text())
        .put("title", buyer.name())
        .put("text", invoicesOf(buyer))
        .put("href", "");
  }

  private static String invoicesOf(StoredBuyer buyer) {
    var count =
        switch (buyer.invoices()) {
          case 0 -> "keine lesbare Rechnung";
          case 1 -> "1 Rechnung";
          default -> buyer.invoices() + " Rechnungen";
        };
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
    return find(key).orElseThrow(BuyerRoutes::unknownBuyer);
  }

  private Optional<StoredBuyer> find(BuyerKey key) throws IOException {
    return invoices.buyers().stream().filter(buyer -> buyer.key().equals(key)).findFirst();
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

  private static String checkedKey(String key) {
    if (key.isEmpty() || key.codePointCount(0, key.length()) > MAX_KEY) {
      throw new RequestFailure(400, "The key must have 1 to " + MAX_KEY + " characters.");
    }
    return key;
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
