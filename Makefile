# Local and CI entry points for E-Rechnung.
# Portable to BSD make (macOS) and GNU make. Recipes use POSIX sh.
# Requires Java 25 and the Gradle wrapper (./gradlew).
# Does not require a system Gradle install or LibreOffice.
#
#   make                 compile, test, and collect reports (default)
#   make setup           resolve runtime and test classpaths
#   make build           compile sources and build the shadow JAR
#   make test            run unit tests and write coverage
#   make report          collect test output and coverage
#   make docs            render docs/ to HTML under build/docs
#   make package         build the runnable shadow JAR
#   make publish-github  upload the shadow JAR from build/libs to a GitHub release
#
# publish-github reads RELEASE_TAG and either GH_TOKEN or GITHUB_TOKEN.
# The token needs contents:write and is never printed. gh must be on PATH.
# The JAR is the one make build already wrote. This target does not assemble it.
# When VERSION is set, that value is the JAR version.
# This target does not publish to Maven Central or GitHub Packages.

SHELL = /bin/sh

.PHONY: all setup build test package report docs publish-github

# Default for local development: compile, test, and collect reports. No LibreOffice.
all: build test report

GRADLEW = ./gradlew

setup:
	$(GRADLEW) --version
	$(GRADLEW) resolveDependencies

build:
	$(GRADLEW) classes testClasses assemble

test:
	$(GRADLEW) test

package:
	$(GRADLEW) assemble

# Copies JUnit output and JaCoCo coverage into build/pipeline-report.
# Succeeds when those directories have no files.
report:
	set -eu; \
	found=0; \
	if [ -d build/reports/tests ] && find build/reports/tests -type f | grep -q .; then \
	mkdir -p build/pipeline-report/tests; \
	cp -R build/reports/tests/. build/pipeline-report/tests/; \
	found=1; \
	fi; \
	if [ -d build/reports/jacoco ] && find build/reports/jacoco -type f | grep -q .; then \
	mkdir -p build/pipeline-report/coverage; \
	cp -R build/reports/jacoco/. build/pipeline-report/coverage/; \
	found=1; \
	fi; \
	if [ -d build/test-results/test ] && find build/test-results/test -type f | grep -q .; then \
	mkdir -p build/pipeline-report/test-results; \
	cp -R build/test-results/test/. build/pipeline-report/test-results/; \
	found=1; \
	fi; \
	if [ "$$found" -eq 0 ]; then \
	echo "report: no test or coverage artifacts; skipping."; \
	exit 0; \
	fi; \
	echo "report: collected test output and coverage in build/pipeline-report"

# Renders docs/**/*.md to HTML under build/docs. That HTML is not packed into the JAR.
docs:
	python3 scripts/render-docs.py docs build/docs

# Attaches the shadow JAR in build/libs to an existing GitHub release.
# The JAR is produced by make build.
publish-github:
	set -eu; \
	if [ -z "$${GH_TOKEN:-}" ] && [ -z "$${GITHUB_TOKEN:-}" ]; then \
	echo "publish-github: set GH_TOKEN or GITHUB_TOKEN with contents:write. The token is not printed." >&2; \
	exit 1; \
	fi; \
	if [ -z "$${RELEASE_TAG:-}" ]; then \
	echo "publish-github: set RELEASE_TAG to an existing GitHub release tag." >&2; \
	exit 1; \
	fi; \
	if [ -z "$${GH_TOKEN:-}" ]; then \
	GH_TOKEN="$${GITHUB_TOKEN}"; \
	export GH_TOKEN; \
	fi; \
	command -v gh >/dev/null 2>&1 || { echo "publish-github: gh is required on PATH." >&2; exit 1; }; \
	count=0; \
	jar=; \
	for f in build/libs/erechnung-*.jar; do \
	case "$$f" in \
	*'erechnung-*.jar') \
	echo "publish-github: no shadow JAR in build/libs. Run make build first." >&2; \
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
	echo "publish-github: expected one shadow JAR in build/libs, found $$count." >&2; \
	exit 1; \
	fi; \
	echo "publish-github: uploading $$jar to release $$RELEASE_TAG"; \
	gh release upload "$$RELEASE_TAG" "$$jar" --clobber
