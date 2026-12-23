package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Converts a filled Writer document to PDF/A-3 with a running Odisee (rbe/odisee26,
 * docs/adr/ADR-2026-12-23-fj8.md). It stores the document as a template and asks for the PDF of
 * that template without any instruction, because the placeholders are filled already. Each
 * conversion uses a template name of its own, so two conversions at the same time never mix their
 * invoices.
 *
 * <p>The folder holds what Odisee writes at its start: the bearer token in {@code token} and the
 * certificate in {@code cert.pem}. Both are read for each conversion, because Odisee can start
 * after this process. Only that certificate is trusted.
 */
public final class OdiseeConverter implements OdtToPdfConverter {

  private static final Logger LOGGER = LoggerFactory.getLogger(OdiseeConverter.class);

  static final String TOKEN_FILE = "token";

  static final String CERTIFICATE_FILE = "cert.pem";

  static final String TEMPLATE_PREFIX = "erechnung-";

  private static final String GENERATE_REQUEST =
      """
      {"request":{"name":"%1$s","template":{"name":"%1$s","outputFormat":"pdf",\
      "revision":"LATEST"},"instructions":[],"output":{"format":{"type":"pdf",\
      "options":[{"name":"pdf-version","value":"3"}]}}}}\
      """;

  private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);

  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

  private static final Duration ANSWER_TIMEOUT = Duration.ofMinutes(2);

  private static final int LOG_LIMIT = 2_000;

  private static final int MAX_ANSWER_BYTES = 50 * 1024 * 1024;

  private final String url;

  private final Path folder;

  /**
   * @param url the address of Odisee with its context path, such as {@code
   *     https://127.0.0.1:8080/odisee}
   * @param folder the folder with the token and the certificate of Odisee
   */
  public OdiseeConverter(String url, Path folder) {
    if (url == null || !url.startsWith("https://")) {
      throw new InvoiceException("The address of Odisee must start with https://");
    }
    if (folder == null) {
      throw new InvoiceException("The folder with the token of Odisee is required (ODISEE_DIR)");
    }
    this.url = url.replaceAll("/+$", "");
    this.folder = folder;
  }

  @Override
  public void convert(Path odt, Path targetPdf) {
    LOGGER.info("Converting Writer document to PDF/A-3 with Odisee at {}", url);
    var template = WriterTemplate.bytesOf(odt);
    var name = TEMPLATE_PREFIX + UUID.randomUUID();
    var token = token();
    try (var client = client()) {
      send(client, token, "/template/" + name, "application/octet-stream", template, 201);
      var request = GENERATE_REQUEST.formatted(name).getBytes(StandardCharsets.UTF_8);
      var pdf = send(client, token, "/document/generate", "application/json", request, 200);
      Files.write(targetPdf, requirePdf(pdf));
    } catch (HttpTimeoutException e) {
      throw new InvoiceException("Odisee did not answer in time", e);
    } catch (IOException e) {
      throw new InvoiceException(
          "Odisee could not be reached at " + url + ". It needs about a minute to start.", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new InvoiceException("The request to Odisee was interrupted", e);
    }
  }

  private byte[] send(
      HttpClient client, String token, String path, String type, byte[] body, int expectedStatus)
      throws IOException, InterruptedException {
    var request =
        HttpRequest.newBuilder(URI.create(url + path))
            .timeout(ANSWER_TIMEOUT)
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", type)
            .POST(BodyPublishers.ofByteArray(body))
            .build();
    var response = client.send(request, BodyHandlers.ofInputStream());
    try (var answer = response.body()) {
      var bytes = answer.readNBytes(MAX_ANSWER_BYTES + 1);
      if (response.statusCode() != expectedStatus) {
        throw refused(path, response.statusCode(), bytes);
      }
      if (bytes.length > MAX_ANSWER_BYTES) {
        throw new InvoiceException("The PDF of Odisee is larger than 50 MiB");
      }
      return bytes;
    }
  }

  /** The log keeps the text of Odisee. The message names only the route and the status. */
  private static InvoiceException refused(String path, int status, byte[] body) {
    LOGGER.warn(
        "Odisee answered {} for {}: {}",
        status,
        path,
        new String(body, 0, Math.min(body.length, LOG_LIMIT), StandardCharsets.UTF_8));
    return new InvoiceException("Odisee answered " + path + " with the status " + status);
  }

  private static byte[] requirePdf(byte[] answer) {
    if (!Arrays.equals(
        PDF_SIGNATURE, Arrays.copyOf(answer, Math.min(answer.length, PDF_SIGNATURE.length)))) {
      throw new InvoiceException("Odisee did not answer with a PDF");
    }
    return answer;
  }

  private String token() {
    try {
      return Files.readString(folder.resolve(TOKEN_FILE), StandardCharsets.UTF_8).strip();
    } catch (IOException e) {
      throw notStarted(e);
    }
  }

  private HttpClient client() {
    return HttpClient.newBuilder()
        .sslContext(trustingOnlyOdisee())
        .connectTimeout(CONNECT_TIMEOUT)
        .version(HttpClient.Version.HTTP_1_1)
        .build();
  }

  private SSLContext trustingOnlyOdisee() {
    try (InputStream in = Files.newInputStream(folder.resolve(CERTIFICATE_FILE))) {
      var store = KeyStore.getInstance("PKCS12");
      store.load(null, null);
      store.setCertificateEntry(
          "odisee", CertificateFactory.getInstance("X.509").generateCertificate(in));
      var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
      trust.init(store);
      var context = SSLContext.getInstance("TLS");
      context.init(null, trust.getTrustManagers(), null);
      return context;
    } catch (IOException e) {
      throw notStarted(e);
    } catch (GeneralSecurityException e) {
      throw new InvoiceException("The certificate of Odisee is not usable", e);
    }
  }

  private static InvoiceException notStarted(IOException cause) {
    return new InvoiceException(
        "Odisee is not started: its token or its certificate is missing. It needs about a minute"
            + " to start.",
        cause);
  }
}
