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
IMAGE_NAME ?= ghcr.io/$(OWNER)/$(NAME)
IMAGE ?= $(IMAGE_NAME)
PACKAGE ?= $(OWNER)/$(NAME)
KEEP_VERSIONS ?= 2
SDLC_JOBS ?= setup build test docs publish-container publish-github
SDLC_CI ?= setup build editorconfig format lint test integration coverage docs report
HELP_LEAD ?= E-Rechnung. The Makefile is the interface. A laptop and CI run the same targets.
CI_IMAGE ?= localhost/$(NAME):ci
JAR_GLOB ?= build/libs/$(NAME)-*.jar
# The Gradle version of the wrapper. jvm.mk keeps this value and builds
# GRADLE_IMAGE from it.
GRADLE_VERSION ?= 9.8.1
GRADLE_IMAGE ?= docker.io/library/gradle:$(GRADLE_VERSION)-jdk25
GRADLE_RUN ?= mkdir -p "$(GRADLE_CACHE)" && podman run --rm $(PODMAN_NET_ARGS) $(MAVEN_MIRROR_ARGS) -e CI -e GITHUB_RUN_NUMBER -e GRADLE_USER_HOME=/gradle \
	-v "$(GRADLE_CACHE)":/gradle:Z -v "$(CURDIR)":/work:Z -w /work
GRADLE ?= $(GRADLE_RUN) $(GRADLE_IMAGE) gradle --console=plain
# Host mode (TOOLS=host of r-project-setup): Gradle runs from the JDK on
# PATH, for a machine without Podman, such as a cloud session. In host
# mode GRADLE_RUN drops the image name that follows it.
ifeq ($(value TOOLS),host)
GRADLE = $(GRADLE_RUN) $(GRADLE_IMAGE) ./gradlew --console=plain
endif

# The command variables of the contract. A # inside one is written \#.
SETUP_CMD = set -eu; \
	mkdir -p build/logs build/summaries; \
	$(GRADLE) --version; \
	$(GRADLE) resolveDependencies; \
	printf '\# setup\n\nDependencies resolved into the Gradle cache.\n' > build/summaries/setup.md
BUILD_CMD = set -eu; \
	$(GRADLE) assemble; \
	jars=$$(ls $(JAR_GLOB) 2>/dev/null | grep -v -- '-original.jar$$' || true); \
	test "$$(printf '%s\n' "$$jars" | grep -c .)" -eq 1; \
	mkdir -p build/dist build/summaries; \
	cp "$$jars" build/dist/$(NAME).jar; \
	printf '\# build\n\nJAR build/dist/%s.jar\n' "$(NAME)" > build/summaries/build.md
# The test task builds the shadow JAR first. PackagingTest checks that JAR.
TEST_CMD = set -eu; \
	$(GRADLE) test jacocoTestReport; \
	mkdir -p build/summaries; \
	printf '\# test\n\nJUnit XML in build/test-results. Coverage in build/reports/jacoco.\n' > build/summaries/test.md
FORMAT_CMD = $(GRADLE) spotlessCheck
FORMAT_FIX_CMD = $(GRADLE) spotlessApply
LINT_CMD = $(GRADLE) checkstyleMain checkstyleTest
# No integration entry. The build has no integrationTest task.
INTEGRATION_CMD = true
# diff-cover finds Java sources under src/main/java and src/test/java. The
# Java code of this repository is under server/src, so the diff drops the
# server/ prefix before diff-cover reads it. The recipe writes the new text
# into the same file and does not rename a file over it. On a Mac, the
# Podman machine can keep the old file of a rename, and diff-cover then
# finds no build/change.diff.
COVERAGE_CMD = set -eu; \
	$(GRADLE) test jacocoTestReport; \
	$(PYTHON) .claude/skills/r-project-report/scripts/jacoco_cover_map.py; \
	sed 's|server/src/|src/|g' build/change.diff > build/change.diff.tmp; \
	cat build/change.diff.tmp > build/change.diff; \
	report=$$(find build -name jacocoTestReport.xml | head -n 1); \
	test -n "$$report"; \
	REPORT="$$report" $(DIFF_COVER)
# The tests that cover the diff. make coverage writes the coverage map.
# The test task sets forkEvery = 1, so each test class has its own entry.
TEST_CHANGED_CMD = chosen=$$($(PYTHON) .claude/skills/r-project-report/scripts/changed_tests.py --print) || exit 1; \
	chosen=$$(printf '%s' "$$chosen" | tr '\n' ' '); \
	if [ -z "$$chosen" ]; then printf '%s\n' "test-changed: no test covers the changed files. make test runs the full suite."; \
	else printf 'test-changed: %s\n' "$$chosen"; args=""; for name in $$chosen; do args="$$args --tests $$name"; done; $(GRADLE) test $$args; fi
RENDER_DOCS = 1
PUBLISH_IMAGE = 1

# The image targets come from container.mk. make image builds the image
# from the tested JAR in build/dist. No Gradle runs in it, and nothing is
# pushed. publish-container builds that image first.
CONTAINERFILE = build/image-context/Containerfile
IMAGE_CONTEXT = build/image-context
IMAGE_BUILD_ARGS = --pull --build-arg "VERSION=$${IMAGE_VERSION:-local}" --build-arg "REVISION=$(or $(GITHUB_SHA),local)"
SMOKE_ARGS = --help
IMAGE_PREPARE = test -f build/dist/$(NAME).jar; \
	rm -rf build/image-context; \
	mkdir -p build/image-context; \
	cp build/dist/$(NAME).jar build/image-context/erechnung.jar; \
	cp scripts/container-entrypoint.sh build/image-context/entrypoint.sh; \
	cp .containerignore build/image-context/.containerignore; \
	cp Containerfile build/image-context/Containerfile
PUBLISH_PREPARE = $(THIS_MAKE) --no-print-directory image

include .claude/skills/r-github-pipeline/sdlc.mk
include .claude/skills/r-jvm/jvm.mk
include .claude/skills/r-node/node.mk

# Project targets.

.PHONY: publish-github clean jacoco-coverage

# help-group: Delivery
publish-github: ## Match CI: release MAJOR.MINOR.PATCH-run with the tested JAR
	@$(call SDLC_LOG,publish-github,_publish-github)

# help-group: Project
clean: ## Remove build/ and .gradle/
	rm -rf build .gradle

_publish-github:
	@set -eu; \
	test -f build/dist/$(NAME).jar; \
	version=$$($(THIS_MAKE) -s --no-print-directory version); \
	asset=build/dist/$(NAME)-$$version.jar; \
	cp build/dist/$(NAME).jar "$$asset"; \
	$(THIS_MAKE) --no-print-directory gh-image; \
	if $(GH) release view "$$version" -R "$(PACKAGE)" >/dev/null 2>&1; then \
	  $(GH) release upload "$$version" "$$asset" -R "$(PACKAGE)" --clobber; \
	else \
	  $(GH) release create "$$version" "$$asset" -R "$(PACKAGE)" --title "$$version" \
	    --notes "E-Rechnung $$version." --target "$$(git rev-parse HEAD)"; \
	fi; \
	mkdir -p build/summaries; \
	printf '# publish-github\n\nStatus: released\nRelease: %s\n' "$$version" > build/summaries/publish-github.md

# jacoco_summary.py of r-project-report writes build/summaries/coverage.md
# from jacocoTestReport.xml. This runs before the report recipe of sdlc.mk,
# which copies build/summaries into index.md.
report: jacoco-coverage

jacoco-coverage:
	@$(PYTHON) .claude/skills/r-project-report/scripts/jacoco_summary.py
