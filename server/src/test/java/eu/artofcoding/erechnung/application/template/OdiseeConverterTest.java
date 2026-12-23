package eu.artofcoding.erechnung.application.template;

// id: ADR-2026-12-23-fj8

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import eu.artofcoding.erechnung.application.http.TestTls;
import eu.artofcoding.erechnung.domain.InvoiceException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs the converter against an HTTPS server that stands in for Odisee. */
class OdiseeConverterTest {

  private static final String TOKEN = "0123456789abcdef";

  private static final byte[] PDF = "%PDF-1.7 test".getBytes(StandardCharsets.US_ASCII);

  @TempDir Path tempDir;

  private final List<Call> calls = new ArrayList<>();

  private HttpsServer odisee;

  private int templateStatus = 201;

  private int generateStatus = 200;

  private byte[] generated = PDF;

  private Path odt;

  private Path pdf;

  private record Call(String path, String authorization, String contentType, byte[] body) {}

  @BeforeEach
  void startOdisee() throws Exception {
    odt = tempDir.resolve("filled.odt");
    pdf = tempDir.resolve("visual.pdf");
    SampleOdt.write(odt);
    TestTls.copyInto(tempDir);
    Files.writeString(tempDir.resolve("token"), TOKEN + "\n");
    odisee = HttpsServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
    odisee.setHttpsConfigurator(new HttpsConfigurator(TestTls.server()));
    answer("/odisee/template/erechnung-", () -> templateStatus, () -> "{}".getBytes());
    answer("/odisee/document/generate", () -> generateStatus, () -> generated);
    odisee.start();
  }

  @AfterEach
  void stopOdisee() {
    odisee.stop(0);
  }

  @Test
  @DisplayName("stores the filled document as a template, then writes the PDF that Odisee makes")
  void should_write_the_pdf_when_odisee_answers() throws Exception {
    converter().convert(odt, pdf);

    assertEquals("%PDF-1.7 test", Files.readString(pdf));
    assertEquals(
        List.of("/odisee/template/" + generatedTemplate(1), "/odisee/document/generate"),
        calls.stream().map(Call::path).toList());
  }

  @Test
  @DisplayName("sends the token of the data folder with each request")
  void should_send_the_bearer_token_when_it_calls_odisee() {
    converter().convert(odt, pdf);

    assertEquals(
        List.of("Bearer " + TOKEN, "Bearer " + TOKEN),
        calls.stream().map(Call::authorization).toList());
  }

  @Test
  @DisplayName("uploads a file with the media type of a Writer template and the same content")
  void should_upload_a_writer_template_when_the_document_is_an_odt() throws Exception {
    converter().convert(odt, pdf);

    var uploaded = tempDir.resolve("uploaded.ott");
    Files.write(uploaded, calls.getFirst().body());
    try (var zip = new ZipFile(uploaded.toFile());
        var source = new ZipFile(odt.toFile())) {
      var first = zip.entries().nextElement();
      assertEquals("mimetype", first.getName());
      assertEquals(ZipEntry.STORED, first.getMethod());
      assertEquals(WriterTemplate.TEMPLATE_TYPE, text(zip, "mimetype"));
      assertTrue(
          text(zip, "META-INF/manifest.xml").contains('"' + WriterTemplate.TEMPLATE_TYPE + '"'));
      assertEquals(text(source, "content.xml"), text(zip, "content.xml"));
    }
  }

  @Test
  @DisplayName("asks for PDF/A-3 of the newest revision without an instruction")
  void should_ask_for_pdf_a3_when_it_generates_the_document() throws Exception {
    converter().convert(odt, pdf);

    var request = new ObjectMapper().readTree(calls.getLast().body()).path("request");
    assertEquals("LATEST", request.at("/template/revision").asText());
    assertEquals(0, request.path("instructions").size());
    assertEquals("pdf", request.at("/output/format/type").asText());
    assertEquals("pdf-version", request.at("/output/format/options/0/name").asText());
    assertEquals("3", request.at("/output/format/options/0/value").asText());
  }

