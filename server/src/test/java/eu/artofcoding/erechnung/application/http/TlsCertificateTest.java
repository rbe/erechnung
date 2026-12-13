package eu.artofcoding.erechnung.application.http;

// id: ADR-0010

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TlsCertificateTest {

    @TempDir Path folder;

    @Test
    @DisplayName("the files cert.pem and key.pem of a folder make the server context")
    void should_load_the_context_when_both_pem_files_exist() throws Exception {
        assertEquals("TLS", TestTls.server().getProtocol());
    }

    @Test
    @DisplayName("a folder without the files makes the server refuse to start")
    void should_refuse_when_a_pem_file_is_missing() throws Exception {
        Files.copy(
                TestTls.folder().resolve(TlsCertificate.CERTIFICATE_FILE),
                folder.resolve(TlsCertificate.CERTIFICATE_FILE));

        var failure = assertThrows(IOException.class, () -> TlsCertificate.load(folder));

        assertTrue(failure.getMessage().contains(TlsCertificate.KEY_FILE));
    }

    @Test
    @DisplayName("an expired certificate makes the server refuse to start")
    void should_refuse_when_the_certificate_has_expired() {
        var expired = Path.of("server/src/test/resources/test-tls-expired").toAbsolutePath();

        var failure = assertThrows(IOException.class, () -> TlsCertificate.load(expired));

        assertTrue(failure.getMessage().contains("not usable"));
    }

    @Test
    @DisplayName("a key that is not a PKCS#8 PEM file makes the server refuse to start")
    void should_refuse_when_the_key_is_not_pkcs8() throws Exception {
        TestTls.copyInto(folder);
        Files.writeString(folder.resolve(TlsCertificate.KEY_FILE), "not a key\n");

        assertThrows(IOException.class, () -> TlsCertificate.load(folder));
    }

    @Test
    @DisplayName("the server answers HTTPS to the client that trusts its certificate")
    void should_answer_https_when_the_client_trusts_the_certificate() throws Exception {
        try (var server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options())) {
            var response =
                    TestTls.client()
                            .send(
                                    HttpRequest.newBuilder(
                                                    URI.create(
                                                            "https://127.0.0.1:"
                                                                    + server.port()
                                                                    + "/health"))
                                            .build(),
                                    HttpResponse.BodyHandlers.ofString());

            assertEquals(200, response.statusCode());
        }
    }

    @Test
    @DisplayName("the server does not answer a plain HTTP request")
    void should_not_answer_plain_http() throws Exception {
        try (var server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options())) {
            var request =
                    HttpRequest.newBuilder(
                                    URI.create("http://127.0.0.1:" + server.port() + "/health"))
                            .build();

            assertThrows(
                    IOException.class,
                    () ->
                            java.net.http.HttpClient.newHttpClient()
                                    .send(request, HttpResponse.BodyHandlers.ofString()));
        }
    }

    @Test
    @DisplayName("a client that does not trust the certificate cannot connect")
    void should_refuse_a_client_that_does_not_trust_the_certificate() throws Exception {
        try (var server = InvoiceHttpServer.start("127.0.0.1", 0, TestTls.options())) {
            var request =
                    HttpRequest.newBuilder(
                                    URI.create("https://127.0.0.1:" + server.port() + "/health"))
                            .build();

            assertThrows(
                    IOException.class,
                    () ->
                            java.net.http.HttpClient.newHttpClient()
                                    .send(request, HttpResponse.BodyHandlers.ofString()));
        }
    }
}
