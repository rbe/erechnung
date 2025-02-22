package eu.artofcoding.erechnung.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class Configuration {

    private static final Logger LOGGER = LoggerFactory.getLogger(Configuration.class);

    private static final Properties PROPERTIES;

    static {
        PROPERTIES = new Properties();
        try (var propsFromResources = Configuration.class.getResourceAsStream("/erechnung.properties")) {
            loadProperties(propsFromResources);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        var userPropsPath = Path.of("erechnung.properties");
        Properties userProperties = null;
        if (Files.exists(userPropsPath)) {
            try (var inputStream = Files.newInputStream(userPropsPath)) {
                userProperties = new Properties();
                loadProperties(inputStream);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        if (null != userProperties) {
            PROPERTIES.putAll(userProperties);
        }
    }

    private Configuration() {
        throw new AssertionError();
    }

    private static void loadProperties(InputStream propsFromResources) throws IOException {
        if (null != propsFromResources) {
            try (var reader = new InputStreamReader(propsFromResources, StandardCharsets.UTF_8)) {
                Configuration.PROPERTIES.load(reader);
            }
        } else {
            LOGGER.error("erechnung.properties not found in classpath");
        }
    }

    public static Path bookPath() {
        return Path.of(get("erechnung.book.path"));
    }

    public static Path outboundInvoicePath() {
        return Path.of(get("erechnung.outboundInvoice.path"));
    }

    private static String get(Object key) {
        return (String) getOrDefault(key, "");
    }

    private static String getOrDefault(Object key, Object defaultValue) {
        return (String) PROPERTIES.getOrDefault(key, defaultValue);
    }

}
