package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Checks JSON bodies against {@code shared/openapi.json}.
 *
 * <p>The supported schema subset is objects, strings, booleans, integers, and numbers, plus {@code
 * required}, {@code properties}, {@code additionalProperties}, {@code minLength}, and internal
 * {@code $ref}. {@code shared/src/validate.mjs} implements the same subset. A keyword outside that
 * subset is a broken contract, not a failed request.
 */
public final class OpenApiValidator {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final Set<String> SCHEMA_KEYWORDS =
      Set.of(
          "$ref",
          "type",
          "properties",
          "required",
          "additionalProperties",
          "minLength",
          "description",
          "title",
          "example",
          "examples",
          "default",
          "items");

  private final JsonNode spec;

  private OpenApiValidator(JsonNode spec) {
    this.spec = spec;
  }

  /**
   * Loads the shared OpenAPI document from the repository when this process is running in a
   * checkout, and from the classpath copy packed into the JAR otherwise.
   */
  public static OpenApiValidator load() {
    var file = repositorySpec();
    try {
      if (file != null) {
        return new OpenApiValidator(MAPPER.readTree(Files.readString(file)));
      }
      try (var stream = classpathSpec()) {
        if (stream == null) {
          throw new IllegalStateException(
              "OpenAPI spec not found on the classpath or in shared/openapi.json");
        }
        return new OpenApiValidator(MAPPER.readTree(stream));
      }
    } catch (IOException e) {
      throw new IllegalStateException("Could not read the OpenAPI spec", e);
    }
  }

  /**
   * @return failures for the request body; empty when the body matches the operation
   */
  public List<String> requestFailures(String path, String method, JsonNode body) {
    var operation = operation(path, method);
    var schema =
        operation.path("requestBody").path("content").path("application/json").path("schema");
    if (schema.isMissingNode()) {
      throw new IllegalStateException(
          "operation " + method + " " + path + " has no JSON request schema");
    }
    return schemaFailures(schema, body, "$");
  }

  /**
   * @return failures for the response body; empty when the body matches the status
   */
  public List<String> responseFailures(String path, String method, int status, JsonNode body) {
    var response = operation(path, method).path("responses").path(Integer.toString(status));
    if (response.isMissingNode()) {
      return List.of("no response " + status + " for " + method + " " + path);
    }
    response = resolve(response);
    var schema = response.path("content").path("application/json").path("schema");
    if (schema.isMissingNode()) {
      throw new IllegalStateException(
          "response " + status + " for " + path + " has no JSON schema");
    }
    return schemaFailures(schema, body, "$");
  }

  public boolean hasPost(String path) {
    return !spec.path("paths").path(path).path("post").isMissingNode();
  }

  /**
   * @return the arguments of an operation as one JSON Schema: its parameters and the fields of its
   *     body, without a reference into the document
   */
  ObjectNode argumentSchema(String path, String method) {
    var operation = operation(path, method);
    var schema = MAPPER.createObjectNode().put("type", "object");
    var properties = schema.putObject("properties");
    var required = schema.putArray("required");
    var ofThePath = spec.path("paths").path(path).path("parameters");
    for (var parameters : List.of(ofThePath, operation.path("parameters"))) {
      for (var parameter : parameters) {
        var name = parameter.get("name").asText();
        properties.set(name, parameterSchema(parameter));
        if (parameter.path("required").asBoolean()) {
          required.add(name);
        }
      }
    }
    var body =
        inlined(
            operation.path("requestBody").path("content").path("application/json").path("schema"));
    body.path("properties")
        .fields()
        .forEachRemaining(f -> properties.set(f.getKey(), f.getValue()));
    body.path("required").forEach(required::add);
    return schema;
  }

  private ObjectNode parameterSchema(JsonNode parameter) {
    var schema = ((ObjectNode) inlined(parameter.get("schema")));
    if (parameter.has("description")) {
      schema.set("description", parameter.get("description"));
    }
    return schema;
  }

  /** A copy of {@code schema} with each reference replaced. */
  private JsonNode inlined(JsonNode schema) {
    var resolved = resolve(schema).deepCopy();
    if (resolved instanceof ObjectNode object) {
      object.fields().forEachRemaining(field -> field.setValue(inlined(field.getValue())));
    }
    return resolved;
  }

  private JsonNode operation(String path, String method) {
    var operation = spec.path("paths").path(path).path(method.toLowerCase());
    if (operation.isMissingNode()) {
      throw new IllegalStateException("no " + method + " operation at " + path);
    }
    return operation;
  }

