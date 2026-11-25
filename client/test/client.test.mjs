// id: ADR-0007
import assert from "node:assert/strict";
import { test } from "node:test";
import { ErechnungClient, ErechnungClientError } from "../dist/client/src/index.js";

test("does not send a request the spec rejects", async () => {
  let called = false;
  const client = new ErechnungClient("http://127.0.0.1:9", async () => {
    called = true;
    throw new Error("fetch should not run");
  });

  await assert.rejects(
    () => client.createZugferdPdf({ tenantId: "1", customerId: "1" }),
    ErechnungClientError,
  );
  assert.equal(called, false);
});

test("returns the created PDF path when the reply matches the spec", async () => {
  const seen = [];
  const client = new ErechnungClient("http://127.0.0.1:8080", async (url, init) => {
    seen.push({ url: String(url), body: init.body });
    return new Response(JSON.stringify({ pdf: "/data/152567.zugferd.pdf" }), {
      status: 200,
      headers: { "content-type": "application/json" },
    });
  });

  const result = await client.createZugferdPdf({
    tenantId: "1",
    customerId: "1",
    invoiceId: "567",
  });

  assert.equal(result.pdf, "/data/152567.zugferd.pdf");
  assert.equal(seen[0].url, "http://127.0.0.1:8080/invoices");
  assert.deepEqual(JSON.parse(seen[0].body), {
    tenantId: "1",
    customerId: "1",
    invoiceId: "567",
  });
});

test("rejects a reply the spec does not allow", async () => {
  const client = new ErechnungClient("http://127.0.0.1:8080", async () => {
    return new Response(JSON.stringify({ pdf: "/data/out.pdf", extra: true }), { status: 200 });
  });

  await assert.rejects(
    () => client.createZugferdPdf({ tenantId: "1", customerId: "1", invoiceId: "567" }),
    ErechnungClientError,
  );
});

test("surfaces an error document from the server", async () => {
  const client = new ErechnungClient("http://127.0.0.1:8080", async () => {
    return new Response(JSON.stringify({ message: "Invoice PDF not found" }), { status: 400 });
  });

  await assert.rejects(
    () => client.checkZugferdPdf({ file: "/data/missing.pdf" }),
    (error) => error instanceof ErechnungClientError && error.status === 400 && error.message === "Invoice PDF not found",
  );
});

test("check, extract, pdfa, and the writer template use their operations", async () => {
  const paths = [];
  const client = new ErechnungClient("http://127.0.0.1:8080/", async (url) => {
    paths.push(new URL(url).pathname);
    const path = new URL(url).pathname;
    const body = {
      "/invoices/extract": { extracted: false, xml: "" },
      "/invoices/check": { valid: true, report: "" },
      "/invoices/pdfa": { target: "/data/input.pdfa.pdf" },
      "/invoices/from-template": { output: "/data/invoice.pdf" },
    }[path];
    return new Response(JSON.stringify(body), { status: 200 });
  });

  await client.extractZugferdXml({ file: "/data/plain.pdf" });
  await client.checkZugferdPdf({ file: "/data/invoice.pdf" });
  await client.convertPdfToPdfA({ source: "/data/input.pdf" });
  await client.createFromTemplate({
    json: "/data/invoice.json",
    template: "/data/template.odt",
    output: "/data/invoice.pdf",
  });

  assert.deepEqual(paths, [
    "/invoices/extract",
    "/invoices/check",
    "/invoices/pdfa",
    "/invoices/from-template",
  ]);
});
