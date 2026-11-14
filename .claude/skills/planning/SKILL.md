---
name: planning
description: Use before a behavior or design change, when choosing libraries, layers, or a ZUGFeRD profile.
---

# Planning

Choose libraries and frameworks for ZUGFeRD/Factur-X compliance first, and prefer maintained ones with active communities.

Model the domain accurately. Invoices, line items, tenants, and related business objects are first-class domain objects. Prefer immutable domain objects, and use records for immutable value objects where appropriate. Define clear interfaces between layers before implementing. Keep the design scalable, maintainable, and robust. For testability, avoid static state and use constructor injection.

The implemented ZUGFeRD/Factur-X profile is EN 16931. Follow that profile, the XML schema, and its required fields. BASIC, COMFORT, and EXTENDED are not implemented. `domain` does not import `application`.

The architect owns the domain model, layers, CLI structure, library and framework choice, and module APIs.

## Grilling

- Restate the asked change in one sentence.
- Ask one question at a time: scope, non-goals, which ZUGFeRD profile the change targets (EN 16931 is implemented; BASIC, COMFORT, and EXTENDED are not), and whether the tenant workbook or the `{Mandant}{Prefix}{Rechnungsnr}.pdf` contract changes.
- Do not edit, branch, or open a PR until the user answers. If they say to proceed on stated assumptions, record those assumptions and stop asking.
