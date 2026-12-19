package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import eu.artofcoding.erechnung.domain.numbering.NumberRangeKey;
import eu.artofcoding.erechnung.domain.numbering.SentInvoiceNumberException;
import eu.artofcoding.erechnung.domain.numbering.UnknownInvoiceNumberException;
import java.io.IOException;
import java.util.regex.Pattern;

/**
 * {@code GET} and {@code POST /invoice-numbers}, {@code POST /invoices/{number}/sent}, and {@code
 * DELETE /invoices/{number}} of subsystem mode (docs/adr/ADR-0011.md rules 2 to 4 and 9).
 */
final class InvoiceNumberRoutes {

    static final String NUMBERS = "/invoice-numbers";

    static final String SENT = "/invoices/{number}/sent";

    static final String INVOICE = "/invoices/{number}";

    private static final Pattern SENT_PATH = Pattern.compile("/invoices/([0-9]+)/sent");

    private static final Pattern INVOICE_PATH = Pattern.compile("/invoices/([0-9]+)");

    private final InvoiceNumberStore store;

    private final OpenApiValidator validator;

    InvoiceNumberRoutes(InvoiceNumberStore store, OpenApiValidator validator) {
        this.store = store;
        this.validator = validator;
    }

    static boolean matches(String path) {
        return NUMBERS.equals(path)
                || SENT_PATH.matcher(path).matches()
                || INVOICE_PATH.matcher(path).matches();
    }

    void handle(HttpExchange exchange, String path, String method) throws IOException {
        var sent = SENT_PATH.matcher(path);
        var invoice = INVOICE_PATH.matcher(path);
        try {
            if (NUMBERS.equals(path) && "POST".equals(method)) {
                issue(exchange);
            } else if (NUMBERS.equals(path) && "GET".equals(method)) {
                list(exchange);
            } else if (sent.matches() && "POST".equals(method)) {
                markSent(exchange, InvoiceNumber.parse(sent.group(1)));
            } else if (invoice.matches() && "DELETE".equals(method)) {
                delete(exchange, InvoiceNumber.parse(invoice.group(1)));
            } else {
                throw new RequestFailure(404, "No such operation");
            }
        } catch (UnknownInvoiceNumberException e) {
            throw new RequestFailure(404, e.getMessage());
        } catch (SentInvoiceNumberException e) {
            throw new RequestFailure(409, e.getMessage());
        }
    }

    private void issue(HttpExchange exchange) throws IOException {
        var body = InvoiceHttpServer.readBody(exchange);
        var failures = validator.requestFailures(NUMBERS, "post", body);
        if (!failures.isEmpty()) {
            throw new RequestFailure(400, String.join("; ", failures));
        }
        var key = new NumberRangeKey(body.get("tenant").asInt(), body.get("range").asInt());
        var number = store.issue(key);
        reply(
                exchange,
                NUMBERS,
                201,
                Replies.MAPPER.createObjectNode().put("number", number.toString()));
    }

    private void list(HttpExchange exchange) throws IOException {
        var body = Replies.MAPPER.createObjectNode();
        var numbers = body.putArray("numbers");
        for (var range : store.ranges()) {
            for (var number : range.issued()) {
                numbers.addObject()
                        .put("number", number.toString())
                        .put("sent", range.isSent(number));
            }
        }
        reply(exchange, NUMBERS, 200, body);
    }

    private void markSent(HttpExchange exchange, InvoiceNumber number) throws IOException {
        store.markSent(number);
        var body =
                Replies.MAPPER
                        .createObjectNode()
                        .put("number", number.toString())
                        .put("sent", true);
        reply(exchange, SENT, 200, body);
    }

    private void delete(HttpExchange exchange, InvoiceNumber number) throws IOException {
        store.delete(number);
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
        Replies.logAnswer(exchange, 204);
    }

    private void reply(HttpExchange exchange, String path, int status, ObjectNode body)
            throws IOException {
        var method = exchange.getRequestMethod().toLowerCase();
        var failures = validator.responseFailures(path, method, status, (JsonNode) body);
        if (!failures.isEmpty()) {
            throw new IllegalStateException(
                    "Response for " + path + " does not match the contract: " + failures);
        }
        Replies.json(exchange, status, body);
    }
}