  @Test
  @DisplayName("each conversion uses a template of its own, so invoices never mix")
  void should_use_another_template_when_it_converts_again() throws Exception {
    converter().convert(odt, pdf);
    converter().convert(odt, pdf);

    assertNotEquals(generatedTemplate(1), generatedTemplate(3));
    assertEquals("/odisee/template/" + generatedTemplate(3), calls.get(2).path());
  }

  @Test
  @DisplayName("a refused request names the route and the status, and writes no PDF")
  void should_reject_when_odisee_answers_with_an_error() {
    generateStatus = 503;
    generated = "{\"error\":\"/home/odisee/secret\"}".getBytes(StandardCharsets.UTF_8);

    var failure = assertThrows(InvoiceException.class, () -> converter().convert(odt, pdf));

    assertEquals("Odisee answered /document/generate with the status 503", failure.getMessage());
    assertFalse(Files.exists(pdf));
  }

  @Test
  @DisplayName("a refused template stops before the document is generated")
  void should_not_generate_when_the_template_is_refused() {
    templateStatus = 422;

    assertThrows(InvoiceException.class, () -> converter().convert(odt, pdf));

    assertEquals(1, calls.size());
  }

  @Test
  @DisplayName("an answer that is no PDF is refused")
  void should_reject_when_the_answer_is_no_pdf() {
    generated = "<html>".getBytes(StandardCharsets.UTF_8);

    var failure = assertThrows(InvoiceException.class, () -> converter().convert(odt, pdf));

    assertEquals("Odisee did not answer with a PDF", failure.getMessage());
  }

  @Test
  @DisplayName("without the token file the message says that Odisee is not started")
  void should_say_not_started_when_the_token_is_missing() throws Exception {
    Files.delete(tempDir.resolve("token"));

    var failure = assertThrows(InvoiceException.class, () -> converter().convert(odt, pdf));

    assertTrue(failure.getMessage().startsWith("Odisee is not started"));
  }

  @Test
  @DisplayName("without a listener the message names the address of Odisee")
  void should_name_the_address_when_odisee_does_not_listen() {
    var url = url();
    odisee.stop(0);

    var failure =
        assertThrows(
            InvoiceException.class, () -> new OdiseeConverter(url, tempDir).convert(odt, pdf));

    assertTrue(failure.getMessage().startsWith("Odisee could not be reached at " + url));
  }

  @Test
  @DisplayName("a server with another certificate gets no token")
  void should_send_nothing_when_the_certificate_is_not_the_one_of_odisee() throws Exception {
    Files.copy(
        TestTls.folder().resolveSibling("test-tls-expired").resolve("cert.pem"),
        tempDir.resolve("cert.pem"),
        java.nio.file.StandardCopyOption.REPLACE_EXISTING);

    assertThrows(InvoiceException.class, () -> converter().convert(odt, pdf));

    assertTrue(calls.isEmpty());
  }

  @Test
  @DisplayName("an address without HTTPS is refused")
  void should_reject_when_the_address_is_plain_http() {
    assertThrows(
        InvoiceException.class, () -> new OdiseeConverter("http://127.0.0.1:8080", tempDir));
  }

  /** The template name in the body of the call with this index. */
  private String generatedTemplate(int call) throws IOException {
    return new ObjectMapper()
        .readTree(calls.get(call).body())
        .at("/request/template/name")
        .asText();
  }

  private OdiseeConverter converter() {
    return new OdiseeConverter(url(), tempDir);
  }

  private String url() {
    return "https://127.0.0.1:" + odisee.getAddress().getPort() + "/odisee";
  }

  private static String text(ZipFile zip, String name) throws IOException {
    return new String(
        zip.getInputStream(zip.getEntry(name)).readAllBytes(), StandardCharsets.UTF_8);
  }

  private void answer(
      String path,
      java.util.function.IntSupplier status,
      java.util.function.Supplier<byte[]> body) {
    odisee.createContext(
        path,
        exchange -> {
          var headers = exchange.getRequestHeaders();
          calls.add(
              new Call(
                  exchange.getRequestURI().getPath(),
                  headers.getFirst("Authorization"),
                  headers.getFirst("Content-Type"),
                  exchange.getRequestBody().readAllBytes()));
          var bytes = body.get();
          exchange.sendResponseHeaders(status.getAsInt(), bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
  }
}
