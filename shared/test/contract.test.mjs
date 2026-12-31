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
  assert.equal(rejected.length, 6);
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

// id: ADR-0010
test("the file list of subsystem mode matches the OpenAPI document", () => {
  const listed = {
    files: [{ name: "rechnungen/2026-001.pdf", size: 1024, modified: "2026-12-06T12:00:00Z" }],
  };
  assert.deepEqual(responseFailures("/files", "get", 200, listed), []);
  assert.ok(responseFailures("/files", "get", 200, { files: [{ name: "a.pdf" }] }).length > 0);
  assert.ok(responseFailures("/files", "get", 200, { files: "a.pdf" }).length > 0);
});

// id: ADR-0010
test("an error answer has the error body of the OrgMe contract", () => {
  assert.deepEqual(responseFailures("/files/{name}", "put", 413, { error: "too large" }), []);
  assert.ok(responseFailures("/invoices/check", "post", 400, { message: "old shape" }).length > 0);
});

// id: ADR-2026-12-30-7fx
test("the invoice list matches the OpenAPI document", () => {
  const listed = {
    total: 2,
    next: 1,
    invoices: [{ number: "1010002", sent: false, buyer: "Muster GmbH", gross: 119.5 }],
  };
  assert.deepEqual(responseFailures("/invoices", "get", 200, listed), []);
  listed.invoices[0].gross = "119.5";
  assert.ok(responseFailures("/invoices", "get", 200, listed).length > 0);
});

// id: ADR-0011
test("the sent mark and the delete of an invoice match the OpenAPI document", () => {
  const mark = { number: "1010001", sent: true };
  assert.deepEqual(responseFailures("/invoices/{number}/sent", "post", 200, mark), []);
  assert.ok(responseFailures("/invoices/{number}/sent", "post", 200, { number: "1010001" }).length > 0);
  assert.deepEqual(responseFailures("/invoices/{number}", "delete", 409, { error: "sent" }), []);
  assert.deepEqual(responseFailures("/invoices/{number}", "delete", 404, { error: "unknown" }), []);
});
