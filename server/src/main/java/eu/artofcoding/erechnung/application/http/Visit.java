package eu.artofcoding.erechnung.application.http;

import com.sun.net.httpserver.HttpExchange;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** One request, as {@link LoginGate} reads it. */
record Visit(HttpExchange exchange) {

  private static final Pattern OWN_ADDRESS =
      Pattern.compile("(127\\.0\\.0\\.1|localhost)(:[0-9]{1,5})?", Pattern.CASE_INSENSITIVE);

  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

  String method() {
    return exchange.getRequestMethod();
  }

  boolean isGet(String path) {
    return "GET".equals(method()) && path.equals(path());
  }

  boolean changesSomething() {
    return !SAFE_METHODS.contains(method());
  }

  String path() {
    return Objects.requireNonNullElse(exchange.getRequestURI().getPath(), "");
  }

  /** The path and the query as the browser sent them. */
  String target() {
    var address = exchange.getRequestURI();
    var query = address.getRawQuery();
    return address.getRawPath() + (query == null ? "" : "?" + query);
  }

  /** A parameter of the query, or an empty text. */
  String parameter(String name) {
    var query = Objects.requireNonNullElse(exchange.getRequestURI().getRawQuery(), "");
    return Stream.of(query.split("&"))
        .filter(pair -> pair.startsWith(name + "="))
        .map(pair -> URLDecoder.decode(pair.substring(name.length() + 1), StandardCharsets.UTF_8))
        .findFirst()
        .orElse("");
  }

  String header(String name) {
    return Objects.requireNonNullElse(exchange.getRequestHeaders().getFirst(name), "");
  }

  /** The names and the values of the cookies, in the order of the browser. */
  List<Map.Entry<String, String>> cookies() {
    return exchange.getRequestHeaders().getOrDefault("Cookie", List.of()).stream()
        .flatMap(line -> Stream.of(line.split(";")))
        .map(pair -> pair.strip().split("=", 2))
        .filter(pair -> pair.length == 2)
        .map(pair -> Map.entry(pair[0], pair[1]))
        .toList();
  }

  String cookie(String name) {
    return cookies().stream()
        .filter(cookie -> cookie.getKey().equals(name))
        .map(Map.Entry::getValue)
        .findFirst()
        .orElse("");
  }

  /** The host and the port that the request names, or nothing for another machine. */
  Optional<String> address() {
    var host = header("Host");
    return OWN_ADDRESS.matcher(host).matches() ? Optional.of(host.toLowerCase()) : Optional.empty();
  }

  /** Whether the browser opens a page, and does not load a part of one. */
  boolean opensPage() {
    if (!"GET".equals(method())) {
      return false;
    }
    var mode = header("Sec-Fetch-Mode");
    return mode.isEmpty() ? header("Accept").contains("text/html") : "navigate".equals(mode);
  }
}
