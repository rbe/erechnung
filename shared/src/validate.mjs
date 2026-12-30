import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

/**
 * Checks JSON bodies against shared/openapi.json.
 * The Java class OpenApiValidator accepts the same schema subset.
 */

const SCHEMA_KEYWORDS = new Set([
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
  "items",
]);

const spec = JSON.parse(
  readFileSync(fileURLToPath(new URL("../openapi.json", import.meta.url)), "utf8"),
);

export class ContractError extends Error {
  constructor(failures) {
    super(failures.join("; "));
    this.name = "ContractError";
    this.failures = failures;
  }
}

export function validateRequest(path, method, body) {
  const failures = requestFailures(path, method, body);
  if (failures.length > 0) {
    throw new ContractError(failures);
  }
}

export function validateResponse(path, method, status, body) {
  const failures = responseFailures(path, method, status, body);
  if (failures.length > 0) {
    throw new ContractError(failures);
  }
}

export function requestFailures(path, method, body) {
  const schema = operation(path, method).requestBody?.content?.["application/json"]?.schema;
  if (!schema) {
    throw new ContractError([`operation ${method} ${path} has no JSON request schema`]);
  }
  return schemaFailures(schema, body, "$");
}

export function responseFailures(path, method, status, body) {
  let response = operation(path, method).responses?.[String(status)];
  if (!response) {
    return [`no response ${status} for ${method} ${path}`];
  }
  response = resolve(response);
  const schema = response.content?.["application/json"]?.schema;
  if (!schema) {
    throw new ContractError([`response ${status} for ${path} has no JSON schema`]);
  }
  return schemaFailures(schema, body, "$");
}

function operation(path, method) {
  const item = spec.paths?.[path]?.[method.toLowerCase()];
  if (!item) {
    throw new ContractError([`no ${method} operation at ${path}`]);
  }
  return item;
}

function schemaFailures(schema, value, pointer) {
  const resolved = resolve(schema);
  assertSupported(resolved);
  const failures = [];
  switch (resolved.type) {
    case "object":
      validateObject(resolved, value, pointer, failures);
      break;
    case "string":
      validateString(resolved, value, pointer, failures);
      break;
    case "boolean":
      if (typeof value !== "boolean") {
        failures.push(`${pointer} must be a boolean`);
      }
      break;
    case "integer":
      if (typeof value !== "number" || !Number.isInteger(value)) {
        failures.push(`${pointer} must be an integer`);
      }
      break;
    case "number":
      if (typeof value !== "number" || !Number.isFinite(value)) {
        failures.push(`${pointer} must be a number`);
      }
      break;
    case "array":
      if (!Array.isArray(value)) {
        failures.push(`${pointer} must be an array`);
      } else {
        value.forEach((item, index) => {
          failures.push(...schemaFailures(resolved.items, item, `${pointer}[${index}]`));
        });
      }
      break;
    default:
      throw new ContractError([`unsupported schema type ${resolved.type}`]);
  }
  return failures;
}

function validateObject(schema, value, pointer, failures) {
  if (value === null || typeof value !== "object" || Array.isArray(value)) {
    failures.push(`${pointer} must be an object`);
    return;
  }
  const properties = schema.properties ?? {};
  for (const name of schema.required ?? []) {
    if (!Object.prototype.hasOwnProperty.call(value, name) || value[name] === null) {
      failures.push(`${pointer}.${name} is required`);
    }
  }
  const additional = schema.additionalProperties;
  if (additional !== undefined && typeof additional !== "boolean") {
    throw new ContractError(["unsupported additionalProperties schema"]);
  }
  for (const key of Object.keys(value)) {
    if (Object.prototype.hasOwnProperty.call(properties, key)) {
      if (value[key] === null) {
        continue;
      }
      failures.push(...schemaFailures(properties[key], value[key], `${pointer}.${key}`));
    } else if (additional === false) {
      failures.push(`${pointer}.${key} is not allowed`);
    }
  }
}

function validateString(schema, value, pointer, failures) {
  if (typeof value !== "string") {
    failures.push(`${pointer} must be a string`);
    return;
  }
  if (typeof schema.minLength === "number" && value.length < schema.minLength) {
    failures.push(`${pointer} must be at least ${schema.minLength} characters`);
  }
}

function resolve(schema) {
  if (schema && schema.$ref) {
    if (!schema.$ref.startsWith("#/")) {
      throw new ContractError([`external ref ${schema.$ref}`]);
    }
    let node = spec;
    for (const part of schema.$ref.slice(2).split("/")) {
      node = node?.[part];
    }
    if (!node) {
      throw new ContractError([`unresolved ${schema.$ref}`]);
    }
    return resolve(node);
  }
  return schema;
}

function assertSupported(schema) {
  for (const key of Object.keys(schema)) {
    if (!SCHEMA_KEYWORDS.has(key)) {
      throw new ContractError([`unsupported schema keyword ${key}`]);
    }
  }
}
