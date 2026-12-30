package eu.artofcoding.erechnung.application.http;

// id: ADR-2026-12-30-7fx

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import eu.artofcoding.erechnung.domain.numbering.NumberRangeKey;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoredInvoiceRoutesTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final NumberRangeKey RANGE = new NumberRangeKey(1, 1);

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
  @DisplayName("the list has the buyer, the dates, and the gross amount, newest number first")
  void should_list_the_invoices_when_numbers_were_given() throws Exception {
    store.markSent(invoice("Muster GmbH", "Beratung"));
    invoice("Beispiel AG", "Wartung");
    store.issue(RANGE);

    var listed = json(get("/invoices"));

    assertEquals(
        MAPPER.readTree(
            """
            {"total": 3, "invoices": [
              {"number": "1010003", "sent": false},
              {"number": "1010002", "sent": false, "buyer": "Beispiel AG",
               "issueDate": "2026-12-01", "dueDate": "2026-12-15", "currency": "EUR", "gross": 119.5},
              {"number": "1010001", "sent": true, "buyer": "Muster GmbH",
               "issueDate": "2026-12-01", "dueDate": "2026-12-15", "currency": "EUR", "gross": 119.5}]}
            """),
        listed);
  }

  @Test
  @DisplayName("a text narrows the list by the number, the buyer, and a line, not by the seller")
  void should_narrow_the_list_when_a_text_is_given() throws Exception {
    invoice("Müller & Söhne", "Beratung");
    invoice("Beispiel AG", "Wartung");

    assertEquals(List.of("1010001"), numbers("/invoices?text=m%C3%BCller+%26"));
    assertEquals(List.of("1010002"), numbers("/invoices?text=WARTUNG"));
    assertEquals(List.of("1010002"), numbers("/invoices?text=1010002"));
    assertEquals(List.of(), numbers("/invoices?text=Kim"));
  }

  @Test
  @DisplayName("a long list comes in parts below the answer limit of OrgMe")
  void should_answer_in_parts_when_the_list_is_long() throws Exception {
    for (var i = 0; i < 150; i++) {
      invoice("Muster GmbH " + "x".repeat(100), "Beratung");
    }
    var seen = new ArrayList<String>();
    JsonNode part;
    var offset = 0;
    do {
      var answer = get("/invoices?offset=" + offset);
      assertTrue(answer.body().length() < 20_000);
      part = json(answer);
      part.get("invoices").forEach(invoice -> seen.add(invoice.get("number").asText()));
      offset = part.path("next").asInt();
    } while (part.has("next"));

    assertEquals(150, seen.size());
    assertEquals(150, new HashSet<>(seen).size());
    assertEquals(400, get("/invoices?offset=-1").statusCode());
  }

  @Test
  @DisplayName("one invoice has its JSON, its sent mark, and the PDF when it exists")
  void should_read_one_invoice_when_the_number_was_given() throws Exception {
    var number = invoice("Muster GmbH", "Beratung");
    var draft = json(get("/invoices/" + number));
    Files.writeString(store.invoicePdf(number), "%PDF");
    var rendered = json(get("/invoices/" + number));

    assertEquals("Beratung", draft.at("/invoice/lines/0/name").asText());
    assertFalse(draft.has("pdf"));
    assertEquals("invoices/1010001.pdf", rendered.get("pdf").asText());
    assertEquals("Kim Beispiel", draft.at("/invoice/seller/name").asText());
    assertFalse(draft.toString().contains("DE89"));
  }

  @Test
  @DisplayName("a PDF that is older than the invoice, or of a deleted invoice, is not its PDF")
  void should_leave_out_the_pdf_when_it_shows_another_state() throws Exception {
    var number = invoice("Muster GmbH", "Beratung");
    Files.writeString(store.invoicePdf(number), "%PDF");
    Files.setLastModifiedTime(store.invoicePdf(number), FileTime.fromMillis(0));
    assertFalse(json(get("/invoices/" + number)).has("pdf"));

    Files.writeString(store.visualPdf(number), "%PDF");
    store.delete(number);

    assertFalse(Files.exists(store.invoicePdf(number)));
    assertFalse(Files.exists(store.visualPdf(number)));
  }

  @Test
  @DisplayName("the PDF list leaves out the outgoing invoices and other files")
  void should_list_the_other_pdfs_when_there_are_invoices() throws Exception {
    Files.writeString(store.invoicePdf(invoice("Muster GmbH", "Beratung")), "%PDF");
    Files.createDirectories(folder.resolve("eingang"));
    Files.writeString(folder.resolve("eingang/Lieferant.PDF"), "%PDF");
    Files.writeString(folder.resolve("notiz.txt"), "x");

    assertEquals(
        MAPPER.readTree("{\"total\": 1, \"pdfs\": [\"eingang/Lieferant.PDF\"]}"),
        json(get("/pdfs")));
  }

  @Test
  @DisplayName(
      "a deleted number, a missing or damaged invoice JSON, and a wrong number are refused")
  void should_refuse_when_there_is_no_invoice() throws Exception {
    var damaged = invoice("Muster GmbH", "Beratung");
    Files.writeString(store.invoiceJson(damaged), "{");
    var deleted = invoice("Muster GmbH", "Beratung");
    store.delete(deleted);
    Files.writeString(store.invoiceJson(deleted), "{}");

    assertEquals(404, get("/invoices/" + damaged).statusCode());
    assertEquals(404, get("/invoices/" + deleted).statusCode());
    assertEquals(400, get("/invoices/12").statusCode());
    assertEquals(List.of("1010001"), numbers("/invoices"));
  }

  @Test
  @DisplayName("each tool names a route of the contract and holds its whole input")
  void should_list_the_tools_when_tools_are_requested() throws Exception {
    var answer = json(get("/tools"));

    assertEquals(List.of(), OpenApiValidator.load().responseFailures("/tools", "get", 200, answer));
    assertFalse(answer.toString().contains("$ref"));
    var kinds = new java.util.LinkedHashMap<String, String>();
    for (var tool : answer.get("tools")) {
      kinds.put(tool.get("name").asText(), tool.get("kind").asText());
      assertTrue(tool.get("name").asText().matches("[a-z][a-z0-9_]{0,39}"));
      assertTrue(tool.get("description").asText().length() <= 1000);
      assertFalse(tool.get("external").asBoolean());
      assertFalse(tool.get("path").asText().endsWith("/sent"));
      assertEquals(
          tool.get("path").asText().contains("{number}"),
          tool.at("/input/required").toString().contains("\"number\""));
    }
    assertEquals(
        Map.of(
            "list_invoices", "read",
            "read_invoice", "read",
            "delete_draft", "delete",
            "list_pdfs", "read",
            "check_pdf", "read"),
        kinds);
    var read = answer.get("tools").get(1).get("input");
    assertEquals("number", read.get("required").get(0).asText());
    assertEquals("string", read.at("/properties/number/type").asText());
  }

  @Test
  @DisplayName("without a data folder the invoice routes answer 404")
  void should_answer_404_when_no_data_folder_is_set() throws Exception {
    server.close();
    server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());

    assertEquals(404, get("/invoices").statusCode());
    assertEquals(404, get("/invoices/1010001").statusCode());
  }

  private InvoiceNumber invoice(String buyer, String line) throws Exception {
    var number = store.issue(RANGE);
    var json = MAPPER.createObjectNode().put("invoiceNumber", number.toString());
    json.put("issueDate", "2026-12-01").put("dueDate", "2026-12-15").put("currency", "EUR");
    json.putObject("seller").put("name", "Kim Beispiel").put("iban", "DE89");
    json.putObject("buyer").put("name", buyer);
    json.putArray("lines").addObject().put("name", line);
    json.putObject("totals").put("gross", 119.5);
    var file = store.invoiceJson(number);
    Files.createDirectories(file.getParent());
    Files.writeString(file, json.toString());
    return number;
  }

  private List<String> numbers(String path) throws Exception {
    var numbers = new ArrayList<String>();
    json(get(path)).get("invoices").forEach(i -> numbers.add(i.get("number").asText()));
    return numbers;
  }

  private static JsonNode json(HttpResponse<String> response) throws Exception {
    assertEquals(200, response.statusCode(), response.body());
    return MAPPER.readTree(response.body());
  }

  private HttpResponse<String> get(String path) throws Exception {
    var uri = URI.create("https://127.0.0.1:" + server.port() + path);
    try (var client = TestTls.client()) {
      return client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
    }
  }
}
