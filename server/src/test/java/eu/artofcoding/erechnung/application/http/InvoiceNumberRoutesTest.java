package eu.artofcoding.erechnung.application.http;

// id: ADR-0011

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InvoiceNumberRoutesTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final String RANGE_ONE = "{\"tenant\": 1, \"range\": 1}";

  @TempDir Path folder;

  private InvoiceHttpServer server;

  @AfterEach
  void stop() {
    if (server != null) {
      server.close();
    }
  }

  @Test
  @DisplayName("each call gives the next number of the tenant and the range, with 201")
  void should_give_consecutive_numbers_when_numbers_are_requested() throws Exception {
    startInSubsystemMode();
    var first = send(post("/invoice-numbers", RANGE_ONE));
    var second = send(post("/invoice-numbers", RANGE_ONE));
    var other = send(post("/invoice-numbers", "{\"tenant\": 2, \"range\": 30}"));

    assertEquals(201, first.statusCode());
    assertEquals("1010001", json(first).get("number").asText());
    assertEquals("1010002", json(second).get("number").asText());
    assertEquals("2300001", json(other).get("number").asText());
    assertEquals(
        List.of(),
        OpenApiValidator.load().responseFailures("/invoice-numbers", "post", 201, json(first)));
  }

  @Test
  @DisplayName("parallel calls never get the same number")
  void should_give_distinct_numbers_when_calls_run_in_parallel() throws Exception {
    startInSubsystemMode();
    var calls = new ArrayList<Callable<String>>();
    for (var i = 0; i < 20; i++) {
      calls.add(() -> json(send(post("/invoice-numbers", RANGE_ONE))).get("number").asText());
    }
    var numbers = new HashSet<String>();
    try (var pool = Executors.newFixedThreadPool(8)) {
      for (var future : pool.invokeAll(calls)) {
        numbers.add(future.get());
      }
    }

    assertEquals(20, numbers.size());
    assertTrue(numbers.contains("1010020"));
  }

  @Test
  @DisplayName("a tenant outside 1 to 9 or a body with an unknown field answers 400")
  void should_answer_400_when_the_tenant_or_the_body_is_wrong() throws Exception {
    startInSubsystemMode();
    var tenant = send(post("/invoice-numbers", "{\"tenant\": 0, \"range\": 1}"));
    var range = send(post("/invoice-numbers", "{\"tenant\": 1, \"range\": 100}"));
    var extra = send(post("/invoice-numbers", "{\"tenant\": 1, \"range\": 1, \"x\": 1}"));

    assertEquals(400, tenant.statusCode());
    assertEquals("The tenant must be a digit from 1 to 9.", json(tenant).get("error").asText());
    assertEquals(400, range.statusCode());
    assertEquals(400, extra.statusCode());
  }

  @Test
  @DisplayName("a sent mark answers 200 twice, and a delete of the sent number answers 409")
  void should_keep_a_sent_number_when_it_is_deleted() throws Exception {
    startInSubsystemMode();
    send(post("/invoice-numbers", RANGE_ONE));
    var first = send(post("/invoices/1010001/sent", null));
    var again = send(post("/invoices/1010001/sent", null));
    var delete = send(delete("/invoices/1010001"));
    var next = send(post("/invoice-numbers", RANGE_ONE));

    assertEquals(200, first.statusCode());
    assertTrue(json(first).get("sent").asBoolean());
    assertEquals(json(first), json(again));
    assertEquals(409, delete.statusCode());
    assertFalse(json(delete).get("error").asText().isBlank());
    assertEquals("1010002", json(next).get("number").asText());
  }

  @Test
  @DisplayName("deleting the last number removes its invoice JSON and gives the number again")
  void should_give_the_number_again_when_the_last_invoice_is_deleted() throws Exception {
    startInSubsystemMode();
    send(post("/invoice-numbers", RANGE_ONE));
    send(post("/invoice-numbers", RANGE_ONE));
    var invoice = folder.resolve("invoices/1010002.json");
    Files.createDirectories(invoice.getParent());
    Files.writeString(invoice, "{}");

    var deleted = send(delete("/invoices/1010002"));
    var next = send(post("/invoice-numbers", RANGE_ONE));

    assertEquals(204, deleted.statusCode());
    assertFalse(Files.exists(invoice));
    assertEquals("1010002", json(next).get("number").asText());
  }

  @Test
  @DisplayName("a deleted number before the last stays a gap and is unknown afterwards")
  void should_keep_a_gap_when_a_number_before_the_last_is_deleted() throws Exception {
    startInSubsystemMode();
    send(post("/invoice-numbers", RANGE_ONE));
    send(post("/invoice-numbers", RANGE_ONE));

    var deleted = send(delete("/invoices/1010001"));
    var again = send(delete("/invoices/1010001"));
    var sent = send(post("/invoices/1010001/sent", null));
    var next = send(post("/invoice-numbers", RANGE_ONE));

    assertEquals(204, deleted.statusCode());
    assertEquals(404, again.statusCode());
    assertEquals(404, sent.statusCode());
    assertEquals("1010003", json(next).get("number").asText());
  }

  @Test
  @DisplayName("the list holds each given number that was not deleted, with its sent mark")
  void should_list_given_numbers_with_sent_marks_when_numbers_are_listed() throws Exception {
    startInSubsystemMode();
    var empty = send(get("/invoice-numbers"));
    send(post("/invoice-numbers", "{\"tenant\": 2, \"range\": 30}"));
    send(post("/invoice-numbers", RANGE_ONE));
    send(post("/invoice-numbers", RANGE_ONE));
    send(post("/invoice-numbers", RANGE_ONE));
    send(post("/invoices/1010003/sent", null));
    send(delete("/invoices/1010002"));

    var listed = send(get("/invoice-numbers"));

    assertEquals(200, empty.statusCode());
    assertEquals(0, json(empty).get("numbers").size());
    assertEquals(200, listed.statusCode());
    assertEquals(
        MAPPER.readTree(
            "{\"numbers\": ["
                + "{\"number\": \"1010001\", \"sent\": false},"
                + "{\"number\": \"1010003\", \"sent\": true},"
                + "{\"number\": \"2300001\", \"sent\": false}]}"),
        json(listed));
    assertEquals(
        List.of(),
        OpenApiValidator.load().responseFailures("/invoice-numbers", "get", 200, json(listed)));
  }

  @Test
  @DisplayName("a number that was not given answers 404, a text that is no number answers 400")
  void should_answer_404_or_400_when_the_number_is_unknown_or_malformed() throws Exception {
    startInSubsystemMode();

    assertEquals(404, send(post("/invoices/1010001/sent", null)).statusCode());
    assertEquals(404, send(delete("/invoices/1010001")).statusCode());
    assertEquals(400, send(delete("/invoices/0010001")).statusCode());
    assertEquals(400, send(delete("/invoices/10100001")).statusCode());
  }

  @Test
  @DisplayName("the state folder is out of reach of the file routes")
  void should_hide_the_state_when_the_file_routes_are_called() throws Exception {
    startInSubsystemMode();
    send(post("/invoice-numbers", RANGE_ONE));

    var list = json(send(get("/files")));
    var read = send(get("/files/.invoice-numbers/101.json"));

    assertTrue(Files.isRegularFile(folder.resolve(".invoice-numbers/101.json")));
    assertEquals(0, list.get("files").size());
    assertEquals(400, read.statusCode());
  }

  @Test
  @DisplayName("without a data folder the number routes answer 404")
  void should_answer_404_when_no_data_folder_is_set() throws Exception {
    server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());

    assertEquals(404, send(post("/invoice-numbers", RANGE_ONE)).statusCode());
    assertEquals(404, send(get("/invoice-numbers")).statusCode());
    assertEquals(404, send(delete("/invoices/1010001")).statusCode());
  }

  @ParameterizedTest(name = "state [{0}]")
  @ValueSource(
      strings = {
        "",
        "{}",
        "[]",
        "{\"last\": 3",
        "{\"last\": \"x\", \"sent\": [], \"deleted\": []}",
        "{\"last\": -1, \"sent\": [], \"deleted\": []}",
        "{\"last\": 2.5, \"sent\": [], \"deleted\": []}",
        "{\"last\": 3, \"deleted\": []}",
        "{\"last\": 3, \"sent\": [], \"deleted\": {}}",
        "{\"last\": 3, \"sent\": [\"1\"], \"deleted\": []}",
        "{\"last\": 3, \"sent\": [4], \"deleted\": []}"
      })
  @DisplayName("a damaged number state gives no number and stays as it is")
  void should_give_no_number_when_the_state_file_is_damaged(String damaged) throws Exception {
    startInSubsystemMode();
    var state = folder.resolve(".invoice-numbers/101.json");
    Files.createDirectories(state.getParent());
    Files.writeString(state, damaged);

    var issued = send(post("/invoice-numbers", RANGE_ONE));
    var listed = send(get("/invoice-numbers"));

    assertEquals(500, issued.statusCode(), issued.body());
    assertEquals(500, listed.statusCode(), listed.body());
    assertEquals(damaged, Files.readString(state));
  }

  @Test
  @DisplayName("the state of a range whose only number was deleted is read again")
  void should_give_the_first_number_again_when_the_stored_last_is_zero() throws Exception {
    startInSubsystemMode();
    send(post("/invoice-numbers", RANGE_ONE));
    send(delete("/invoices/1010001"));

    var next = send(post("/invoice-numbers", RANGE_ONE));

    assertEquals("1010001", json(next).get("number").asText());
  }

  private void startInSubsystemMode() throws Exception {
    server =
        InvoiceHttpServer.start(
            "127.0.0.1",
            0,
            new InvoiceHttpServer.Options(DataFolder.of(folder, null), null, TestTls.server()));
  }

  private HttpRequest.Builder post(String path, String body) {
    var builder = HttpRequest.newBuilder(uri(path));
    if (body == null) {
      return builder.POST(HttpRequest.BodyPublishers.noBody());
    }
    return builder
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body));
  }

  private HttpRequest.Builder delete(String path) {
    return HttpRequest.newBuilder(uri(path)).DELETE();
  }

  private HttpRequest.Builder get(String path) {
    return HttpRequest.newBuilder(uri(path)).GET();
  }

  private URI uri(String path) {
    return URI.create("https://127.0.0.1:" + server.port() + path);
  }

  private static JsonNode json(HttpResponse<String> response) throws Exception {
    return MAPPER.readTree(response.body());
  }

  private static HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
    return TestTls.client().send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }
}
