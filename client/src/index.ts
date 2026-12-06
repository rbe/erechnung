import { ContractError, validateRequest, validateResponse } from "../../shared/src/validate.mjs";
import type { components } from "../../shared/src/generated.js";

export type CreateZugferdPdfRequest = components["schemas"]["CreateZugferdPdfRequest"];
export type CreateZugferdPdfResponse = components["schemas"]["CreateZugferdPdfResponse"];
export type ExtractZugferdXmlRequest = components["schemas"]["ExtractZugferdXmlRequest"];
export type ExtractZugferdXmlResponse = components["schemas"]["ExtractZugferdXmlResponse"];
export type CheckZugferdPdfRequest = components["schemas"]["CheckZugferdPdfRequest"];
export type CheckZugferdPdfResponse = components["schemas"]["CheckZugferdPdfResponse"];
export type ConvertPdfARequest = components["schemas"]["ConvertPdfARequest"];
export type ConvertPdfAResponse = components["schemas"]["ConvertPdfAResponse"];
export type CreateFromTemplateRequest = components["schemas"]["CreateFromTemplateRequest"];
export type CreateFromTemplateResponse = components["schemas"]["CreateFromTemplateResponse"];
export type ErrorBody = components["schemas"]["Error"];

/**
 * The invoice API rejected a call, or a body did not match the OpenAPI document.
 * Status 0 means the request was not sent.
 */
export class ErechnungClientError extends Error {
  readonly status: number;
  readonly body: ErrorBody;

  constructor(status: number, body: ErrorBody) {
    super(body.error);
    this.name = "ErechnungClientError";
    this.status = status;
    this.body = body;
  }
}

/**
 * Calls the local E-Rechnung HTTP API. Without a token file the API has no credentials.
 * Every request and response is checked against the shared OpenAPI document.
 */
export class ErechnungClient {
  constructor(
    private readonly baseUrl: string,
    private readonly fetchImpl: typeof fetch = globalThis.fetch,
  ) {
    if (!baseUrl) {
      throw new ErechnungClientError(0, { error: "baseUrl is required" });
    }
  }

  /** Same operation as `erechnung -p -t tenant -c customer -i invoice`. */
  createZugferdPdf(body: CreateZugferdPdfRequest): Promise<CreateZugferdPdfResponse> {
    return this.post("/invoices", body);
  }

  /** Same operation as `erechnung -x -f invoice.pdf`. */
  extractZugferdXml(body: ExtractZugferdXmlRequest): Promise<ExtractZugferdXmlResponse> {
    return this.post("/invoices/extract", body);
  }

  /** Same operation as `erechnung -k invoice.pdf`. */
  checkZugferdPdf(body: CheckZugferdPdfRequest): Promise<CheckZugferdPdfResponse> {
    return this.post("/invoices/check", body);
  }

  /** Same operation as `erechnung -a input.pdf -o output.pdf`. */
  convertPdfToPdfA(body: ConvertPdfARequest): Promise<ConvertPdfAResponse> {
    return this.post("/invoices/pdfa", body);
  }

  /** Same operation as `erechnung -w -j invoice.json -d template.odt -u invoice.pdf`. */
  createFromTemplate(body: CreateFromTemplateRequest): Promise<CreateFromTemplateResponse> {
    return this.post("/invoices/from-template", body);
  }

  private async post<T>(path: string, body: unknown): Promise<T> {
    try {
      validateRequest(path, "post", body);
    } catch (error) {
      throw this.asClientError(0, error);
    }
    const base = this.baseUrl.endsWith("/") ? this.baseUrl : `${this.baseUrl}/`;
    const url = new URL(path.replace(/^\//, ""), base);
    const response = await this.fetchImpl(url, {
      method: "POST",
      headers: {
        "content-type": "application/json",
        accept: "application/json",
      },
      body: JSON.stringify(body),
    });
    const text = await response.text();
    let parsed: unknown;
    try {
      parsed = text === "" ? null : JSON.parse(text);
    } catch {
      throw new ErechnungClientError(response.status, { error: "Response was not JSON" });
    }
    try {
      validateResponse(path, "post", response.status, parsed);
    } catch (error) {
      throw this.asClientError(response.status, error);
    }
    if (response.status >= 400) {
      const error = isErrorBody(parsed) ? parsed.error : "Request failed";
      throw new ErechnungClientError(response.status, { error });
    }
    return parsed as T;
  }

  private asClientError(status: number, error: unknown): Error {
    if (error instanceof ContractError) {
      return new ErechnungClientError(status, { error: error.message });
    }
    return error instanceof Error ? error : new ErechnungClientError(status, { error: "Request failed" });
  }
}

function isErrorBody(value: unknown): value is ErrorBody {
  return typeof value === "object"
    && value !== null
    && "error" in value
    && typeof value.error === "string";
}
