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
            "report",
            "publish-github");

    private static final Pattern JOB_KEY = Pattern.compile("^  [a-z0-9-]+:$");

    @Test
    @DisplayName("The repository has one workflow file")
    void should_keep_a_single_workflow_file_when_workflows_are_listed() throws IOException {
        try (var files = Files.list(root().resolve(".github/workflows"))) {
            var names = files.map(path -> path.getFileName().toString()).sorted().toList();
            assertEquals(List.of("ci.yml"), names);
        }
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
    @DisplayName("publish-github downloads the shadow JAR from build")
    void should_download_the_shadow_jar_when_publish_github_runs() throws IOException {
        var yaml = workflow();
        var build = jobBody(yaml, "build");
        assertTrue(build.contains("inputs.job == 'publish-github'"));
        assertTrue(build.contains("name: shadow-jar"));

        var publish = jobBody(yaml, "publish-github");
        assertTrue(publish.contains("needs: [build, test]"));
        assertTrue(publish.contains("name: shadow-jar"));
        assertFalse(publish.contains("assemble"));
        assertFalse(publish.contains("gradlew"));
        assertFalse(publish.contains("setup-gradle"));

        var test = jobBody(yaml, "test");
        assertTrue(test.contains("inputs.job == 'publish-github'"));
        assertTrue(test.contains("needs.build.result == 'success'"));
    }

    @Test
    @DisplayName("publish-github uploads the JAR make build already wrote")
    void should_upload_an_existing_jar_when_publish_github_target_is_read() throws IOException {
        var makefile = Files.readString(root().resolve("Makefile"));
        var recipe = makefile.substring(makefile.indexOf("\npublish-github:\n"));
        assertFalse(recipe.contains("assemble"));
        assertFalse(recipe.contains("gradlew"));
        assertTrue(recipe.contains("build/libs/erechnung-*.jar"));
    }

    @Test
    @DisplayName("report runs when test artifacts exist")
    void should_require_test_artifacts_when_report_job_is_defined() throws IOException {
        var report = jobBody(workflow(), "report");
        assertTrue(report.contains("needs.test.outputs.reports == 'true'"));
    }

    @Test
    @DisplayName("VERSION is set once on the workflow")
    void should_set_version_once_when_workflow_is_read() throws IOException {
        var yaml = workflow();
        assertTrue(yaml.contains("VERSION: \"1.0.0\""));
        assertEquals(1, yaml.split("1\\.0\\.0", -1).length - 1);
    }

    @Test
    @DisplayName("Makefile declares the pipeline targets")
    void should_declare_pipeline_targets_when_makefile_is_read() throws IOException {
        var makefile = Files.readString(root().resolve("Makefile"));
        assertTrue(makefile.contains(".PHONY: all setup build test package report docs publish-github"));
        for (var job : JOBS) {
            assertTrue(makefile.lines().anyMatch(line -> line.equals(job + ":")), job);
        }
        assertFalse(makefile.lines().anyMatch(line -> line.equals("publish:")));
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
