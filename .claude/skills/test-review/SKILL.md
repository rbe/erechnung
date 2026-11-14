---
name: test-review
description: Use when adding tests, reviewing a change, or checking that `make` still passes.
---

# Test and review

`make` should pass without warnings.

## Tests

Write comprehensive JUnit 5 tests for domain and application logic, and keep them in the development lifecycle. Use `@DisplayName` on every test. Put tests in `server/src/test/java`, mirroring the main packages. The shared contract cases in `shared/contract/cases.json` run from JUnit and from `npm test` in `shared/` and `client/`. Name them `should_<expected>_when_<condition>`. One assertion concept per test method.

Use XMLUnit for ZUGFeRD/Factur-X XML. Where possible, also validate that XML against the schema. Cover invoice calculations, data mapping, XML generation, CLI argument parsing and error output, and new code paths. Regression-test so changes do not break existing behavior. File I/O uses `@TempDir`, not fixed paths.

Do not test Picocli or Mustang internals; test this project's integration with them. Prefer real objects over mocks. Mock only external I/O or third-party services.

QA owns the tests.

## Review

Check the change against the `develop` skill. Require a test for each new path. Run `make`.
