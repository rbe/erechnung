package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineReportTest {

    @Test
    @DisplayName("report skips when the build directory has nothing to collect")
    void should_skip_when_the_build_directory_has_no_artifacts(@TempDir Path temp) throws Exception {
        var build = temp.resolve("build");
        Files.createDirectories(build);
        var output = assemble(build);
        assertTrue(output.contains("skipping"));
        assertFalse(Files.exists(build.resolve("pipeline-report")));
    }

    @Test
    @DisplayName("report summarizes tests, coverage, and the shadow JAR")
    void should_summarize_tests_coverage_and_the_jar_when_outputs_exist(@TempDir Path temp) throws Exception {
        var build = temp.resolve("build");
        Files.createDirectories(build.resolve("test-results/test"));
        Files.writeString(build.resolve("test-results/test/TEST-sample.xml"), """
                <testsuite name="sample" tests="2" failures="1" errors="0" skipped="0" time="1.5">
                  <testcase name="ok" classname="a.B" time="0.5"/>
                  <testcase name="bad" classname="a.B" time="1.0">
                    <failure message="nope">stack</failure>
                  </testcase>
                </testsuite>
                """);
        Files.createDirectories(build.resolve("reports/jacoco/test"));
        // Gradle writes jacocoTestReport.xml. A file named jacoco.xml must not supply the totals.
        Files.writeString(build.resolve("reports/jacoco/test/jacoco.xml"), """
                <report name="decoy">
                  <counter type="INSTRUCTION" missed="0" covered="1"/>
                  <counter type="LINE" missed="0" covered="1"/>
                  <counter type="BRANCH" missed="0" covered="1"/>
                </report>
                """);
        Files.writeString(build.resolve("reports/jacoco/test/jacocoTestReport.xml"), """
                <report name="test">
                  <package name="example">
                    <counter type="LINE" missed="50" covered="0"/>
                  </package>
                  <counter type="INSTRUCTION" missed="25" covered="75"/>
                  <counter type="LINE" missed="10" covered="30"/>
                  <counter type="BRANCH" missed="1" covered="1"/>
                </report>
                """);
        var jar = build.resolve("libs/erechnung-9.9.9.jar");
        writeJar(jar);
        Files.writeString(build.resolve("libs/erechnung-9.9.9-original.jar"), "not the shadow jar");

        assemble(build);

        var page = Files.readString(build.resolve("pipeline-report/index.html"));
        var summary = Files.readString(build.resolve("pipeline-report/summary.md"));
        assertTrue(page.contains("Tests"));
        assertTrue(page.contains(">2<") || page.contains(">2</td>"));
        assertTrue(summary.contains("Failures: 1"));
        assertTrue(summary.contains("a.B.bad"));
        assertTrue(summary.contains("Line: 75.0%"));
        assertFalse(summary.contains("Line: 37.5%"));
        assertTrue(summary.contains("Instruction: 75.0%"));
        assertTrue(summary.contains("Branch: 50.0%"));
        var digest = sha256(jar);
        assertTrue(summary.contains(digest));
        assertTrue(summary.contains("eu.artofcoding.erechnung.application.Main"));
        assertTrue(Files.exists(build.resolve("pipeline-report/artifacts/erechnung-9.9.9.jar")));
        assertFalse(Files.exists(build.resolve("pipeline-report/artifacts/erechnung-9.9.9-original.jar")));
    }

    @Test
    @DisplayName("report records skipped publish jobs")
    void should_record_skipped_publish_jobs_when_the_job_file_says_skipped(@TempDir Path temp) throws Exception {
        var build = temp.resolve("build");
        Files.createDirectories(build.resolve("report-input"));
        Files.writeString(build.resolve("report-input/jobs.tsv"),
                "setup\tsuccess\n"
                        + "build\tsuccess\n"
                        + "test\tsuccess\n"
                        + "docs\tsuccess\n"
                        + "publish-container\tskipped\n"
                        + "publish-github\tskipped\n");
        assemble(build);
        var page = Files.readString(build.resolve("pipeline-report/index.html"));
        assertTrue(page.contains("publish-container"));
        assertTrue(page.contains("skipped"));
        assertTrue(page.contains("did not build or push an image"));
        assertTrue(page.contains("did not attach a GitHub release asset"));
    }

    @Test
    @DisplayName("report escapes markup in run metadata")
    void should_escape_markup_when_run_metadata_is_written_into_html(@TempDir Path temp) throws Exception {
        var build = temp.resolve("build");
        Files.createDirectories(build.resolve("report-input"));
        Files.writeString(build.resolve("report-input/run.properties"),
                "release_tag_input=<script>alert(1)</script>\n");
        assemble(build);
        var page = Files.readString(build.resolve("pipeline-report/index.html"));
        var summary = Files.readString(build.resolve("pipeline-report/summary.md"));
        assertFalse(page.contains("<script>"));
        assertTrue(page.contains("&lt;script&gt;"));
        assertFalse(summary.contains("<script>"));
    }

    @Test
    @DisplayName("report keeps make and Gradle logs")
    void should_include_make_and_gradle_logs_when_job_logs_exist(@TempDir Path temp) throws Exception {
        var build = temp.resolve("build");
        Files.createDirectories(build.resolve("job-logs"));
        Files.writeString(build.resolve("job-logs/setup.log"), "Gradle 9.8.1\n");
        Files.writeString(build.resolve("job-logs/build.log"), "BUILD SUCCESSFUL\n");
        Files.writeString(build.resolve("job-logs/dependencies.txt"), "runtimeClasspath\n");
        Files.writeString(build.resolve("job-logs/build.log.status"), "stale");
        assemble(build);
        var page = Files.readString(build.resolve("pipeline-report/index.html"));
        assertTrue(page.contains("Make output"));
        assertTrue(page.contains("Gradle output"));
        assertTrue(page.contains("logs/build.log"));
        assertTrue(page.contains("logs/dependencies.txt"));
        assertTrue(Files.readString(build.resolve("pipeline-report/logs/setup.log")).contains("Gradle 9.8.1"));
        assertFalse(Files.exists(build.resolve("pipeline-report/logs/build.log.status")));
    }

    @Test
    @DisplayName("report describes the container build when image metadata exists")
    void should_describe_the_container_when_image_metadata_exists(@TempDir Path temp) throws Exception {
        var build = temp.resolve("build");
        Files.createDirectories(build.resolve("job-logs"));
        Files.writeString(build.resolve("job-logs/image.txt"), """
                runtime=eclipse-temurin:25-jre
                startup=java -jar /opt/erechnung/erechnung.jar
                tags=ghcr.io/rbe/erechnung:9.9.9
                digest=sha256:abc
                smoke=ok
                push=ok
                """);
        Files.writeString(build.resolve("job-logs/container-build.log"), "STEP 1\n");
        Files.writeString(build.resolve("job-logs/container-push.log"), "pushed\n");
        Files.createDirectories(build.resolve("report-input"));
        Files.writeString(build.resolve("report-input/jobs.tsv"), "publish-container\tsuccess\n");
        assemble(build);
        var summary = Files.readString(build.resolve("pipeline-report/summary.md"));
        assertTrue(summary.contains("eclipse-temurin:25-jre"));
        assertTrue(summary.contains("sha256:abc"));
        assertTrue(summary.contains("smoke: ok"));
        assertTrue(Files.exists(build.resolve("pipeline-report/logs/container-build.log")));
        assertTrue(Files.exists(build.resolve("pipeline-report/logs/container-push.log")));
    }

    private static void writeJar(Path jar) throws IOException {
        Files.createDirectories(jar.getParent());
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, "eu.artofcoding.erechnung.application.Main");
        try (var out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            out.putNextEntry(new JarEntry("eu/artofcoding/erechnung/application/Main.class"));
            out.write(new byte[] {1, 2, 3});
            out.closeEntry();
        }
    }

    private static String sha256(Path path) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        digest.update(Files.readAllBytes(path));
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String assemble(Path build) throws Exception {
        var script = root().resolve("scripts/assemble-report.py");
        var process = new ProcessBuilder("python3", script.toString(), "--build", build.toString())
                .redirectErrorStream(true)
                .start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("assemble-report timed out\n" + output);
        }
        assertEquals(0, process.exitValue(), output);
        return output;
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
