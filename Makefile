# E-Rechnung. The Makefile is the interface. A laptop and CI run the same targets.
# GNU make. Recipes use POSIX sh. sdlc.mk is the shared pipeline makefile.
# Java 25 comes from the Gradle toolchain. The wrapper is ./gradlew.
# Podman builds and pushes the image. LibreOffice is not required here.
#
#   make                     list targets
#   make ci                  setup, build, test, docs, and report. Does not publish
#   make setup               resolve runtime and test classpaths into the Gradle cache
#   make build               shadow JAR, staged at build/dist/erechnung.jar
#   make test                unit tests, JUnit XML, and JaCoCo
#   make report              write build/report/index.md
#   make docs                render docs/ to HTML under build/docs
#   make image               build the image from the staged JAR. No push
#   make publish-container   push the version, and latest on the default branch
#   make publish-github      GitHub release of that version with the staged JAR
#
# The published version is the nearest strict vMAJOR.MINOR.PATCH tag, without
# the v, plus GITHUB_RUN_NUMBER. The repository tag is v1.0.0. A nearer
# pre-release tag fails the publish. There is no sha tag and no bare v* tag.
# publish-tags adds latest only on the default branch. Cleanup then keeps that
# run and the next-lower run on the same line, and it leaves latest and any
# tag that is not MAJOR.MINOR.PATCH-<run>. Any other ref tags the version only.

NAME ?= erechnung
OWNER ?= rbe
IMAGE_NAME ?= ghcr.io/$(OWNER)/$(NAME)
IMAGE ?= $(IMAGE_NAME)
PACKAGE ?= $(OWNER)/$(NAME)
KEEP_VERSIONS ?= 2
SDLC_JOBS ?= setup build test docs publish-container publish-github
HELP_LEAD ?= E-Rechnung. The Makefile is the interface. A laptop and CI run the same targets.
CI_IMAGE ?= localhost/$(NAME):ci
# Host JDK. Recorded under Divergences in docs/pipeline-rules.md.
GRADLE ?= ./gradlew --console=plain

include sdlc.mk

.PHONY: login

setup: ## Match CI: resolve Gradle dependencies into the Gradle cache
	@$(call SDLC_LOG,setup,_setup)

build: ## Match CI: build the runnable JAR and stage it in build/dist
	@$(call SDLC_LOG,build,_build)

# The test task builds the shadow JAR first. PackagingTest checks that JAR, so this
# target succeeds on a clean checkout and when CI runs test without the build job.
test: ## Match CI: tests, JUnit XML, and coverage under build/
	@$(call SDLC_LOG,test,_test)

docs: ## Match CI: render docs/ to HTML under build/docs
	@$(call SDLC_LOG,docs,_docs)

login: ## Match CI: log in to ghcr.io with REGISTRY_USER and REGISTRY_TOKEN
	@set -eu; \
	if [ -z "$${REGISTRY_USER:-}" ] || [ -z "$${REGISTRY_TOKEN:-}" ]; then \
	  echo "login: set REGISTRY_USER and REGISTRY_TOKEN. The token is not printed." >&2; \
	  exit 1; \
	fi; \
	printf '%s\n' "$$REGISTRY_TOKEN" | podman login ghcr.io --username "$$REGISTRY_USER" --password-stdin

image: ## Build the image from the tested JAR. No Gradle, no push
	@set -eu; \
	podman=podman; \
	if [ "$${PODMAN_ROOTFUL:-}" = 1 ]; then podman="sudo podman"; fi; \
	if ! command -v podman >/dev/null 2>&1; then \
	  if command -v sudo >/dev/null 2>&1 && command -v apt-get >/dev/null 2>&1; then \
	    sudo apt-get update; \
	    sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -o Dpkg::Options::=--force-confdef -o Dpkg::Options::=--force-confold podman; \
	  else \
	    echo "image: podman is required on PATH." >&2; \
	    exit 1; \
	  fi; \
	fi; \
	test -f build/dist/$(NAME).jar; \
	rm -rf build/image-context; \
	mkdir -p build/image-context; \
	cp build/dist/$(NAME).jar build/image-context/erechnung.jar; \
	cp scripts/container-entrypoint.sh build/image-context/entrypoint.sh; \
	cp .containerignore build/image-context/.containerignore; \
	cp Containerfile build/image-context/Containerfile; \
	revision="$${GITHUB_SHA:-}"; \
	if [ -z "$$revision" ]; then revision=$$(git rev-parse HEAD 2>/dev/null || printf '%s' unknown); fi; \
	version="$${IMAGE_VERSION:-local}"; \
	$$podman build -f build/image-context/Containerfile --pull \
	  --build-arg "VERSION=$$version" \
	  --build-arg "REVISION=$$revision" \
	  --label org.opencontainers.image.source="https://github.com/$(PACKAGE)" \
	  -t "$(CI_IMAGE)" build/image-context; \
	$$podman run --rm "$(CI_IMAGE)" --help

