// The UI package of E-Rechnung (docs/adr/ADR-0010.md rule 7, rule 9 of the
// contract of rbe/orgme-contract). OrgMe imports "erechnung/ui". The consumer
// provides react, react-dom, @rbe/orgme-contract, and @rbe/orgme-ui.
import type { SubsystemNavGroup, SubsystemRoute, SubsystemUiPackage } from '@rbe/orgme-contract'
import { FilesPage } from './FilesPage'
import '@rbe/orgme-ui/tokens.css'
import './styles.css'

export type { FilesPageProps } from './FilesPage'
export { FilesPage }

/** The pages of E-Rechnung. */
export const routes: SubsystemRoute[] = [{ path: '', Page: FilesPage }]

/** The group of E-Rechnung in the sidebar. Each href is relative to the mount place. */
export const navGroup: SubsystemNavGroup = {
  id: 'erechnung',
  title: 'E-Rechnung',
  items: [{ id: 'erechnung-files', label: 'Dateien', href: '' }],
}

/** The whole package, for a shell that takes the exports as one value. */
export const erechnungUi: SubsystemUiPackage = { navGroup, routes }
