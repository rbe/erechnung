<purpose>
This file gives the JVM facts that `r-component-upgrade` needs. It adds no step.
</purpose>

<rules>
- The JDK is `JDK_IMAGE` in the Makefile. The Makefile of the pipeline also has `JRE_IMAGE`, and the Containerfile has the same `JRE_IMAGE` default.
- Gradle is `GRADLE_VERSION` in the Makefile. `GRADLE_IMAGE` reads it. The wrapper in `gradle/wrapper/` is the Gradle that the project runs.
- A project that builds its own Gradle tool image moves to `jvm.mk` when it upgrades the skills. It deletes its own `gradle-image` or `tool-image` target, each `$(THIS_MAKE) gradle-image` call, each `ifeq ($(value TOOLS),host)` block for that image, and its own `GRADLE_IMAGE` line. It moves the Containerfile to `tools/Containerfile`, or sets `TOOL_CONTAINERFILE`, and replaces `GRADLE_IMAGE_TAR` with `TOOL_IMAGE_TAR`. It uses `$(GRADLE_TOOL_IMAGE)` in `GRADLE` and `GRADLE_PODMAN`. It also copies the new `ci.yml` template with `make workflow-sync`: the tool image steps are plain steps now, and the Gradle blocks keep only the dependency cache.
- A multi-module project deletes its own JaCoCo aggregate task and its own `COVERAGE_CMD` lines, and sets `COVERAGE_CMD = $(GRADLE_COVERAGE)`. That recipe of `jvm.mk` uses `jacocoRepoReport` from `reports.gradle`.
- A project whose `BUILD_CMD` searches `build/libs` with `JAR_GLOB` deletes that search and the variable. It adds the task `distJar` as `references/tooling.md` says, and its `BUILD_CMD` runs `$(GRADLE) assemble distJar`. The search fails after a change of the version, because `build/libs` then holds two JARs. The JAR in `build/dist` now has the name of the Gradle project and not `NAME`. If a recipe reads `build/dist/$(NAME).jar` and the two names differ, change the `rename` of `distJar`.
- A library or a plugin is in the build file. The version catalog holds it when the project has one.
- To change the Gradle version, set `GRADLE_VERSION` and run `make wrapper`. Commit `gradlew`, `gradlew.bat`, and `gradle/wrapper/`.
- The tag of `GRADLE_IMAGE` ends in a JDK number, such as `-jdk25`. A change of the JDK major version changes `JDK_IMAGE`, `JRE_IMAGE`, and that tag in the same slice.
- A build file or a catalog entry changes a library version. The collection has no target that writes a lock file. `make setup` resolves the test classpath and writes nothing.
- A Groovy or Grails component follows the same pins. The collection names no other pin for them.
- To find the newest version of a library or a plugin, read its `maven-metadata.xml` on Maven Central or on the Gradle plugin portal. `https://services.gradle.org/versions/current` names the newest Gradle. The page of the JDK vendor names the LTS lines of the JDK.
</rules>
