package eu.artofcoding.erechnung.domain;

// id: ADR-0001

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DomainDependencyTest {

    @Test
    @DisplayName("domain sources do not import the application package")
    void should_not_import_application_when_domain_sources_are_scanned() throws Exception {
        var domain = Path.of("server/src/main/java/eu/artofcoding/erechnung/domain");
        var offenders = new ArrayList<String>();
        try (var files = Files.walk(domain)) {
            for (var file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                var text = Files.readString(file);
                if (text.contains("eu.artofcoding.erechnung.application")) {
                    offenders.add(
                            domain.getParent().relativize(file).toString().replace('\\', '/'));
                }
            }
        }
        assertEquals(List.of(), offenders);
    }
}
