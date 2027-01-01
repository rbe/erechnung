# Gradle

The Gradle wrapper is the Gradle the project runs. Versions live in the version catalog when the project has one. The template build file has them inline.

`make build` and `make test` call the wrapper. A workflow step calls `make`, not the wrapper.

`make format` runs google-java-format through Spotless (`spotlessCheck`). `make lint` runs Checkstyle (`checkstyleMain`).

## Coverage and changed tests

`make coverage` runs JaCoCo's XML through diff-cover. It also runs `jacoco_cover_map.py` from `r-project-report`. That script reads the JaCoCo execution data and writes the coverage map: each test class, and the source files that ran in its JVM.

The init script `reports.gradle` beside `jvm.mk` adds two tasks to the root project, for a build of one module and for a build of many. `jacocoRepoReport` writes one JaCoCo XML report over the root project and every module that applies the `jacoco` plugin: `build/reports/jacoco/repo/jacocoRepoReport.xml`. `testRepoReport` writes one HTML test report over the test tasks of all modules: `build/reports/tests/repo`. `GRADLE_RUN` mounts the script, and host mode passes it with `--init-script`. A task of the same name in the build files wins. The script works on Gradle 8.14 and 9.x.

`GRADLE_COVERAGE` of `jvm.mk`, the value of `COVERAGE_CMD`, runs `test jacocoRepoReport testRepoReport`. It gives `jacoco_cover_map.py` the file `build/jacoco/test.exec` of the root project and of every module. It runs `jacoco_repo_paths.py` on the repo report, so diff-cover finds the sources of every module and every Groovy tree. A project writes no coverage task of its own.

The test task sets `forkEvery = 1`, so each test class has its own JVM and its own entry in the coverage map. With one JVM for all tests, `make test-changed` runs every test.

`jacoco_repo_paths.py REPORT.xml OUTPUT.xml` of `r-project-report` writes a copy of the report with the path of each source file from the repository root. diff-cover reads that copy.

`jacoco_summary.py [REPORT.xml]` of `r-project-report` writes `build/summaries/coverage.md`, for the report job of `r-github-pipeline`. `GRADLE_COVERAGE` runs it on the repo report. Without an argument it reads `jacocoTestReport.xml`.

## Gradle tool image

A project that needs more than the JDK in the Gradle container, for example `make`, `git`, or a Podman client, keeps a Containerfile in `tools/Containerfile`. It sets `TOOL_CONTAINERFILE` for another path. `tool-image.mk` of `r-project-setup` then tags the image `localhost/<NAME>-tools:<checksum>`. The checksum covers the Containerfile, the image name, and `TOOL_IMAGE_BUILD_ARGS`, whose default in a Gradle project is `--build-arg JDK_IMAGE=$(JDK_IMAGE)`. `GRADLE_RUN` builds the image when Podman does not have it. The target `tool-image` does the same step by hand. In host mode, `TOOLS=host`, the step does not run.

`GRADLE` and `GRADLE_PODMAN` of `jvm.mk` run `GRADLE_WRAPPER` (`./gradlew --no-daemon --console=plain`) in `$(GRADLE_TOOL_IMAGE)`. `GRADLE_PODMAN` adds the host network and `$(PODMAN_SOCKET_ARGS)`, and runs `make podman-socket` first. A project sets them only when it needs another command. It is `JDK_IMAGE` when the project has no Containerfile, and then nothing builds. `GRADLE_IMAGE` stays the stock Gradle image that `make wrapper` uses.

`TOOL_IMAGE_TAR` names a file. `GRADLE_RUN` loads the image from that file when the file exists, and saves the image there after a build. The workflow template caches that file, so `build` and `test` load the image and do not build it again. A pull request from a fork reads the cache without a token. A missing cache only means a build.

`make test-changed` gives the test classes that `changed_tests.py --print` names to Gradle: `TEST_CHANGED_RUNNER = $(GRADLE) -PtestChanged test` with `TEST_CHANGED_ARG = --tests`. With the property `testChanged`, `reports.gradle` lets a module with no chosen class pass. Without it, a misspelled `--tests` name fails ([R-2026-12-22-xtn](../../../../apm_modules/rbe/ralfskills/docs/requirements/jvm.md#r-2026-12-22-xtn)).
