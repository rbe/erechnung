# JVM tooling

## `make jvm-tooling`

`jvm.mk` beside this skill has the targets `wrapper` and `jvm-tooling`, and the defaults of `JDK_IMAGE`, `GRADLE_VERSION`, `GRADLE_IMAGE`, `GRADLE_RUN`, and `GRADLE_TOOL_IMAGE`. `podman-socket`, `PODMAN_SOCKET`, and `PODMAN_SOCKET_ARGS` come from `tools.mk` of `r-project-setup`, and the tool image from `tool-image.mk`. The Makefile includes it with `include .claude/skills/r-jvm/jvm.mk` after `project.mk` or `sdlc.mk`. To change a variable, set it before that include.

`GRADLE_RUN_ARGS` adds `podman run` arguments at the end of `GRADLE_RUN`, such as `--init` or `-e GITHUB_RUN_NUMBER`. A project sets it and keeps `GRADLE_RUN`, with its Gradle cache and Maven mirror. Host mode ignores it.

If Maven Central answers HTTP 429, run the target with `MAVEN_MIRROR` set to a mirror of Maven Central, for example `make test MAVEN_MIRROR=https://maven-central.storage-download.googleapis.com/maven2/`. `jvm.mk` then mounts the init script `maven-mirror.gradle` into Gradle, and Gradle reads each Maven Central artifact from the mirror. The build files stay as they are. If the settings file declares no plugin repository, the init script adds the mirror and then the Gradle Plugin Portal. The reason is that the Plugin Portal sends many plugin dependencies on to Maven Central. A project that sets its own `GRADLE_RUN` adds `$(MAVEN_MIRROR_ARGS)` to it. In CI, the repository variable `MAVEN_MIRROR` sets it, as `r-github-pipeline` says.

`make jvm-tooling` sets up a new Gradle project in one run. It does these things in order:

1. If neither `build.gradle` nor `build.gradle.kts` exists, it writes `build.gradle` from `templates/build.gradle`.
2. If neither `settings.gradle` nor `settings.gradle.kts` exists, it writes `settings.gradle` from `templates/settings.gradle` with the project name `NAME`. The default of `NAME` is the repository name of the remote `origin`, else the directory name.
3. If `config/checkstyle/checkstyle.xml` is missing, it writes that file from `templates/checkstyle.xml`.
4. If `gradlew` is missing, it runs `make wrapper`, which writes the Gradle wrapper.
5. It adds `build/` and `.gradle/` to `.gitignore`.
6. It runs `make format-fix`.

## After the first run

Set the project name in `settings.gradle`. Set the group and the version in `build.gradle`. Gradle names the JAR after them: `make build` writes `build/libs/<name>-<version>.jar`.

`build/libs` also keeps the JARs of earlier versions, so no recipe searches that folder. In a project that ships an image, `make build` also runs the task `distJar`, which copies the JAR of the current version to `build/dist/<name>.jar`. If the build file has no `distJar`, copy the task from `templates/build.gradle` and name the task that packs the JAR, such as `jar`, `bootJar`, or `shadowJar`.

- In a module of a larger build, the task writes into `rootProject.layout.buildDirectory.dir('dist')`, because the image takes only `build/dist` of the repository root.
- `Sync` removes every other file from `build/dist`. If another step also writes a file there, use the type `Copy`.
- In a `build.gradle.kts`, the first line is `tasks.register<Sync>("distJar") {`, each call has parentheses, as `from(tasks.named("jar"))`, and each string has double quotes.

A project that ships an image or a runnable JAR removes the comment marks from the `jar { manifest }` block of `build.gradle` and names its main class. Without it, `java -jar` fails with "no main manifest attribute".

Commit `gradlew`, `gradlew.bat`, and `gradle/wrapper/`.

## The templates

`templates/build.gradle`, `templates/settings.gradle`, and `templates/checkstyle.xml` are the build file, the settings file, and the Checkstyle config that the commands of `templates/Makefile.gradle` need. If the project has none of these files, `r-project-setup` copies them to `build.gradle`, `settings.gradle`, and `config/checkstyle/checkstyle.xml`.
