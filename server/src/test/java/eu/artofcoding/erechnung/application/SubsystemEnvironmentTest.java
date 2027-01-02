package eu.artofcoding.erechnung.application;

// id: ADR-0010

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.application.http.TestTls;
import eu.artofcoding.erechnung.domain.support.Configuration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SubsystemEnvironmentTest {

  @TempDir Path folder;

  @Test
  @DisplayName("without ORGME_SUBSYSTEM_DIR the server keeps paths of the machine and no token")
  void should_keep_the_standalone_mode_when_no_variable_is_set() throws Exception {
    var environment = SubsystemEnvironment.from(Map.of());
    TestTls.copyInto(folder.resolve("tls"));
    var options = environment.serverOptions(folder);

    assertFalse(environment.subsystemMode());
    assertNull(options.dataFolder());
    assertNull(options.token());
  }

  @Test
  @DisplayName("subsystem mode creates the data folder and the token file and listens on 8082")
  void should_create_folder_and_token_when_both_variables_are_set() throws Exception {
    var data = folder.resolve("erechnung");
    TestTls.copyInto(data.resolve("tls"));
    var environment =
        SubsystemEnvironment.from(
            Map.of(
                "ORGME_SUBSYSTEM_DIR", data.toString(),
                "ORGME_TOKEN_FILE", data.resolve("token").toString()));
    var options = environment.serverOptions();

    assertTrue(environment.subsystemMode());
    assertEquals(8082, SubsystemEnvironment.SUBSYSTEM_PORT);
    assertEquals("127.0.0.1", SubsystemEnvironment.SUBSYSTEM_HOST);
    assertEquals(data.toRealPath(), options.dataFolder().root());
    assertEquals(options.token() + "\n", Files.readString(data.resolve("token")));
  }

  @Test
  @DisplayName("only an API that runs alone has a login service")
  void should_use_the_login_service_when_there_is_no_data_folder() {
    var login = Map.of("ORGME_LOGIN_CLIENT_DIR", "/login-client");
    var subsystem =
        Map.of("ORGME_LOGIN_CLIENT_DIR", "/login-client", "ORGME_SUBSYSTEM_DIR", "/data");

    assertNotNull(SubsystemEnvironment.from(login).loginService());
    assertNull(SubsystemEnvironment.from(subsystem).loginService());
    assertNull(SubsystemEnvironment.from(Map.of()).loginService());
  }

  @Test
  @DisplayName(
      "subsystem mode reads erechnung.properties of the data folder and resolves its paths there")
  void should_resolve_configured_paths_in_the_data_folder_when_subsystem_mode_is_on()
      throws Exception {
    TestTls.copyInto(folder.resolve("tls"));
    Files.writeString(
        folder.resolve("erechnung.properties"),
        "erechnung.book.path=mandant.xlsx\nerechnung.outboundInvoice.path=/srv/pdf\n");
    SubsystemEnvironment.from(Map.of("ORGME_SUBSYSTEM_DIR", folder.toString())).serverOptions();

    assertEquals(folder.toRealPath().resolve("mandant.xlsx"), Configuration.bookPath());
    assertEquals(Path.of("/srv/pdf"), Configuration.outboundInvoicePath());
  }

  @Test
  @DisplayName("without the TLS files the server does not start")
  void should_refuse_to_start_when_the_tls_files_are_missing() {
    var environment = SubsystemEnvironment.from(Map.of("ORGME_SUBSYSTEM_DIR", folder.toString()));

    org.junit.jupiter.api.Assertions.assertThrows(
        java.io.IOException.class, environment::serverOptions);
  }
}
