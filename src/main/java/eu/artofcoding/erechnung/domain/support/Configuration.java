package eu.artofcoding.erechnung.domain.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Reads {@code erechnung.properties} from the classpath, then overlays a file
 * of the same name in the working directory. Callers use it for the tenant
 * workbook and the directory of visual invoice PDFs.
 */
public final class Configuration {

    private static final Logger LOGGER = LoggerFactory.getLogger(Configuration.class);

    private static final Properties PROPERTIES;

    static {
        try (var propsFromResources = Configuration.class.getResourceAsStream("/erechnung.properties")) {
            PROPERTIES = merge(propsFromResources, Path.of("erechnung.properties"));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private Configuration() {
        throw new AssertionError();
    }

    /**
     * Classpath entries first, then keys from {@code userPropsPath} when that file exists.
     * A missing classpath stream is logged and does not stop the working-directory file from loading.
     */
    static Properties merge(InputStream classpathProps, Path userPropsPath) throws IOException {
        var properties = new Properties();
        if (null != classpathProps) {
            try (var reader = new InputStreamReader(classpathProps, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } else {
            LOGGER.error("erechnung.properties not found in classpath");
        }
        if (userPropsPath != null && Files.exists(userPropsPath)) {
            var userProperties = new Properties();
            try (var inputStream = Files.newInputStream(userPropsPath);
                 var reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
                userProperties.load(reader);
            } catch (IOException e) {
                throw new IllegalStateException("Could not read " + userPropsPath.toAbsolutePath(), e);
            }
            properties.putAll(userProperties);
        }
        return properties;
    }

    /**
     * Tenant workbook from {@code erechnung.book.path}.
     */
    public static Path bookPath() {
        return requiredPath("erechnung.book.path");
    }

    /**
     * Directory of visual invoice PDFs from {@code erechnung.outboundInvoice.path}.
     */
    public static Path outboundInvoicePath() {
        return requiredPath("erechnung.outboundInvoice.path");
    }

    private static Path requiredPath(String key) {
        var value = get(key);
        if (value.isBlank()) {
            throw new IllegalStateException(key + " is not set. Add it to erechnung.properties.");
        }
        return Path.of(value);
    }

    private static String get(Object key) {
        return (String) getOrDefault(key, "");
    }

    private static String getOrDefault(Object key, Object defaultValue) {
        return (String) PROPERTIES.getOrDefault(key, defaultValue);
    }

}
