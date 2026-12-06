// The calls of the page. The page only formats what the server sent
// (shared/openapi.json: listFiles, downloadFile, uploadFile, checkZugferdPdf).

export const MAX_UPLOAD_BYTES = 25 * 1024 * 1024

export type FileEntry = { name: string; size: number; modified: string }
export type CheckResult = { valid: boolean; report: string }

/** The `error` text of a JSON error body, or the fallback. */
export class ApiError extends Error {}

export function filePath(apiBase: string, name: string): string {
  return `${apiBase}/files/${name.split('/').map(encodeURIComponent).join('/')}`
}

async function failure(response: Response, fallback: string): Promise<ApiError> {
  try {
    const body: unknown = await response.json()
    if (body && typeof body === 'object' && 'error' in body && typeof body.error === 'string' && body.error) {
      return new ApiError(body.error)
    }
  } catch {
    // The body is not JSON: use the generic text.
  }
  return new ApiError(fallback)
}

export async function listFiles(apiBase: string, fallback: string): Promise<FileEntry[]> {
  const response = await fetch(`${apiBase}/files`)
  if (!response.ok) throw await failure(response, fallback)
  const body = (await response.json()) as { files: FileEntry[] }
  return body.files
}

export async function uploadFile(apiBase: string, file: File, fallback: string): Promise<void> {
  const response = await fetch(filePath(apiBase, file.name), {
    method: 'PUT',
    headers: { 'Content-Type': 'application/octet-stream' },
    body: await file.arrayBuffer(),
  })
  if (!response.ok) throw await failure(response, fallback)
}

export async function checkFile(apiBase: string, name: string, fallback: string): Promise<CheckResult> {
  const response = await fetch(`${apiBase}/invoices/check`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ file: name }),
  })
  if (!response.ok) throw await failure(response, fallback)
  return (await response.json()) as CheckResult
}
