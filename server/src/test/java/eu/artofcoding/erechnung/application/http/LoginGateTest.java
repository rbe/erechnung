package eu.artofcoding.erechnung.application.http;

// id: ADR-0010

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class LoginGateTest {

  private static final String DATA = "/tools";

  private static final String TOKEN = "a".repeat(64);

  @TempDir Path folder;

  private FakeLoginService service;

  private InvoiceHttpServer server;

  private HttpClient client;

  private Instant now = Instant.EPOCH;

  /** The JDK client sends Host only when this property names it. */
  @BeforeAll
  static void allowHost() {
    System.setProperty("jdk.httpclient.allowRestrictedHeaders", "host");
  }

  @BeforeEach
  void start() throws Exception {
    service = new FakeLoginService(folder);
    client = TestTls.client();
    server = start(null);
  }

  @AfterEach
  void stop() {
    server.close();
    service.close();
  }

  private InvoiceHttpServer start(String token) throws Exception {
    InstantSource time = () -> now;
    Clock clock = time.withZone(ZoneOffset.UTC);
    var login = new LoginService(folder, service.address(), clock);
    var options = new InvoiceHttpServer.Options(null, token, TestTls.server(), login);
    return InvoiceHttpServer.start("127.0.0.1", 0, options);
  }

  @Test
  @DisplayName("a sign-in opens the page that the owner wanted, with a token as a cookie")
  void should_set_the_token_when_the_sign_in_succeeds() throws Exception {
    var start = ask("/login?to=" + encoded("/tools?a=%20b"));
    var query = query(start);
    var back = comeBack(start, "the-code", cookies(start));

    assertEquals(303, start.statusCode());
    assertTrue(location(start).startsWith("https://localhost:8453/auth?"));
    assertEquals("erechnung", query.get("client_id"));
    assertEquals(base() + "/login/callback", query.get("redirect_uri"));
    assertEquals("/tools?a=%20b", location(back));
    var sent = service.exchanges.getFirst();
    assertEquals(query.get("redirect_uri"), sent.get("redirect_uri"));
    var digest =
        MessageDigest.getInstance("SHA-256")
            .digest(sent.get("code_verifier").getBytes(StandardCharsets.UTF_8));
    assertEquals(
        query.get("code_challenge"),
        Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
    var cookie = back.headers().allValues("set-cookie").getLast();
    assertTrue(cookie.startsWith("__Host-erechnung-login-token=the-token; "));
    for (var part : List.of("HttpOnly", "Secure", "SameSite=Lax", "Path=/")) {
      assertTrue(cookie.contains(part));
    }
    assertEquals(200, ask(DATA, "Cookie", cookies(back)).statusCode());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://example.org",
        "//example.org",
        "/\\example.org",
        "/.//example.org",
        "/a/..//example.org",
        "/a\r\nX-Header: b",
        "/login?to=/login"
      })
  @DisplayName("the sign-in goes back only to a page of this API")
  void should_open_the_start_page_when_the_wanted_page_is_foreign(String wanted) throws Exception {
    var start = ask("/login?to=" + encoded(wanted));

    assertEquals("/", location(comeBack(start, "the-code", cookies(start))));
  }

  @Test
  @DisplayName("localhost leads to the address that the login service knows")
  void should_redirect_when_the_browser_uses_localhost() throws Exception {
    var answer = ask("/login?to=/tools", "Host", "localhost:" + server.port());

    assertEquals(base() + "/login?to=%2Ftools", location(answer));
  }

  @Test
  @DisplayName("an answer that this browser did not ask for is refused")
  void should_refuse_when_the_state_or_the_code_is_foreign() throws Exception {
    var start = ask("/login");
    var state = query(start).get("state");
    var own = cookies(start);
    var damaged = cookies(start).split("=")[0] + "=%%%";
    var refused =
        List.of(
            comeBack(start, "the-code", "a=b"),
            comeBack(start, "the-code", damaged),
            ask("/login/callback?code=the-code&state=other", "Cookie", own),
            ask("/login/callback?error=denied&state=" + state, "Cookie", own),
            comeBack(start, "old", own));

    for (var answer : refused) {
      assertEquals(400, answer.statusCode());
      assertFalse(answer.headers().allValues("set-cookie").toString().contains("the-token"));
    }
  }

  @Test
  @DisplayName("two tabs sign in, and only the three newest open sign-ins stay")
  void should_keep_a_cookie_for_each_tab() throws Exception {
    var first = ask("/login?to=/a");
    var second = ask("/login?to=/b");
    var both = cookies(first) + "; " + cookies(second);

    assertEquals("/a", location(comeBack(first, "the-code", both)));
    assertEquals("/b", location(comeBack(second, "the-code", both)));

    var steps =
        IntStream.range(0, 4)
            .mapToObj(number -> "__Host-erechnung-login-step-" + number + "=x")
            .collect(Collectors.joining("; "));
    var dropped =
        ask("/login", "Cookie", steps).headers().allValues("set-cookie").stream()
            .filter(line -> line.contains("Max-Age=0"))
            .map(line -> line.split("=")[0])
            .toList();
    assertEquals(
        List.of("__Host-erechnung-login-step-0", "__Host-erechnung-login-step-1"), dropped);
  }

  @Test
  @DisplayName("each request needs a sign-in, except for the health")
  void should_refuse_a_request_when_nobody_is_signed_in() throws Exception {
    var refused = ask(DATA);
    var page = ask("/tools?a=b", "Accept", "text/html");

    assertEquals(401, refused.statusCode());
    assertEquals("Bearer", refused.headers().firstValue("WWW-Authenticate").orElse(""));
    assertTrue(refused.body().contains("/login"));
    assertEquals(401, ask(DATA, "Cookie", "__Host-erechnung-login-token=other").statusCode());
    assertEquals(200, ask("/health").statusCode());
    assertEquals(401, post("/health", "Accept", "*/*").statusCode());
    assertEquals(401, post("/invoices", "Accept", "*/*").statusCode());
    assertEquals("/login?to=%2Ftools%3Fa%3Db", location(page));
    assertEquals(405, post("/login", "Accept", "*/*").statusCode());
  }

  @Test
  @DisplayName("the start page says that the owner is signed in and links to the sign-out")
  void should_show_the_sign_out_when_the_owner_is_signed_in() throws Exception {
    var page = ask("/", "Cookie", signIn());

    assertEquals(200, page.statusCode());
    assertTrue(page.body().contains("<a href=\"https://localhost:8453\">"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://127.0.0.1:1", "https://example.org", "null"})
  @DisplayName("another site cannot send a request that changes something")
  void should_refuse_a_change_when_the_origin_is_foreign(String origin) throws Exception {
    var signedIn = signIn();

    assertEquals(403, post("/invoices", "Cookie", signedIn, "Origin", origin).statusCode());
    assertEquals(400, post("/invoices", "Cookie", signedIn, "Origin", base()).statusCode());
    assertEquals(403, ask(DATA, "Cookie", signedIn, "Host", "example.org").statusCode());
    assertEquals(403, ask("/login", "Host", "example.org").statusCode());
  }

  @Test
  @DisplayName("a sign-out counts within a minute, and one question serves a minute")
  void should_ask_once_a_minute_when_a_browser_is_signed_in() throws Exception {
    var signedIn = signIn();
    ask(DATA, "Cookie", signedIn);
    service.active = false;
    now = now.plusSeconds(59);

    assertEquals(200, ask(DATA, "Cookie", signedIn).statusCode());
    assertEquals(1, service.questions);

    now = now.plusSeconds(1);
    assertEquals(401, ask(DATA, "Cookie", signedIn).statusCode());
  }

  @Test
  @DisplayName("a silent login service lets nobody in, and the answer says so")
  void should_answer_503_when_the_login_service_is_silent() throws Exception {
    var signedIn = signIn();
    service.close();
    var refused = ask(DATA, "Cookie", signedIn);
    var page = ask("/login", "Accept", "text/html");

    assertEquals(503, refused.statusCode());
    assertTrue(refused.body().contains("login service"));
    assertEquals(503, page.statusCode());
    assertTrue(page.body().contains("make run"));
  }

  @Test
  @DisplayName("a login service that hangs holds one request and not the next ones")
  void should_answer_at_once_when_the_login_service_hung_a_moment_ago() throws Exception {
    try (var hanging = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
      var login =
          new LoginService(
              folder,
              "https://127.0.0.1:" + hanging.getLocalPort(),
              Clock.fixed(now, ZoneOffset.UTC));
      assertThrows(LoginService.SilentException.class, login::check);

      assertTimeout(
          Duration.ofSeconds(1),
          () -> assertThrows(LoginService.SilentException.class, () -> login.isActive("a")));
    }
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"a\r\nX-Evil: 1", ""})
  @DisplayName("a token that is no token goes into no header")
  void should_answer_503_when_the_answer_has_no_token(String token) throws Exception {
    service.token = token;
    var start = ask("/login");

    assertEquals(503, comeBack(start, "the-code", cookies(start)).statusCode());
  }

  @Test
  @DisplayName("a program uses the token file, and a browser the sign-in")
  void should_take_either_of_the_two_when_there_is_a_token_file() throws Exception {
    server.close();
    server = start(TOKEN);

    assertEquals(200, ask(DATA, "Authorization", "Bearer " + TOKEN).statusCode());
    assertEquals(401, ask(DATA, "Authorization", "Bearer x").statusCode());
    assertEquals(200, ask(DATA, "Cookie", signIn()).statusCode());
  }

  @Test
  @DisplayName("the login service has an https address")
  void should_refuse_an_address_when_it_is_not_https() {
    assertThrows(
        IllegalArgumentException.class, () -> new LoginService(folder, "http://127.0.0.1:1"));
  }

  private String base() {
    return "https://127.0.0.1:" + server.port();
  }

  private String signIn() throws Exception {
    var start = ask("/login");
    return cookies(comeBack(start, "the-code", cookies(start)));
  }

  private HttpResponse<String> comeBack(HttpResponse<String> start, String code, String cookies)
      throws Exception {
    var state = query(start).get("state");
    return ask("/login/callback?code=" + code + "&state=" + state, "Cookie", cookies);
  }

  private HttpResponse<String> ask(String target, String... headers) throws Exception {
    return send(HttpRequest.newBuilder(URI.create(base() + target)), headers);
  }

  private HttpResponse<String> post(String target, String... headers) throws Exception {
    var body = HttpRequest.BodyPublishers.ofString("{}");
    var request = HttpRequest.newBuilder(URI.create(base() + target)).POST(body);
    return send(request.header("Content-Type", "application/json"), headers);
  }

  private HttpResponse<String> send(HttpRequest.Builder request, String... headers)
      throws Exception {
    if (headers.length > 0) {
      request.headers(headers);
    }
    return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private static String location(HttpResponse<String> answer) {
    return answer.headers().firstValue("Location").orElse("");
  }

  private static Map<String, String> query(HttpResponse<String> answer) {
    return FakeLoginService.parameters(URI.create(location(answer)).getRawQuery());
  }

  /** What the browser sends next. */
  private static String cookies(HttpResponse<String> answer) {
    return answer.headers().allValues("set-cookie").stream()
        .map(line -> line.split(";")[0])
        .collect(Collectors.joining("; "));
  }

  private static String encoded(String text) {
    return URLEncoder.encode(text, StandardCharsets.UTF_8);
  }
}
