---
id: H-2026-12-31-look-and-language
title: The files page follows the language of OrgMe and takes its look
status: open
adrs: [ADR-0010]
skills: [r-plan, r-develop, r-review, r-record, r-node, r-ux-ui-design]
roadmap: []
proposals: []
---

# The files page follows the language of OrgMe and takes its look

## Plan

size: normal. The owner said on 2026-12-31: "Yes, all should look the same and integrate seamless with OrgMe!". Out of scope: a new function, and the invoice page of OrgMe.

boundary: OrgMe owns the language, the margins, the plain elements, and the `ui-` classes. The page owns its texts and only the styles that the package has no class for. Pattern: rule 9 of rbe/orgme-contract v0.16.0.

- security: no listener, no secret, no new input. Each text is a React text node.
- privacy: the browser keeps only the chosen language.
- ux-ui-design: the empty and the error state use the components of the package.
- api-design: `navGroups` and the prop `language` are new and optional, contract rule 9 of v0.16.0. No route changes.
- observability: no new message of the server.
- performance: the texts are in the bundle, no new request. A change of the language loads nothing again.

## Develop

`r-node`. The page uses `PageHead`, `Card`, `EmptyState`, `ErrorState`, and `Btn` of the package, and its own styles shrink to the upload row and the table. The file field no longer runs over the edge of a phone.
Decided: the title of the page is now "Dateien" and "Files", as the item in the sidebar. If wrong: change `title` in `ui/src/texts.ts`.
Decided: the JAR has the version 1.5.0 too, because one tag holds both. If wrong: set `VERSION`.

## Review

plan: met. regression: `FilesPage.test.tsx` proves the prop, the hidden switch, the date, and that a change of the language asks the server nothing.
Looked at in Chromium inside OrgMe: German in light, English in dark, and English at 390 px. No page scrolls sideways. Not looked at on a Mac.
