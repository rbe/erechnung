// id: ADR-0007
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdtempSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { requestFailures, responseFailures } from "../src/validate.mjs";

const root = fileURLToPath(new URL("..", import.meta.url));
const cases = JSON.parse(readFileSync(new URL("../contract/cases.json", import.meta.url), "utf8"));

test("shared contract examples match the OpenAPI document", () => {
  for (const item of cases) {
    if (item.requestValid === false) {
      continue;
    }
    assert.deepEqual(requestFailures(item.path, item.method, item.request), [], item.name);
    assert.deepEqual(
      responseFailures(item.path, item.method, item.status, item.response),
      [],
      item.name,
    );
  }
});

test("shared contract examples that break the document are rejected", () => {
  const rejected = cases.filter((item) => item.requestValid === false);
  assert.equal(rejected.length, 5);
  for (const item of rejected) {
    assert.ok(requestFailures(item.path, item.method, item.request).length > 0, item.name);
  }
});

test("generated types match the OpenAPI document", () => {
  const dir = mkdtempSync(join(tmpdir(), "erechnung-types-"));
  const out = join(dir, "generated.ts");
  execFileSync(join(root, "node_modules/.bin/openapi-typescript"), ["openapi.json", "-o", out], {
    cwd: root,
  });
  assert.equal(readFileSync(out, "utf8"), readFileSync(join(root, "src/generated.ts"), "utf8"));
});
