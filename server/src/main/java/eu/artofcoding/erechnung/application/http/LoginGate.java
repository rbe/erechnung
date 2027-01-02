package eu.artofcoding.erechnung.application.http;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Who may call the API when a login service signs the owner in (rule 20 of rbe/orgme-contract,
 * docs/adr/ADR-0010.md rule 10). {@code /login} and {@code /login/callback} sign a browser in. Each
 * other request needs an active token in a cookie, except {@code GET /health}.
 */
final class LoginGate {

  private static final Logger LOGGER = LoggerFactory.getLogger(LoginGate.class);

  private static final String START = "/login";

  private static final String CALLBACK = "/login/callback";

  private static final String OWN_HOST = "127.0.0.1";

  private static final String TOKEN_COOKIE = "__Host-" + LoginService.APP + "-login-token";

  private static final String STEP_COOKIE = "__Host-" + LoginService.APP + "-login-step-";

  private static final int STEP_SECONDS = 60 * 60;

  private static final int TOKEN_SECONDS = 90 * 24 * 60 * 60;

  /**
   * A foreign page can open {@code /login} again and again. A browser with too many cookies is
   * refused, and it sends the cookies of every app on 127.0.0.1.
   */
  private static final int MAX_OPEN_STEPS = 3;

  private static final int MAX_PAGE_LENGTH = 200;

  /** A path of this API that no browser reads as another host. */
  private static final Pattern OWN_PAGE =
      Pattern.compile(
          "/(?!/|\\.|login)(?:(?!//|/\\.)[!$-;=@-\\[\\]_a-z~])*(?:\\?[!$-;=?-\\[\\]_a-z~]*)?");

  private static final SecureRandom RANDOM = new SecureRandom();

  private final LoginService service;

  /** What a browser keeps between the start and the end of one sign-in. */
  private record Step(String state, String verifier, String page) {}

  LoginGate(LoginService service) {
    this.service = service;
  }

  /** Whether the request may go on to the routes of the API. If not, it has its answer. */
  boolean mayPass(HttpExchange exchange) throws IOException {
    var visit = new Visit(exchange);
    try {
      return pass(visit);
    } catch (LoginService.SilentException e) {
      LOGGER.error(e.getMessage());
      if (visit.opensPage()) {
        LoginPages.silent(exchange);
      } else {
        Replies.unavailable(exchange, "The login service does not answer.");
      }
      return false;
    }
  }

  private boolean pass(Visit visit) throws IOException {
    if (visit.isGet("/health")) {
      return true;
    }
    var address = ownAddress(visit);
    if (START.equals(visit.path()) || CALLBACK.equals(visit.path())) {
      signIn(visit, address);
      return false;
    }
    if (!isSignedIn(visit)) {
      askToSignIn(visit);
      return false;
    }
    if (visit.isGet("/")) {
      LoginPages.signedIn(visit.exchange());
      return false;
    }
    return true;
  }

  /** A page of another site can reach this port, also under a name of its own. */
  private static String ownAddress(Visit visit) {
    var address =
        visit
            .address()
            .orElseThrow(() -> new RequestFailure(403, "The API answers only as 127.0.0.1."));
    var origin = visit.exchange().getRequestHeaders().getFirst("Origin");
    if (visit.changesSomething() && origin != null && !origin.equals("https://" + address)) {
      throw new RequestFailure(403, "Another site sent this request.");
    }
    return address;
  }

  private boolean isSignedIn(Visit visit) {
    var token = visit.cookie(TOKEN_COOKIE);
    return !token.isEmpty() && service.isActive(token);
  }

  private static void askToSignIn(Visit visit) throws IOException {
    if (visit.opensPage()) {
      LoginPages.redirect(visit.exchange(), startWith(visit.target()));
    } else {
      Replies.unauthorized(
          visit.exchange(),
          "This request needs a sign-in at /login, or the bearer token of ORGME_TOKEN_FILE.");
    }
  }

  private static String startWith(String page) {
    return START + "?" + LoginService.encoded(Map.of("to", page));
  }

  private void signIn(Visit visit, String address) throws IOException {
    if (!"GET".equals(visit.method())) {
      throw new RequestFailure(405, "This path does not take this method.");
    }
    if (START.equals(visit.path())) {
      start(visit, address);
    } else {
      finish(visit, address);
    }
  }