publish-container: ## Match CI: push the version, and latest on the default branch
	@$(call SDLC_LOG,publish-container,_publish-container)

publish-github: ## Match CI: release MAJOR.MINOR.PATCH-run with the tested JAR
	@$(call SDLC_LOG,publish-github,_publish-github)

clean: ## Remove build/ and .gradle/
	rm -rf build .gradle

_setup:
	@set -eu; \
	$(GRADLE) --version; \
	$(GRADLE) resolveDependencies; \
	printf '# setup\n\nDependencies resolved into the Gradle cache.\n' > build/summaries/setup.md

_build:
	@set -eu; \
	$(GRADLE) assemble; \
	jars=$$(ls build/libs/$(NAME)-*.jar 2>/dev/null | grep -v -- '-original.jar$$' || true); \
	test "$$(printf '%s\n' "$$jars" | grep -c .)" -eq 1; \
	mkdir -p build/dist; \
	cp "$$jars" build/dist/$(NAME).jar; \
	printf '# build\n\nJAR build/dist/%s.jar\n' "$(NAME)" > build/summaries/build.md

_test:
	@set -eu; \
	$(GRADLE) test jacocoTestReport; \
	printf '# test\n\nJUnit XML in build/test-results. Coverage in build/reports/jacoco.\n' > build/summaries/test.md

_docs:
	@set -eu; \
	mkdir -p build/docs; \
	python3 scripts/render-docs.py docs build/docs; \
	printf '# docs\n\n%s HTML files.\n' "$$(find build/docs -type f | wc -l | tr -d ' ')" > build/summaries/docs.md

_publish-container:
	@set -eu; \
	podman=podman; \
	if [ "$${PODMAN_ROOTFUL:-}" = 1 ]; then podman="sudo podman"; fi; \
	version=$$($(THIS_MAKE) -s --no-print-directory version); \
	case "$$version" in \
	  v*) echo "publish-container: refusing to push a v* tag." >&2; exit 1 ;; \
	esac; \
	mkdir -p build; \
	printf '%s\n' "$$version" > build/publish-version.txt; \
	IMAGE_VERSION="$$version" $(THIS_MAKE) --no-print-directory image; \
	tags=$$($(THIS_MAKE) -s --no-print-directory publish-tags); \
	for tag in $$tags; do \
	  $$podman tag "$(CI_IMAGE)" "$(IMAGE):$$tag"; \
	  $$podman push "$(IMAGE):$$tag"; \
	done; \
	shown=$$(printf '%s\n' "$$tags" | sed 's/^/- /'); \
	printf '# publish-container\n\nStatus: pushed\nImage: %s\nTags:\n%s\n' "$(IMAGE)" "$$shown" > build/summaries/publish-container.md

_publish-github:
	@set -eu; \
	version=$$($(THIS_MAKE) -s --no-print-directory version); \
	case "$$version" in \
	  v*) echo "publish-github: refusing a v* release name." >&2; exit 1 ;; \
	esac; \
	if [ -z "$${GH_TOKEN:-}" ] && [ -z "$${GITHUB_TOKEN:-}" ]; then \
	  echo "publish-github: set GH_TOKEN or GITHUB_TOKEN with contents:write. The token is not printed." >&2; \
	  exit 1; \
	fi; \
	if [ -z "$${GH_TOKEN:-}" ]; then GH_TOKEN="$$GITHUB_TOKEN"; export GH_TOKEN; fi; \
	command -v gh >/dev/null 2>&1 || { echo "publish-github: gh is required on PATH." >&2; exit 1; }; \
	test -f build/dist/$(NAME).jar; \
	asset=build/dist/$(NAME)-$$version.jar; \
	cp build/dist/$(NAME).jar "$$asset"; \
	if gh release view "$$version" >/dev/null 2>&1; then \
	  gh release upload "$$version" "$$asset" --clobber; \
	else \
	  gh release create "$$version" "$$asset" --title "$$version" \
	    --notes "E-Rechnung $$version." --target "$$(git rev-parse HEAD)"; \
	fi; \
	printf '# publish-github\n\nStatus: released\nRelease: %s\n' "$$version" > build/summaries/publish-github.md

# Gradle writes jacocoTestReport.xml. A file named jacoco.xml is not the report.
# This runs before the shared report recipe, which copies build/summaries into index.md.
report: jacoco-coverage

.PHONY: jacoco-coverage
jacoco-coverage:
	@python3 scripts/jacoco-coverage.py
