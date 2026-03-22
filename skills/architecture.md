# Architecture

## Principles
- Separate domain logic from application/infrastructure concerns. The `domain` package must not depend on `application`.
- Model the domain accurately: invoices, line items, tenants are first-class objects.
- Prefer immutability in domain objects.
- Define clear interfaces between layers before implementing.

## Decision Guidance
- Evaluate libraries against ZUGFeRD/Factur-X compliance requirements first.
- Prefer well-maintained libraries with active communities (e.g., Mustang Project for e-invoicing).
- Keep the CLI layer thin — it delegates to domain/application services, never contains business logic.
- Design for testability: avoid static state, prefer constructor injection.
