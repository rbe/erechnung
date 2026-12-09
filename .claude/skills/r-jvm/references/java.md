# Java

Prefer a record for an immutable value. A domain type does not depend on the entry point that calls it. Constructor injection over static state.

## Code

- A recoverable domain failure throws an unchecked exception of the project. A programming error stays unchecked. The code catches `Exception` or `Throwable` only with a comment that says why.
- The source has no magic string and no hardcoded file path. It uses a constant or an enum.
- A public method of the domain or the application layer has Javadoc that says what it does and why. A constraint on a parameter is in that Javadoc.
- The code handles null, an empty collection, a missing file, and a permission error.
- Delete code. Do not comment it out.
- A custom Gradle task stays in the build file until it is large enough for a `buildSrc` plugin.

## Tests (JUnit 5)

- A test name says the expected result and the condition. One assertion concept per test.
- A test that writes files uses `@TempDir`, not a fixed path.
- A test does not test the internals of a library. It tests how the project uses the library.
- A new code path gets a test.
