# Local and CI entry points for E-Rechnung.
# Portable to BSD make (macOS) and GNU make. Recipes use POSIX sh.
# Requires Java 25 and the Gradle wrapper (./gradlew).
# Does not require a system Gradle install or LibreOffice.
# make image and make publish-container require Podman.
#
#   make                 compile, test, and collect the pipeline report
#   make setup           resolve runtime and test classpaths
#   make build           compile sources and build the shadow JAR
#   make test            run unit tests and write coverage
#   make report          assemble build/pipeline-report
#   make docs            render docs/ to HTML under build/docs
#   make package         build the runnable shadow JAR
#   make image           build the container image from the shadow JAR, no push
#   make publish-container  push ghcr.io/rbe/erechnung
#   make publish-github  upload the shadow JAR from build/libs to a GitHub release
#
# publish-container reads IMAGE (default ghcr.io/rbe/erechnung) and VERSION
# (default 1.0.0). A push also reads GH_TOKEN or GITHUB_TOKEN (packages:write).
# The token is never printed. Podman must be on PATH. The image is the shadow
# JAR make build already wrote, on the JRE named in the Containerfile.
# Set PODMAN_ROOTFUL=1 to run sudo podman.
#
# publish-github reads RELEASE_TAG and either GH_TOKEN or GITHUB_TOKEN.
# The token needs contents:write and is never printed. gh must be on PATH.
# The JAR is the one make build already wrote. This target does not assemble it.
# When VERSION is set, that value is the JAR version and the image tag.
# These targets do not publish to Maven Central, GitHub Packages, or npm.

SHELL = /bin/sh

.PHONY: all setup build test package report docs image publish-container publish-github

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

# Attaches the shadow JAR in build/libs to an existing GitHub release.
# The JAR is produced by make build.
publish-github:
	sh scripts/run-logged.sh build/job-logs/publish-github.log sh scripts/publish-github.sh
