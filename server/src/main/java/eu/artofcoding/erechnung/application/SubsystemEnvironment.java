package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.application.http.DataFolder;
import eu.artofcoding.erechnung.application.http.InvoiceHttpServer;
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
 */
record SubsystemEnvironment(Path dataFolder, Path tokenFile) {

    /** The fixed port of E-Rechnung in the OrgMe contract. */
    static final int SUBSYSTEM_PORT = 8082;

    static final String SUBSYSTEM_HOST = "127.0.0.1";

    static SubsystemEnvironment from(Map<String, String> environment) {
        return new SubsystemEnvironment(
                pathOf(environment.get("ORGME_SUBSYSTEM_DIR")),
                pathOf(environment.get("ORGME_TOKEN_FILE")));
    }

    boolean subsystemMode() {
        return dataFolder != null;
    }

    /**
     * Creates the data folder and the token file when they are missing, and points the
     * configuration at the data folder.
     */
    InvoiceHttpServer.Options serverOptions() throws IOException {
        DataFolder folder = null;
        if (dataFolder != null) {
            folder = DataFolder.of(dataFolder, tokenFile);
            Configuration.useDataFolder(folder.root());
        }
        var token = tokenFile == null ? null : TokenFile.loadOrCreate(tokenFile);
        return new InvoiceHttpServer.Options(folder, token);
    }

    private static Path pathOf(String value) {
        return value == null || value.isBlank() ? null : Path.of(value);
    }
}
