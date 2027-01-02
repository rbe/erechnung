package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.application.http.DataFolder;
import eu.artofcoding.erechnung.application.http.InvoiceHttpServer;
import eu.artofcoding.erechnung.application.http.LoginService;
import eu.artofcoding.erechnung.application.http.TlsCertificate;
import eu.artofcoding.erechnung.application.http.TokenFile;
import eu.artofcoding.erechnung.domain.support.Configuration;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/**
 * The variables that OrgMe sets for a subsystem (rule 12 of rbe/orgme-contract,
 * docs/adr/ADR-0010.md rules 3 and 4).
 *
 * @param dataFolder {@code ORGME_SUBSYSTEM_DIR}, or {@code null}
 * @param tokenFile {@code ORGME_TOKEN_FILE}, or {@code null}
 * @param loginFolder {@code ORGME_LOGIN_CLIENT_DIR}, or {@code null} without a login service
 * @param loginAddress {@code ORGME_LOGIN_URL}, or {@code null} for the address of make run
 */
record SubsystemEnvironment(
    Path dataFolder, Path tokenFile, Path loginFolder, String loginAddress) {

  /** The fixed port of E-Rechnung in the OrgMe contract. */
  static final int SUBSYSTEM_PORT = 8082;

  static final String SUBSYSTEM_HOST = "127.0.0.1";

  static SubsystemEnvironment from(Map<String, String> environment) {
    return new SubsystemEnvironment(
        pathOf(environment.get("ORGME_SUBSYSTEM_DIR")),
        pathOf(environment.get("ORGME_TOKEN_FILE")),
        pathOf(environment.get("ORGME_LOGIN_CLIENT_DIR")),
        environment.get("ORGME_LOGIN_URL"));
  }

  boolean subsystemMode() {
    return dataFolder != null;
  }

  /**
   * Creates the data folder and the token file when they are missing, points the configuration at
   * the data folder, and loads the certificate and key from the folder {@code tls} of the data
   * folder. Without a data folder that folder is {@code tls} in the working directory.
   */
  InvoiceHttpServer.Options serverOptions() throws IOException {
    return serverOptions(Path.of("").toAbsolutePath());
  }

  /** Same as {@link #serverOptions()}, with {@code workingFolder} as the working directory. */
  InvoiceHttpServer.Options serverOptions(Path workingFolder) throws IOException {
    DataFolder folder = null;
    if (dataFolder != null) {
      folder = DataFolder.of(dataFolder, tokenFile);
      Configuration.useDataFolder(folder.root());
    }
    var token = tokenFile == null ? null : TokenFile.loadOrCreate(tokenFile);
    var tlsFolder =
        folder == null
            ? workingFolder.resolve(DataFolder.TLS_FOLDER)
            : folder.root().resolve(DataFolder.TLS_FOLDER);
    return new InvoiceHttpServer.Options(
        folder, token, TlsCertificate.load(tlsFolder), loginService());
  }

  /** In subsystem mode only OrgMe asks, with the token, so no browser signs in. */
  LoginService loginService() {
    return subsystemMode() || loginFolder == null
        ? null
        : new LoginService(loginFolder, loginAddress);
  }

  private static Path pathOf(String value) {
    return value == null || value.isBlank() ? null : Path.of(value);
  }
}
