package eu.artofcoding.erechnung;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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

        var result = version(repo, "8");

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

        var result = version(repo, "8");

        assertEquals(0, result.exit(), result.output());
        assertEquals("1.0.0-8", result.output().trim());
    }

    @Test
    @DisplayName("the most recently created tag on a commit is the version")
    void should_use_the_most_recent_tag_when_two_v_tags_share_a_commit() throws Exception {
        var repo = initRepo(temp.resolve("tie"));
        annotated(repo, "v1.2.0", "2026-01-01T00:00:00Z");
        annotated(repo, "v1.10.0", "2026-01-02T00:00:00Z");
        annotated(repo, "v1.0.0", "2026-01-03T00:00:00Z");

        var result = version(repo, "8");

        assertEquals(0, result.exit(), result.output());
        assertEquals("1.0.0-8", result.output().trim());
    }

    @Test
    @DisplayName("tags that are not vMAJOR.MINOR.PATCH do not invent a version")
    void should_fail_when_no_v_tag_is_reachable() throws Exception {
        var repo = initRepo(temp.resolve("invalid"));
        git(repo, "tag", "v1.0.0-rc1");
        git(repo, "tag", "1.2.3");
        git(repo, "tag", "v1");

        var result = version(repo, "8");

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertFalse(result.output().lines().anyMatch(line -> line.matches("[0-9]+\\.[0-9]+\\.[0-9]+-[0-9]+")));
    }

    @Test
    @DisplayName("a nearer pre-release tag fails the version")
    void should_fail_when_a_nearer_tag_is_a_prerelease() throws Exception {
        var repo = initRepo(temp.resolve("prerelease"));
        git(repo, "tag", "v1.4.0");
        commitMore(repo, "head\n");
        git(repo, "tag", "v1.4.0-rc1");

        var result = version(repo, "3");

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertFalse(result.output().contains("1.4.0-3"));
    }

    @Test
    @DisplayName("PRINT=tag prints the v tag without a run number")
    void should_print_the_tag_when_print_is_tag() throws Exception {
        var repo = initRepo(temp.resolve("print-tag"));
        git(repo, "tag", "v1.0.0");

        var result = run(make(repo, "version", "PRINT=tag"), null);

        assertEquals(0, result.exit(), result.output());
        assertEquals("v1.0.0", result.output().trim());
    }

    @Test
    @DisplayName("a missing run number does not invent a build")
    void should_fail_when_the_run_number_is_missing() throws Exception {
        var repo = initRepo(temp.resolve("norun"));
        git(repo, "tag", "v1.0.0");

        var missing = version(repo, null);
        var zero = version(repo, "0");

        assertNotEquals(0, missing.exit(), missing.output());
        assertTrue(missing.output().contains("Refusing to invent a build number"));
        assertNotEquals(0, zero.exit(), zero.output());
        assertTrue(zero.output().contains("Refusing to invent a build number"));
    }

    @Test
    @DisplayName("container publish fails before Podman when no v tag exists")
    void should_fail_the_container_publish_when_no_v_tag_exists() throws Exception {
        var repo = initRepo(temp.resolve("container"));
        var called = temp.resolve("podman-called");
        var bin = temp.resolve("podman-bin");
        Files.createDirectories(bin);
        Files.writeString(bin.resolve("podman"), """
                #!/bin/sh
                echo called > "$PODMAN_CALLED"
                exit 1
                """);
        bin.resolve("podman").toFile().setExecutable(true);
        var builder = make(repo, "publish-container");
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("GITHUB_RUN_NUMBER", "4");
        env.put("PODMAN_CALLED", called.toString());
        env.put("GH_TOKEN", TOKEN);

        var result = run(builder, null);

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertFalse(Files.exists(called));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("GitHub publish fails before gh when no v tag exists")
    void should_fail_the_github_publish_when_no_v_tag_exists() throws Exception {
        var repo = initRepo(temp.resolve("github"));
        var log = temp.resolve("gh-early.log");
        var bin = fakeGh(temp.resolve("gh-early"), log, temp.resolve("missing.json"));
        var builder = make(repo, "publish-github");
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("GITHUB_RUN_NUMBER", "4");
        env.put("GH_TOKEN", TOKEN);

        var result = run(builder, null);

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to invent a version"));
        assertEquals("", Files.readString(log));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("login sends the token to podman and does not print it")
    void should_pass_the_token_to_podman_when_login_runs() throws Exception {
        var repo = plainRepo(temp.resolve("login"));
        var log = temp.resolve("login-podman.log");
        var stdin = temp.resolve("login-stdin");
        var bin = temp.resolve("login-bin");
        Files.createDirectories(bin);
        Files.writeString(bin.resolve("podman"), """
                #!/bin/sh
                printf '%s\\n' "$*" >> "$PODMAN_LOG"
                cat > "$PODMAN_STDIN"
                exit 0
                """);
        bin.resolve("podman").toFile().setExecutable(true);
        var builder = make(repo, "login");
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("REGISTRY_USER", "octocat");
        env.put("REGISTRY_TOKEN", TOKEN);
        env.put("PODMAN_LOG", log.toString());
        env.put("PODMAN_STDIN", stdin.toString());

        var result = run(builder, null);

        assertEquals(0, result.exit(), result.output());
        assertTrue(Files.readString(log).contains("login ghcr.io --username octocat --password-stdin"));
        assertEquals(TOKEN, Files.readString(stdin).trim());
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("login fails before podman when the registry token is missing")
    void should_fail_login_before_podman_when_the_token_is_missing() throws Exception {
        var repo = plainRepo(temp.resolve("login-missing"));
        var called = temp.resolve("login-called");
        var bin = temp.resolve("login-missing-bin");
        Files.createDirectories(bin);
        Files.writeString(bin.resolve("podman"), """
                #!/bin/sh
                echo called > "$PODMAN_CALLED"
                exit 0
                """);
        bin.resolve("podman").toFile().setExecutable(true);
        var builder = make(repo, "login");
        var env = builder.environment();
        env.put("PATH", bin + ":" + env.getOrDefault("PATH", ""));
        env.put("REGISTRY_USER", "octocat");
        env.remove("REGISTRY_TOKEN");
        env.put("PODMAN_CALLED", called.toString());

        var result = run(builder, null);

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("set REGISTRY_USER and REGISTRY_TOKEN"));
        assertFalse(Files.exists(called));
    }

    @Test
    @DisplayName("image cleanup deletes package versions older than the former")
    void should_delete_only_image_versions_older_than_the_former_when_three_exist() throws Exception {
        var repo = plainRepo(temp.resolve("images"));
        var log = temp.resolve("images-gh.log");
        var fixture = temp.resolve("images.json");
        Files.writeString(fixture, """
                [
                  {"id": 1, "created_at": "2026-01-01T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-40"]}}},
                  {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41"]}}},
                  {"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42", "latest"]}}}
                ]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-container-versions", log, fixture, "User", null);

        assertEquals(0, result.exit(), result.output());
        assertTrue(deleteLines(log).stream().anyMatch(line -> line.contains("/versions/1")));
        assertFalse(String.join("\n", deleteLines(log)).contains("/versions/2"));
        assertFalse(String.join("\n", deleteLines(log)).contains("/versions/3"));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("one image version deletes nothing")
    void should_delete_nothing_when_one_image_version_exists() throws Exception {
        var repo = plainRepo(temp.resolve("one-image"));
        var log = temp.resolve("one-image-gh.log");
        var fixture = temp.resolve("one-image.json");
        Files.writeString(fixture, """
                [{"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42", "latest"]}}}]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-container-versions", log, fixture, "User", null);

        assertEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Nothing older"));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("a version tag selects the current image without requiring latest")
    void should_keep_the_version_tag_when_latest_is_on_another_version() throws Exception {
        var repo = plainRepo(temp.resolve("no-latest"));
        var log = temp.resolve("no-latest-gh.log");
        var fixture = temp.resolve("no-latest.json");
        Files.writeString(fixture, """
                [
                  {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41", "latest"]}}},
                  {"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42"]}}}
                ]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-container-versions", log, fixture, "User", null);

        assertEquals(0, result.exit(), result.output());
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("an organization package uses the org API")
    void should_list_org_package_versions_when_the_owner_is_an_organization() throws Exception {
        var repo = plainRepo(temp.resolve("org"));
        var log = temp.resolve("org-gh.log");
        var fixture = temp.resolve("org.json");
        Files.writeString(fixture, """
                [
                  {"id": 1, "created_at": "2026-01-01T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41"]}}},
                  {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42", "latest"]}}}
                ]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-container-versions", log, fixture, "Organization", null);

        assertEquals(0, result.exit(), result.output());
        assertTrue(Files.readString(log).contains("orgs/rbe/packages/container/erechnung/versions"), Files.readString(log));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("a bare v tag is refused before any delete")
    void should_refuse_a_v_tag_before_deleting_when_cleanup_runs() throws Exception {
        var repo = plainRepo(temp.resolve("bad-tag"));
        var log = temp.resolve("bad-tag-gh.log");
        Files.createDirectories(repo.resolve("build"));
        Files.writeString(repo.resolve("build/publish-version.txt"), "v1.0.0\n");
        var bin = fakeGh(temp.resolve("bad-tag-bin"), log, temp.resolve("bad-tag.json"));
        Files.writeString(temp.resolve("bad-tag.json"), "[]");

        var result = cleanup(repo, "cleanup-container-versions", log, temp.resolve("bad-tag.json"), "User", bin);

        assertNotEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Refusing to delete"));
        assertEquals("", Files.readString(log));
    }

    @Test
    @DisplayName("release cleanup keeps the current release and one former and never deletes a v tag")
    void should_delete_older_releases_and_keep_the_v_tag_when_more_than_two_exist() throws Exception {
        var repo = plainRepo(temp.resolve("releases"));
        var log = temp.resolve("releases-gh.log");
        var fixture = temp.resolve("releases.json");
        Files.writeString(fixture, """
                [
                  {"id": 10, "tag_name": "v1.0.0", "created_at": "2026-01-01T00:00:00Z"},
                  {"id": 40, "tag_name": "1.0.0-40", "created_at": "2026-01-02T00:00:00Z"},
                  {"id": 41, "tag_name": "1.0.0-41", "created_at": "2026-01-03T00:00:00Z"},
                  {"id": 42, "tag_name": "1.0.0-42", "created_at": "2026-01-04T00:00:00Z"}
                ]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-github-releases", log, fixture, "User", null);
        var deletes = String.join("\n", deleteLines(log));

        assertEquals(0, result.exit(), result.output());
        assertTrue(deletes.contains("/releases/40"));
        assertTrue(deletes.contains("refs/tags/1.0.0-40"));
        assertFalse(deletes.contains("/releases/41"));
        assertFalse(deletes.contains("/releases/42"));
        assertFalse(deletes.contains("refs/tags/v1.0.0"));
        assertFalse(deletes.contains("/releases/10"));
        assertFalse(result.output().contains(TOKEN));
    }

    @Test
    @DisplayName("one GitHub release deletes nothing")
    void should_delete_nothing_when_one_release_exists() throws Exception {
        var repo = plainRepo(temp.resolve("one-release"));
        var log = temp.resolve("one-release-gh.log");
        var fixture = temp.resolve("one-release.json");
        Files.writeString(fixture, """
                [{"id": 42, "tag_name": "1.0.0-42", "created_at": "2026-01-04T00:00:00Z"}]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-github-releases", log, fixture, "User", null);

        assertEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("Nothing older"));
        assertTrue(deleteLines(log).isEmpty());
    }

    @Test
    @DisplayName("DRY_RUN prints deletions and deletes nothing")
    void should_print_deletions_when_dry_run_is_set() throws Exception {
        var repo = plainRepo(temp.resolve("dry"));
        var log = temp.resolve("dry-gh.log");
        var fixture = temp.resolve("dry.json");
        Files.writeString(fixture, """
                [
                  {"id": 1, "created_at": "2026-01-01T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-40"]}}},
                  {"id": 2, "created_at": "2026-01-02T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-41"]}}},
                  {"id": 3, "created_at": "2026-01-03T00:00:00Z", "metadata": {"container": {"tags": ["1.0.0-42"]}}}
                ]
                """);
        writeVersion(repo);

        var result = cleanup(repo, "cleanup-container-versions", log, fixture, "User", null, "1");

        assertEquals(0, result.exit(), result.output());
        assertTrue(result.output().contains("would delete package version 1"));
        assertTrue(deleteLines(log).isEmpty());
    }

    private Run version(Path repo, String runNumber) throws Exception {
        var builder = make(repo, "version");
        if (runNumber == null) {
            builder.environment().remove("GITHUB_RUN_NUMBER");
        } else {
            builder.environment().put("GITHUB_RUN_NUMBER", runNumber);
        }
        return run(builder, null);
    }

    private Run cleanup(Path repo, String target, Path log, Path fixture, String ownerType, Path bin) throws Exception {
        return cleanup(repo, target, log, fixture, ownerType, bin, null);
    }

    private Run cleanup(
            Path repo, String target, Path log, Path fixture, String ownerType, Path bin, String dryRun)
            throws Exception {
        var ghBin = bin == null ? fakeGh(temp.resolve("bin-" + repo.getFileName()), log, fixture) : bin;
        var builder = make(repo, target, "IMAGE=ghcr.io/rbe/erechnung", "PACKAGE=rbe/erechnung");
        if (dryRun != null) {
            builder.command().add("DRY_RUN=" + dryRun);
        }
        var env = builder.environment();
        env.put("PATH", ghBin + ":" + env.getOrDefault("PATH", ""));
        env.put("GH_TOKEN", TOKEN);
        env.put("GH_LOG", log.toString());
        env.put("GH_FIXTURE", fixture.toString());
        env.put("GH_USER_TYPE", ownerType);
        return run(builder, null);
    }

    private static void writeVersion(Path repo) throws Exception {
        Files.createDirectories(repo.resolve("build"));
        Files.writeString(repo.resolve("build/publish-version.txt"), "1.0.0-42\n");
    }

    private static Path fakeGh(Path dir, Path log, Path fixture) throws Exception {
        Files.createDirectories(dir);
        Files.writeString(log, "");
        var script = dir.resolve("gh");
        Files.writeString(script, """
                #!/usr/bin/env python3
                import json, os, sys
                from pathlib import Path
                log = Path(os.environ["GH_LOG"])
                with log.open("a", encoding="utf-8") as handle:
                    handle.write(json.dumps(sys.argv[1:]) + "\\n")
                args = sys.argv[1:]
                if "DELETE" in args:
                    raise SystemExit(0)
                jq = args[args.index("--jq") + 1] if "--jq" in args else ""
                path = next((arg for arg in args if arg.startswith(("users/", "orgs/", "repos/"))), "")
                if path.startswith("users/") and "/packages/" not in path:
                    print(os.environ.get("GH_USER_TYPE", "User"))
                    raise SystemExit(0)
                payload = json.loads(Path(os.environ["GH_FIXTURE"]).read_text(encoding="utf-8"))
                if "tag_name" in jq:
                    for item in payload:
                        print(f"{item['id']}\\t{item['tag_name']}\\t{item['created_at']}")
                elif "metadata" in jq or path.find("versions") >= 0:
                    for item in payload:
                        tags = item.get("metadata", {}).get("container", {}).get("tags") or []
                        print(f"{item['id']}\\t{item['created_at']}\\t{','.join(tags)}")
                else:
                    sys.stderr.write("unexpected gh " + " ".join(args) + "\\n")
                    raise SystemExit(1)
                """);
        script.toFile().setExecutable(true);
        return dir;
    }

    private static List<String> deleteLines(Path log) throws Exception {
        if (!Files.exists(log) || Files.readString(log).isBlank()) {
            return List.of();
        }
        return Files.readAllLines(log).stream().filter(line -> line.contains("DELETE")).toList();
    }

    private static Path plainRepo(Path dir) throws Exception {
        Files.createDirectories(dir);
        Files.copy(root().resolve("Makefile"), dir.resolve("Makefile"));
        Files.copy(root().resolve("sdlc.mk"), dir.resolve("sdlc.mk"));
        return dir;
    }

    private static ProcessBuilder make(Path repo, String target, String... assignments) {
        var command = new ArrayList<String>();
        command.add("make");
        command.add("-C");
        command.add(repo.toString());
        command.add("--no-print-directory");
        command.add(target);
        command.addAll(List.of(assignments));
        return new ProcessBuilder(command);
    }

    private static Path initRepo(Path dir) throws Exception {
        var repo = plainRepo(dir);
        git(repo, "init", "-b", "master");
        git(repo, "config", "user.email", "test@example.com");
        git(repo, "config", "user.name", "Test");
        git(repo, "config", "commit.gpgsign", "false");
        git(repo, "config", "tag.gpgSign", "false");
        Files.writeString(repo.resolve("README.md"), "one\n");
        git(repo, "add", "README.md");
        git(repo, "commit", "-m", "one");
        return repo;
    }

    private static void annotated(Path repo, String name, String date) throws Exception {
        var command = new ArrayList<String>();
        command.add("git");
        command.add("-C");
        command.add(repo.toString());
        command.add("-c");
        command.add("user.email=test@example.com");
        command.add("-c");
        command.add("user.name=Test");
        command.add("tag");
        command.add("-a");
        command.add(name);
        command.add("-m");
        command.add(name);
        var builder = new ProcessBuilder(command);
        builder.environment().put("GIT_COMMITTER_DATE", date);
        var result = run(builder, null);
        assertEquals(0, result.exit(), result.output());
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
        command.addAll(List.of(args));
        var result = run(new ProcessBuilder(command), null);
        assertEquals(0, result.exit(), result.output());
    }

    private static Run run(ProcessBuilder builder, String ignored) throws Exception {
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
