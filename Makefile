# Local and CI entry points for E-Rechnung.
# Portable to BSD make (macOS) and GNU make. Recipes use POSIX sh.
# Requires Java 25 and the Gradle wrapper (./gradlew).
# Does not require a system Gradle install or LibreOffice.
#
#   make            compile and run unit tests (default)
#   make build      compile main and test sources
#   make test       run unit tests
#   make package    build the runnable shadow JAR
#   make publish    upload that JAR to an existing GitHub release
#
# publish reads RELEASE_TAG and either GH_TOKEN or GITHUB_TOKEN.
# The token needs contents:write and is never printed. gh must be on PATH.
# This target does not publish to Maven Central or GitHub Packages.

SHELL = /bin/sh

.PHONY: all build test package publish

# Default for local development: compile and test. No LibreOffice.
all: build test

GRADLEW = ./gradlew

build:
	$(GRADLEW) classes testClasses

test: build
	$(GRADLEW) test

package: build
	$(GRADLEW) assemble

# Attaches build/libs/erechnung-<version>.jar to an existing GitHub release.
publish: package
	set -eu; \
	if [ -z "$${GH_TOKEN:-}" ] && [ -z "$${GITHUB_TOKEN:-}" ]; then \
	echo "publish: set GH_TOKEN or GITHUB_TOKEN with contents:write. The token is not printed." >&2; \
	exit 1; \
	fi; \
	if [ -z "$${RELEASE_TAG:-}" ]; then \
	echo "publish: set RELEASE_TAG to an existing GitHub release tag." >&2; \
	exit 1; \
	fi; \
	if [ -z "$${GH_TOKEN:-}" ]; then \
	GH_TOKEN="$${GITHUB_TOKEN}"; \
	export GH_TOKEN; \
	fi; \
	command -v gh >/dev/null 2>&1 || { echo "publish: gh is required on PATH." >&2; exit 1; }; \
	count=0; \
	jar=; \
	for f in build/libs/erechnung-*.jar; do \
	case "$$f" in \
	*'erechnung-*.jar') \
	echo "publish: no shadow JAR in build/libs." >&2; \
	exit 1; \
	;; \
	*-original.jar) \
	;; \
	*) \
	count=$$((count + 1)); \
	jar="$$f"; \
	;; \
	esac; \
	done; \
	if [ "$$count" -ne 1 ]; then \
	echo "publish: expected one shadow JAR in build/libs, found $$count." >&2; \
	exit 1; \
	fi; \
	echo "publish: uploading $$jar to release $$RELEASE_TAG"; \
	gh release upload "$$RELEASE_TAG" "$$jar" --clobber
