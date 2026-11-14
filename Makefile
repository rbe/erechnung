# Local and CI entry points for E-Rechnung.
# Portable to BSD make (macOS) and GNU make. Recipes use POSIX sh.
# Requires Java 25 and the Gradle wrapper (./gradlew).
# Does not require a system Gradle install or LibreOffice.
# make image and make publish-container require Podman.
#
#   make                 compile, test, and collect the pipeline report
#   make setup           resolve runtime and test classpaths
#   make build           compile sources and build the shadow JAR
#   make test            run unit tests, the shared contract tests, and the client tests
#   make report          assemble build/pipeline-report
#   make docs            render docs/ to HTML under build/docs
#   make package         build the runnable shadow JAR
#   make image           build the container image from the shadow JAR, no push
#   make publish-container  push ghcr.io/rbe/erechnung
#   make publish-github  upload the shadow JAR from build/libs to a GitHub release
#   make cleanup-container-versions  keep the published image version and one former
#   make cleanup-github-releases     keep the published GitHub release and one former
#
# publish-container reads IMAGE (default ghcr.io/rbe/erechnung). The published
# tag is MAJOR.MINOR.PATCH-RUN: the nearest git tag vMAJOR.MINOR.PATCH, without
# the leading v, and GITHUB_RUN_NUMBER. The same image is also tagged latest.
# latest is a tag on that package version, not a second version. There is no
# sha tag and no v* image tag. A push reads GH_TOKEN or GITHUB_TOKEN
# (packages:write). The token is never printed. Podman must be on PATH. The
# image is the shadow JAR make build already wrote, on the JRE named in the
# Containerfile. Set PODMAN_ROOTFUL=1 to run sudo podman. If the v* tag or the
# run number is missing, the push fails instead of inventing a version.
#
# publish-github publishes that same MAJOR.MINOR.PATCH-RUN release and uploads
# the JAR make build already wrote. It does not publish a v* release or a sha
# tag. It reads GH_TOKEN or GITHUB_TOKEN (contents:write). The token is never
# printed. gh must be on PATH. This target does not assemble the JAR.
# Gradle reads VERSION for the JAR name. The published tag does not.
#
# cleanup-container-versions and cleanup-github-releases keep the version just
# published and exactly one former, and delete every older one. One existing
# version is left in place. They use the same token as publish and do not print
# it. These targets do not publish to Maven Central, GitHub Packages, or npm.

SHELL = /bin/sh

.PHONY: all setup build test package report docs image publish-container publish-github cleanup-container-versions cleanup-github-releases

# Default for local development: compile, test, and collect the report. No LibreOffice, no Podman.
all: build test report

GRADLEW = ./gradlew

setup:
	sh scripts/run-logged.sh build/job-logs/setup.log $(GRADLEW) --version
	sh scripts/run-logged.sh build/job-logs/setup-resolve.log $(GRADLEW) --console=plain resolveDependencies

build:
	sh scripts/run-logged.sh build/job-logs/build.log $(GRADLEW) --console=plain classes testClasses assemble
	sh scripts/run-logged.sh build/job-logs/dependencies.txt $(GRADLEW) --console=plain dependencies --configuration runtimeClasspath

test:
	sh scripts/run-logged.sh build/job-logs/test.log $(GRADLEW) --console=plain test
	sh scripts/run-logged.sh build/job-logs/contract-install.log npm ci --prefix shared
	sh scripts/run-logged.sh build/job-logs/contract-test.log npm test --prefix shared
	sh scripts/run-logged.sh build/job-logs/client-install.log npm ci --prefix client
	sh scripts/run-logged.sh build/job-logs/client-test.log npm test --prefix client

package:
	$(GRADLEW) assemble

# Assembles build/pipeline-report from logs, tests, coverage, the shadow JAR,
# and container or release metadata when those files are present.
report:
	python3 scripts/assemble-report.py

# Renders docs/**/*.md to HTML under build/docs. That HTML is not packed into the JAR or the image.
docs:
	sh scripts/run-logged.sh build/job-logs/docs.log python3 scripts/render-docs.py docs build/docs

# Builds the container from the shadow JAR. Does not push.
image:
	sh scripts/publish-container.sh

# Builds and pushes the container. Does not run Gradle.
publish-container:
	sh scripts/publish-container.sh --push

# Creates the MAJOR.MINOR.PATCH-RUN release and attaches the shadow JAR in build/libs.
# The JAR is produced by make build. The release is not named with a v* tag.
publish-github:
	sh scripts/run-logged.sh build/job-logs/publish-github.log sh scripts/publish-github.sh

# After a successful image push: keep that package version and one former.
cleanup-container-versions:
	sh scripts/run-logged.sh build/job-logs/cleanup-container-versions.log python3 scripts/cleanup-published.py container

# After a successful GitHub publish: keep that release and one former.
cleanup-github-releases:
	sh scripts/run-logged.sh build/job-logs/cleanup-github-releases.log python3 scripts/cleanup-published.py releases
