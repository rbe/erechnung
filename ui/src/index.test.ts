// id: ADR-0010
import { describe, expect, it } from 'vitest'
import { FilesPage, erechnungUi, navGroup, routes } from './index'

describe('UI package of E-Rechnung', () => {
  it('exports the files page as its one route and one group for the sidebar', () => {
    expect(routes).toEqual([{ path: '', Page: FilesPage }])
    expect(navGroup).toEqual({
      id: 'erechnung',
      title: 'E-Rechnung',
      items: [{ id: 'erechnung-files', label: 'Dateien', href: '' }],
    })
    expect(erechnungUi).toEqual({ navGroup, routes })
  })
})