  private List<String> schemaFailures(JsonNode schema, JsonNode value, String pointer) {
    var resolved = resolve(schema);
    assertSupported(resolved);
    var failures = new ArrayList<String>();
    var type = requiredText(resolved, "type");
    switch (type) {
      case "object" -> validateObject(resolved, value, pointer, failures);
      case "string" -> validateString(resolved, value, pointer, failures);
      case "boolean" -> {
        if (value == null || !value.isBoolean()) {
          failures.add(pointer + " must be a boolean");
        }
      }
      case "integer" -> {
        if (value == null || !value.isIntegralNumber()) {
          failures.add(pointer + " must be an integer");
        }
      }
      case "number" -> {
        if (value == null || !value.isNumber()) {
          failures.add(pointer + " must be a number");
        }
      }
      case "array" -> validateArray(resolved, value, pointer, failures);
      default -> throw new IllegalStateException("unsupported schema type " + type);
    }
    return failures;
  }

  private void validateObject(
      JsonNode schema, JsonNode value, String pointer, List<String> failures) {
    if (value == null || !value.isObject()) {
      failures.add(pointer + " must be an object");
      return;
    }
    var properties = schema.path("properties");
    var required = schema.path("required");
    if (required.isArray()) {
      for (var name : required) {
        var field = name.asText();
        if (!value.has(field) || value.get(field).isNull()) {
          failures.add(pointer + "." + field + " is required");
        }
      }
    }
    var allowAdditional = allowsAdditional(schema);
    var fields = value.fields();
    while (fields.hasNext()) {
      var field = fields.next();
      var property = properties.get(field.getKey());
      if (property != null) {
        if (field.getValue().isNull()) {
          continue;
        }
        failures.addAll(schemaFailures(property, field.getValue(), pointer + "." + field.getKey()));
      } else if (!allowAdditional) {
        failures.add(pointer + "." + field.getKey() + " is not allowed");
      }
    }
  }

  private void validateArray(
      JsonNode schema, JsonNode value, String pointer, List<String> failures) {
    if (value == null || !value.isArray()) {
      failures.add(pointer + " must be an array");
      return;
    }
    for (var index = 0; index < value.size(); index++) {
      failures.addAll(
          schemaFailures(schema.get("items"), value.get(index), pointer + "[" + index + "]"));
    }
  }

  private static void validateString(
      JsonNode schema, JsonNode value, String pointer, List<String> failures) {
    if (value == null || !value.isTextual()) {
      failures.add(pointer + " must be a string");
      return;
    }
    if (schema.has("minLength") && value.asText().length() < schema.get("minLength").asInt()) {
      failures.add(
          pointer + " must be at least " + schema.get("minLength").asInt() + " characters");
    }
  }

  private boolean allowsAdditional(JsonNode schema) {
    if (!schema.has("additionalProperties")) {
      return true;
    }
    var value = schema.get("additionalProperties");
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    throw new IllegalStateException("unsupported additionalProperties schema");
  }

  private JsonNode resolve(JsonNode schema) {
    if (schema != null && schema.has("$ref")) {
      var ref = schema.get("$ref").asText();
      if (!ref.startsWith("#/")) {
        throw new IllegalStateException("external ref " + ref);
      }
      var node = spec;
      for (var part : ref.substring(2).split("/")) {
        node = node.get(part);
        if (node == null) {
          throw new IllegalStateException("unresolved " + ref);
        }
      }
      return resolve(node);
    }
    return schema;
  }

  private static void assertSupported(JsonNode schema) {
    var fields = schema.fieldNames();
    while (fields.hasNext()) {
      var key = fields.next();
      if (!SCHEMA_KEYWORDS.contains(key)) {
        throw new IllegalStateException("unsupported schema keyword " + key);
      }
    }
  }

  private static String requiredText(JsonNode schema, String field) {
    var value = schema.get(field);
    if (value == null || !value.isTextual()) {
      throw new IllegalStateException("schema is missing " + field);
    }
    return value.asText();
  }

  private static Path repositorySpec() {
    var dir = Path.of("").toAbsolutePath();
    while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
      dir = dir.getParent();
    }
    if (dir == null) {
      return null;
    }
    var spec = dir.resolve("shared/openapi.json");
    return Files.isRegularFile(spec) ? spec : null;
  }

  private static InputStream classpathSpec() {
    return OpenApiValidator.class.getClassLoader().getResourceAsStream("openapi.json");
  }
}
