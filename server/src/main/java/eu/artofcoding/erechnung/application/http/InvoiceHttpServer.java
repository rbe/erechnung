package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import eu.artofcoding.erechnung.application.TemplateInvoiceService;
import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.impl.Domain;
import eu.artofcoding.erechnung.domain.support.IOUtils;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import javax.net.ssl.SSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serves the five invoice operations over HTTPS for callers on this machine (docs/adr/ADR-0007.md).
 * With a token, every route needs it, or the sign-in of a browser when {@link LoginService} is set.
 * With a data folder, every path is relative to that folder and the file routes and the invoice
 * list exist (docs/adr/ADR-0010.md). Each JSON request and each JSON reply of an invoice operation
 * is checked against the OpenAPI document before the caller sees it.
 */
public final class InvoiceHttpServer implements AutoCloseable {

  /** The contract version of rbe/orgme-contract that this server follows. */
  public static final int CONTRACT_VERSION = 4;

  private static final Logger LOGGER = LoggerFactory.getLogger(InvoiceHttpServer.class);

  private static final long DISCARD_LIMIT_BYTES = 26L * 1024 * 1024;

  private static final int MAX_BODY_BYTES = 1_048_576;

  private final HttpsServer server;

  private final OpenApiValidator validator;

  private final Domain domain;

  private final TemplateInvoiceService templates;

  private final Options options;

  private final BearerToken bearer;

  private final LoginGate login;

  private final FileRoutes files;

  private final InvoiceNumberRoutes numbers;

  private final StoredInvoiceRoutes invoices;

  private final BuyerRoutes buyers;

  private final ObjectNode tools;

  private final ReentrantLock operations = new ReentrantLock();

  private final CountDownLatch stopped = new CountDownLatch(1);

  private final AtomicBoolean closed = new AtomicBoolean();

  /**
   * @param dataFolder the data folder of subsystem mode, or {@code null} for paths of the machine
   * @param token the bearer token, or {@code null} for no token
   * @param tls the certificate and key of the HTTPS server, never {@code null}
   * @param login the login service, or {@code null} when no browser signs in
   */
  public record Options(DataFolder dataFolder, String token, SSLContext tls, LoginService login) {

    public Options {
      Objects.requireNonNull(tls, "The server listens with HTTPS only and needs a TLS context");
    }

    /** No login service. */
    public Options(DataFolder dataFolder, String token, SSLContext tls) {
      this(dataFolder, token, tls, null);
    }

    /** No data folder and no token. */
    public static Options of(SSLContext tls) {
      return new Options(null, null, tls);
    }
  }

  private InvoiceHttpServer(
      HttpsServer server,
      OpenApiValidator validator,
      Domain domain,
      TemplateInvoiceService templates,
      Options options) {
    this.server = server;
    this.validator = validator;
    this.domain = domain;
    this.templates = templates;
    this.options = options;
    this.bearer = options.token() == null ? null : new BearerToken(options.token());
    this.login = options.login() == null ? null : new LoginGate(options.login());
    if (options.dataFolder() == null) {
      this.files = null;
      this.numbers = null;
      this.invoices = null;
      this.buyers = null;
    } else {
      var store = new InvoiceNumberStore(options.dataFolder());
      var stored = new StoredInvoiceJson(store);
      var links = new PersonLinkStore(options.dataFolder());
      var cleanup = new LinkCleanup(stored, links);
      this.files = new FileRoutes(options.dataFolder(), cleanup);
      this.numbers = new InvoiceNumberRoutes(store, cleanup, validator);
      this.invoices = new StoredInvoiceRoutes(options.dataFolder(), store, validator);
      this.buyers = new BuyerRoutes(stored, links, validator);
    }
    this.tools = AssistantTools.list(validator);
  }

  /**
   * Binds {@code host:port} with HTTPS, and with a token and a data folder when {@code options}
   * name them. Port {@code 0} asks the operating system for a free port. {@link #port()} reports
   * the bound port.
   */
  public static InvoiceHttpServer start(String host, int port, Options options) throws IOException {
    return start(
        host, port, new Domain(), new TemplateInvoiceService(), OpenApiValidator.load(), options);
  }