  private void start(Visit visit, String address) throws IOException {
    var page = ownPage(visit.parameter("to"));
    var origin = "https://" + address.replaceFirst("^localhost", OWN_HOST);
    if (!address.startsWith(OWN_HOST)) {
      LoginPages.redirect(visit.exchange(), origin + startWith(page));
      return;
    }
    service.check();
    var step = new Step(randomText(), randomText(), page);
    forgetOldSteps(visit);
    setCookie(visit, stepCookie(step.state()), encoded(step), STEP_SECONDS);
    var asked = new LinkedHashMap<String, String>();
    asked.put("client_id", LoginService.APP);
    asked.put("response_type", "code");
    asked.put("scope", "openid");
    asked.put("redirect_uri", origin + CALLBACK);
    asked.put("state", step.state());
    asked.put("code_challenge", base64(sha256(step.verifier())));
    asked.put("code_challenge_method", "S256");
    LoginPages.redirect(
        visit.exchange(), LoginPages.LOGIN_ADDRESS + "/auth?" + LoginService.encoded(asked));
  }

  private void finish(Visit visit, String address) throws IOException {
    var code = visit.parameter("code");
    var state = visit.parameter("state");
    var step = readStep(visit, state);
    if (code.isEmpty() || step.isEmpty()) {
      LOGGER.warn("Refused a sign-in that this browser did not start");
      LoginPages.refused(visit.exchange());
      return;
    }
    var callback = "https://" + address + CALLBACK;
    var token = service.tokenOfCode(code, step.get().verifier(), callback);
    setCookie(visit, stepCookie(state), "", 0);
    if (token.isEmpty()) {
      LOGGER.warn("The login service refused the code of a sign-in");
      LoginPages.refused(visit.exchange());
      return;
    }
    setCookie(visit, TOKEN_COOKIE, token.get(), TOKEN_SECONDS);
    LoginPages.redirect(visit.exchange(), step.get().page());
  }

  private static String ownPage(String wanted) {
    var isOwn = wanted.length() <= MAX_PAGE_LENGTH && OWN_PAGE.matcher(wanted).matches();
    return isOwn ? wanted : "/";
  }

  /** Each sign-in has a cookie of its own, because two tabs can sign in at the same time. */
  private static String stepCookie(String state) {
    return STEP_COOKIE + HexFormat.of().formatHex(sha256(state), 0, 4);
  }

  /** The parts hold no line feed: two are random texts, and the page matches OWN_PAGE. */
  private static String encoded(Step step) {
    var text = String.join("\n", step.state(), step.verifier(), step.page());
    return base64(text.getBytes(StandardCharsets.UTF_8));
  }

  private static Optional<Step> readStep(Visit visit, String state) {
    try {
      var bytes = Base64.getUrlDecoder().decode(visit.cookie(stepCookie(state)));
      var parts = new String(bytes, StandardCharsets.UTF_8).split("\n", -1);
      var isMine = parts.length == 3 && MessageDigest.isEqual(sha256(parts[0]), sha256(state));
      return isMine
          ? Optional.of(new Step(parts[0], parts[1], ownPage(parts[2])))
          : Optional.empty();
    } catch (IllegalArgumentException e) {
      LOGGER.debug("The cookie of a sign-in is damaged", e);
      return Optional.empty();
    }
  }

  /** Forgets the oldest sign-ins that this browser did not finish. It sends the oldest first. */
  private static void forgetOldSteps(Visit visit) {
    var open =
        visit.cookies().stream()
            .map(Map.Entry::getKey)
            .filter(name -> name.startsWith(STEP_COOKIE))
            .toList();
    open.stream()
        .limit(Math.max(0, open.size() - MAX_OPEN_STEPS + 1))
        .forEach(name -> setCookie(visit, name, "", 0));
  }

  /** {@code Lax}, because the browser comes back from the page of the login service. */
  private static void setCookie(Visit visit, String name, String value, int seconds) {
    var rule = "; Max-Age=" + seconds + "; Path=/; HttpOnly; Secure; SameSite=Lax";
    visit.exchange().getResponseHeaders().add("Set-Cookie", name + "=" + value + rule);
  }

  private static String randomText() {
    var bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return base64(bytes);
  }

  private static String base64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static byte[] sha256(String text) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Every JDK has SHA-256", e);
    }
  }
}
