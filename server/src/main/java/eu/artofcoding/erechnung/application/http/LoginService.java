package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * The server as a client of the login service rbe/orgme-login (rule 20 of rbe/orgme-contract,
 * docs/adr/ADR-0010.md rule 10). The client folder holds the secret of E-Rechnung and the
 * certificate of the service. Both are read at each request. The secret and a token go into no log
 * line and no answer.
 */
public final class LoginService {

  /** The name of E-Rechnung at the service. */
  static final String APP = "erechnung";

  private static final String DEFAULT_ADDRESS = "https://host.containers.internal:8453";

  private static final Duration TIMEOUT = Duration.ofSeconds(5);

  private static final long MAX_ANSWER_BYTES = 100_000;

  private static final Duration KEEP = Duration.ofSeconds(60);

  /**
   * How long nobody asks again after no answer. The server handles one request after the other, so
   * a service that hangs would hold each of them.
   */
  private static final Duration PAUSE = Duration.ofSeconds(10);

  /** Anybody on this machine can send a cookie, so the list of answers has an end. */
  private static final int MAX_KEPT_ANSWERS = 200;

  /** The characters of a token, which goes into a header (RFC 6750). */
  private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9._~+/-]+=*");

  private final Path folder;

  private final URI address;

  private final Clock clock;

  private final Map<String, KeptAnswer> kept = new LinkedHashMap<>();

  private volatile Instant pausedUntil = Instant.MIN;

  private record KeptAnswer(boolean active, Instant until) {}

  /** The service gives no answer, or not the one that it promises. */
  static final class SilentException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    SilentException(String detail, Throwable cause) {
      super("Login service: " + detail, cause);
    }
  }

  /**
   * @param folder the client folder of E-Rechnung, with {@code secret} and {@code cert.pem}
   * @param address the https address of the service, or {@code null} for the one of make run
   */
  public LoginService(Path folder, String address) {
    this(folder, address, Clock.systemUTC());
  }

  LoginService(Path folder, String address, Clock clock) {
    this.folder = folder;
    this.address = URI.create(address == null || address.isBlank() ? DEFAULT_ADDRESS : address);
    this.clock = clock;
    if (!"https".equals(this.address.getScheme()) || this.address.getHost() == null) {
      throw new IllegalArgumentException("ORGME_LOGIN_URL is not an https address");
    }
  }

  /** Throws a {@link SilentException} when nobody can sign in now. */
  void check() {
    requireOk(send("/health", null));
  }

  /** The access token for a code, or nothing when the service refuses the code. */
  Optional<String> tokenOfCode(String code, String verifier, String callback) {
    var answer =
        send(
            "/token",
            Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "code_verifier", verifier,
                "redirect_uri", callback));
    if (answer.statusCode() == 400) {
      return Optional.empty();
    }
    var token = fieldsOf(answer).path("access_token");
    if (!token.isTextual() || !TOKEN.matcher(token.textValue()).matches()) {
      throw new SilentException("an answer without a token", null);
    }
    return Optional.of(token.textValue());
  }

  /** Asks at most once a minute for each token. A failure is not kept. */
  synchronized boolean isActive(String token) {
    var now = clock.instant();
    var known = kept.remove(token);
    if (known == null || !known.until().isAfter(now)) {
      var active = fieldsOf(send("/introspection", Map.of("token", token))).path("active");
      known = new KeptAnswer(active.isBoolean() && active.booleanValue(), now.plus(KEEP));
    }
    kept.put(token, known);
    if (kept.size() > MAX_KEPT_ANSWERS) {
      kept.remove(kept.keySet().iterator().next());
    }
    return known.active();
  }

  private static void requireOk(HttpResponse<String> answer) {
    if (answer.statusCode() != 200) {
      throw new SilentException("status " + answer.statusCode(), null);
    }
  }

  private static JsonNode fieldsOf(HttpResponse<String> answer) {
    requireOk(answer);
    try {
      return Replies.MAPPER.readTree(answer.body());
    } catch (IOException e) {
      throw new SilentException("an answer without JSON", null);
    }
  }

  private HttpResponse<String> send(String route, Map<String, String> form) {
    if (clock.instant().isBefore(pausedUntil)) {
      throw new SilentException("no answer a moment ago", null);
    }
    var request = HttpRequest.newBuilder(address.resolve(route));
    if (form != null) {
      request
          .header("Authorization", "Basic " + credentials())
          .header("Content-Type", "application/x-www-form-urlencoded")
          .POST(HttpRequest.BodyPublishers.ofString(encoded(form)));
    }
    var client =
        HttpClient.newBuilder().sslContext(trusted()).proxy(HttpClient.Builder.NO_PROXY).build();
    var body =
        HttpResponse.BodyHandlers.limiting(
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), MAX_ANSWER_BYTES);
    try {
      return client.sendAsync(request.build(), body).get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (ExecutionException e) {
      pausedUntil = clock.instant().plus(PAUSE);
      throw new SilentException(
          "no answer (" + e.getCause().getClass().getSimpleName() + ")", e.getCause());
    } catch (TimeoutException e) {
      pausedUntil = clock.instant().plus(PAUSE);
      throw new SilentException("no answer in time", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new SilentException("the server stops", e);
    } finally {
      client.shutdownNow();
    }
  }

  static String encoded(Map<String, String> form) {
    return form.entrySet().stream()
        .map(field ->
            field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
        .collect(Collectors.joining("&"));
  }

  private String credentials() {
    try {
      var secret = Files.readString(folder.resolve("secret")).strip();
      return Base64.getEncoder()
          .encodeToString((APP + ":" + secret).getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw unreadable(e);
    }
  }

  /** A TLS context that trusts only the certificate of the service. */
  private SSLContext trusted() {
    try (InputStream in = Files.newInputStream(folder.resolve("cert.pem"))) {
      var store = KeyStore.getInstance("PKCS12");
      store.load(null, null);
      store.setCertificateEntry(
          "login", CertificateFactory.getInstance("X.509").generateCertificate(in));
      var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
      trust.init(store);
      var context = SSLContext.getInstance("TLS");
      context.init(null, trust.getTrustManagers(), null);
      return context;
    } catch (IOException | GeneralSecurityException e) {
      throw unreadable(e);
    }
  }

  private static SilentException unreadable(Exception e) {
    return new SilentException(
        "its files cannot be read (" + e.getClass().getSimpleName() + ")", e);
  }
}
