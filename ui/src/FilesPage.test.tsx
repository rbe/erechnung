// id: ADR-0010
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { FilesPage } from './FilesPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

const FILES = {
  files: [
    { name: 'rechnung 1.pdf', size: 2048, modified: '2026-12-01T10:30:00Z' },
    { name: 'sub/notes.txt', size: 12, modified: '2026-12-02T08:00:00Z' },
  ],
}

type Call = { url: string; init?: RequestInit }
let calls: Call[]
let container: HTMLElement
let root: Root

function stubFetch(handler: (url: string, init?: RequestInit) => Response | Promise<Response>) {
  calls = []
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      calls.push({ url, init })
      return handler(url, init)
    }),
  )
}

async function render(apiBase = '/api/erechnung', language?: 'de' | 'en') {
  await act(async () => {
    root.render(<FilesPage apiBase={apiBase} language={language} />)
  })
}

const text = () => container.textContent ?? ''
const button = (label: string) =>
  [...container.querySelectorAll('button')].find((b) => (b.getAttribute('aria-label') ?? b.textContent) === label) as
    HTMLButtonElement | undefined

async function click(element: Element | undefined) {
  await act(async () => {
    element?.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
}

async function pick(file: File) {
  const input = container.querySelector('input[type=file]') as HTMLInputElement
  Object.defineProperty(input, 'files', { value: [file], configurable: true })
  await act(async () => {
    input.dispatchEvent(new Event('change', { bubbles: true }))
  })
}

beforeEach(() => {
  vi.stubGlobal('navigator', { language: 'en-US' })
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
})

afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  vi.unstubAllGlobals()
})

describe('files page', () => {
  it('lists the files with name, size, and time from the server', async () => {
    stubFetch(() => json(FILES))
    await render()
    expect(calls[0].url).toBe('/api/erechnung/files')
    const rows = container.querySelectorAll('tbody tr')
    expect(rows).toHaveLength(2)
    expect(rows[0].textContent).toContain('rechnung 1.pdf')
    expect(rows[0].textContent).toContain('2 KB')
    expect(rows[0].textContent).toMatch(/2026|Dec/)
    const link = rows[0].querySelector('a') as HTMLAnchorElement
    expect(link.getAttribute('href')).toBe('/api/erechnung/files/rechnung%201.pdf')
    expect(link.hasAttribute('download')).toBe(true)
    expect((rows[1].querySelector('a') as HTMLAnchorElement).getAttribute('href')).toBe(
      '/api/erechnung/files/sub/notes.txt',
    )
  })

  it('shows the empty state and keeps the upload control', async () => {
    stubFetch(() => json({ files: [] }))
    await render()
    expect(text()).toContain('The folder has no file yet')
    expect(container.querySelector('input[type=file]')).not.toBeNull()
  })

  it('shows the error text of the server and loads again on the button', async () => {
    let answer: Response = json({ error: 'Not in subsystem mode' }, 404)
    stubFetch(() => answer)
    await render()
    expect(text()).toContain('Not in subsystem mode')
    answer = json(FILES)
    await click(button('Load again'))
    expect(calls).toHaveLength(2)
    expect(container.querySelectorAll('tbody tr')).toHaveLength(2)
  })

  it('shows a generic text when the error body is not JSON', async () => {
    stubFetch(() => new Response('<html>', { status: 502 }))
    await render()
    expect(text()).toContain('The request failed.')
  })

  it('uploads the raw bytes with the encoded name and reloads', async () => {
    stubFetch((_url, init) =>
      init?.method === 'PUT' ? json({ name: 'a b.pdf', size: 3, modified: 'x' }, 201) : json(FILES),
    )
    await render()
    await pick(new File([new Uint8Array([1, 2, 3])], 'a b.pdf'))
    await act(async () => {
      container.querySelector('form')?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    })
    const put = calls.find((c) => c.init?.method === 'PUT')
    expect(put?.url).toBe('/api/erechnung/files/a%20b.pdf')
    expect((put?.init?.headers as Record<string, string>)['Content-Type']).toBe('application/octet-stream')
    expect(calls.filter((c) => !c.init?.method)).toHaveLength(2)
  })

  it('refuses a file over 25 MB without a request', async () => {
    stubFetch(() => json(FILES))
    await render()
    const big = new File([], 'big.pdf')
    Object.defineProperty(big, 'size', { value: 25 * 1024 * 1024 + 1 })
    await pick(big)
    await act(async () => {
      container.querySelector('form')?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    })
    expect(text()).toContain('larger than 25 MB')
    expect(calls.filter((c) => c.init?.method === 'PUT')).toHaveLength(0)
  })

  it('checks a PDF and shows valid or invalid as text, only for PDF files', async () => {
    stubFetch((url) =>
      url.endsWith('/invoices/check') ? json({ valid: false, report: 'Rule BR-1 failed' }) : json(FILES),
    )
    await render()
    expect(container.querySelectorAll('tbody tr')[1].querySelector('button')).toBeNull()
    await click(button('Check: rechnung 1.pdf'))
    const post = calls.find((c) => c.init?.method === 'POST')
    expect(post?.url).toBe('/api/erechnung/invoices/check')
    expect(JSON.parse(post?.init?.body as string)).toEqual({ file: 'rechnung 1.pdf' })
    expect(text()).toContain('Valid: no')
    expect(container.querySelector('details')?.textContent).toContain('Rule BR-1 failed')
  })

  it('shows a valid result as text', async () => {
    stubFetch((url) => (url.endsWith('/invoices/check') ? json({ valid: true, report: 'ok' }) : json(FILES)))
    await render()
    await click(button('Check: rechnung 1.pdf'))
    expect(text()).toContain('Valid: yes')
  })

  it('switches the language of the visible texts', async () => {
    stubFetch(() => json({ files: [] }))
    await render()
    expect(text()).toContain('The folder has no file yet')
    await click(button('DE'))
    expect(text()).toContain('Der Ordner enthält noch keine Datei')
    expect(button('DE')?.getAttribute('aria-pressed')).toBe('true')
    expect(button('EN')?.getAttribute('aria-pressed')).toBe('false')
  })

  it('starts in German when the browser language is German', async () => {
    vi.stubGlobal('navigator', { language: 'de-DE' })
    stubFetch(() => json({ files: [] }))
    await render()
    expect(text()).toContain('Der Ordner enthält noch keine Datei')
  })

  it('follows the language of the shell and shows no switch then', async () => {
    stubFetch(() => json(FILES))
    await render('/api/erechnung', 'de')
    expect(text()).toContain('Dateien')
    expect(text()).toContain('01.12.2026')
    expect(button('EN')).toBeUndefined()
    await render('/api/erechnung', 'en')
    expect(text()).toContain('Files')
    expect(text()).toContain('1 Dec 2026')
    expect(calls).toHaveLength(1)
  })
})
