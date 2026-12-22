# The Gradle targets of a project: wrapper and jvm-tooling. A project includes this file after project.mk or
# sdlc.mk, from the installed skill, and does not keep a copy of the
# targets in its Makefile.
#
#     include .claude/skills/r-project-setup/project.mk
#     include .claude/skills/r-jvm/jvm.mk
#
# A project that sets JDK_IMAGE, GRADLE_VERSION, GRADLE_IMAGE, GRADLE_CACHE,
# GRADLE_RUN, MAVEN_MIRROR, GRADLE_TOOL_IMAGE, TOOL_CONTAINERFILE, or
# TOOL_IMAGE_TAR before the include keeps its value. A project that only
# adds podman arguments sets GRADLE_RUN_ARGS and keeps GRADLE_RUN. A project that sets its own GRADLE_RUN adds
# $(MAVEN_MIRROR_ARGS) and $(GRADLE_RUN_ARGS) to it.
#
# MAVEN_MIRROR is empty by default, and Gradle then reads Maven Central.
# If it is a URL, Gradle reads each Maven Central artifact from that URL.
# Use it when Maven Central answers HTTP 429, for example
#   make test MAVEN_MIRROR=https://maven-central.storage-download.googleapis.com/maven2/
# reports.gradle beside this file is an init script. It adds the tasks
# jacocoRepoReport and testRepoReport, one report over every module, to
# each Gradle run of GRADLE_RUN, so the project build files stay as they are.
#
# A project that needs more than the JDK in the Gradle container, for
# example make, git, or a Podman client, keeps a Containerfile in
# tools/Containerfile. tool-image.mk of r-project-setup builds that image
# once, tags it localhost/NAME-tools:CHECKSUM, and reuses it. GRADLE_RUN
# calls $(TOOL_IMAGE_ENSURE) first. This file sets the default build
# argument --build-arg JDK_IMAGE=$(JDK_IMAGE), so the Containerfile may
# read ARG JDK_IMAGE. GRADLE_TOOL_IMAGE is the tool image, else JDK_IMAGE.
# GRADLE and GRADLE_PODMAN use $(GRADLE_TOOL_IMAGE). A project keeps no
# tool-image target of its own and needs no ifeq for host mode.
#
# GRADLE runs the Gradle wrapper: $(GRADLE) test. GRADLE_PODMAN runs it
# for a Gradle task that starts containers, such as Testcontainers: it
# starts the Podman API socket of this user with make podman-socket, and
# runs the wrapper with the host network and $(PODMAN_SOCKET_ARGS), so
# Gradle reaches the published ports of those containers on 127.0.0.1.
# A project names only its tasks, and sets GRADLE or GRADLE_PODMAN only
# when it needs another command.
#
# A new project, or a project with no wrapper yet, runs
#   make jvm-tooling
# once. It writes the wrapper, the build files, and the config files,
# and formats the project. NAME sets the project name in settings.gradle.
# A file already in the project stays as it is. Commit gradlew,
# gradlew.bat, and gradle/wrapper/.
#
# GNU Make 3.81. See project.mk for the rules of a recipe.

ifndef JVM_MK
JVM_MK := 1

# The folder of this file, read before another file is included.
JVM_MK_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))

# NAME, the project name of a new project, comes from tools.mk: the
# repository name of the remote origin, else the directory name.
# make jvm-tooling writes it to settings.gradle.
JDK_IMAGE ?= docker.io/library/eclipse-temurin:25-jdk
GRADLE_VERSION ?= 9.1.0
GRADLE_IMAGE ?= docker.io/library/gradle:$(GRADLE_VERSION)-jdk25
MAVEN_MIRROR ?=
# The init script maven-mirror.gradle beside this file does the change.
MAVEN_MIRROR_ARGS = $(if $(strip $(MAVEN_MIRROR)),-e MAVEN_MIRROR=$(strip $(MAVEN_MIRROR)) \
	-v "$(JVM_MK_DIR)maven-mirror.gradle":/gradle/init.d/r-maven-mirror.gradle:ro)
# Each project has its own Gradle user home on the host. Two Gradle
# containers that share one folder wait for each other's cache lock until
# the time runs out, because the release message does not reach another
# container. A project that sets its own GRADLE_RUN mounts $(GRADLE_CACHE).
GRADLE_CACHE ?= $$HOME/.gradle/projects/$(or $(NAME),$(notdir $(CURDIR)))
# GRADLE_RUN_ARGS holds extra podman run arguments, such as --init or -e
# variables. They come last, so a later -e or -w replaces an earlier one.
# Host mode ignores them.
GRADLE_RUN_ARGS ?=
# The init script reports.gradle is always mounted. GRADLE_USER_HOME is
# /gradle, so Gradle runs every script in /gradle/init.d.
REPORTS_ARGS = -v "$(JVM_MK_DIR)reports.gradle":/gradle/init.d/r-reports.gradle:ro
# The tool image is the one of tool-image.mk (r-project-setup): a project
# with tools/Containerfile gets the image that it builds, and GRADLE_RUN
# builds it on first use. Without that Containerfile GRADLE_TOOL_IMAGE is
# JDK_IMAGE and nothing builds. The Containerfile reads ARG JDK_IMAGE.
ifeq ($(strip $(value TOOL_IMAGE_DEFAULT_ARGS)),)
TOOL_IMAGE_DEFAULT_ARGS = --build-arg JDK_IMAGE=$(JDK_IMAGE)
endif
GRADLE_TOOL_IMAGE ?= $(or $(TOOL_IMAGE),$(JDK_IMAGE))
GRADLE_RUN ?= $(TOOL_IMAGE_ENSURE) && mkdir -p "$(GRADLE_CACHE)" && podman run --rm --quiet $(PODMAN_NET_ARGS) $(MAVEN_MIRROR_ARGS) $(REPORTS_ARGS) -e CI -e GRADLE_USER_HOME=/gradle \
	-v "$(GRADLE_CACHE)":/gradle:Z -v "$(CURDIR)":/work:Z -w /work $(GRADLE_RUN_ARGS)
