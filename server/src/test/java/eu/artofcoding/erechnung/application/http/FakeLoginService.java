package eu.artofcoding.erechnung.application.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The login service as E-Rechnung sees it. It takes one code and gives one token. */
final class FakeLoginService implements AutoCloseable {

  static final String TOKEN = "the-token";

  private static final String SECRET = "5".repeat(64);

  private final HttpsServer server;

  final List<Map<String, String>> exchanges = new ArrayList<>();

  String token = TOKEN;

  boolean active = true;

  int questions;

  /** Starts the service and writes the client folder of E-Rechnung. */
  FakeLoginService(Path folder) throws Exception {
    Files.writeString(folder.resolve("secret"), SECRET + "\n");
    Files.copy(TestTls.folder().resolve("cert.pem"), folder.resolve("cert.pem"));
    server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setHttpsConfigurator(new HttpsConfigurator(TestTls.server()));
    server.createContext("/", this::answer);
    server.start();
  }

  String address() {
    return "https://127.0.0.1:" + server.getAddress().getPort();
  }

  @Override
  public void close() {
    server.stop(0);
  }

  private void answer(HttpExchange exchange) throws IOException {
    var form = form(exchange);
    var path = exchange.getRequestURI().getPath();
    if ("/health".equals(path)) {
      send(exchange, 200, "{}");
    } else if (!authorization().equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
      send(exchange, 401, "{}");
    } else if ("/introspection".equals(path)) {
      questions++;
      send(exchange, 200, "{\"active\": " + (active && TOKEN.equals(form.get("token"))) + "}");
    } else {
      exchanges.add(form);
      var isCode = "the-code".equals(form.get("code"));
      var body = Replies.MAPPER.createObjectNode().put("access_token", token).toString();
      send(exchange, isCode ? 200 : 400, isCode ? body : "{}");
    }
  }

  private static String authorization() {
    var name = ("erechnung:" + SECRET).getBytes(StandardCharsets.UTF_8);
    return "Basic " + Base64.getEncoder().encodeToString(name);
  }

  private static Map<String, String> form(HttpExchange exchange) throws IOException {
    var text = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    return parameters(text);
  }

  static Map<String, String> parameters(String text) {
    return Stream.of(text.split("&"))
        .map(pair -> pair.split("=", 2))
        .filter(pair -> pair.length == 2)
        .collect(
            Collectors.toMap(
                pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
  }

  private static void send(HttpExchange exchange, int status, String body) throws IOException {
    var bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(status, bytes.length);
    try (var output = exchange.getResponseBody()) {
      output.write(bytes);
    }
  }
}
