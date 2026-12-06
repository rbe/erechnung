package eu.artofcoding.erechnung.application.http;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * The version of the JAR, from the resource that the build writes (docs/adr/ADR-0010.md rule 1).
 */
final class BuildVersion {

    private static final String RESOURCE = "/erechnung-version.properties";

    private BuildVersion() {
        throw new AssertionError();
    }

    static String current() {
        try (var stream = BuildVersion.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException(RESOURCE + " is missing from the build");
            }
            var properties = new Properties();
            properties.load(stream);
            return properties.getProperty("version", "").strip();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + RESOURCE, e);
        }
    }
}
