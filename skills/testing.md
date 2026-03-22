# Testing

## Framework & Structure
- Use JUnit 5 for all tests. Use `@DisplayName` for readable test descriptions.
- Use XMLUnit for asserting ZUGFeRD/Factur-X XML output correctness.
- Place tests in `src/test/java` mirroring the main package structure.

## What to Test
- Domain logic: invoice calculations, data mapping, XML generation.
- Validate generated XML against ZUGFeRD/Factur-X schema where possible.
- CLI commands: test argument parsing and error output.
- File I/O: use temp files (`@TempDir`) — never rely on fixed paths.

## Standards
- One assertion concept per test method.
- Test method names: `should_<expected>_when_<condition>`.
- Do not test framework code (Picocli, Mustang internals) — test your integration with it.
- Prefer real objects over mocks; mock only external I/O or third-party services.