  static InvoiceHttpServer start(
      String host,
      int port,
      Domain domain,
      TemplateInvoiceService templates,
      OpenApiValidator validator,
      Options options)
      throws IOException {
    var http = HttpsServer.create(new InetSocketAddress(host, port), 0);
    http.setHttpsConfigurator(new HttpsConfigurator(options.tls()));
    var invoiceServer = new InvoiceHttpServer(http, validator, domain, templates, options);
    http.createContext("/", invoiceServer::handle);
    http.start();
    return invoiceServer;
  }

  public int port() {
    return server.getAddress().getPort();
  }

  /** Blocks until {@link #close()} runs. The CLI uses this to stay up until the process stops. */
  public void await() throws InterruptedException {
    stopped.await();
  }

  @Override
  public void close() {
    if (!closed.compareAndSet(false, true)) {
      return;
    }
    server.stop(0);
    stopped.countDown();
  }

  private void handle(HttpExchange exchange) throws IOException {
    var path = exchange.getRequestURI().getPath();
    // The decoded path can hold a line break, which would forge a line of the log.
    var sentPath = exchange.getRequestURI().getRawPath();
    try {
      if (!mayPass(exchange)) {
        return;
      }
      route(exchange, path, exchange.getRequestMethod().toUpperCase());
    } catch (RequestFailure e) {
      LOGGER.warn("Rejected {} {}: {}", exchange.getRequestMethod(), sentPath, e.getMessage());
      if (e.status() == 413) {
        discardBody(exchange);
      }
      Replies.error(exchange, e.status(), e.getMessage());
    } catch (IllegalArgumentException | InvoiceException e) {
      // A rejected invoice is the fault of the request. Its text names no path of the
      // machine.
      LOGGER.warn("Invoice operation rejected for {}", sentPath, e);
      Replies.error(exchange, 400, e.getMessage());
    } catch (RuntimeException | IOException e) {
      // One failed invoice must not take down the process. The answer names no cause.
      LOGGER.error("Invoice operation failed for {}", sentPath, e);
      Replies.error(exchange, 500, Replies.INTERNAL_ERROR);
    }
  }

  /** Whether the caller may use the routes. If not, the request has its answer. */
  private boolean mayPass(HttpExchange exchange) throws IOException {
    var hasToken =
        bearer != null && bearer.accepts(exchange.getRequestHeaders().getFirst("Authorization"));
    if (hasToken) {
      return true;
    }
    if (login != null) {
      return login.mayPass(exchange);
    }
    if (bearer != null) {
      Replies.unauthorized(exchange, "The bearer token is missing or wrong.");
      return false;
    }
    return true;
  }

  /**
   * Reads and drops the rest of a refused upload, at most 26 MB. A TLS client that still sends when
   * the server answers and closes sees a reset and never reads the 413.
   */
  private static void discardBody(HttpExchange exchange) {
    try (var body = exchange.getRequestBody()) {
      var buffer = new byte[64 * 1024];
      long total = 0;
      int read;
      while (total <= DISCARD_LIMIT_BYTES && (read = body.read(buffer)) != -1) {
        total += read;
      }
    } catch (IOException e) {
      LOGGER.debug("The client closed the refused upload", e);
    }
  }

  private void route(HttpExchange exchange, String path, String method) throws IOException {
    if ("/health".equals(path) && "GET".equals(method)) {
      Replies.json(exchange, 200, health());
    } else if ("/tools".equals(path) && "GET".equals(method)) {
      Replies.json(exchange, 200, tools);
    } else if (files != null && FileRoutes.matches(path)) {
      files.handle(exchange, path, method);
    } else if (invoices != null && "GET".equals(method) && StoredInvoiceRoutes.matches(path)) {
      invoices.handle(exchange, path);
    } else if (buyers != null && BuyerRoutes.matches(path, method)) {
      buyers.handle(exchange, path);
    } else if (BuyerRoutes.matches(path, method)) {
      throw new RequestFailure(404, "This operation needs the data folder of subsystem mode");
    } else if (numbers != null && InvoiceNumberRoutes.matches(path)) {
      numbers.handle(exchange, path, method);
    } else if (validator.hasPost(path) && "POST".equals(method)) {
      invoiceOperation(exchange, path);
    } else {
      throw new RequestFailure(404, "No such operation");
    }
  }

  private static ObjectNode health() {
    return Replies.MAPPER
        .createObjectNode()
        .put("name", "erechnung")
        .put("version", BuildVersion.current())
        .put("contract", CONTRACT_VERSION)
        .put("tools", true)
        .put("persons", true)
        .put("personLinks", true);
  }

