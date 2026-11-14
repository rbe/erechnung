package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineWorkflowTest {

    private static final List<String> JOBS = List.of(
            "setup",
            "build",
            "test",
            "docs",
            "publish-container",
            "publish-github",
            "report");

    private static final Pattern JOB_KEY = Pattern.compile("^  [a-z0-9-]+:$");

    @Test
    @DisplayName("The application pipeline stays in ci.yml and the client publishes from its own workflow")
    void should_keep_the_application_pipeline_separate_from_the_client_workflow_when_workflows_are_listed() throws IOException {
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
    @DisplayName("Pipeline jobs stay in pipeline order")
    void should_list_pipeline_jobs_in_order_when_workflow_is_read() throws IOException {
        assertEquals(JOBS, jobNames(workflow()));
    }

    @Test
    @DisplayName("Each job runs the Makefile target with the same name")
    void should_call_the_matching_make_target_when_a_job_is_defined() throws IOException {
        var yaml = workflow();
        for (var job : JOBS) {
            var callsTarget = jobBody(yaml, job).lines()
                    .map(String::trim)
                    .anyMatch(line -> line.equals("run: make " + job));
            assertTrue(callsTarget, job);
        }
    }

    @Test
    @DisplayName("publish-github runs on the default branch and from a manual dispatch")
    void should_run_publish_github_on_the_default_branch_and_from_manual_dispatch_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        var header = yaml.substring(0, yaml.indexOf("\njobs:"));
        assertTrue(header.contains("push:"));
        assertTrue(header.contains("workflow_dispatch:"));
        assertFalse(header.contains("pull_request:"));
        assertFalse(header.contains("release:"));

        var publish = jobBody(yaml, "publish-github");
        assertTrue(publish.contains("!cancelled()"));
        assertTrue(publish.contains("needs.build.result == 'success'"));
        assertTrue(publish.contains("needs.test.result == 'success'"));
        assertTrue(publish.contains(
                "github.event_name == 'push' && (github.ref == 'refs/heads/master' || github.ref == 'refs/heads/main')"));
        assertTrue(publish.contains("github.event_name == 'workflow_dispatch' && inputs.job == 'publish-github'"));
        assertFalse(publish.contains("refs/tags"));
    }

    @Test
    @DisplayName("publish-container runs on the default branch and from a manual dispatch")
    void should_run_publish_container_on_the_default_branch_and_from_manual_dispatch_when_workflow_is_read() throws IOException {
        var header = workflow().substring(0, workflow().indexOf("\njobs:"));
        assertTrue(header.contains("- publish-container"));

        var publish = jobBody(workflow(), "publish-container");
        assertTrue(publish.contains("!cancelled()"));
        assertTrue(publish.contains("needs: [build, test]"));
        assertTrue(publish.contains("needs.build.result == 'success'"));
        assertTrue(publish.contains("needs.test.result == 'success'"));
        assertTrue(publish.contains(
                "github.event_name == 'push' && (github.ref == 'refs/heads/master' || github.ref == 'refs/heads/main')"));
        assertTrue(publish.contains("github.event_name == 'workflow_dispatch' && inputs.job == 'publish-container'"));
        assertTrue(publish.contains("packages: write"));
        assertFalse(publish.contains("refs/tags"));
        assertFalse(publish.contains("gradlew"));
        assertFalse(publish.contains("assemble"));
    }

    @Test
    @DisplayName("publish-github downloads the shadow JAR from build")
    void should_download_the_shadow_jar_when_publish_github_runs() throws IOException {
        var yaml = workflow();
        var build = jobBody(yaml, "build");
        assertTrue(build.contains("inputs.job == 'publish-github'"));
        assertTrue(build.contains("inputs.job == 'publish-container'"));
        assertTrue(build.contains("name: shadow-jar"));

        var publish = jobBody(yaml, "publish-github");
        assertTrue(publish.contains("needs: [build, test]"));
        assertTrue(publish.contains("name: shadow-jar"));
        assertFalse(publish.contains("assemble"));
        assertFalse(publish.contains("gradlew"));
        assertFalse(publish.contains("setup-gradle"));

        var test = jobBody(yaml, "test");
        assertTrue(test.contains("inputs.job == 'publish-github'"));
        assertTrue(test.contains("inputs.job == 'publish-container'"));
        assertTrue(test.contains("needs.build.result == 'success'"));
    }

    @Test
    @DisplayName("publish-container downloads the shadow JAR and does not rebuild it")
    void should_download_the_shadow_jar_when_publish_container_runs() throws IOException {
        var publish = jobBody(workflow(), "publish-container");
        assertTrue(publish.contains("name: shadow-jar"));
        assertTrue(publish.contains("PODMAN_ROOTFUL"));
        assertFalse(publish.contains("setup-java"));
        assertFalse(publish.contains("gradlew"));
    }

    @Test
    @DisplayName("publish-github uploads the JAR make build already wrote")
    void should_upload_an_existing_jar_when_publish_github_target_is_read() throws IOException {
        var recipe = targetBody(Files.readString(root().resolve("Makefile")), "publish-github");
        assertTrue(recipe.contains("scripts/publish-github.sh"));
        assertFalse(recipe.contains("gradlew"));
        assertFalse(recipe.contains("assemble"));

        var script = Files.readString(root().resolve("scripts/publish-github.sh"));
        assertTrue(script.contains("scripts/shadow-jar-path.sh"));
        assertTrue(script.contains("gh release upload"));
        assertFalse(script.contains("gradlew"));
        assertFalse(script.contains("assemble"));
        assertFalse(script.contains("npm"));

        var finder = Files.readString(root().resolve("scripts/shadow-jar-path.sh"));
        assertTrue(finder.contains("build/libs/erechnung-*.jar"));
        assertTrue(finder.contains("*-original.jar"));
    }

    @Test
    @DisplayName("report runs after the publish jobs and still runs when they are skipped")
    void should_run_report_when_publish_jobs_are_skipped() throws IOException {
        var report = jobBody(workflow(), "report");
        assertEquals("report", JOBS.get(JOBS.size() - 1));
        assertTrue(report.contains("needs: [setup, build, test, docs, publish-container, publish-github]"));
        assertTrue(report.contains("!cancelled()"));
        assertTrue(report.contains("github.event_name == 'push'"));
        assertTrue(report.contains("inputs.job == 'report' && needs.test.result == 'success'"));
        assertFalse(report.contains("needs.test.outputs.reports"));
        assertFalse(report.contains("needs['publish-container'].result == 'success'"));
        assertFalse(report.contains("needs['publish-github'].result == 'success'"));
        assertFalse(report.contains("needs.publish-container.result == 'success'"));
        assertFalse(report.contains("needs.publish-github.result == 'success'"));
    }

    @Test
    @DisplayName("report collects build, test, container, and publish artifacts")
    void should_collect_run_artifacts_when_report_job_is_defined() throws IOException {
        var report = jobBody(workflow(), "report");
        assertTrue(report.contains("scripts/download-report-inputs.sh"));
        assertTrue(report.contains("build/pipeline-report"));
        var download = Files.readString(root().resolve("scripts/download-report-inputs.sh"));
        for (var name : List.of(
                "trace-setup",
                "trace-build",
                "trace-test",
                "trace-docs",
                "trace-publish-container",
                "trace-publish-github",
                "shadow-jar",
                "test-output")) {
            assertTrue(download.contains(name), name);
        }
    }

    @Test
    @DisplayName("VERSION is set once on the workflow")
    void should_set_version_once_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        assertTrue(yaml.contains("VERSION: \"1.0.0\""));
        assertEquals(1, yaml.split("1\\.0\\.0", -1).length - 1);
    }

    @Test
    @DisplayName("IMAGE is set once on the workflow")
    void should_set_the_image_name_once_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        assertEquals(1, yaml.split("IMAGE: ghcr.io/rbe/erechnung", -1).length - 1);
    }

    @Test
    @DisplayName("This repository does not publish to npm")
    void should_omit_npm_publish_when_workflow_and_makefile_are_read() throws IOException {
        var yaml = workflow();
        assertFalse(yaml.contains("publish-npm"));
        assertFalse(yaml.contains("npm-package"));
        assertFalse(Files.readString(root().resolve("Makefile")).contains("npm publish"));
    }

    @Test
    @DisplayName("Makefile declares the pipeline targets")
    void should_declare_pipeline_targets_when_makefile_is_read() throws IOException {
        var makefile = Files.readString(root().resolve("Makefile"));
        assertTrue(makefile.contains(
                ".PHONY: all setup build test package report docs image publish-container publish-github cleanup-container-versions cleanup-github-releases"));
        for (var job : JOBS) {
            assertTrue(makefile.lines().anyMatch(line -> line.equals(job + ":")), job);
        }
        assertFalse(makefile.lines().anyMatch(line -> line.equals("publish:")));
        assertFalse(makefile.lines().anyMatch(line -> line.equals("publish-npm:")));
    }

    @Test
    @DisplayName("Only publish-container pushes the image")
    void should_push_only_from_publish_container_when_makefile_is_read() throws IOException {
        var makefile = Files.readString(root().resolve("Makefile"));
        var image = targetBody(makefile, "image");
        var publish = targetBody(makefile, "publish-container");
        assertTrue(image.contains("scripts/publish-container.sh"));
        assertFalse(image.contains("--push"));
        assertTrue(publish.contains("scripts/publish-container.sh --push"));
        assertFalse(publish.contains("gradlew"));
        assertFalse(publish.contains("assemble"));
    }

    @Test
    @DisplayName("publish jobs prune older versions only after a successful publish")
    void should_prune_older_publishes_only_after_the_publish_step_succeeds_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        assertEquals(JOBS, jobNames(yaml));
        assertEquals(1, countExact(yaml, "run: make cleanup-container-versions"));
        assertEquals(1, countExact(yaml, "run: make cleanup-github-releases"));

        var container = jobBody(yaml, "publish-container");
        var github = jobBody(yaml, "publish-github");
        var report = jobBody(yaml, "report");
        assertTrue(lineIndex(container, "run: make publish-container") < lineIndex(container, "run: make cleanup-container-versions"));
        assertTrue(lineIndex(container, "run: make cleanup-container-versions") < lineIndex(container, "if: always()"));
        assertTrue(lineIndex(github, "run: make publish-github") < lineIndex(github, "run: make cleanup-github-releases"));
        assertTrue(lineIndex(github, "run: make cleanup-github-releases") < lineIndex(github, "if: always()"));
        assertFalse(stepForRun(container, "run: make cleanup-container-versions").contains("if:"));
        assertFalse(stepForRun(github, "run: make cleanup-github-releases").contains("if:"));
        assertTrue(stepForRun(container, "run: make cleanup-container-versions").contains("GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}"));
        assertTrue(stepForRun(github, "run: make cleanup-github-releases").contains("GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}"));
        assertFalse(report.contains("cleanup-container-versions"));
        assertFalse(report.contains("cleanup-github-releases"));
        assertTrue(container.contains("fetch-depth: 0"));
        assertTrue(github.contains("fetch-depth: 0"));
    }

    @Test
    @DisplayName("publish uses the nearest v tag and the run number")
    void should_publish_major_minor_patch_run_without_a_sha_or_v_tag_when_scripts_are_read() throws IOException {
        var yaml = workflow();
        assertFalse(yaml.contains("sha-"));
        assertFalse(yaml.contains("v${VERSION}"));
        assertFalse(yaml.contains("inputs.release_tag"));
        assertFalse(yaml.contains("release_tag:"));

        var container = Files.readString(root().resolve("scripts/publish-container.sh"));
        assertTrue(container.contains("scripts/publish-version.sh"));
        assertTrue(container.indexOf("push not requested") < container.indexOf(":latest"));
        assertFalse(container.contains("sha-"));
        assertFalse(container.contains("${VERSION}"));
        assertFalse(container.contains(":$VERSION"));

        var github = Files.readString(root().resolve("scripts/publish-github.sh"));
        assertTrue(github.contains("scripts/publish-version.sh"));
        assertTrue(github.contains("gh release upload"));
        assertTrue(github.contains("gh release create"));
        assertFalse(github.contains("sha-"));
        assertFalse(github.contains("v$"));
        assertFalse(github.contains("${VERSION}"));

        var makefile = Files.readString(root().resolve("Makefile"));
        assertTrue(makefile.contains("scripts/cleanup-published.py container"));
        assertTrue(makefile.contains("scripts/cleanup-published.py releases"));
        assertTrue(makefile.contains("all: build test report"));
    }

    private static int lineIndex(String body, String exactTrimmed) {
        var lines = body.split("\n", -1);
        for (var i = 0; i < lines.length; i++) {
            if (lines[i].trim().equals(exactTrimmed)) {
                return i;
            }
        }
        return -1;
    }

    private static long countExact(String text, String exactTrimmed) {
        return text.lines().filter(line -> line.trim().equals(exactTrimmed)).count();
    }

    private static String stepForRun(String body, String runLine) {
        var lines = body.split("\n", -1);
        var runAt = lineIndex(body, runLine);
        var start = runAt;
        while (start > 0 && !lines[start].trim().startsWith("- ")) {
            start--;
        }
        var step = new StringBuilder();
        for (var i = start; i <= runAt; i++) {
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

    private static String targetBody(String makefile, String target) {
        var body = new StringBuilder();
        var inTarget = false;
        for (var line : makefile.split("\n", -1)) {
            if (!inTarget) {
                if (line.equals(target + ":")) {
                    inTarget = true;
                }
                continue;
            }
            if (!line.isEmpty() && !line.startsWith("\t") && !line.startsWith(" ") && !line.startsWith("#")) {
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
            throw new IllegalStateException("repository root not found from " + Path.of("").toAbsolutePath());
        }
        return dir;
    }
}
