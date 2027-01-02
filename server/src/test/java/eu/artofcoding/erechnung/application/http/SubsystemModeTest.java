package eu.artofcoding.erechnung.application.http;

// id: ADR-0010

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SubsystemModeTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final String TOKEN = "a".repeat(64);

  @TempDir Path folder;

  private InvoiceHttpServer server;

  @AfterEach
  void stop() {
    if (server != null) {
      server.close();
    }
  }

  @Test
  @DisplayName("health answers the name, the version, and contract version 4")
  void should_answer_name_version_and_contract_when_health_is_called() throws Exception {
    startWithToken();
    var response = send(get("/health").header("Authorization", "Bearer " + TOKEN));
    var body = MAPPER.readTree(response.body());

    assertEquals(200, response.statusCode());
    assertEquals("erechnung", body.get("name").asText());
    assertFalse(body.get("version").asText().isBlank());
    assertEquals(4, body.get("contract").asInt());
    assertTrue(body.get("tools").asBoolean());
    assertTrue(body.get("persons").asBoolean());
    assertTrue(body.get("personLinks").asBoolean());
    assertEquals(List.of(), validator().responseFailures("/health", "get", 200, body));
  }

  @Test
  @DisplayName("a request without the token gets 401 with the error body and WWW-Authenticate")
  void should_refuse_a_request_when_the_token_is_missing_or_wrong() throws Exception {
    startWithToken();
    var missing = send(get("/health"));
    var wrong = send(get("/files").header("Authorization", "Bearer " + "b".repeat(64)));

    assertEquals(401, missing.statusCode());
    assertEquals("Bearer", missing.headers().firstValue("WWW-Authenticate").orElse(""));
    assertFalse(MAPPER.readTree(missing.body()).get("error").asText().isBlank());
    assertEquals(401, wrong.statusCode());
    assertFalse(missing.body().contains(TOKEN));
  }

  @Test
  @DisplayName("an upload creates a file, a second upload replaces it, and the list shows it")
  void should_create_replace_and_list_a_file_when_it_is_uploaded() throws Exception {
    startWithToken();
    var created = send(put("/files/rechnungen/2026-001.pdf", "first"));
    var replaced = send(put("/files/rechnungen/2026-001.pdf", "second, longer"));
    var listed = MAPPER.readTree(send(authorized(get("/files"))).body());

    assertEquals(201, created.statusCode());
    assertEquals(200, replaced.statusCode());
    assertEquals("rechnungen/2026-001.pdf", MAPPER.readTree(replaced.body()).get("name").asText());
    assertEquals("second, longer", Files.readString(folder.resolve("rechnungen/2026-001.pdf")));
    assertEquals(1, listed.get("files").size());
    assertEquals(14, listed.get("files").get(0).get("size").asLong());
    assertEquals(List.of(), validator().responseFailures("/files", "get", 200, listed));
  }

  @Test
  @DisplayName("the tls folder with the private key is never listed, read, or written")
  void should_hide_the_tls_folder_when_file_routes_are_called() throws Exception {
    startWithToken();
    TestTls.copyInto(folder.resolve("tls"));
    var listed = MAPPER.readTree(send(authorized(get("/files"))).body());
    var read = send(authorized(get("/files/tls/key.pem")));
    var write =
        send(
            authorized(
                HttpRequest.newBuilder(uri("/files/tls/key.pem"))
                    .PUT(HttpRequest.BodyPublishers.ofString("x"))));

    assertEquals(0, listed.get("files").size());
    assertEquals(404, read.statusCode());
    assertEquals(404, write.statusCode());
  }

  @Test
  @DisplayName("a download answers the bytes of the file")
  void should_answer_the_bytes_when_a_file_is_downloaded() throws Exception {
    startWithToken();
    Files.write(folder.resolve("invoice.pdf"), new byte[] {1, 2, 3});
    var response =
        TestTls.client()
            .send(
                authorized(get("/files/invoice.pdf")).build(),
                HttpResponse.BodyHandlers.ofByteArray());

    assertEquals(200, response.statusCode());
    assertArrayEquals(new byte[] {1, 2, 3}, response.body());
    assertEquals(404, send(authorized(get("/files/missing.pdf"))).statusCode());
  }

  @Test
  @DisplayName("the token file is never listed, read, or written by a file route")
  void should_hide_the_token_file_when_a_file_route_names_it() throws Exception {
    startWithToken();
    var listed = send(authorized(get("/files"))).body();

    assertFalse(listed.contains("token"));
    assertEquals(404, send(authorized(get("/files/token"))).statusCode());
    assertEquals(404, send(put("/files/token", "x")).statusCode());
    assertEquals(TOKEN + "\n", Files.readString(folder.resolve("token")));
  }

  @Test
  @DisplayName("a file name that leaves the folder or breaks the segment rules gets 400")
  void should_refuse_a_name_when_it_breaks_the_segment_rules() throws Exception {
    startWithToken();
    for (var name : List.of("..%2Fescape.pdf", ".hidden", "a%5Cb.pdf", "a//b.pdf", "a%01.pdf")) {
      var response = send(put("/files/" + name, "x"));
      assertEquals(400, response.statusCode(), name);
      assertFalse(MAPPER.readTree(response.body()).get("error").asText().isBlank());
    }
    assertFalse(Files.exists(folder.getParent().resolve("escape.pdf")));
  }

  @Test
  @DisplayName("an upload over 25 MB gets 413 and writes no file")
  void should_refuse_an_upload_when_it_is_larger_than_25_mb() throws Exception {
    startWithToken();
    var large = new byte[(int) FileRoutes.MAX_UPLOAD_BYTES + 1];
    var response =
        send(
            authorized(
                HttpRequest.newBuilder(uri("/files/large.pdf"))
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(large))));

    assertEquals(413, response.statusCode());
    assertFalse(Files.exists(folder.resolve("large.pdf")));
  }

  @Test
  @DisplayName("an invoice path is relative to the data folder, and an absolute path gets 400")
  void should_resolve_invoice_paths_in_the_data_folder_when_check_is_called() throws Exception {
    startWithToken();
    Files.copy(Path.of("server/src/test/resources/EmptyPDF.pdf"), folder.resolve("empty.pdf"));
    var relative = send(postJson("/invoices/check", "{\"file\":\"empty.pdf\"}"));
    var absolute =
        send(postJson("/invoices/check", "{\"file\":\"" + folder.resolve("empty.pdf") + "\"}"));
    var outside = send(postJson("/invoices/check", "{\"file\":\"../empty.pdf\"}"));

    assertEquals(200, relative.statusCode());
    assertFalse(MAPPER.readTree(relative.body()).get("valid").asBoolean());
    assertEquals(400, absolute.statusCode());
    assertEquals(400, outside.statusCode());
  }

  @ParameterizedTest(name = "output {0}")
  @ValueSource(
      strings = {
        ".invoice-numbers/101.json",
        "invoices/.hidden.pdf",
        "a/../.invoice-numbers/101.json",
        "erechnung.properties",
        "Erechnung.Properties"
      })
  @DisplayName("an operation cannot write over the number state or the settings")
  void should_refuse_the_path_when_an_operation_targets_a_private_file(String target)
      throws Exception {
    startWithToken();
    Files.copy(Path.of("server/src/test/resources/EmptyPDF.pdf"), folder.resolve("empty.pdf"));

    var response =
        send(
            postJson("/invoices/pdfa", "{\"source\":\"empty.pdf\",\"target\":\"" + target + "\"}"));

    assertEquals(400, response.statusCode());
    assertEquals(
        "The path is not allowed.", MAPPER.readTree(response.body()).get("error").asText());
    assertFalse(Files.exists(folder.resolve(target).normalize()));
  }

  @ParameterizedTest(name = "{0} {1}")
  @CsvSource(
      delimiter = '|',
      value = {
        "/invoices/check|{\"file\":\"missing.pdf\"}",
        "/invoices/extract|{\"file\":\"missing.pdf\"}",
        "/invoices/pdfa|{\"source\":\"missing.pdf\"}",
        "/invoices/embed|{\"json\":\"a.json\",\"pdf\":\"missing.pdf\",\"output\":\"b.pdf\"}",
        "/invoices/from-template|{\"json\":\"a.json\",\"template\":\"missing.odt\",\"output\":\"b.pdf\"}",
        "/invoices/from-template|{\"json\":\"missing.json\",\"template\":\"a.odt\",\"output\":\"b.pdf\"}"
      })
  @DisplayName("a 400 answer names no folder of the machine")
  void should_name_only_the_file_when_an_operation_is_rejected(String route, String body)
      throws Exception {
    startWithToken();
    Files.writeString(folder.resolve("a.odt"), "not an archive");

    var response = send(postJson(route, body));

    assertEquals(400, response.statusCode(), response.body());
    assertFalse(response.body().contains(folder.getFileName().toString()), response.body());
  }

  @Test
  @DisplayName("an internal failure answers 500 with a fixed text and no cause")
  void should_hide_the_cause_when_an_operation_fails_inside_the_server() throws Exception {
    // Empty settings in the data folder make the domain fail inside the server.
    Files.writeString(
        folder.resolve("erechnung.properties"),
        "erechnung.book.path=\nerechnung.outboundInvoice.path=\n");
    eu.artofcoding.erechnung.domain.support.Configuration.useDataFolder(folder);
    startWithToken();
    var response =
        send(
            postJson(
                "/invoices", "{\"tenantId\":\"1\",\"customerId\":\"1\",\"invoiceId\":\"567\"}"));

    assertEquals(500, response.statusCode());
    assertEquals(Replies.INTERNAL_ERROR, MAPPER.readTree(response.body()).get("error").asText());
    assertFalse(response.body().contains("erechnung.properties"));
  }

  @Test
  @DisplayName("without a data folder the file routes answer 404")
  void should_answer_404_for_file_routes_when_no_data_folder_is_set() throws Exception {
    server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());
    var response = send(get("/files"));

    assertEquals(404, response.statusCode());
    assertEquals("No such operation", MAPPER.readTree(response.body()).get("error").asText());
  }

  private void startWithToken() throws Exception {
    Files.writeString(folder.resolve("token"), TOKEN + "\n");
    Files.setPosixFilePermissions(
        folder.resolve("token"),
        java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
    var dataFolder = DataFolder.of(folder, folder.resolve("token"));
    var token = TokenFile.loadOrCreate(folder.resolve("token"));
    server =
        InvoiceHttpServer.start(
            "127.0.0.1", 0, new InvoiceHttpServer.Options(dataFolder, token, TestTls.server()));
  }

  private static OpenApiValidator validator() {
    return OpenApiValidator.load();
  }

  private URI uri(String path) {
    return URI.create("https://127.0.0.1:" + server.port() + path);
  }

  private HttpRequest.Builder get(String path) {
    return HttpRequest.newBuilder(uri(path)).GET();
  }

  private HttpRequest.Builder put(String path, String body) {
    return authorized(
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/octet-stream")
            .PUT(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)));
  }

  private HttpRequest.Builder postJson(String path, String json) {
    return authorized(
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json)));
  }

  private static HttpRequest.Builder authorized(HttpRequest.Builder builder) {
    return builder.header("Authorization", "Bearer " + TOKEN);
  }

  private static HttpResponse<String> send(HttpRequest.Builder builder) throws Exception {
    return TestTls.client().send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }
}
