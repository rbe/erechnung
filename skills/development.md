# Development

## Java Standards
- Use Java records for immutable value objects where appropriate.
- Prefer checked exceptions for recoverable domain errors, unchecked for programming errors.
- Use SLF4J for all logging — never `System.out` or `System.err`.
- Log at appropriate levels: DEBUG for trace data, INFO for lifecycle events, WARN for recoverable issues, ERROR for failures.

## Gradle
- Define all dependency versions in `gradle/libs.versions.toml` (version catalog).
- Use `build.gradle.kts` (Kotlin DSL) exclusively.
- Keep custom tasks in `build.gradle.kts` unless they grow large enough to warrant a `buildSrc` plugin.

## General
- Follow existing package structure: `application` for CLI/entry points, `domain` for business logic.
- Keep methods short and focused. Extract named methods over inline comments.
- No magic strings — use constants or enums.
