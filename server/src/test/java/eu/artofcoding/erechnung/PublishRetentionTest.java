package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublishRetentionTest {

    private static final String TOKEN = "super-secret-token-value";

    @TempDir
    Path temp;

    @Test
    @DisplayName("the nearest v tag and the run number form the publish version")
    void should_use_the_nearest_v_tag_and_the_run_number_when_the_commit_is_tagged() throws Exception {
        var repo = initRepo(temp.resolve("nearest"));
        git(repo, "tag", "v2.0.0");
        commitMore(repo, "later\n");
        git(repo, "tag", "v1.5.0");
        commitMore(repo, "head\n");

        var result = run(versionCommand(repo, "8"));

        assertEquals(0, result.exit(), result.output());
        assertEquals("1.5.0-8", result.output().trim());
    }

    @Test
    @DisplayName("a higher tag on an older commit is not the publish version")
    void should_ignore_a_higher_tag_when_a_closer_v_tag_exists() throws Exception {
        var repo = initRepo(temp.resolve("closer"));
        git(repo, "tag", "v9.0.0");
        commitMore(repo, "head\n");
        git(repo, "tag", "v1.0.0");

        var result = run(versionCommand(repo, "8"));

        assertEquals(0, result.exit(), result.output());
        assertEquals("1.0.0-8", result.output().trim());
    }

    @Test
    @DisplayName("tags on the same commit use numeric semver order")
    void should_pick_the_higher_semver_when_two_v_tags_share_a_commit() throws Exception {
        var repo = initRepo(temp.resolve("tie"));
        git(repo, "tag", "v1.2.0");
        git(repo, "tag", "v1.10.0");
        git(repo, "tag", "v1.0.0");

        var result = run(versionCommand(repo, "8"));

        assertEquals(0, result.exit(), result.output());
        assertEquals("1.10.0-8", result.output().trim());
    }

    @Test
    @DisplayName("tags that are not vMAJOR.MINOR.PATCH do not invent a version")
    void should_fail_when_no_v_tag_is_reachable() throws Exception {
        var repo = initRepo(temp.resolve("invalid"));
        git(repo, "tag", "v1.0.0-rc1");
        git(repo, "tag", "1.2.3");
        git(repo, "tag", "v1");

        var result = run(versionCommand(repo, "8"));

        assertEquals(1, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertFalse(result.output().lines().anyMatch(line -> line.matches("[0-9]+\\.[0-9]+\\.[0-9]+-[0-9]+")));
    }

    @Test
    @DisplayName("an older valid tag is used when the commit tag is not a release version")
    void should_use_an_older_valid_tag_when_the_head_tag_is_not_a_release_version() throws Exception {
        var repo = initRepo(temp.resolve("skip"));
        git(repo, "tag", "v1.4.0");
        commitMore(repo, "head\n");
        git(repo, "tag", "v1.4.0-rc1");

        var result = run(versionCommand(repo, "3"));

        assertEquals(0, result.exit(), result.output());
        assertEquals("1.4.0-3", result.output().trim());
    }

    @Test
    @DisplayName("a missing run number does not invent a build")
    void should_fail_when_the_run_number_is_missing() throws Exception {
        var repo = initRepo(temp.resolve("norun"));
        git(repo, "tag", "v1.0.0");

        var missing = run(versionCommand(repo, null));
        var zero = run(versionCommand(repo, "0"));

        assertEquals(1, missing.exit(), missing.output());
        assertTrue(missing.output().contains("Refusing to invent a build number"));
        assertEquals(1, zero.exit(), zero.output());
        assertTrue(zero.output().contains("Refusing to invent a build number"));
    }

    @Test
    @DisplayName("container publish fails before Podman when no v tag exists")
    void should_fail_the_container_publish_when_no_v_tag_exists() throws Exception {
        var repo = initRepo(temp.resolve("container"));
        var called = temp.resolve("podman-called");
        var bin = temp.resolve("bin");
        Files.createDirectories(bin);
        Files.writeString(bin.resolve("podman"), """
                #!/bin/sh
                echo called > "$PODMAN_CALLED"
                exit 1
                """);
        bin.resolve("podman").toFile().setExecutable(true);
        var builder = new ProcessBuilder("sh", root().resolve("scripts/publish-container.sh").toString(), "--push");
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("PUBLISH_REPO", repo.toString());
        env.put("GITHUB_RUN_NUMBER", "4");
        env.put("PODMAN_CALLED", called.toString());
        env.put("GH_TOKEN", TOKEN);

        var result = run(builder);

        assertEquals(1, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertFalse(Files.exists(called));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("GitHub publish fails before gh when no v tag exists")
    void should_fail_the_github_publish_when_no_v_tag_exists() throws Exception {
        var repo = initRepo(temp.resolve("github"));
        var log = temp.resolve("gh.log");
        Files.writeString(log, "");
        var bin = fakeGh(temp.resolve("gh-bin"));
        var builder = new ProcessBuilder("sh", root().resolve("scripts/publish-github.sh").toString());
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("PUBLISH_REPO", repo.toString());
        env.put("GITHUB_RUN_NUMBER", "4");
        env.put("GH_TOKEN", TOKEN);
        env.put("GH_LOG", log.toString());
        env.put("GH_FIXTURE", temp.resolve("missing.json").toString());

        var result = run(builder);

        assertEquals(1, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertEquals("", Files.readString(log));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("three published items keep the current item and one former")
    void should_delete_items_older_than_the_former_when_three_or_more_exist() throws Exception {
        var result = plan("""
                {"current":"d","items":[
                  {"id":"a","created_at":"2026-01-01T00:00:00Z"},
                  {"id":"b","created_at":"2026-01-02T00:00:00Z"},
                  {"id":"c","created_at":"2026-01-03T00:00:00Z"},
                  {"id":"d","created_at":"2026-01-04T00:00:00Z"}
                ]}
                """);

        assertEquals(0, result.exit(), result.output());
        assertEquals("{\"current\": \"d\", \"delete\": [\"a\", \"b\"], \"former\": \"c\"}", result.output().trim());
    }

    @Test
    @DisplayName("the current item and one former are kept")
    void should_delete_nothing_when_only_the_current_item_and_one_former_exist() throws Exception {
        var result = plan("""
                {"current":"b","items":[
                  {"id":"a","created_at":"2026-01-01T00:00:00Z"},
                  {"id":"b","created_at":"2026-01-02T00:00:00Z"}
                ]}
                """);

        assertEquals(0, result.exit(), result.output());
        assertEquals("{\"current\": \"b\", \"delete\": [], \"former\": \"a\"}", result.output().trim());
    }

    @Test
    @DisplayName("a single published item is left in place")
    void should_delete_nothing_when_only_the_current_item_exists() throws Exception {
        var result = plan("""
                {"current":"only","items":[{"id":"only","created_at":"2026-01-01T00:00:00Z"}]}
                """);

        assertEquals(0, result.exit(), result.output());
        assertEquals("{\"current\": \"only\", \"delete\": [], \"former\": null}", result.output().trim());
    }

    @Test
    @DisplayName("a missing current item deletes nothing")
    void should_fail_without_deleting_when_the_current_item_is_missing() throws Exception {
        var result = plan("""
                {"current":"missing","items":[{"id":"only","created_at":"2026-01-01T00:00:00Z"}]}
                """);

        assertEquals(1, result.exit(), result.output());
        assertTrue(result.output().contains("deleting nothing"));
        assertTrue(result.output().contains("\"delete\": []"));
    }

    @Test
    @DisplayName("an item newer than the current publish is not deleted")
    void should_keep_a_newer_item_when_the_current_item_is_older() throws Exception {
        var result = plan("""
                {"current":"b","items":[
                  {"id":"a","created_at":"2026-01-01T00:00:00Z"},
                  {"id":"c","created_at":"2026-01-02T00:00:00Z"},
                  {"id":"b","created_at":"2026-01-03T00:00:00Z"},
                  {"id":"d","created_at":"2026-01-04T00:00:00Z"}
                ]}
                """);

        assertEquals(0, result.exit(), result.output());
        assertEquals("{\"current\": \"b\", \"delete\": [\"a\"], \"former\": \"c\"}", result.output().trim());
    }

    @Test
    @DisplayName("image cleanup deletes package versions older than the former")
    void should_delete_only_image_versions_older_than_the_former_when_latest_is_on_the_current_version() throws Exception {
        var repo = taggedRepo(temp.resolve("images"));
        var log = temp.resolve("images-gh.log");
        var fixture = temp.resolve("images.json");
        Files.writeString(fixture, """
                [
                  [
                    {"id": 1, "created_at": "2026-01-01T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-40"]}}},
                    {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41"]}}}
                  ],
                  [
                    {"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42", "latest"]}}}
                  ]
                ]
                """);

        var result = cleanup("container", repo, log, fixture);

        assertEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("deleting image version 1"));
        assertFalse(result.output().contains("deleting image version 2"));
        assertFalse(result.output().contains("deleting image version 3"));
        assertTrue(deleteLines(log).stream().anyMatch(line -> line.contains("/versions/1")));
        assertFalse(String.join("\n", deleteLines(log)).contains("/versions/2"));
        assertFalse(String.join("\n", deleteLines(log)).contains("/versions/3"));
        assertFalse(result.output().contains(TOKEN));
        assertFalse(Files.readString(log).contains(TOKEN));
    }

    @Test
    @DisplayName("one image version deletes nothing")
    void should_delete_nothing_when_one_image_version_exists() throws Exception {
        var repo = taggedRepo(temp.resolve("one-image"));
        var log = temp.resolve("one-image-gh.log");
        var fixture = temp.resolve("one-image.json");
        Files.writeString(fixture, """
                [[{"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42", "latest"]}}}]]
                """);

        var result = cleanup("container", repo, log, fixture);

        assertEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("deleting nothing"));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("latest on another version is not a reason to delete")
    void should_delete_nothing_when_the_current_image_is_not_tagged_latest() throws Exception {
        var repo = taggedRepo(temp.resolve("no-latest"));
        var log = temp.resolve("no-latest-gh.log");
        var fixture = temp.resolve("no-latest.json");
        Files.writeString(fixture, """
                [[
                  {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41", "latest"]}}},
                  {"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42"]}}}
                ]]
                """);

        var result = cleanup("container", repo, log, fixture);

        assertEquals(1, result.exit(), result.output());
        assertTrue(result.output().contains("not tagged latest"));
        assertTrue(result.output().contains("deleting nothing"));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("an organization package uses the org API")
    void should_list_org_package_versions_when_the_owner_is_an_organization() throws Exception {
        var repo = taggedRepo(temp.resolve("org"));
        var log = temp.resolve("org-gh.log");
        var fixture = temp.resolve("org.json");
        Files.writeString(fixture, """
                [[
                  {"id": 1, "created_at": "2026-01-01T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41"]}}},
                  {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42", "latest"]}}}
                ]]
                """);

        var result = cleanup("container", repo, log, fixture, "Organization");

        assertEquals(0, result.exit(), result.output());
        assertTrue(Files.readString(log).contains("/orgs/rbe/packages/container/erechnung/versions"));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("release cleanup keeps the current release and one former")
    void should_delete_older_releases_and_keep_the_v_tag_when_more_than_two_exist() throws Exception {
        var repo = taggedRepo(temp.resolve("releases"));
        var log = temp.resolve("releases-gh.log");
        var fixture = temp.resolve("releases.json");
        Files.writeString(fixture, """
                [[
                  {"tag_name": "v1.0.0", "published_at": "2026-01-01T00:00:00Z"},
                  {"tag_name": "1.0.0-40", "published_at": null, "created_at": "2026-01-02T00:00:00Z"},
                  {"tag_name": "1.0.0-41", "published_at": "2026-01-03T00:00:00Z"},
                  {"tag_name": "1.0.0-42", "published_at": "2026-01-04T00:00:00Z"}
                ]]
                """);

        var result = cleanup("releases", repo, log, fixture);
        var deletes = deleteLines(log);

        assertEquals(0, result.exit(), result.output());
        assertTrue(deletes.stream().anyMatch(line -> line.contains("\"v1.0.0\"") && !line.contains("cleanup-tag")));
        assertTrue(deletes.stream().anyMatch(line -> line.contains("\"1.0.0-40\"") && line.contains("cleanup-tag")));
        assertFalse(deletes.stream().anyMatch(line -> line.contains("\"1.0.0-41\"")));
        assertFalse(deletes.stream().anyMatch(line -> line.contains("\"1.0.0-42\"")));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("one GitHub release deletes nothing")
    void should_delete_nothing_when_one_release_exists() throws Exception {
        var repo = taggedRepo(temp.resolve("one-release"));
        var log = temp.resolve("one-release-gh.log");
        var fixture = temp.resolve("one-release.json");
        Files.writeString(fixture, """
                [[{"tag_name": "1.0.0-42", "published_at": "2026-01-04T00:00:00Z"}]]
                """);

        var result = cleanup("releases", repo, log, fixture);

        assertEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("deleting nothing"));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("client package releases stay when application releases are pruned")
    void should_keep_client_releases_when_application_releases_are_pruned() throws Exception {
        var repo = taggedRepo(temp.resolve("client-release"));
        var log = temp.resolve("client-release-gh.log");
        var fixture = temp.resolve("client-release.json");
        Files.writeString(fixture, """
                [[
                  {"tag_name": "client-v0.1.0", "published_at": "2025-01-01T00:00:00Z"},
                  {"tag_name": "1.0.0-41", "published_at": "2026-01-03T00:00:00Z"},
                  {"tag_name": "1.0.0-42", "published_at": "2026-01-04T00:00:00Z"}
                ]]
                """);

        var result = cleanup("releases", repo, log, fixture);

        assertEquals(0, result.exit(), result.output());
        assertTrue(deleteLines(log).isEmpty());
        assertFalse(result.output().contains("client-v0.1.0"));
    }

    private static Run plan(String json) throws Exception {
        var builder = new ProcessBuilder(
                "python3",
                root().resolve("scripts/cleanup-published.py").toString(),
                "plan");
        var process = builder.redirectErrorStream(true).start();
        process.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
        process.getOutputStream().close();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("plan timed out\n" + output);
        }
        return new Run(process.exitValue(), output);
    }

    private Run cleanup(String command, Path repo, Path log, Path fixture) throws Exception {
        return cleanup(command, repo, log, fixture, "User");
    }

    private Run cleanup(String command, Path repo, Path log, Path fixture, String ownerType) throws Exception {
        Files.writeString(log, "");
        var bin = fakeGh(temp.resolve("bin-" + command + "-" + ownerType));
        var builder = new ProcessBuilder(
                "python3",
                root().resolve("scripts/cleanup-published.py").toString(),
                command);
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("PUBLISH_REPO", repo.toString());
        env.put("GITHUB_RUN_NUMBER", "42");
        env.put("GITHUB_REPOSITORY", "rbe/erechnung");
        env.put("IMAGE", "ghcr.io/rbe/erechnung");
        env.put("GH_TOKEN", TOKEN);
        env.put("GH_LOG", log.toString());
        env.put("GH_FIXTURE", fixture.toString());
        env.put("GH_USER_TYPE", ownerType);
        env.put("CLEANUP_ATTEMPTS", "1");
        env.put("CLEANUP_PAUSE_SECONDS", "0");
        return run(builder);
    }

    private static Path fakeGh(Path dir) throws Exception {
        Files.createDirectories(dir);
        var script = dir.resolve("gh");
        Files.writeString(script, """
                #!/usr/bin/env python3
                import json, os, sys
                from pathlib import Path
                log = os.environ["GH_LOG"]
                with open(log, "a", encoding="utf-8") as handle:
                    handle.write(json.dumps(sys.argv[1:]) + "\\n")
                args = sys.argv[1:]
                joined = " ".join(args)
                if args[:1] == ["api"] and "--method" not in args and "versions" not in joined and "releases" not in joined:
                    print(json.dumps({"type": os.environ.get("GH_USER_TYPE", "User")}))
                    raise SystemExit(0)
                if "versions" in joined and "--method" not in args:
                    sys.stdout.write(Path(os.environ["GH_FIXTURE"]).read_text(encoding="utf-8"))
                    raise SystemExit(0)
                if args[:1] == ["api"] and "releases" in joined and "--method" not in args:
                    sys.stdout.write(Path(os.environ["GH_FIXTURE"]).read_text(encoding="utf-8"))
                    raise SystemExit(0)
                if args[:2] == ["release", "delete"] or ("--method" in args and "DELETE" in args):
                    raise SystemExit(0)
                sys.stderr.write("unexpected gh " + joined + "\\n")
                raise SystemExit(1)
                """);
        script.toFile().setExecutable(true);
        return dir;
    }

    private static java.util.List<String> deleteLines(Path log) throws Exception {
        return Files.readAllLines(log).stream()
                .filter(line -> line.contains("\"delete\"") || line.contains("DELETE"))
                .toList();
    }

    private static Path taggedRepo(Path dir) throws Exception {
        var repo = initRepo(dir);
        git(repo, "tag", "v1.0.0");
        return repo;
    }

    private static ProcessBuilder versionCommand(Path repo, String runNumber) {
        var builder = new ProcessBuilder("sh", root().resolve("scripts/publish-version.sh").toString());
        var env = builder.environment();
        env.put("PUBLISH_REPO", repo.toString());
        if (runNumber == null) {
            env.remove("GITHUB_RUN_NUMBER");
        } else {
            env.put("GITHUB_RUN_NUMBER", runNumber);
        }
        return builder;
    }

    private static Path initRepo(Path dir) throws Exception {
        Files.createDirectories(dir);
        git(dir, "init", "-b", "master");
        git(dir, "config", "user.email", "test@example.com");
        git(dir, "config", "user.name", "Test");
        git(dir, "config", "commit.gpgsign", "false");
        git(dir, "config", "tag.gpgSign", "false");
        Files.writeString(dir.resolve("README.md"), "one\n");
        git(dir, "add", "README.md");
        git(dir, "commit", "-m", "one");
        return dir;
    }

    private static void commitMore(Path repo, String text) throws Exception {
        Files.writeString(repo.resolve("README.md"), text);
        git(repo, "add", "README.md");
        git(repo, "commit", "-m", text.trim());
    }

    private static void git(Path repo, String... args) throws Exception {
        var command = new ArrayList<String>();
        command.add("git");
        command.add("-C");
        command.add(repo.toString());
        command.addAll(java.util.List.of(args));
        var result = run(new ProcessBuilder(command));
        assertEquals(0, result.exit(), result.output());
    }

    private static Run run(ProcessBuilder builder) throws Exception {
        var process = builder.redirectErrorStream(true).start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("timed out\n" + output);
        }
        return new Run(process.exitValue(), output);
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

    private record Run(int exit, String output) {
    }
}
