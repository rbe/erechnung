# Documentation

## Javadoc
- Document public API methods in `domain` and `application` packages.
- Focus on *why* and *what*, not *how* — the code explains how.
- Document non-obvious parameters, especially ZUGFeRD profile constraints.

## Code Comments
- Only comment logic that is not self-evident (e.g., ZUGFeRD spec workarounds, edge cases in XML parsing).
- Do not comment out code — delete it, git has history.

## Project Documentation
- `AGENTS.md`: project overview, tech stack, build instructions, and agent roles.
- `SKILL.md` files: skill taxonomies per module, used as context for AI agents.
- `skills/`: actionable process guidelines (architecture, development, testing, review, documentation).
- Update `AGENTS.md` when the tech stack or project structure changes.
