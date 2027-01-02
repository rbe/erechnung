package eu.artofcoding.erechnung.application.http;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * The pages of the sign-in, in German and English. The pages of E-Rechnung itself are in OrgMe
 * (docs/adr/ADR-0010.md rules 7 and 10).
 */
final class LoginPages {

  /** Where a browser finds the login service. Its cookies do not mix with those of 127.0.0.1. */
  static final String LOGIN_ADDRESS = "https://localhost:8453";

  private static final String SIGN_IN_AGAIN =
      "<a href=\"/login\">Erneut anmelden / <span lang=\"en\">Sign in again</span></a>";

  private static final String SIGN_OUT =
      "<a href=\"" + LOGIN_ADDRESS + "\">Abmelden / <span lang=\"en\">Sign out</span></a>";

  private LoginPages() {
    throw new AssertionError();
  }

  static void signedIn(HttpExchange exchange) throws IOException {
    page(
        exchange,
        200,
        "Sie sind bei E-Rechnung angemeldet. Die Seiten von E-Rechnung sind in OrgMe.",
        "You are signed in to E-Rechnung. The pages of E-Rechnung are in OrgMe.",
        SIGN_OUT);
  }

  static void refused(HttpExchange exchange) throws IOException {
    page(
        exchange,
        400,
        "Die Anmeldung ist nicht gelungen.",
        "The sign-in did not succeed.",
        SIGN_IN_AGAIN);
  }

  static void silent(HttpExchange exchange) throws IOException {
    page(
        exchange,
        503,
        "Der Anmeldedienst antwortet nicht. „make run“ im Ordner von E-Rechnung startet ihn.",
        "The login service does not answer. “make run” in the folder of E-Rechnung starts it.",
        SIGN_IN_AGAIN);
  }

  static void redirect(HttpExchange exchange, String location) throws IOException {
    var headers = exchange.getResponseHeaders();
    headers.set("Location", location);
    headers.set("Cache-Control", "no-store");
    headers.set("Referrer-Policy", "no-referrer");
    exchange.sendResponseHeaders(303, -1);
    exchange.close();
    Replies.logAnswer(exchange, 303);
  }

  private static void page(
      HttpExchange exchange, int status, String german, String english, String link)
      throws IOException {
    var html =
        """
        <!doctype html><html lang="de"><meta charset="utf-8">\
        <meta name="viewport" content="width=device-width">\
        <title>E-Rechnung</title><p>%s</p><p lang="en">%s</p><p>%s</p></html>\
        """
            .formatted(german, english, link)
            .getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
    exchange.getResponseHeaders().set("Cache-Control", "no-store");
    exchange.sendResponseHeaders(status, html.length);
    try (var output = exchange.getResponseBody()) {
      output.write(html);
    }
    Replies.logAnswer(exchange, status);
  }
}
