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
# the v, plus GITHUB_RUN_NUMBER.

NAME ?= erechnung
OWNER ?= rbe
PACKAGE ?= $(OWNER)/$(NAME)
KEEP_VERSIONS ?= 2
HELP_LEAD ?= E-Rechnung. The Makefile is the interface. A laptop and CI run the same targets.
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
# The task distJar copies the JAR of the current version to build/dist, which the image
# takes. build/libs is no source, because it also keeps the JARs of earlier versions.
BUILD_CMD = $(GRADLE) assemble
# The test task builds the shadow JAR first. PackagingTest checks that JAR.
# Then Vitest runs the tests of the UI package erechnung/ui. It prints only failed
# tests and the totals, and build/test-results/vitest.xml holds every test.
TEST_CMD = set -eu; \
	$(GRADLE) test jacocoTestReport; \
	$(NODE_DEPS); \
	$(NODE) npm test -- $(VITEST_ARGS)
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
# Only make run binds a port of the host. It sets HOST_PORT for itself, below.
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

# make run starts the pod erechnung-pod (docs/adr/ADR-2026-12-23-fj8.md). It holds
# the HTTP API and Odisee, which makes the PDF of POST /invoices/from-template. The
# image of Odisee is only used here: make image in the checkout of odisee builds it.
# DATA_DIR is the folder of the host that the API sees as its working directory /data.
RUN_IMAGE = 1
RUN_BIND = 127.0.0.1
DATA_DIR = data
ODISEE_IMAGE ?= localhost/odisee:local
# Odisee writes its token and its certificate to this volume, and E-Rechnung reads
# them there. The data folder /odisee of Odisee holds the filled templates, and only
# Odisee sees it. Both are in memory, so nothing of them stays after make stop.
ODISEE_VOLUME = $(POD)-odisee
RUN_PREPARE = $(TOKEN_CHECK); mkdir -p "$(DATA_DIR)"; data_dir=$$(cd "$(DATA_DIR)" && pwd); \
	podman volume create --ignore --opt type=tmpfs --opt device=tmpfs --opt o=mode=1777,size=1m "$(ODISEE_VOLUME)" >/dev/null; \
	podman image exists "$(ODISEE_IMAGE)" || printf '%s\n' "The image $(ODISEE_IMAGE) is missing, so POST /invoices/from-template does not work. Run make build and make image in the checkout of odisee." >&2; \
	$(LOGIN_PREPARE)
RUN_ARGS = -v "$$data_dir:/data:Z" -v "$(ODISEE_VOLUME):/odisee:ro,z" \
	-e ODISEE_URL=https://127.0.0.1:8080/odisee -e ODISEE_DIR=/odisee $(TOKEN_ARGS) $(LOGIN_ARGS)
# A program sends the token of ORGME_TOKEN_FILE. The variable names a file with mode 600 by
# its absolute path (docs/adr/ADR-2026-12-23-fj8.md rule 3).
TOKEN_ARGS = $${ORGME_TOKEN_FILE:+-e ORGME_TOKEN_FILE=/api-token -v "$$ORGME_TOKEN_FILE:/api-token:ro,z"}
# A wrong file stops make run here, before it replaces the running pod.
TOKEN_CHECK = case "$${ORGME_TOKEN_FILE:-/}" in (/*) ;; (*) echo "ORGME_TOKEN_FILE must be an absolute path." >&2; exit 1 ;; esac; \
	if [ -n "$${ORGME_TOKEN_FILE:-}" ] && [ -z "$$(find "$$ORGME_TOKEN_FILE" -prune -type f -perm 600)" ]; then \
		echo "ORGME_TOKEN_FILE must name a file with mode 600." >&2; exit 1; fi
# With the image of the login service rbe/orgme-login, make run also starts that service,
# prints its sign-in link, and mounts the client folder of E-Rechnung (docs/adr/ADR-0010.md
# rule 10). LOGIN_PREPARE sets the shell variable login_client, which LOGIN_ARGS reads in the
# same recipe.
LOGIN_IMAGE ?= localhost/orgme-login:local
LOGIN_STATE_DIR ?= $${XDG_STATE_HOME:-$$HOME/.local/state}/orgme-login
LOGIN_SERVICE = LOGIN_IMAGE="$(LOGIN_IMAGE)" LOGIN_STATE_DIR="$(LOGIN_STATE_DIR)" sh scripts/login-service.sh erechnung
LOGIN_PREPARE = login_client=$$($(LOGIN_SERVICE) "$(HOST_PORT)" 8449) || exit 1
LOGIN_ARGS = $${login_client:+-e ORGME_LOGIN_CLIENT_DIR=/login-client -v "$$login_client:/login-client:ro,z"}
POD_MEMBERS_CMD = printf '%s\n' "odisee $(ODISEE_IMAGE)"
POD_MEMBER_ARGS = --tmpfs /odisee:rw,mode=1777,size=1g -v "$(ODISEE_VOLUME):/odisee/tls:z" \
	-e ORGME_SUBSYSTEM_DIR=/odisee -e ORGME_TOKEN_FILE=/odisee/tls/token

# After a push to the default branch passed, the CI job release-tag tags the
# version of this file, if it is higher than the newest v* tag.
TAG_VERSION_FILE = package.json

include .claude/skills/r-github-pipeline/sdlc.mk
include .claude/skills/r-jvm/jvm.mk
include .claude/skills/r-node/node.mk

# Project targets.

run check-host-port: HOST_PORT = 8449

# make pod-test makes one invoice with Odisee. It needs the image of Odisee, which CI
# does not have. So POD_TEST_CMD stands after the include, and make integration does
# not run it.
POD_TEST_IMAGE = $(CURL_IMAGE)
POD_TEST_ARGS = --user 0:0
POD_TEST_CMD = sh scripts/pod-test.sh
_container-pod-test: DATA_DIR = build/pod-test
# The test calls the API as a program, without a sign-in and without a token.
_container-pod-test: LOGIN_PREPARE = login_client=
_container-pod-test: TOKEN_ARGS =
_container-pod-test: TOKEN_CHECK = true

.PHONY: clean contract-check demo-data _demo-data sign-in

# help-group: Project
sign-in: ## Print a new sign-in link of the login service
	@client=$$($(LOGIN_SERVICE) 8449 8449) || exit 1; \
	if [ -z "$$client" ]; then echo "sign-in: the image $(LOGIN_IMAGE) is missing. Without it, E-Rechnung needs no sign-in." >&2; exit 1; fi

# help-group: Project
contract-check: ## Check shared/openapi.json against the OrgMe subsystem contract
	@set -eu; $(NODE_DEPS); $(NODE) npm run --silent contract-check

# make demo-data writes invented invoices into the demo folder DEMO_DIR
# (docs/adr/ADR-0010.md). make demo-data of rbe/orgme calls this target with
# its own DEMO_DIR. The folder is /demo in Podman and has its own path in host mode.
DEMO_DIR ?= build/demo
DEMO_PATH = $(abspath $(DEMO_DIR))
DEMO_TARGET = $(if $(filter host,$(value TOOLS)),$(DEMO_PATH),/demo)
_demo-data: GRADLE_RUN_ARGS += -v "$(DEMO_PATH)":/demo:Z
_demo-data:
	@mkdir -p "$(DEMO_PATH)"
	@$(GRADLE) --quiet demoData --args="$(DEMO_TARGET)"

# help-group: Project
demo-data: ## Write invented invoices to DEMO_DIR (default build/demo), for a test without your own data
	@$(THIS_MAKE) --no-print-directory _demo-data

# help-group: Project
clean: ## Remove build/ and .gradle/
	rm -rf build .gradle
