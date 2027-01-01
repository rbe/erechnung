package eu.artofcoding.erechnung.application.http;

import com.sun.net.httpserver.HttpExchange;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Reads one parameter of the query of a request. */
final class QueryParameter {

  private QueryParameter() {
    throw new AssertionError();
  }

  /** The first value of {@code name}, or {@code fallback} when the query does not name it. */
  static String of(HttpExchange exchange, String name, String fallback) {
    var query = exchange.getRequestURI().getRawQuery();
    if (query == null) {
      return fallback;
    }
    for (var pair : query.split("&")) {
      if (pair.startsWith(name + "=")) {
        return URLDecoder.decode(pair.substring(name.length() + 1), StandardCharsets.UTF_8);
      }
    }
    return fallback;
  }
}
