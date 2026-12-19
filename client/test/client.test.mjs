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
    return new Response(JSON.stringify({ error: "Invoice PDF not found" }), { status: 400 });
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

// id: ADR-0011
test("invoice numbers, the list, the sent mark, the delete, and embed use their routes", async () => {
  const seen = [];
  const client = new ErechnungClient("http://127.0.0.1:8082", async (url, init) => {
    const path = new URL(url).pathname;
    seen.push(`${init.method} ${path}`);
    if (init.method === "DELETE") {
      return new Response(null, { status: 204 });
    }
    if (init.method === "GET") {
      return new Response(JSON.stringify({ numbers: [{ number: "1010001", sent: true }] }), { status: 200 });
    }
    const body = {
      "/invoice-numbers": [{ number: "1010001" }, 201],
      "/invoices/1010001/sent": [{ number: "1010001", sent: true }, 200],
      "/invoices/embed": [{ output: "invoices/1010001.pdf" }, 200],
    }[path];
    return new Response(JSON.stringify(body[0]), { status: body[1] });
  });

  assert.equal((await client.issueInvoiceNumber({ tenant: 1, range: 1 })).number, "1010001");
  assert.equal((await client.markInvoiceSent("1010001")).sent, true);
  assert.deepEqual((await client.listInvoiceNumbers()).numbers, [{ number: "1010001", sent: true }]);
  assert.equal(await client.deleteInvoice("1010001"), undefined);
  await client.embedXml({ json: "invoices/1010001.json", pdf: "a.pdf", output: "invoices/1010001.pdf" });

  assert.deepEqual(seen, [
    "POST /invoice-numbers",
    "POST /invoices/1010001/sent",
    "GET /invoice-numbers",
    "DELETE /invoices/1010001",
    "POST /invoices/embed",
  ]);
});

// id: ADR-0011
test("a sent invoice cannot be deleted, and a malformed number is not sent", async () => {
  let calls = 0;
  const client = new ErechnungClient("http://127.0.0.1:8082", async () => {
    calls += 1;
    return new Response(JSON.stringify({ error: "The invoice 1010001 was sent." }), { status: 409 });
  });

  await assert.rejects(
    () => client.deleteInvoice("1010001"),
    (error) => error instanceof ErechnungClientError && error.status === 409,
  );
  await assert.rejects(() => client.deleteInvoice("../files"), ErechnungClientError);
  assert.equal(calls, 1);
});
