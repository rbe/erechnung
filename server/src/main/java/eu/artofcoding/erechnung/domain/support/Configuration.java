package eu.artofcoding.erechnung.domain.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads {@code erechnung.properties} from the classpath, then overlays a file of the same name in
 * the working directory. Callers use it for the tenant workbook and the directory of visual invoice
 * PDFs.
 */
public final class Configuration {

    private static final Logger LOGGER = LoggerFactory.getLogger(Configuration.class);

    private static final Properties PROPERTIES;

    static {
        PROPERTIES = new Properties();
        try (var classpath = Configuration.class.getResourceAsStream("/erechnung.properties")) {
            loadInto(PROPERTIES, classpath, Path.of("erechnung.properties"));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read erechnung.properties", e);
        }
    }

    private static volatile Path dataFolder;

    private Configuration() {
        throw new AssertionError();
    }

    /**
     * Subsystem mode (docs/adr/ADR-0010.md rule 4): reads {@code erechnung.properties} of {@code
     * folder} in place of the file in the working directory, and resolves a relative path of that
     * file against {@code folder}.
     */
    public static synchronized void useDataFolder(Path folder) {
        var fresh = new Properties();
        try (var classpath = Configuration.class.getResourceAsStream("/erechnung.properties")) {
            loadInto(fresh, classpath, folder.resolve("erechnung.properties"));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read erechnung.properties", e);
        }
        PROPERTIES.clear();
        PROPERTIES.putAll(fresh);
        dataFolder = folder;
    }

    /**
     * Loads the classpath file, then overlays {@code userFile} when that file exists. A missing
     * classpath resource is not an error: the working-directory file is the documented override,
     * and a run that has it must not log an error for the default.
     */
    static void loadInto(Properties target, InputStream classpath, Path userFile)
            throws IOException {
        var userPresent = userFile != null && Files.isRegularFile(userFile);
        if (classpath != null) {
            try (var reader = new InputStreamReader(classpath, StandardCharsets.UTF_8)) {
                target.load(reader);
            }
        } else if (userPresent) {
            LOGGER.debug("No classpath erechnung.properties; using {}", userFile.toAbsolutePath());
        } else {
            LOGGER.debug("erechnung.properties not found in classpath");
        }
        if (!userPresent) {
            return;
        }
        var userProperties = new Properties();
        try (var inputStream = Files.newInputStream(userFile);
                var reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            userProperties.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + userFile.toAbsolutePath(), e);
        }
        target.putAll(userProperties);
    }

    /** Tenant workbook from {@code erechnung.book.path}. */
    public static Path bookPath() {
        return requiredPath("erechnung.book.path");
    }

    /** Directory of visual invoice PDFs from {@code erechnung.outboundInvoice.path}. */
    public static Path outboundInvoicePath() {
        return requiredPath("erechnung.outboundInvoice.path");
    }

    private static Path requiredPath(String key) {
        var value = get(key);
        if (value.isBlank()) {
            throw new IllegalStateException(key + " is not set. Add it to erechnung.properties.");
        }
        var path = Path.of(value);
        var folder = dataFolder;
        return folder == null || path.isAbsolute() ? path : folder.resolve(path);
    }

    private static String get(Object key) {
        return (String) getOrDefault(key, "");
    }

    private static String getOrDefault(Object key, Object defaultValue) {
        return (String) PROPERTIES.getOrDefault(key, defaultValue);
    }
}
