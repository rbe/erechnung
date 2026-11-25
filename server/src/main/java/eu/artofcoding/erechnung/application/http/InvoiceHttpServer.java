package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import eu.artofcoding.erechnung.application.TemplateInvoiceService;
import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.impl.Domain;
import eu.artofcoding.erechnung.domain.support.IOUtils;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serves the five invoice operations over HTTP. The process is unauthenticated and is meant for
 * callers on this machine. Each request and each reply is checked against the OpenAPI document
 * before the caller sees it.
 */
public final class InvoiceHttpServer implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvoiceHttpServer.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final int MAX_BODY_BYTES = 1_048_576;

    private final HttpServer server;

    private final OpenApiValidator validator;

    private final Domain domain;

    private final TemplateInvoiceService templates;

    private final ReentrantLock operations = new ReentrantLock();

    private final CountDownLatch stopped = new CountDownLatch(1);

    private final AtomicBoolean closed = new AtomicBoolean();

    private InvoiceHttpServer(
            HttpServer server,
            OpenApiValidator validator,
            Domain domain,
            TemplateInvoiceService templates) {
        this.server = server;
        this.validator = validator;
        this.domain = domain;
        this.templates = templates;
    }

    /**
     * Binds {@code host:port} and starts accepting requests. Port {@code 0} asks the operating
     * system for a free port. {@link #port()} reports the bound port.
     */
    public static InvoiceHttpServer start(String host, int port) throws IOException {
        return start(
                host, port, new Domain(), new TemplateInvoiceService(), OpenApiValidator.load());
    }

    static InvoiceHttpServer start(
            String host,
            int port,
            Domain domain,
            TemplateInvoiceService templates,
            OpenApiValidator validator)
            throws IOException {
        var http = HttpServer.create(new InetSocketAddress(host, port), 0);
        var invoiceServer = new InvoiceHttpServer(http, validator, domain, templates);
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
        var method = exchange.getRequestMethod();
        try {
            if (!"POST".equalsIgnoreCase(method)) {
                writeError(exchange, 400, "POST is required");
                return;
            }
            if (!validator.hasPost(path)) {
                writeError(exchange, 404, "No such operation");
                return;
            }
            var body = readBody(exchange);
            if (body == null) {
                return;
            }
            var requestFailures = validator.requestFailures(path, "post", body);
            if (!requestFailures.isEmpty()) {
                LOGGER.warn("Rejected {} {}: {}", method, path, requestFailures);
                writeError(exchange, 400, String.join("; ", requestFailures));
                return;
            }
            Reply reply;
            operations.lock();
            try {
                reply = dispatch(path, body);
            } finally {
                operations.unlock();
            }
            var responseFailures =
                    validator.responseFailures(path, "post", reply.status(), reply.body());
            if (!responseFailures.isEmpty()) {
                LOGGER.error(
                        "Response for {} does not match the OpenAPI contract: {}",
                        path,
                        responseFailures);
                writeError(exchange, 500, "Response does not match the contract");
                return;
            }
            writeJson(exchange, reply.status(), reply.body());
        } catch (RuntimeException e) {
            // One failed invoice must not take down the process. The status is the HTTP result.
            LOGGER.error("Invoice operation failed for {}", path, e);
            var status =
                    e instanceof IllegalArgumentException || e instanceof InvoiceException
                            ? 400
                            : 500;
            var message = e.getMessage();
            writeError(
                    exchange,
                    status,
                    message == null || message.isBlank() ? "Invoice operation failed" : message);
        }
    }

    private Reply dispatch(String path, JsonNode body) {
        return switch (path) {
            case "/invoices" -> create(body);
            case "/invoices/extract" -> extract(body);
            case "/invoices/check" -> check(body);
            case "/invoices/pdfa" -> convert(body);
            case "/invoices/from-template" -> fromTemplate(body);
            default -> throw new IllegalArgumentException("No such operation");
        };
    }

    private Reply create(JsonNode body) {
        var pdf =
                domain.createZugferdPdf(
                        text(body, "tenantId"), text(body, "customerId"), text(body, "invoiceId"));
        return Reply.ok(MAPPER.createObjectNode().put("pdf", pdf.toAbsolutePath().toString()));
    }

    private Reply extract(JsonNode body) {
        var file = Path.of(text(body, "file"));
        var extracted = domain.extractZugferdXml(file);
        var xml =
                extracted
                        ? IOUtils.changeExtension(file, "zugferd.xml").toAbsolutePath().toString()
                        : "";
        return Reply.ok(MAPPER.createObjectNode().put("extracted", extracted).put("xml", xml));
    }

    private Reply check(JsonNode body) {
        var outcome = domain.checkZugferdPdf(Path.of(text(body, "file")));
        var report = outcome.report() == null ? "" : outcome.report();
        return Reply.ok(
                MAPPER.createObjectNode().put("valid", outcome.valid()).put("report", report));
    }

    private Reply convert(JsonNode body) {
        var source = Path.of(text(body, "source"));
        Path target = body.hasNonNull("target") ? Path.of(text(body, "target")) : null;
        var written = domain.convertPdfToPdfA(source, target);
        return Reply.ok(
                MAPPER.createObjectNode().put("target", written.toAbsolutePath().toString()));
    }

    private Reply fromTemplate(JsonNode body) {
        var json = Path.of(text(body, "json"));
        var template = Path.of(text(body, "template"));
        var output = Path.of(text(body, "output"));
        templates.createValidatedZugferdPdf(json, template, output);
        return Reply.ok(
                MAPPER.createObjectNode().put("output", output.toAbsolutePath().toString()));
    }

    private JsonNode readBody(HttpExchange exchange) throws IOException {
        var contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.toLowerCase().startsWith("application/json")) {
            writeError(exchange, 400, "Content-Type must be application/json");
            return null;
        }
        var bytes = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (bytes.length == 0) {
            writeError(exchange, 400, "Request body is required");
            return null;
        }
        if (bytes.length > MAX_BODY_BYTES) {
            writeError(exchange, 400, "Request body is too large");
            return null;
        }
        try {
            return MAPPER.readTree(bytes);
        } catch (JsonProcessingException e) {
            LOGGER.warn("Rejected a request that is not JSON");
            writeError(exchange, 400, "Request body is not JSON");
            return null;
        }
    }

    private void writeError(HttpExchange exchange, int status, String message) throws IOException {
        var text = message == null || message.isBlank() ? "Invoice operation failed" : message;
        var body = MAPPER.createObjectNode().put("message", text);
        var failures =
                validator.responseFailures("/invoices", "post", status == 404 ? 400 : status, body);
        if (status != 404 && !failures.isEmpty()) {
            LOGGER.error("Error response does not match the OpenAPI contract: {}", failures);
            body.put("message", "Invoice operation failed");
        }
        if (status == 404) {
            var errorFailures = validator.responseFailures("/invoices", "post", 400, body);
            if (!errorFailures.isEmpty()) {
                body.put("message", "No such operation");
            }
        }
        writeJson(exchange, status, body);
    }

    private void writeJson(HttpExchange exchange, int status, JsonNode body) throws IOException {
        var bytes = MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
        LOGGER.info(
                "HTTP {} {} -> {}",
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                status);
    }

    private static String text(JsonNode body, String field) {
        return body.get(field).asText();
    }

    private record Reply(int status, ObjectNode body) {

        private static Reply ok(ObjectNode body) {
            return new Reply(200, body);
        }
    }
}