  private void invoiceOperation(HttpExchange exchange, String path) throws IOException {
    var body = readBody(exchange);
    var requestFailures = validator.requestFailures(path, "post", body);
    if (!requestFailures.isEmpty()) {
      throw new RequestFailure(400, String.join("; ", requestFailures));
    }
    ObjectNode reply;
    operations.lock();
    try {
      reply = dispatch(path, body);
    } finally {
      operations.unlock();
    }
    var responseFailures = validator.responseFailures(path, "post", 200, reply);
    if (!responseFailures.isEmpty()) {
      throw new IllegalStateException(
          "Response for " + path + " does not match the contract: " + responseFailures);
    }
    Replies.json(exchange, 200, reply);
  }

  private ObjectNode dispatch(String path, JsonNode body) {
    return switch (path) {
      case "/invoices" -> create(body);
      case "/invoices/extract" -> extract(body);
      case "/invoices/check" -> check(body);
      case "/invoices/pdfa" -> convert(body);
      case "/invoices/from-template" -> fromTemplate(body);
      case "/invoices/embed" -> embed(body);
      default -> throw new RequestFailure(404, "No such operation");
    };
  }

  private ObjectNode create(JsonNode body) {
    var pdf =
        domain.createZugferdPdf(
            text(body, "tenantId"), text(body, "customerId"), text(body, "invoiceId"));
    return Replies.MAPPER.createObjectNode().put("pdf", shown(pdf));
  }

  private ObjectNode extract(JsonNode body) {
    var file = requestPath(body, "file");
    var extracted = domain.extractZugferdXml(file);
    var xml = extracted ? shown(IOUtils.changeExtension(file, "zugferd.xml")) : "";
    return Replies.MAPPER.createObjectNode().put("extracted", extracted).put("xml", xml);
  }

  private ObjectNode check(JsonNode body) {
    var outcome = domain.checkZugferdPdf(requestPath(body, "file"));
    var report = outcome.report() == null ? "" : outcome.report();
    return Replies.MAPPER.createObjectNode().put("valid", outcome.valid()).put("report", report);
  }

  private ObjectNode convert(JsonNode body) {
    var source = requestPath(body, "source");
    Path target = body.hasNonNull("target") ? requestPath(body, "target") : null;
    var written = domain.convertPdfToPdfA(source, target);
    return Replies.MAPPER.createObjectNode().put("target", shown(written));
  }

  private ObjectNode fromTemplate(JsonNode body) {
    var json = requestPath(body, "json");
    var template = requestPath(body, "template");
    var output = requestPath(body, "output");
    templates.createValidatedZugferdPdf(json, template, output);
    return Replies.MAPPER.createObjectNode().put("output", shown(output));
  }

  private ObjectNode embed(JsonNode body) {
    var json = requestPath(body, "json");
    var pdf = requestPath(body, "pdf");
    var output = requestPath(body, "output");
    templates.embedValidatedZugferdXml(json, pdf, output);
    return Replies.MAPPER.createObjectNode().put("output", shown(output));
  }

  /** A path of the request: relative to the data folder in subsystem mode (ADR-0010 rule 4). */
  private Path requestPath(JsonNode body, String field) {
    var value = text(body, field);
    return options.dataFolder() == null
        ? Path.of(value)
        : options.dataFolder().resolveRequestPath(value);
  }

  /** A path of the answer: relative to the data folder in subsystem mode (ADR-0010 rule 4). */
  private String shown(Path path) {
    return options.dataFolder() == null
        ? path.toAbsolutePath().toString()
        : options.dataFolder().relative(path);
  }

  static JsonNode readBody(HttpExchange exchange) throws IOException {
    var contentType = exchange.getRequestHeaders().getFirst("Content-Type");
    if (contentType == null || !contentType.toLowerCase().startsWith("application/json")) {
      throw new RequestFailure(400, "Content-Type must be application/json");
    }
    var bytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
    if (bytes.length == 0) {
      throw new RequestFailure(400, "Request body is required");
    }
    if (bytes.length > MAX_BODY_BYTES) {
      throw new RequestFailure(400, "Request body is too large");
    }
    try {
      return Replies.MAPPER.readTree(bytes);
    } catch (JsonProcessingException e) {
      throw new RequestFailure(400, "Request body is not JSON");
    }
  }

  private static String text(JsonNode body, String field) {
    return body.get(field).asText();
  }
}
