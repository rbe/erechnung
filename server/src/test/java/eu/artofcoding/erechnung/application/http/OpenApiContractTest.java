package eu.artofcoding.erechnung.application.http;

// id: ADR-0007

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OpenApiContractTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("shared contract examples match the OpenAPI document")
    void should_accept_shared_examples_when_they_match_the_spec() throws Exception {
        var validator = OpenApiValidator.load();
        for (var item : cases()) {
            if (!requestValid(item)) {
                continue;
            }
            var name = item.get("name").asText();
            assertEquals(
                    java.util.List.of(),
                    validator.requestFailures(
                            item.get("path").asText(),
                            item.get("method").asText(),
                            item.get("request")),
                    name);
            assertEquals(
                    java.util.List.of(),
                    validator.responseFailures(
                            item.get("path").asText(),
                            item.get("method").asText(),
                            item.get("status").asInt(),
                            item.get("response")),
                    name);
        }
    }

    @Test
    @DisplayName("shared contract examples that break the document are rejected")
    void should_reject_shared_examples_when_they_do_not_match_the_spec() throws Exception {
        var validator = OpenApiValidator.load();
        var rejected = 0;
        for (var item : cases()) {
            if (requestValid(item)) {
                continue;
            }
            rejected++;
            assertFalse(
                    validator
                            .requestFailures(
                                    item.get("path").asText(),
                                    item.get("method").asText(),
                                    item.get("request"))
                            .isEmpty(),
                    item.get("name").asText());
        }
        assertEquals(6, rejected);
    }

    @Test
    @DisplayName("the OpenAPI document is packed for the server")
    void should_pack_the_openapi_document_when_resources_are_built() {
        assertNotNull(OpenApiValidator.class.getClassLoader().getResource("openapi.json"));
    }

    private static boolean requestValid(com.fasterxml.jackson.databind.JsonNode item) {
        return !item.has("requestValid") || item.get("requestValid").asBoolean();
    }

    private static com.fasterxml.jackson.databind.JsonNode cases() throws Exception {
        return MAPPER.readTree(Files.readString(root().resolve("shared/contract/cases.json")));
    }

    private static Path root() {
        var dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException(
                    "repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }
}
