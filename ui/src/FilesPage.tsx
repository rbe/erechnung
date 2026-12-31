import { useCallback, useEffect, useState } from 'react'
import { Badge, Btn, Card, EmptyState, ErrorState, PageHead } from '@rbe/orgme-ui'
import { ApiError, MAX_UPLOAD_BYTES, checkFile, filePath, listFiles, uploadFile } from './api'
import type { CheckResult, FileEntry } from './api'
import { TEXTS, defaultLanguage } from './texts'
import type { Language } from './texts'

export type FilesPageProps = {
  /** The start of the URL of the E-Rechnung API, without a trailing slash (rule 9 of the contract). */
  apiBase: string
  /** The language of the shell. Without it, the page has its own switch. */
  language?: Language
}

type CheckState = { running: true } | { running: false; result?: CheckResult; error?: string }

const message = (error: unknown, fallback: string): string => (error instanceof ApiError ? error.message : fallback)

/** The files of the data folder: list, upload, download, and the PDF check (docs/adr/ADR-0010.md). */
export function FilesPage({ apiBase, language: ofShell }: FilesPageProps) {
  const [chosen, setChosen] = useState<Language>(defaultLanguage)
  const language = ofShell ?? chosen
  const [files, setFiles] = useState<FileEntry[] | null>(null)
  const [loadError, setLoadError] = useState('')
  const [uploadError, setUploadError] = useState('')
  const [uploading, setUploading] = useState(false)
  const [picked, setPicked] = useState<File | null>(null)
  const [checks, setChecks] = useState<Record<string, CheckState>>({})
  const t = TEXTS[language]

  const load = useCallback(async () => {
    setLoadError('')
    try {
      setFiles(await listFiles(apiBase, TEXTS[language].genericError))
    } catch (error) {
      setFiles(null)
      setLoadError(message(error, TEXTS[language].genericError))
    }
  }, [apiBase, language])

  useEffect(() => {
    void load()
    // Load once per apiBase: a language switch must not reload the list.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [apiBase])

  const upload = async () => {
    if (!picked) return
    setUploadError('')
    if (picked.size > MAX_UPLOAD_BYTES) {
      setUploadError(t.tooLarge)
      return
    }
    setUploading(true)
    try {
      await uploadFile(apiBase, picked, t.uploadFailed)
      setPicked(null)
      await load()
    } catch (error) {
      setUploadError(message(error, t.uploadFailed))
    } finally {
      setUploading(false)
    }
  }

  const check = async (name: string) => {
    setChecks((current) => ({ ...current, [name]: { running: true } }))
    try {
      const result = await checkFile(apiBase, name, t.checkFailed)
      setChecks((current) => ({ ...current, [name]: { running: false, result } }))
    } catch (error) {
      setChecks((current) => ({ ...current, [name]: { running: false, error: message(error, t.checkFailed) } }))
    }
  }

  const size = new Intl.NumberFormat(t.locale, { style: 'unit', unit: 'byte', unitDisplay: 'narrow' })
  const kilo = new Intl.NumberFormat(t.locale, { maximumFractionDigits: 1 })
  const formatSize = (bytes: number) =>
    bytes >= 1024 * 1024
      ? `${kilo.format(bytes / (1024 * 1024))} MB`
      : bytes >= 1024
        ? `${kilo.format(bytes / 1024)} KB`
        : size.format(bytes)
  const date = new Intl.DateTimeFormat(t.locale, { dateStyle: 'medium', timeStyle: 'short' })
  const formatDate = (iso: string) => {
    const parsed = new Date(iso)
    return Number.isNaN(parsed.getTime()) ? iso : date.format(parsed)
  }

  return (
    <div className="erechnung-ui" lang={language}>
      <PageHead title={t.title} sub={files ? t.fileCount(files.length) : undefined} />
      {!ofShell && (
        <div role="group" aria-label={t.language} className="ui-chips">
          {(['de', 'en'] as const).map((code) => (
            <button
              key={code}
              type="button"
              className="ui-chip"
              aria-pressed={language === code}
              onClick={() => setChosen(code)}
            >
              {code.toUpperCase()}
            </button>
          ))}
        </div>
      )}

      <form
        className="ui-card erechnung-upload"
        onSubmit={(event) => {
          event.preventDefault()
          void upload()
        }}
      >
        <label htmlFor="erechnung-file">{t.uploadLabel}</label>
        <input id="erechnung-file" type="file" onChange={(event) => setPicked(event.target.files?.[0] ?? null)} />
        <Btn type="submit" disabled={!picked || uploading}>
          {t.uploadButton}
        </Btn>
        {uploading && <p role="status">{t.uploading}</p>}
        {uploadError && <p role="alert">{uploadError}</p>}
      </form>

      {loadError ? (
        <ErrorState onRetry={() => void load()} retryLabel={t.reload}>
          {loadError}
        </ErrorState>
      ) : files === null ? (
        <p role="status">{t.loading}</p>
      ) : files.length === 0 ? (
        <EmptyState>{t.empty}</EmptyState>
      ) : (
        <Card title={t.listCaption} className="ui-scroll">
          <table className="erechnung-table" aria-label={t.listCaption}>
            <thead>
              <tr>
                <th scope="col">{t.colName}</th>
                <th scope="col">{t.colSize}</th>
                <th scope="col">{t.colModified}</th>
                <th scope="col">{t.colActions}</th>
              </tr>
            </thead>
            <tbody>
              {files.map((file) => {
                const state = checks[file.name]
                return (
                  <tr key={file.name}>
                    <td>{file.name}</td>
                    <td>{formatSize(file.size)}</td>
                    <td>{formatDate(file.modified)}</td>
                    <td className="erechnung-actions">
                      <a href={filePath(apiBase, file.name)} download>
                        {t.download}
                      </a>
                      {file.name.toLowerCase().endsWith('.pdf') && (
                        <>
                          {' '}
                          <Btn
                            size="sm"
                            variant="secondary"
                            aria-label={`${t.check}: ${file.name}`}
                            disabled={state?.running === true}
                            onClick={() => void check(file.name)}
                          >
                            {t.check}
                          </Btn>
                          <div aria-live="polite">
                            {state?.running && <span>{t.checking}</span>}
                            {state && !state.running && state.error && <span role="alert">{state.error}</span>}
                            {state && !state.running && state.result && (
                              <>
                                <Badge tone={state.result.valid ? 'ok' : 'bad'}>
                                  {state.result.valid ? t.valid : t.invalid}
                                </Badge>
                                <details>
                                  <summary>{t.report}</summary>
                                  <pre>{state.result.report}</pre>
                                </details>
                              </>
                            )}
                          </div>
                        </>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </Card>
      )}
    </div>
  )
}