GRADLE_WRAPPER ?= ./gradlew --no-daemon --console=plain
GRADLE ?= $(GRADLE_RUN) $(GRADLE_TOOL_IMAGE) $(GRADLE_WRAPPER)
# GRADLE_PODMAN adds the host network, unless PODMAN_NET_ARGS already
# names a network: Podman refuses a second --network.
GRADLE_PODMAN_NETWORK = $(if $(findstring --network,$(PODMAN_NET_ARGS)),,--network host)
GRADLE_PODMAN ?= $(THIS_MAKE) -s --no-print-directory podman-socket >/dev/null && \
	$(GRADLE_RUN) $(GRADLE_PODMAN_NETWORK) --security-opt label=disable $(PODMAN_SOCKET_ARGS) \
	$(GRADLE_TOOL_IMAGE) $(GRADLE_WRAPPER)
# Host mode (TOOLS=host of podman-python.mk): Gradle runs from the JDK on
# PATH. GRADLE_RUN drops the image name that follows it, so
# $(GRADLE_RUN) $(JDK_IMAGE) ./gradlew runs ./gradlew. GRADLE_PODMAN
# needs no socket, because a container that Gradle starts uses the
# engine of the host. These replace the values that the project set.
ifeq ($(value TOOLS),host)
GRADLE_RUN = env MAVEN_MIRROR="$(strip $(MAVEN_MIRROR))" sh -c 'shift; exec "$$@" --init-script "$(JVM_MK_DIR)reports.gradle" $(if $(strip $(MAVEN_MIRROR)),--init-script "$(JVM_MK_DIR)maven-mirror.gradle")' gradle-host
GRADLE_PODMAN = $(GRADLE_RUN) $(JDK_IMAGE) $(GRADLE_WRAPPER)
endif

# The recipe of COVERAGE_CMD. jacocoRepoReport and testRepoReport come
# from reports.gradle beside this file. They cover the root project and
# every module, so one command serves a single-module and a multi-module
# build. A project with another recipe sets COVERAGE_CMD to it.
GRADLE_COVERAGE ?= set -eu; \
	$(GRADLE) test jacocoRepoReport testRepoReport; \
	files=$$(find . \( -path ./apm_modules -o -path ./node_modules -o -path ./.claude \) -prune -o -path '*/build/jacoco/test.exec' -print | sed 's|^\./||' | sort | tr '\n' ' '); \
	$(PYTHON) .claude/skills/r-project-report/scripts/jacoco_cover_map.py $$files; \
	report=build/reports/jacoco/repo/jacocoRepoReport.xml; \
	repo=build/reports/jacoco/repo/jacocoRepo.xml; \
	$(PYTHON) .claude/skills/r-project-report/scripts/jacoco_repo_paths.py "$$report" "$$repo"; \
	$(PYTHON) .claude/skills/r-project-report/scripts/jacoco_summary.py "$$repo"; \
	REPORT="$$repo" $(DIFF_COVER)

.PHONY: wrapper jvm-tooling

# help-group: Tools
wrapper: ## Write the Gradle wrapper in Podman. A new project runs this once
	$(GRADLE_RUN) $(GRADLE_IMAGE) gradle --console=plain wrapper --gradle-version $(GRADLE_VERSION)

# One target for the Gradle tooling, every step through Podman:
# 1. build.gradle, settings.gradle with the name NAME, and
#    config/checkstyle/checkstyle.xml from the r-jvm skill, and
#    .editorconfig from r-project-setup, each one when missing
# 2. the Gradle wrapper (make wrapper) when gradlew is missing. Gradle
#    needs the settings file of step 1 to write it.
# 3. build/ and .gradle/ in .gitignore, each line when missing
# 4. make format-fix, so make format passes from the first commit
# A file already in the project stays as it is, and a Kotlin build file
# (build.gradle.kts, settings.gradle.kts) counts as present. Set the
# group in the build file afterwards.
jvm-tooling: ## Set up the wrapper, Gradle files, Checkstyle, and EditorConfig, then format
	@set -eu; \
	if [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then cp .claude/skills/r-jvm/templates/build.gradle build.gradle; fi; \
	if [ ! -f settings.gradle ] && [ ! -f settings.gradle.kts ]; then sed "s/'project-name'/'$(NAME)'/" .claude/skills/r-jvm/templates/settings.gradle > settings.gradle; fi; \
	if [ ! -f config/checkstyle/checkstyle.xml ]; then mkdir -p config/checkstyle; cp .claude/skills/r-jvm/templates/checkstyle.xml config/checkstyle/checkstyle.xml; fi; \
	if [ ! -f gradlew ]; then $(MAKE) --no-print-directory wrapper; fi; \
	if [ ! -f .editorconfig ]; then cp .claude/skills/r-project-setup/templates/editorconfig .editorconfig; fi; \
	touch .gitignore; \
	for line in build/ .gradle/; do \
	  if ! grep -qx "$$line" .gitignore; then printf '%s\n' "$$line" >> .gitignore; fi; \
	done; \
	$(MAKE) --no-print-directory format-fix

# help is the default goal. This fragment does not take it.
.DEFAULT_GOAL := help

endif
