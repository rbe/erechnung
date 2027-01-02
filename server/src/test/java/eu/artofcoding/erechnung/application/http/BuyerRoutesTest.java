package eu.artofcoding.erechnung.application.http;

// id: ADR-2027-01-01-swc

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import eu.artofcoding.erechnung.domain.numbering.NumberRangeKey;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuyerRoutesTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final String PERSON = "person-kim";

  @TempDir Path folder;

  private InvoiceNumberStore store;

  private InvoiceHttpServer server;

  @BeforeEach
  void start() throws Exception {
    var data = DataFolder.of(folder, null);
    store = new InvoiceNumberStore(data);
    server =
        InvoiceHttpServer.start(
            "127.0.0.1", 0, new InvoiceHttpServer.Options(data, null, TestTls.server()));
  }

  @AfterEach
  void stop() {
    server.close();
  }

  @Test
  @DisplayName("each buyer is listed once per tenant, by name, with the name of its last invoice")
  void should_list_each_buyer_once_when_invoices_name_it() throws Exception {
    invoice(1, "K-1", "Zeder GmbH");
    invoice(1, "K-1", "Öztürk GmbH");
    invoice(2, "K-1", "Pinie AG");
    invoice(1, "", "Ohne Nummer");
    Files.writeString(store.invoiceJson(invoice(1, "K-9", "Defekt")), "{");

    assertEquals(
        MAPPER.readTree(
            """
            {"buyers": [
              {"tenant": 1, "buyer": "K-1", "name": "Öztürk GmbH", "invoices": 2},
              {"tenant": 2, "buyer": "K-1", "name": "Pinie AG", "invoices": 1}]}
            """),
        json(get("/buyers")));
  }

  @Test
  @DisplayName("without an invoice there is no buyer and no linked person")
  void should_answer_empty_lists_when_there_is_no_invoice() throws Exception {
    assertEquals(0, json(get("/buyers")).get("buyers").size());
    assertEquals(0, json(get("/persons?id=" + PERSON)).get("persons").size());
  }

  @Test
  @DisplayName("a link holds for one tenant, is replaced by a new one, and survives a restart")
  void should_keep_the_link_when_a_buyer_is_linked() throws Exception {
    invoice(1, "K-1", "Kim Beispiel");
    invoice(2, "K-1", "Pinie AG");
    link(1, "K-1", "person-other");

    assertEquals(PERSON, json(link(1, "K-1", PERSON)).get("person").asText());
    stop();
    start();

    var buyers = json(get("/buyers")).get("buyers");
    assertEquals(PERSON, buyers.get(0).get("person").asText());
    assertFalse(buyers.get(1).has("person"));
    assertEquals(
        MAPPER.readTree(
            """
            {"persons": [
              {"key": "1:K-1", "title": "Kim Beispiel", "text": "Käufer, Mandant 1, 1 Rechnung",
               "href": ""}]}
            """),
        json(get("/persons?id=" + PERSON)));
    assertEquals(0, json(get("/persons?id=person-other")).get("persons").size());
  }

  @Test
  @DisplayName("the link is never in the invoice JSON, and no file route answers its file")
  void should_keep_the_link_out_of_the_invoice_when_a_buyer_is_linked() throws Exception {
    var number = invoice(1, "K-1", "Kim Beispiel");
    var before = Files.readString(store.invoiceJson(number));
    link(1, "K-1", PERSON);

    assertEquals(before, Files.readString(store.invoiceJson(number)));
    assertFalse(get("/files").body().contains(PersonLinkStore.FILE));
    assertTrue(get("/files/" + PersonLinkStore.FILE).statusCode() >= 400);
  }

  @Test
  @DisplayName("removing a link twice leaves the buyer without a link")
  void should_remove_the_link_when_a_buyer_is_unlinked() throws Exception {
    invoice(1, "K-1", "Kim Beispiel");
    link(1, "K-1", PERSON);
    var body = "{\"tenant\": 1, \"buyer\": \"K-1\"}";

    assertFalse(json(post("/buyers/unlink", body)).has("person"));
    assertFalse(json(post("/buyers/unlink", body)).has("person"));
    assertFalse(json(get("/buyers")).at("/buyers/0").has("person"));
  }

  @Test
  @DisplayName("a wrong id, a wrong body, and an unknown buyer are refused")
  void should_refuse_when_the_input_is_wrong() throws Exception {
    invoice(1, "K-1", "Kim Beispiel");

    assertEquals(200, link(1, "K-1", "x".repeat(200)).statusCode());
    assertEquals(400, link(1, "K-1", "x".repeat(201)).statusCode());
    assertEquals(400, link(1, "K-1", " ").statusCode());
    assertEquals(400, post("/buyers/link", "{\"tenant\": 1, \"buyer\": \"K-1\"}").statusCode());
    assertEquals(404, link(2, "K-1", PERSON).statusCode());
    assertEquals(404, link((1L << 32) + 1, "K-1", PERSON).statusCode());
    assertEquals(404, post("/buyers/unlink", "{\"tenant\": 1, \"buyer\": \"K-2\"}").statusCode());
    assertEquals(400, get("/persons").statusCode());
    assertEquals(400, get("/persons?id=").statusCode());
    assertEquals(400, get("/persons?id=" + "x".repeat(201)).statusCode());
  }

  @Test
  @DisplayName("the link goes with the last invoice of the buyer, not before")
  void should_remove_the_link_when_the_last_invoice_is_deleted() throws Exception {
    var first = invoice(1, "K-1", "Kim Beispiel");
    var second = invoice(1, "K-1", "Kim Beispiel");
    link(1, "K-1", PERSON);

    assertEquals(204, delete(second).statusCode());
    assertEquals(1, json(get("/persons?id=" + PERSON)).get("persons").size());
    assertEquals(204, delete(first).statusCode());
    invoice(1, "K-1", "Neue Kundin");

    assertFalse(json(get("/buyers")).at("/buyers/0").has("person"));
  }

  @Test
  @DisplayName("the link goes when a changed draft names another buyer, and stays for the same one")
  void should_remove_the_link_when_the_last_invoice_names_another_buyer() throws Exception {
    var number = invoice(1, "K-1", "Kim Beispiel");
    link(1, "K-1", PERSON);

    assertEquals(200, change(number, "K-1", "Kim Muster").statusCode());
    assertEquals("Kim Muster", json(get("/persons?id=" + PERSON)).at("/persons/0/title").asText());
    assertEquals(200, change(number, "K-10", "Kim Muster").statusCode());
    invoice(1, "K-1", "Neue Kundin");

    assertEquals(0, json(get("/persons?id=" + PERSON)).get("persons").size());
  }

  @Test
  @DisplayName("a file that is named like an invoice, but has no possible number, is an upload")
  void should_store_the_file_when_its_name_is_no_invoice_number() throws Exception {
    for (var name : new String[] {"1010000", "10100001", "1".repeat(30)}) {
      assertEquals(201, change(name, "K-1", "Kim Beispiel").statusCode());
    }
    assertEquals(201, change("10110000", "K-1", "Kim Beispiel").statusCode());
  }

  @Test
  @DisplayName("a damaged state of another number range keeps the invoice of a linked buyer")
  void should_keep_the_invoice_when_another_range_is_damaged() throws Exception {
    var number = invoice(1, "K-1", "Kim Beispiel");
    link(1, "K-1", PERSON);
    store.issue(new NumberRangeKey(2, 5));
    try (var states = Files.walk(folder)) {
      var state = states.filter(file -> file.endsWith("205.json")).findFirst().orElseThrow();
      Files.writeString(state, "{");
    }

    assertEquals(500, delete(number).statusCode());
    assertTrue(Files.exists(store.invoiceJson(number)));
  }

  @Test
  @DisplayName("the persons are ordered by title")
  void should_order_the_persons_when_two_buyers_are_linked() throws Exception {
    invoice(1, "K-1", "Zeder GmbH");
    invoice(1, "K-2", "Ahorn GmbH");
    link(1, "K-1", PERSON);
    link(1, "K-2", PERSON);

    var persons = json(get("/persons?id=" + PERSON)).get("persons");
    assertEquals("Ahorn GmbH", persons.get(0).get("title").asText());
    assertEquals("Zeder GmbH", persons.get(1).get("title").asText());
  }

  @Test
  @DisplayName("a damaged file of the links answers 500, stays as it is, and deletes no invoice")
  void should_change_nothing_when_the_file_is_damaged() throws Exception {
    var number = invoice(1, "K-1", "Kim Beispiel");
    var file = folder.resolve(PersonLinkStore.FILE);
    for (var damaged : new String[] {"{", "{}", "{\"links\": [{\"tenant\": 1}]}"}) {
      Files.writeString(file, damaged);

      assertEquals(500, get("/buyers").statusCode());
      assertEquals(500, link(1, "K-1", PERSON).statusCode());
      assertEquals(500, delete(number).statusCode());
      assertEquals(damaged, Files.readString(file));
    }
    assertTrue(Files.exists(store.invoiceJson(number)));
  }

  @Test
  @DisplayName("one person has at most 200 buyers in the answer")
  void should_limit_the_answer_when_a_person_has_many_buyers() throws Exception {
    var links = new PersonLinkStore(DataFolder.of(folder, null));
    for (var i = 0; i < 201; i++) {
      invoice(1, "K-" + i, "Kim Beispiel");
      links.link(new BuyerKey(1, "K-" + i), PERSON);
    }

    assertEquals(200, json(get("/persons?id=" + PERSON)).get("persons").size());
  }

  @Test
  @DisplayName("every link is listed by title, and one without a readable invoice is unused")
  void should_list_every_link_when_an_invoice_is_damaged() throws Exception {
    assertEquals(0, json(get("/person-links")).get("links").size());
    var damaged = invoice(1, "K-2", "Ahorn GmbH");
    invoice(2, "K-1", "Kim Beispiel");
    invoice(1, "K-3", "Ohne Link");
    link(1, "K-2", PERSON);
    link(2, "K-1", "person-other");
    Files.writeString(store.invoiceJson(damaged), "{");

    assertEquals(
        MAPPER.readTree(
            """
            {"links": [
              {"key": "1:K-2", "person": "person-kim", "title": "K-2",
               "text": "Käufer, Mandant 1, keine lesbare Rechnung", "href": "", "unused": true},
              {"key": "2:K-1", "person": "person-other", "title": "Kim Beispiel",
               "text": "Käufer, Mandant 2, 1 Rechnung", "href": ""}]}
            """),
        json(get("/person-links")));
  }

  @Test
  @DisplayName("a link moves to another person and goes, also without a readable invoice")
  void should_change_the_link_when_it_is_the_one_that_the_owner_saw() throws Exception {
    var number = invoice(1, "K:1", "Kim Beispiel");
    link(1, "K:1", PERSON);

    assertEquals(204, changeLink("1:K:1", PERSON, "person-other").statusCode());
    assertEquals(1, json(get("/persons?id=person-other")).get("persons").size());
    Files.writeString(store.invoiceJson(number), "{");
    assertEquals(204, changeLink("1:K:1", "person-other", null).statusCode());
    assertEquals(0, json(get("/person-links")).get("links").size());
  }

  @Test
  @DisplayName("a link that changed answers 409, and an unknown buyer answers 404")
  void should_change_nothing_when_the_link_is_another_one() throws Exception {
    invoice(1, "K-1", "Kim Beispiel");
    assertEquals(409, changeLink("1:K-1", PERSON, null).statusCode());
    link(1, "K-1", PERSON);

    assertEquals(409, changeLink("1:K-1", "person-other", null).statusCode());
    assertEquals(409, changeLink("1:K-1", "person-other", "person-third").statusCode());
    for (var unknown : new String[] {"2:K-1", "1:K-2", "K-1", "0:K-1", "1:"}) {
      assertEquals(404, changeLink(unknown, PERSON, null).statusCode());
    }
    assertEquals(1, json(get("/persons?id=" + PERSON)).get("persons").size());
  }

  @Test
  @DisplayName("a change of a link with a wrong body is refused")
  void should_refuse_the_change_when_the_body_is_wrong() throws Exception {
    invoice(1, "K-1", "Kim Beispiel");
    link(1, "K-1", PERSON);

    for (var to : new String[] {"", " ", "x".repeat(201)}) {
      assertEquals(400, changeLink("1:K-1", PERSON, to).statusCode());
      assertEquals(400, changeLink("1:K-1", to, null).statusCode());
    }
    assertEquals(400, changeLink("1:" + "x".repeat(999), PERSON, null).statusCode());
    assertEquals(400, post("/person-links", "{\"key\": \"1:K-1\"}").statusCode());
    var empty = "{\"key\": \"1:K-1\", \"person\": \"person-kim\", \"to\": null}";
    assertEquals(400, post("/person-links", empty).statusCode());
    assertEquals(1, json(get("/persons?id=" + PERSON)).get("persons").size());
  }

  @Test
  @DisplayName("without a data folder the routes answer 404")
  void should_answer_404_when_no_data_folder_is_set() throws Exception {
    server.close();
    server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());

    assertEquals(404, get("/buyers").statusCode());
    assertEquals(404, get("/persons?id=" + PERSON).statusCode());
    assertEquals(404, link(1, "K-1", PERSON).statusCode());
    assertEquals(404, post("/buyers/link", "{}").statusCode());
    assertEquals(404, get("/person-links").statusCode());
    assertEquals(404, post("/person-links", "{}").statusCode());
  }

  private InvoiceNumber invoice(int tenant, String buyer, String name) throws Exception {
    var number = store.issue(new NumberRangeKey(tenant, 1));
    var json = MAPPER.createObjectNode().put("invoiceNumber", number.toString());
    json.putObject("buyer").put("id", buyer).put("name", name);
    var file = store.invoiceJson(number);
    Files.createDirectories(file.getParent());
    Files.writeString(file, json.toString());
    return number;
  }

  private HttpResponse<String> link(long tenant, String buyer, String person) throws Exception {
    var body = MAPPER.createObjectNode().put("tenant", tenant).put("buyer", buyer);
    return post("/buyers/link", body.put("person", person).toString());
  }

  private HttpResponse<String> changeLink(String key, String person, String to) throws Exception {
    var body = MAPPER.createObjectNode().put("key", key).put("person", person);
    return post("/person-links", (to == null ? body : body.put("to", to)).toString());
  }

  private HttpResponse<String> change(Object number, String buyer, String name) throws Exception {
    var json = MAPPER.createObjectNode().put("invoiceNumber", number.toString());
    json.putObject("buyer").put("id", buyer).put("name", name);
    return send(
        HttpRequest.newBuilder(uri("/files/invoices/" + number + ".json"))
            .PUT(BodyPublishers.ofString(json.toString())));
  }

  private HttpResponse<String> delete(InvoiceNumber number) throws Exception {
    return send(HttpRequest.newBuilder(uri("/invoices/" + number)).DELETE());
  }

  private HttpResponse<String> post(String path, String body) throws Exception {
    return send(
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(body)));
  }

  private HttpResponse<String> get(String path) throws Exception {
    return send(HttpRequest.newBuilder(uri(path)));
  }

  private static JsonNode json(HttpResponse<String> response) throws Exception {
    assertEquals(200, response.statusCode(), response.body());
    return MAPPER.readTree(response.body());
  }

  private URI uri(String path) {
    return URI.create("https://127.0.0.1:" + server.port() + path);
  }

  private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
    try (var client = TestTls.client()) {
      return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
  }
}
