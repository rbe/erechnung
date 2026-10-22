# Code Review

## Checklist
- **Correctness**: Does the code handle edge cases (null, empty collections, missing files)?
- **Domain accuracy**: Does it correctly implement ZUGFeRD/Factur-X rules (profiles, required fields)?
- **Layer boundaries**: Does domain code leak into application layer or vice versa?
- **Error handling**: Are exceptions meaningful and propagated appropriately?
- **Logging**: Are important operations logged at the right level?
- **Tests**: Are new code paths covered by tests?
- **Build**: Does `make` (build and test) pass without warnings?

## What to Flag
- Business logic inside CLI command classes.
- Hardcoded file paths or magic strings.
- Missing `@DisplayName` on test methods.
- Catching broad exceptions (`Exception`, `Throwable`) without good reason.
