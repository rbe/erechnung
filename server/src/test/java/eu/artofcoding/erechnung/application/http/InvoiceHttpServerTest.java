package eu.artofcoding.erechnung.application.http;

// id: ADR-0007

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InvoiceHttpServerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private InvoiceHttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    @DisplayName("check reports an invalid PDF")
    void should_report_an_invalid_pdf_when_check_is_called() throws Exception {
        server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());
        var pdf = Path.of("server/src/test/resources/EmptyPDF.pdf").toAbsolutePath();
        var response = post("/invoices/check", "{\"file\":\"" + pdf + "\"}");
        var body = MAPPER.readTree(response.body());

        assertEquals(200, response.statusCode());
        assertFalse(body.get("valid").asBoolean());
        assertTrue(body.get("report").isTextual());
        assertEquals(
                java.util.List.of(),
                OpenApiValidator.load().responseFailures("/invoices/check", "post", 200, body));
    }

    @Test
    @DisplayName("a body the spec does not allow is rejected")
    void should_reject_a_body_the_spec_does_not_allow_when_create_is_called() throws Exception {
        server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());
        var response = post("/invoices", "{}");
        var body = MAPPER.readTree(response.body());

        assertEquals(400, response.statusCode());
        assertTrue(body.get("error").asText().contains("invoiceId"));
    }

    @Test
    @DisplayName("an unknown path is rejected")
    void should_reject_an_unknown_path_when_the_request_is_posted() throws Exception {
        server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options());
        var response = post("/missing", "{}");

        assertEquals(404, response.statusCode());
        assertTrue(
                MAPPER.readTree(response.body())
                        .get("error")
                        .asText()
                        .contains("No such operation"));
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create("https://127.0.0.1:" + server.port() + path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build();
        return TestTls.client().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
