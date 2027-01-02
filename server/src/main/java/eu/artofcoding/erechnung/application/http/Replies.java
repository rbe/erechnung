package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Writes the JSON answers and the error body {@code { "error" }} (docs/adr/ADR-0010.md rule 2). */
final class Replies {

  static final ObjectMapper MAPPER = new ObjectMapper();

  static final String INTERNAL_ERROR = "Invoice operation failed";

  private static final Logger LOGGER = LoggerFactory.getLogger(Replies.class);

  private Replies() {
    throw new AssertionError();
  }

  static void json(HttpExchange exchange, int status, JsonNode body) throws IOException {
    var bytes = MAPPER.writeValueAsBytes(body);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var output = exchange.getResponseBody()) {
      output.write(bytes);
    }
    logAnswer(exchange, status);
  }

  static void error(HttpExchange exchange, int status, String text) throws IOException {
    var shown = status >= 500 || text == null || text.isBlank() ? INTERNAL_ERROR : text;
    json(exchange, status, MAPPER.createObjectNode().put("error", shown));
  }

  static void unauthorized(HttpExchange exchange, String text) throws IOException {
    exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer");
    error(exchange, 401, text);
  }

  /** {@code text} is a fixed text of the server, and no cause. */
  static void unavailable(HttpExchange exchange, String text) throws IOException {
    json(exchange, 503, MAPPER.createObjectNode().put("error", text));
  }

  static void logAnswer(HttpExchange exchange, int status) {
    LOGGER.info(
        "HTTP {} {} -> {}",
        exchange.getRequestMethod(),
        exchange.getRequestURI().getRawPath(),
        status);
  }
}
