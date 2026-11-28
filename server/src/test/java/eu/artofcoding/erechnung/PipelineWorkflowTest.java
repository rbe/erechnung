package eu.artofcoding.erechnung;

// id: ADR-0008

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PipelineWorkflowTest {

    private static final String SDLC_MK = ".claude/skills/r-github-pipeline/sdlc.mk";

    private static final List<String> JOBS =
            List.of(
                    "setup",
                    "build",
                    "test",
                    "docs",
                    "publish-container",
                    "publish-github",
                    "report");

    private static final Set<String> MAKE_RUNS =
            Set.of(
                    "make cleanup-actions-artifacts",
                    "make ci-scope",
                    "make setup",
                    "make build",
                    "make editorconfig",
                    "make format",
                    "make lint",
                    "make test",
                    "make integration",
                    "make coverage",
                    "make docs",
                    "make publish-container",
                    "make cleanup-container-versions",
                    "make publish-github",
                    "make cleanup-github-releases",
                    "make login",
                    "make report");

    private static final List<String> ALLOWED_ACTIONS =
            List.of(
                    "actions/checkout@",
                    "actions/upload-artifact@",
                    "actions/download-artifact@",
                    "actions/cache/restore@",
                    "actions/cache/save@");

    private static final Pattern JOB_KEY = Pattern.compile("^  [a-z0-9-]+:$");

    @Test
    @DisplayName(
            "The application pipeline stays in ci.yml and the client publishes from its own workflow")
    void
            should_keep_the_application_pipeline_separate_from_the_client_workflow_when_workflows_are_listed()
                    throws IOException {
        try (var files = Files.list(root().resolve(".github/workflows"))) {
            var names = files.map(path -> path.getFileName().toString()).sorted().toList();
            assertEquals(List.of("ci.yml", "publish-client.yml"), names);
        }
        var client = Files.readString(root().resolve(".github/workflows/publish-client.yml"));
        assertTrue(client.contains("workflow_dispatch:"));
        assertTrue(client.contains("\"client-v*\""));
        assertTrue(client.contains("npm publish"));
        assertTrue(client.contains("https://npm.pkg.github.com"));
        assertFalse(client.contains("make "));
        assertFalse(workflow().contains("publish-client"));
    }

    @Test
    @DisplayName("Pipeline jobs stay in pipeline order with the shared needs graph")
    void should_list_pipeline_jobs_in_order_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        assertEquals(JOBS, jobNames(yaml));
        assertFalse(
                jobBody(yaml, "setup").lines().anyMatch(line -> line.trim().startsWith("needs:")));
        assertTrue(jobBody(yaml, "build").contains("needs: setup"));
        assertTrue(jobBody(yaml, "test").contains("needs: setup"));
        assertFalse(jobBody(yaml, "test").contains("needs: build"));
        assertFalse(jobBody(yaml, "test").contains("needs.build"));
        assertTrue(jobBody(yaml, "docs").contains("needs: setup"));
        assertTrue(jobBody(yaml, "publish-container").contains("needs: [build, test]"));
        assertTrue(jobBody(yaml, "publish-github").contains("needs: [build, test]"));
        assertTrue(
                jobBody(yaml, "report")
                        .contains(
                                "needs: [setup, build, test, docs, publish-container, publish-github]"));
    }

    @Test
    @DisplayName("The Makefile includes the installed sdlc.mk and keeps no root copy")
    void should_include_the_installed_sdlc_makefile_when_the_makefile_is_read() throws Exception {
        assertFalse(Files.exists(root().resolve("sdlc.mk")));
        assertTrue(Files.exists(root().resolve(SDLC_MK)));

        var makefile = Files.readString(root().resolve("Makefile"));
        assertTrue(makefile.contains("include " + SDLC_MK));
        assertFalse(makefile.contains("include sdlc.mk"));
        assertFalse(makefile.contains("project.mk"));
        assertTrue(makefile.indexOf("include " + SDLC_MK) < makefile.indexOf("publish-github:"));
        assertTrue(makefile.contains("IMAGE_NAME ?= ghcr.io/$(OWNER)/$(NAME)"));
        assertTrue(makefile.contains("PACKAGE ?= $(OWNER)/$(NAME)"));
        assertTrue(makefile.contains("OWNER ?= rbe"));
        assertTrue(makefile.contains("NAME ?= erechnung"));
        for (var target :
                List.of(
                        "setup",
                        "build",
                        "test",
                        "lint",
                        "format",
                        "login",
                        "image",
                        "publish-container")) {
            assertFalse(makefile.lines().anyMatch(line -> line.startsWith(target + ":")), target);
        }
        assertFalse(makefile.lines().anyMatch(line -> line.startsWith("package:")));
        assertFalse(makefile.lines().anyMatch(line -> line.startsWith("all:")));
        assertFalse(makefile.lines().anyMatch(line -> line.equals("publish:")));
    }

    @Test
    @DisplayName("A run step is make")
    void should_limit_run_steps_to_make_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        var runs =
                yaml.lines()
                        .map(PipelineWorkflowTest::normalize)
                        .filter(line -> line.startsWith("run:"))
                        .toList();
        assertFalse(runs.isEmpty());
        for (var run : runs) {
            assertTrue(MAKE_RUNS.contains(run.substring("run: ".length())), run);
        }
        assertEquals(1, runs.stream().filter(line -> line.equals("run: make login")).count());
        assertFalse(yaml.contains("podman login"));
        assertFalse(yaml.contains("printf"));
        for (var line :
                yaml.lines().map(String::trim).filter(item -> item.startsWith("uses:")).toList()) {
            assertTrue(ALLOWED_ACTIONS.stream().anyMatch(line::contains), line);
        }
        assertFalse(yaml.contains("actions/setup-java@"));
        assertFalse(yaml.contains("apt-get"));
        assertFalse(yaml.contains(" tar "));
        assertFalse(yaml.contains("tee "));
        assertFalse(yaml.contains("gradle-user-home"));
        assertFalse(yaml.contains("build-output"));
        assertFalse(yaml.contains("shadow-jar"));
        assertFalse(yaml.contains("test-output"));
        assertFalse(yaml.contains("scripts/"));
    }

    @Test
    @DisplayName("Uploads set retention-days, one day for intermediates and 14 for report and docs")
    void should_set_retention_days_when_artifacts_are_uploaded() throws IOException {
        var blocks = uploadBlocks(workflow());
        assertFalse(blocks.isEmpty());
        for (var block : blocks) {
            assertTrue(block.contains("retention-days:"), block);
            var name = field(block, "name:");
            var days = Integer.parseInt(field(block, "retention-days:"));
            if (name.equals("report") || name.equals("docs")) {
                assertEquals(14, days, name);
            } else {
                assertEquals(1, days, name);
            }
        }
        var names = blocks.stream().map(block -> field(block, "name:")).toList();
        assertTrue(names.contains("jar"));
        assertTrue(names.contains("report"));
        assertTrue(names.contains("docs"));
        assertFalse(names.contains("gradle-user-home"));
        assertFalse(names.contains("build-output"));
    }

    @Test
    @DisplayName("setup frees artifact storage before it uploads")
    void should_delete_old_artifacts_before_upload_when_setup_is_read() throws IOException {
        var setup = jobBody(workflow(), "setup");
        assertTrue(setup.contains("actions: write"));
        assertTrue(
                lineIndex(setup, "run: make cleanup-actions-artifacts")
                        < lineIndex(setup, "run: make setup"));
        assertTrue(
                lineIndex(setup, "run: make cleanup-actions-artifacts")
                        < setup.indexOf("actions/upload-artifact@"));
        assertTrue(
                stepForRun(setup, "run: make cleanup-actions-artifacts")
                        .contains("GH_TOKEN: ${{ github.token }}"));
        assertTrue(setup.contains("run: make setup"));
        assertTrue(jobBody(workflow(), "build").contains("run: make build"));
        assertTrue(jobBody(workflow(), "test").contains("run: make test"));
        assertFalse(workflow().contains("setup-gradle"));
        assertFalse(workflow().contains("gradlew"));
        assertEquals(
                7,
                workflow()
                        .lines()
                        .filter(line -> line.trim().equals("runs-on: ubuntu-26.04"))
                        .count());
    }

    @Test
    @DisplayName(
            "publish jobs run on a manual dispatch or on the default branch with AUTO_PUBLISH and need the tested JAR")
    void should_limit_publish_to_dispatch_or_auto_publish_when_workflow_is_read()
            throws IOException {
        var yaml = workflow();
        var header = yaml.substring(0, yaml.indexOf("\njobs:"));
        assertTrue(header.contains("push:"));
        assertTrue(header.contains("workflow_dispatch:"));
        assertTrue(header.contains("publish-container"));
        assertTrue(header.contains("publish-github"));
        assertFalse(header.contains("pull_request:"));
        assertFalse(header.contains("tags:"));
        assertFalse(yaml.contains("sha-"));
        assertFalse(yaml.contains("VERSION:"));
        assertEquals(1, yaml.split("IMAGE: ghcr.io/rbe/erechnung", -1).length - 1);
        assertTrue(
                header.contains(
                        "SDLC_DEFAULT_BRANCH: ${{ github.event.repository.default_branch }}"));
        assertTrue(header.contains("cancel-in-progress:"));
        assertTrue(header.contains("github.event.repository.default_branch"));

        for (var job : List.of("publish-container", "publish-github")) {
            var publish = jobBody(yaml, job);
            assertTrue(publish.contains("github.event.repository.default_branch"), job);
            assertTrue(publish.contains("vars.AUTO_PUBLISH == 'true'"), job);
            assertTrue(publish.contains("inputs.job == '" + job + "'"), job);
            assertTrue(publish.contains("needs: [build, test]"), job);
            assertFalse(publish.contains("!cancelled()"), job);
            assertFalse(publish.contains("refs/tags"), job);
            assertFalse(publish.contains("gradlew"), job);
            assertFalse(publish.contains("assemble"), job);
            assertFalse(publish.contains("setup-java"), job);
            assertTrue(publish.contains("name: jar"), job);
            assertTrue(publish.contains("path: build/dist"), job);
            assertTrue(publish.contains("fetch-depth: 0"), job);
            assertTrue(publish.contains("fetch-tags: true"), job);
        }
        assertTrue(jobBody(yaml, "publish-container").contains("packages: write"));
        assertTrue(jobBody(yaml, "publish-github").contains("contents: write"));
        assertFalse(jobBody(yaml, "publish-github").contains("setup-gradle"));
        assertTrue(jobBody(yaml, "build").contains("\"publish-github\""));
        assertTrue(jobBody(yaml, "build").contains("\"publish-container\""));
        assertTrue(jobBody(yaml, "build").contains("name: jar"));
        assertTrue(jobBody(yaml, "build").contains("path: build/dist"));
        assertTrue(jobBody(yaml, "test").contains("\"publish-container\""));
        var container = jobBody(yaml, "publish-container");
        assertTrue(container.contains("run: make login"));
        assertTrue(container.contains("REGISTRY_USER: ${{ github.actor }}"));
        assertTrue(container.contains("REGISTRY_TOKEN: ${{ github.token }}"));
        assertTrue(
                lineIndex(container, "run: make login")
                        < lineIndex(container, "run: make publish-container"));
    }

    @Test
    @DisplayName("publish recipes push the staged JAR and do not rebuild it with Gradle")
    void should_publish_the_staged_jar_when_the_makefile_is_read() throws IOException {
        var makefile = Files.readString(root().resolve("Makefile"));
        var prepare = variableBody(makefile, "IMAGE_PREPARE");
        var github = targetBody(makefile, "_publish-github");
        assertTrue(makefile.contains("PUBLISH_IMAGE = 1"));
        assertTrue(makefile.contains("PUBLISH_PREPARE = $(THIS_MAKE) --no-print-directory image"));
        assertTrue(prepare.contains("build/dist/$(NAME).jar"));
        assertTrue(prepare.contains("Containerfile"));
        assertFalse(prepare.contains("push"));
        assertFalse(prepare.contains("gradlew"));
        assertTrue(github.contains("release upload"));
        assertTrue(github.contains("release create"));
        assertTrue(github.contains("build/dist/$(NAME).jar"));
        assertFalse(github.contains("gradlew"));
        assertFalse(github.contains("assemble"));
        assertFalse(github.contains("v$$version"));
        assertFalse(makefile.contains("npm"));
    }

    @Test
    @DisplayName("cleanup follows a successful publish and report stays last")
    void should_prune_older_publishes_only_after_the_publish_step_succeeds_when_workflow_is_read()
            throws IOException {
        var yaml = workflow();
        assertEquals(1, countExact(yaml, "run: make cleanup-container-versions"));
        assertEquals(1, countExact(yaml, "run: make cleanup-github-releases"));
        var container = jobBody(yaml, "publish-container");
        var github = jobBody(yaml, "publish-github");
        var report = jobBody(yaml, "report");
        assertTrue(
                lineIndex(container, "run: make publish-container")
                        < lineIndex(container, "run: make cleanup-container-versions"));
        assertTrue(
                lineIndex(container, "run: make cleanup-container-versions")
                        < lineIndex(container, "if: always()"));
        assertTrue(
                lineIndex(github, "run: make publish-github")
                        < lineIndex(github, "run: make cleanup-github-releases"));
        assertTrue(
                lineIndex(github, "run: make cleanup-github-releases")
                        < lineIndex(github, "if: always()"));
        assertFalse(stepForRun(container, "run: make cleanup-container-versions").contains("if:"));
        assertFalse(stepForRun(github, "run: make cleanup-github-releases").contains("if:"));
        assertTrue(
                stepForRun(container, "run: make cleanup-container-versions")
                        .contains("GH_TOKEN: ${{ github.token }}"));
        assertTrue(
                stepForRun(github, "run: make cleanup-github-releases")
                        .contains("GH_TOKEN: ${{ github.token }}"));
        assertFalse(report.contains("cleanup-container-versions"));
        assertFalse(report.contains("cleanup-github-releases"));
        assertEquals("report", JOBS.get(JOBS.size() - 1));
        assertTrue(report.contains("!cancelled()"));
        assertTrue(report.contains("name: report"));
        assertTrue(report.contains("path: build/report"));
        assertFalse(report.contains("pipeline-report"));
        assertFalse(report.contains("needs.test.result == 'success'"));
        assertFalse(report.contains("needs.publish-container.result == 'success'"));
        assertFalse(report.contains("needs.publish-github.result == 'success'"));
        var shared = Files.readString(root().resolve(SDLC_MK));
        assertTrue(shared.contains("A missing GHCR package (HTTP 404) is an empty list"));
        assertTrue(shared.contains("next-lower run"));
        assertTrue(shared.contains("a v* tag is a version, not a build release"));
    }

    private static List<String> uploadBlocks(String yaml) {
        var lines = yaml.split("\n", -1);
        var blocks = new ArrayList<String>();
        for (var i = 0; i < lines.length; i++) {
            if (!lines[i].trim().equals("- uses: actions/upload-artifact@v7")) {
                continue;
            }
            var block = new StringBuilder();
            for (var j = i; j < lines.length; j++) {
                if (j > i
                        && (lines[j].trim().startsWith("- uses:")
                                || JOB_KEY.matcher(lines[j]).matches())) {
                    break;
                }
                block.append(lines[j]).append('\n');
            }
            blocks.add(block.toString());
        }
        return blocks;
    }

    private static String field(String block, String key) {
        for (var line : block.split("\n", -1)) {
            var trimmed = line.trim();
            if (trimmed.startsWith(key)) {
                return trimmed.substring(key.length()).trim();
            }
        }
        throw new AssertionError("missing " + key + " in\n" + block);
    }

    private static String normalize(String line) {
        var trimmed = line.trim();
        if (trimmed.startsWith("- ")) {
            trimmed = trimmed.substring(2).trim();
        }
        return trimmed;
    }

    private static int lineIndex(String body, String exactTrimmed) {
        var lines = body.split("\n", -1);
        for (var i = 0; i < lines.length; i++) {
            if (normalize(lines[i]).equals(exactTrimmed)) {
                return i;
            }
        }
        return -1;
    }

    private static long countExact(String text, String exactTrimmed) {
        return text.lines().filter(line -> normalize(line).equals(exactTrimmed)).count();
    }

    private static String stepForRun(String body, String runLine) {
        var lines = body.split("\n", -1);
        var runAt = lineIndex(body, runLine);
        var start = runAt;
        while (start > 0 && !lines[start].trim().startsWith("- ")) {
            start--;
        }
        var end = runAt;
        while (end + 1 < lines.length && !lines[end + 1].trim().startsWith("- ")) {
            end++;
        }
        var step = new StringBuilder();
        for (var i = start; i <= end; i++) {
            step.append(lines[i]).append('\n');
        }
        return step.toString();
    }

    private static String workflow() throws IOException {
        return Files.readString(root().resolve(".github/workflows/ci.yml"));
    }

    private static List<String> jobNames(String yaml) {
        var names = new ArrayList<String>();
        var inJobs = false;
        for (var line : yaml.split("\n", -1)) {
            if (!inJobs) {
                if (line.equals("jobs:")) {
                    inJobs = true;
                }
                continue;
            }
            if (JOB_KEY.matcher(line).matches()) {
                names.add(line.substring(2, line.length() - 1));
            }
        }
        return names;
    }

    private static String jobBody(String yaml, String job) {
        var body = new StringBuilder();
        var inJob = false;
        for (var line : yaml.split("\n", -1)) {
            if (!inJob) {
                if (line.equals("  " + job + ":")) {
                    inJob = true;
                }
                continue;
            }
            if (JOB_KEY.matcher(line).matches()) {
                break;
            }
            body.append(line).append('\n');
        }
        return body.toString();
    }

    private static String variableBody(String makefile, String name) {
        var body = new StringBuilder();
        var inVariable = false;
        for (var line : makefile.split("\n", -1)) {
            if (!inVariable) {
                if (line.startsWith(name + " = ")) {
                    inVariable = true;
                    body.append(line).append('\n');
                }
                continue;
            }
            if (!line.startsWith("\t")) {
                break;
            }
            body.append(line).append('\n');
        }
        return body.toString();
    }

    private static String targetBody(String makefile, String target) {
        var body = new StringBuilder();
        var inTarget = false;
        for (var line : makefile.split("\n", -1)) {
            if (!inTarget) {
                if (line.equals(target + ":") || line.startsWith(target + ": ")) {
                    inTarget = true;
                }
                continue;
            }
            if (!line.isEmpty()
                    && !line.startsWith("\t")
                    && !line.startsWith(" ")
                    && !line.startsWith("#")) {
                break;
            }
            body.append(line).append('\n');
        }
        return body.toString();
    }

    private static Path root() {
        var dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve(".github"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException(
                    "repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }
}
