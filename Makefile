# E-Rechnung. The Makefile is the interface. A laptop and CI run the same targets.
# GNU Make 3.81. Recipes use POSIX sh.
# Make contract: project-setup. Delivery contract: github-pipeline.
# This makefile sets the command variables of the contract and includes
# sdlc.mk from the installed skill before any target. sdlc.mk defines help,
# the contract targets, the image targets, version, publish tags, cleanup,
# and report. Do not define one of those targets again below the include.
#
# Gradle runs in Podman, in the Gradle image of jvm.mk (JDK 25). The host
# needs no JDK. jvm.mk of the r-jvm skill follows sdlc.mk and adds wrapper,
# jvm-tooling, and podman-socket. GRADLE_VERSION is set below to the version
# of gradle/wrapper/gradle-wrapper.properties, so make wrapper keeps that
# version. No test starts a container, so no target needs the Podman
# socket. node.mk of the r-node skill adds the package tool targets for
# client/ and shared/.
#
# The published version is the nearest strict vMAJOR.MINOR.PATCH tag, without
# the v, plus GITHUB_RUN_NUMBER. The repository tag is v1.0.0.

NAME ?= erechnung
OWNER ?= rbe
PACKAGE ?= $(OWNER)/$(NAME)
KEEP_VERSIONS ?= 2
HELP_LEAD ?= E-Rechnung. The Makefile is the interface. A laptop and CI run the same targets.
JAR_GLOB ?= build/libs/$(NAME)-*.jar
# The Gradle version of the wrapper. jvm.mk keeps this value and builds
# GRADLE_IMAGE from it.
GRADLE_VERSION ?= 9.8.1
GRADLE_IMAGE ?= docker.io/library/gradle:$(GRADLE_VERSION)-jdk25
# GITHUB_RUN_NUMBER reaches Gradle for the version of the jar. jvm.mk builds
# the podman run line from GRADLE_RUN_ARGS, and host mode ignores it.
GRADLE_RUN_ARGS = -e GITHUB_RUN_NUMBER
GRADLE ?= $(GRADLE_RUN) $(GRADLE_IMAGE) gradle --console=plain
# Host mode (TOOLS=host of r-project-setup): Gradle runs from the JDK on
# PATH, for a machine without Podman, such as a cloud session. In host
# mode GRADLE_RUN drops the image name that follows it.
ifeq ($(value TOOLS),host)
GRADLE = $(GRADLE_RUN) $(GRADLE_IMAGE) ./gradlew --console=plain
endif

# The Node run of r-node/node.mk for the UI package erechnung/ui at the top
# of the repository (docs/adr/ADR-0010.md rule 7). NODE_SETUP installs its
# packages, and NODE_DEPS unpacks them in the jobs after setup.

# The command variables of the contract. A # inside one is written \#.
SETUP_CMD = set -eu; \
	$(GRADLE) --version; \
	$(GRADLE) resolveDependencies; \
	$(NODE_SETUP)
BUILD_CMD = set -eu; \
	$(GRADLE) assemble; \
	jars=$$(ls $(JAR_GLOB) 2>/dev/null | grep -v -- '-original.jar$$' || true); \
	test "$$(printf '%s\n' "$$jars" | grep -c .)" -eq 1; \
	mkdir -p build/dist; \
	cp "$$jars" build/dist/$(NAME).jar
# The test task builds the shadow JAR first. PackagingTest checks that JAR.
# Then Vitest runs the tests of the UI package erechnung/ui.
TEST_CMD = set -eu; \
	$(GRADLE) test jacocoTestReport; \
	$(NODE_DEPS); \
	$(NODE) npm test
FORMAT_CMD = set -eu; $(GRADLE) spotlessCheck; $(NODE_DEPS); $(NODE) npm run --silent format
FORMAT_FIX_CMD = set -eu; $(GRADLE) spotlessApply; $(NODE_DEPS); $(NODE) npm exec -- prettier --write ui
LINT_CMD = set -eu; $(GRADLE) checkstyleMain checkstyleTest; $(NODE_DEPS); $(NODE) npm run --silent lint; $(NODE) npm run --silent typecheck
# No integration entry. The build has no integrationTest task.
INTEGRATION_CMD = true
# GRADLE_COVERAGE of jvm.mk gives diff-cover the report with paths from the
# root of the repository, such as server/src/main/java.
COVERAGE_CMD = $(GRADLE_COVERAGE)
# The tests that cover the diff. make coverage writes the coverage map.
# The test task sets forkEvery = 1, so each test class has its own entry.
TEST_CHANGED_RUNNER = $(GRADLE) test
TEST_CHANGED_ARG = --tests
RENDER_DOCS = 1
PUBLISH_IMAGE = 1

# The image targets come from container.mk. make image builds the image
# from the tested JAR in build/dist. No Gradle runs in it, and nothing is
# pushed. publish-container builds that image first.
CONTAINERFILE = build/image-context/Containerfile
IMAGE_CONTEXT = build/image-context
IMAGE_BUILD_ARGS = --pull --build-arg "VERSION=$${IMAGE_VERSION:-local}" --build-arg "REVISION=$(or $(GITHUB_SHA),local)"
SMOKE_ARGS = --help
# The image is a command line tool and has no native install. make install
# writes a launcher that runs the image with the working directory at /data,
# as the README shows. HOST_PORT is empty, so the launcher publishes no port.
INSTALL_LAUNCHER = 1
HOST_PORT =
# The launcher mounts the directory of the caller. :Z would relabel every file
# below it, which fails in a home directory (~/.Trash on macOS).
LAUNCH_ARGS = --security-opt label=disable -v "$$PWD:/data"
IMAGE_PREPARE = test -f build/dist/$(NAME).jar; \
	rm -rf build/image-context; \
	mkdir -p build/image-context; \
	cp build/dist/$(NAME).jar build/image-context/erechnung.jar; \
	cp scripts/container-entrypoint.sh build/image-context/entrypoint.sh; \
	cp .containerignore build/image-context/.containerignore; \
	cp Containerfile build/image-context/Containerfile

include .claude/skills/r-github-pipeline/sdlc.mk
include .claude/skills/r-jvm/jvm.mk
include .claude/skills/r-node/node.mk

# Project targets.

.PHONY: clean contract-check

# help-group: Project
contract-check: ## Check shared/openapi.json against the OrgMe subsystem contract
	@set -eu; $(NODE_DEPS); $(NODE) npm run --silent contract-check

# help-group: Project
clean: ## Remove build/ and .gradle/
	rm -rf build .gradle
