// id: ADR-0010
import { describe, expect, it } from 'vitest'
import { FilesPage, erechnungUi, navGroup, navGroups, routes } from './index'

describe('UI package of E-Rechnung', () => {
  it('exports the files page as its one route and one group for the sidebar', () => {
    expect(routes).toEqual([{ path: '', Page: FilesPage }])
    expect(navGroup).toEqual({
      id: 'erechnung',
      title: 'E-Rechnung',
      items: [{ id: 'erechnung-files', label: 'Dateien', href: '' }],
    })
    expect(erechnungUi).toEqual({ navGroup, navGroups, routes })
  })

  it('names the page in German and in English at the same place', () => {
    expect(navGroup).toBe(navGroups.de)
    expect(navGroups.en).toEqual({
      id: 'erechnung',
      title: 'E-Rechnung',
      items: [{ id: 'erechnung-files', label: 'Files', href: '' }],
    })
  })
})
