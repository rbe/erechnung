package eu.artofcoding.erechnung;

// id: ADR-0008

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PipelineReportTest {

    @Test
    @DisplayName("report writes index.md with job results")
    void should_record_job_results_when_make_report_runs(@TempDir Path temp) throws Exception {
        install(temp);
        Files.createDirectories(temp.resolve("build/summaries"));
        Files.writeString(
                temp.resolve("build/summaries/setup.md"), "# setup\n\nDependencies resolved.\n");

        var result =
                report(
                        temp,
                        Map.of(
                                "JOB_RESULT_SETUP", "success",
                                "JOB_RESULT_BUILD", "success",
                                "JOB_RESULT_TEST", "success",
                                "JOB_RESULT_DOCS", "success",
                                "JOB_RESULT_PUBLISH_CONTAINER", "skipped",
                                "JOB_RESULT_PUBLISH_GITHUB", "skipped"));

        assertEquals(0, result.exit(), result.output());
        var page = Files.readString(temp.resolve("build/report/index.md"));
        assertTrue(page.contains("| publish-container | skipped |"));
        assertTrue(page.contains("| publish-github | skipped |"));
        assertTrue(page.contains("| setup | success |"));
        assertTrue(page.contains("## setup"));
        assertTrue(page.contains("Dependencies resolved."));
        assertFalse(Files.exists(temp.resolve("build/pipeline-report")));
    }

    @Test
    @DisplayName("report keeps logs and coverage files")
    void should_keep_logs_and_coverage_when_those_files_exist(@TempDir Path temp) throws Exception {
        install(temp);
        Files.createDirectories(temp.resolve("build/logs"));
        Files.createDirectories(temp.resolve("build/reports/jacoco/test"));
        Files.createDirectories(temp.resolve("build/test-results/test"));
        Files.writeString(temp.resolve("build/logs/setup.log"), "Gradle 9.8.1\n");
        Files.writeString(temp.resolve("build/reports/jacoco/test/jacoco.xml"), "<report/>\n");
        Files.writeString(
                temp.resolve("build/test-results/test/TEST-sample.xml"), "<testsuite/>\n");

        var result = report(temp, Map.of("JOB_RESULT_TEST", "success"));

        assertEquals(0, result.exit(), result.output());
        assertTrue(
                Files.readString(temp.resolve("build/report/jobs/local/logs/setup.log"))
                        .contains("Gradle 9.8.1"));
        assertTrue(
                Files.exists(
                        temp.resolve("build/report/jobs/local/reports/jacoco/test/jacoco.xml")));
        assertTrue(
                Files.exists(
                        temp.resolve("build/report/jobs/local/test-results/test/TEST-sample.xml")));
    }

    @Test
    @DisplayName("report reads jacocoTestReport.xml and ignores a jacoco.xml decoy")
    void should_summarize_jacoco_test_report_when_a_decoy_file_is_present(@TempDir Path temp)
            throws Exception {
        install(temp);
        Files.createDirectories(temp.resolve("build/reports/jacoco/test"));
        // Gradle writes jacocoTestReport.xml. A file named jacoco.xml must not supply the totals.
        Files.writeString(
                temp.resolve("build/reports/jacoco/test/jacoco.xml"),
                """
                <report name="decoy">
                  <counter type="INSTRUCTION" missed="0" covered="1"/>
                  <counter type="LINE" missed="0" covered="1"/>
                  <counter type="BRANCH" missed="0" covered="1"/>
                </report>
                """);
        Files.writeString(
                temp.resolve("build/reports/jacoco/test/jacocoTestReport.xml"),
                """
                <report name="test">
                  <package name="example">
                    <counter type="LINE" missed="50" covered="0"/>
                  </package>
                  <counter type="INSTRUCTION" missed="25" covered="75"/>
                  <counter type="LINE" missed="10" covered="30"/>
                  <counter type="BRANCH" missed="1" covered="1"/>
                </report>
                """);

        var result = report(temp, Map.of("JOB_RESULT_TEST", "success"));

        assertEquals(0, result.exit(), result.output());
        var page = Files.readString(temp.resolve("build/report/index.md"));
        assertTrue(page.contains("Instruction: 75.0%"), page);
        assertTrue(page.contains("Line: 75.0%"), page);
        assertTrue(page.contains("Branch: 50.0%"), page);
        assertFalse(page.contains("Line: 37.5%"), page);
        assertFalse(page.contains("Line: 100.0%"), page);
        assertTrue(
                Files.exists(
                        temp.resolve("build/report/jobs/local/reports/jacoco/test/jacoco.xml")));
        assertTrue(
                Files.exists(
                        temp.resolve(
                                "build/report/jobs/local/reports/jacoco/test/jacocoTestReport.xml")));
    }

    private static void install(Path temp) throws Exception {
        Files.copy(root().resolve("Makefile"), temp.resolve("Makefile"));
        copySkills(temp);
        Files.createDirectories(temp.resolve("scripts"));
        Files.copy(
                root().resolve("scripts/jacoco-coverage.py"),
                temp.resolve("scripts/jacoco-coverage.py"));
    }

    private static Run report(Path temp, Map<String, String> env) throws Exception {
        var builder =
                new ProcessBuilder(
                        "make",
                        "-C",
                        temp.toString(),
                        "--no-print-directory",
                        "PYTHON=python3",
                        "report");
        builder.environment().putAll(env);
        builder.redirectErrorStream(true);
        var process = builder.start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("make report timed out\n" + output);
        }
        return new Run(process.exitValue(), output);
    }

    private static void copySkills(Path temp) throws IOException {
        var source = root().resolve(".claude/skills");
        try (var paths = Files.walk(source)) {
            for (var path : paths.toList()) {
                var target =
                        temp.resolve(".claude/skills").resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(path, target);
                }
            }
        }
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

    private record Run(int exit, String output) {}
}
