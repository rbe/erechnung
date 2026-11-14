#!/usr/bin/env python3
"""Assemble build/pipeline-report from build output and downloaded CI artifacts."""

import argparse
import hashlib
import html
import shutil
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZipFile


LOG_SKIP = {".status"}
GRADLE_LOGS = (
    "setup.log",
    "setup-resolve.log",
    "build.log",
    "test.log",
    "dependencies.txt",
)
MAKE_LOGS = GRADLE_LOGS + (
    "docs.log",
    "publish-container.log",
    "publish-github.log",
    "report-download.log",
)
CONTAINER_LOGS = (
    "container-build.log",
    "container-smoke.log",
    "container-push.log",
    "image.txt",
    "podman-version.txt",
)
RELEASE_LOGS = (
    "publish-github.log",
    "release-ensure.log",
    "release-tag.txt",
    "container-push.log",
    "cleanup-container-versions.log",
    "cleanup-github-releases.log",
)


def main(argv):
    parser = argparse.ArgumentParser(description="Assemble the pipeline report.")
    parser.add_argument("--build", type=Path, default=Path("build"))
    args = parser.parse_args(argv)
    build = args.build
    if not has_content(build):
        print("report: no build, test, or publish artifacts; skipping.")
        return 0
    out = build / "pipeline-report"
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    context = collect(build, out)
    summary = render_summary(context)
    (out / "summary.md").write_text(summary, encoding="utf-8")
    (out / "index.html").write_text(render_html(context, summary), encoding="utf-8")
    print(f"report: wrote {out}")
    return 0


def has_content(build):
    logs = build / "job-logs"
    if logs.is_dir() and any(path.is_file() for path in logs.iterdir()):
        return True
    if shadow_jars(build / "libs"):
        return True
    junit = build / "test-results" / "test"
    if junit.is_dir() and any(junit.glob("*.xml")):
        return True
    if find_jacoco(build) is not None:
        return True
    report_input = build / "report-input"
    for name in ("jobs.tsv", "run.properties", "absent.txt", "download-errors.txt"):
        path = report_input / name
        if path.is_file() and path.stat().st_size > 0:
            return True
    reports = build / "reports"
    if reports.is_dir() and any(path.is_file() for path in reports.rglob("*")):
        return True
    return False


def collect(build, out):
    copy_logs(build / "job-logs", out / "logs")
    copy_tree(build / "reports" / "tests", out / "tests")
    copy_tree(build / "reports" / "jacoco", out / "coverage")
    copy_tree(build / "test-results" / "test", out / "test-results")
    copy_process(build / "report-input", out / "process")
    jars = []
    for jar in shadow_jars(build / "libs"):
        jars.append(copy_jar(jar, out / "artifacts"))
    return {
        "run": parse_properties(build / "report-input" / "run.properties"),
        "jobs": parse_jobs(build / "report-input" / "jobs.tsv"),
        "image": parse_properties(build / "job-logs" / "image.txt"),
        "release_tag": parse_properties(build / "job-logs" / "release-tag.txt"),
        "absent": read_lines(build / "report-input" / "absent.txt"),
        "errors": read_lines(build / "report-input" / "download-errors.txt"),
        "artifact_names": read_lines(build / "report-input" / "artifact-names.txt"),
        "junit": parse_junit(build / "test-results" / "test"),
        "coverage": parse_jacoco(find_jacoco(build)),
        "jars": jars,
        "logs": sorted(path.name for path in (out / "logs").glob("*") if path.is_file()),
        "tests_html": (out / "tests" / "test" / "index.html").is_file(),
        "coverage_html": coverage_html(out),
        "setup_log": read_limited(build / "job-logs" / "setup.log", 8000),
        "release_log": read_limited(build / "job-logs" / "release-ensure.log", 8000),
        "git_sha": "",
        "git_subject": "",
    }


def copy_logs(source, dest):
    dest.mkdir(parents=True, exist_ok=True)
    if not source.is_dir():
        return
    for path in source.iterdir():
        if not path.is_file() or path.suffix in LOG_SKIP or path.name.endswith(".status"):
            continue
        shutil.copy2(path, dest / path.name)


def copy_tree(source, dest):
    if source.is_dir():
        shutil.copytree(source, dest, dirs_exist_ok=True)


def copy_process(source, dest):
    dest.mkdir(parents=True, exist_ok=True)
    if not source.is_dir():
        return
    for name in ("jobs.tsv", "run.properties", "absent.txt", "download-errors.txt", "artifact-names.txt"):
        path = source / name
        if path.is_file():
            shutil.copy2(path, dest / name)


def copy_jar(jar, dest):
    dest.mkdir(parents=True, exist_ok=True)
    target = dest / jar.name
    shutil.copy2(jar, target)
    digest = sha256(target)
    (dest / f"{jar.name}.sha256").write_text(digest + "\n", encoding="utf-8")
    manifest = manifest_text(target)
    (dest / f"{jar.name}.manifest.txt").write_text(manifest, encoding="utf-8")
    return {
        "name": jar.name,
        "size": target.stat().st_size,
        "sha256": digest,
        "main_class": manifest_value(manifest, "Main-Class"),
        "manifest": manifest,
    }


def shadow_jars(libs):
    if not libs.is_dir():
        return []
    jars = []
    for path in sorted(libs.glob("erechnung-*.jar")):
        if path.name.endswith("-original.jar"):
            continue
        jars.append(path)
    return jars


def find_jacoco(build):
    reports = build / "reports" / "jacoco"
    if not reports.is_dir():
        return None
    # JacocoReport writes jacocoTestReport.xml. A file named jacoco.xml is not the report.
    matches = sorted(reports.rglob("jacocoTestReport.xml"))
    return matches[0] if matches else None


def coverage_html(out):
    for relative in ("coverage/test/html/index.html", "coverage/test/index.html"):
        if (out / relative).is_file():
            return relative
    return ""


def parse_properties(path):
    values = {}
    if not path.is_file():
        return values
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    return values


def parse_jobs(path):
    if not path.is_file():
        return []
    rows = []
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if not line.strip():
            continue
        if "\t" in line:
            name, result = line.split("\t", 1)
        else:
            parts = line.split()
            if len(parts) < 2:
                continue
            name, result = parts[0], parts[1]
        rows.append((name.strip(), result.strip()))
    return rows


def read_lines(path):
    if not path.is_file():
        return []
    return [line.strip() for line in path.read_text(encoding="utf-8", errors="replace").splitlines() if line.strip()]


def read_limited(path, limit):
    if not path.is_file():
        return ""
    text = path.read_text(encoding="utf-8", errors="replace")
    if len(text) > limit:
        return text[:limit] + "\n…\n"
    return text


def parse_junit(directory):
    result = {
        "tests": 0,
        "failures": 0,
        "errors": 0,
        "skipped": 0,
        "time": 0.0,
        "failed": [],
        "files": 0,
        "problems": [],
    }
    if not directory.is_dir():
        return result
    for path in sorted(directory.glob("*.xml")):
        result["files"] += 1
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as exc:
            result["problems"].append(f"{path.name}: {exc}")
            continue
        if root.tag == "testsuite":
            suites = [root]
        elif root.tag == "testsuites":
            suites = list(root.findall("testsuite"))
        else:
            result["problems"].append(f"{path.name}: unexpected root <{root.tag}>")
            continue
        for suite in suites:
            result["tests"] += integer(suite.attrib.get("tests"))
            result["failures"] += integer(suite.attrib.get("failures"))
            result["errors"] += integer(suite.attrib.get("errors"))
            result["skipped"] += integer(suite.attrib.get("skipped"))
            result["time"] += floating(suite.attrib.get("time"))
            for case in suite.iter("testcase"):
                failure = case.find("failure")
                error = case.find("error")
                node = failure if failure is not None else error
                if node is None:
                    continue
                classname = case.attrib.get("classname", "")
                name = case.attrib.get("name", "")
                label = f"{classname}.{name}" if classname else name
                result["failed"].append((label, node.attrib.get("message", "")))
    return result


def parse_jacoco(path):
    counters = {}
    if path is None:
        return counters
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError as exc:
        return {"_error": str(exc)}
    for counter in root.findall("counter"):
        kind = counter.attrib.get("type", "")
        counters[kind] = (integer(counter.attrib.get("covered")), integer(counter.attrib.get("missed")))
    return counters


def integer(value):
    try:
        return int(value or 0)
    except ValueError:
        return 0


def floating(value):
    try:
        return float(value or 0)
    except ValueError:
        return 0.0


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def manifest_text(jar):
    try:
        with ZipFile(jar) as archive:
            return archive.read("META-INF/MANIFEST.MF").decode("utf-8", errors="replace")
    except Exception as exc:
        return f"(manifest unreadable: {exc})"


def manifest_value(text, name):
    prefix = name.lower() + ":"
    lines = text.splitlines()
    for index, line in enumerate(lines):
        if not line.lower().startswith(prefix):
            continue
        value = line.split(":", 1)[1].strip()
        extra = index + 1
        while extra < len(lines) and lines[extra].startswith((" ", "\t")):
            value += lines[extra].strip()
            extra += 1
        return value
    return ""


def human_size(size):
    value = float(size)
    for unit in ("B", "KB", "MB", "GB"):
        if value < 1024 or unit == "GB":
            if unit == "B":
                return f"{size} B"
            return f"{value:.1f} {unit}"
        value /= 1024
    return f"{size} B"


def percent(covered, missed):
    total = covered + missed
    if total == 0:
        return "n/a"
    return f"{(100.0 * covered / total):.1f}%"


def job_result(jobs, name):
    for job, result in jobs:
        if job == name:
            return result
    return ""


def render_summary(context):
    run = context["run"]
    lines = ["# E-Rechnung pipeline report", ""]
    runtime = context["image"].get("runtime") or "docker.io/library/eclipse-temurin:25-jre"
    startup = context["image"].get("startup") or "java -jar /opt/erechnung/erechnung.jar"
    lines.append(f"Image runtime: {md(runtime)}")
    lines.append(f"Image command: {md(startup)}")
    lines.append("The published image runs the tested shadow JAR on that JRE. A native binary is not in this image.")
    lines.append("")
    lines.extend(run_lines(run))
    lines.extend(job_lines(context["jobs"]))
    lines.extend(test_lines(context["junit"]))
    lines.extend(coverage_lines(context["coverage"]))
    lines.extend(jar_lines(context["jars"]))
    lines.extend(container_lines(context))
    lines.extend(release_lines(context))
    lines.extend(log_lines("Make output", [name for name in MAKE_LOGS if name in context["logs"]]))
    lines.extend(log_lines("Gradle output", [name for name in GRADLE_LOGS if name in context["logs"]]))
    lines.append("Gradle output is the console captured while make ran Gradle. Dependency and version listings are in those logs.")
    lines.append("")
    lines.extend(log_lines("Container build", [name for name in CONTAINER_LOGS if name in context["logs"]]))
    lines.extend(log_lines("Publish results", [name for name in RELEASE_LOGS if name in context["logs"]]))
    if context["absent"]:
        lines.append("## Artifacts not uploaded")
        lines.append("")
        for name in context["absent"]:
            lines.append(f"- {md(name)}")
        lines.append("")
    if context["artifact_names"]:
        lines.append("## Artifacts in this run")
        lines.append("")
        for name in context["artifact_names"]:
            lines.append(f"- {md(name)}")
        lines.append("")
    if context["errors"]:
        lines.append("## Download errors")
        lines.append("")
        for line in context["errors"]:
            lines.append(f"- {md(line)}")
        lines.append("")
    if context["setup_log"]:
        lines.append("## Gradle version")
        lines.append("")
        lines.append("```")
        lines.append(fence(context["setup_log"]).rstrip())
        lines.append("```")
        lines.append("")
    if context["release_log"]:
        lines.append("## GitHub release check")
        lines.append("")
        lines.append("```")
        lines.append(fence(context["release_log"]).rstrip())
        lines.append("```")
        lines.append("")
    return "\n".join(lines).rstrip() + "\n"


def run_lines(run):
    if not run:
        return ["Run metadata was not recorded. This report was assembled from the local build directory.", ""]
    lines = ["## Run", ""]
    server = run.get("server", "").rstrip("/")
    repository = run.get("repository", "")
    run_id = run.get("run_id", "")
    if server and repository and run_id:
        lines.append(f"- Actions run: {server}/{repository}/actions/runs/{run_id}")
    for key in (
        "repository",
        "ref",
        "sha",
        "commit_subject",
        "event",
        "workflow",
        "run_attempt",
        "actor",
        "version",
        "image",
        "selected_job",
        "release_tag_input",
    ):
        if run.get(key):
            lines.append(f"- {key}: {md(run[key])}")
    lines.append("")
    return lines


def job_lines(jobs):
    lines = ["## Jobs", ""]
    if not jobs:
        lines.append("Job results were not recorded.")
        lines.append("")
        return lines
    for name, result in jobs:
        lines.append(f"- {md(name)}: {md(result)}")
    container = job_result(jobs, "publish-container")
    github = job_result(jobs, "publish-github")
    if container == "skipped":
        lines.append("- publish-container was skipped, so this run did not build or push an image.")
    if github == "skipped":
        lines.append("- publish-github was skipped, so this run did not attach a GitHub release asset.")
    lines.append("")
    return lines


def test_lines(junit):
    lines = ["## Tests", ""]
    if junit["files"] == 0 and not junit["problems"]:
        lines.append("No JUnit XML was collected.")
        lines.append("")
        return lines
    lines.append(f"- Files: {junit['files']}")
    lines.append(f"- Tests: {junit['tests']}")
    lines.append(f"- Failures: {junit['failures']}")
    lines.append(f"- Errors: {junit['errors']}")
    lines.append(f"- Skipped: {junit['skipped']}")
    lines.append(f"- Duration: {junit['time']:.3f}s")
    if junit["failed"]:
        lines.append("- Failed tests:")
        for label, message in junit["failed"][:30]:
            detail = f"{label}: {message}" if message else label
            lines.append(f"  - {md(detail)}")
        if len(junit["failed"]) > 30:
            lines.append(f"  - … {len(junit['failed']) - 30} more")
    for problem in junit["problems"]:
        lines.append(f"- Unreadable result: {md(problem)}")
    lines.append("")
    return lines


def coverage_lines(coverage):
    lines = ["## Coverage", ""]
    if not coverage:
        lines.append("No JaCoCo XML was collected.")
        lines.append("")
        return lines
    if "_error" in coverage:
        lines.append(f"JaCoCo XML could not be parsed: {md(coverage['_error'])}")
        lines.append("")
        return lines
    for kind in ("INSTRUCTION", "LINE", "BRANCH", "METHOD"):
        if kind not in coverage:
            continue
        covered, missed = coverage[kind]
        lines.append(f"- {kind.title()}: {percent(covered, missed)} ({covered} covered, {missed} missed)")
    lines.append("")
    return lines


def jar_lines(jars):
    lines = ["## Shadow JAR", ""]
    if not jars:
        lines.append("No shadow JAR was collected.")
        lines.append("")
        return lines
    for jar in jars:
        lines.append(f"- {md(jar['name'])}")
        lines.append(f"  - Size: {human_size(jar['size'])}")
        lines.append(f"  - SHA-256: {jar['sha256']}")
        if jar["main_class"]:
            lines.append(f"  - Main-Class: {md(jar['main_class'])}")
    lines.append("")
    return lines


def container_lines(context):
    image = context["image"]
    result = job_result(context["jobs"], "publish-container")
    lines = ["## Container", ""]
    if result == "skipped":
        lines.append("Container build did not run because publish-container was skipped.")
        lines.append("")
        return lines
    if not image and result == "failure":
        lines.append("publish-container failed before image metadata was written. See the container logs.")
        lines.append("")
        return lines
    if not image:
        lines.append("No container build was recorded for this run.")
        lines.append("")
        return lines
    for key in ("runtime", "startup", "native_slot", "image", "version", "tags", "id", "base_id", "digest", "smoke", "push"):
        if image.get(key):
            lines.append(f"- {key}: {md(image[key])}")
    lines.append("")
    return lines


def release_lines(context):
    result = job_result(context["jobs"], "publish-github")
    tag = context["release_tag"].get("release_tag", "")
    lines = ["## GitHub release", ""]
    if result == "skipped":
        lines.append("GitHub release upload did not run because publish-github was skipped.")
        lines.append("")
        return lines
    if tag:
        lines.append(f"- Release tag: {md(tag)}")
    if result == "failure":
        lines.append("- publish-github failed. See the publish log.")
    elif result == "success":
        lines.append("- publish-github finished. The upload log lists the attached JAR.")
    elif not tag:
        lines.append("No GitHub release upload was recorded for this run.")
    lines.append("")
    return lines


def log_lines(title, names):
    lines = [f"## {title}", ""]
    if not names:
        lines.append("None recorded.")
    else:
        for name in names:
            lines.append(f"- logs/{name}")
    lines.append("")
    return lines


def md(value):
    text = str(value).replace("`", "'").replace("<", "&lt;").replace(">", "&gt;")
    return text.replace("\r", " ").replace("\n", " ")


def fence(text):
    return text.replace("```", "'''")


def render_html(context, summary):
    parts = [
        "<!DOCTYPE html>",
        '<html lang="en">',
        "<head>",
        '<meta charset="utf-8">',
        "<title>E-Rechnung pipeline report</title>",
        "<style>",
        "body { font-family: system-ui, sans-serif; margin: 2rem auto; max-width: 64rem; line-height: 1.45; color: #1c1c1c; }",
        "table { border-collapse: collapse; margin: 0.5rem 0 1.5rem; }",
        "td, th { border: 1px solid #ccc; padding: 0.35rem 0.7rem; text-align: left; vertical-align: top; }",
        "h1, h2 { line-height: 1.2; }",
        ".success { color: #0d5c2e; }",
        ".failure { color: #8a1f11; }",
        ".skipped { color: #555; }",
        "pre { white-space: pre-wrap; background: #f6f6f6; padding: 0.8rem; }",
        "a { color: #0b3d91; }",
        "</style>",
        "</head>",
        "<body>",
        "<h1>E-Rechnung pipeline report</h1>",
    ]
    parts.append(html_run(context))
    parts.append(html_jobs(context["jobs"]))
    parts.append(html_tests(context))
    parts.append(html_coverage(context))
    parts.append(html_jars(context["jars"]))
    parts.append(html_container(context))
    parts.append(html_release(context))
    parts.append(html_links("Make output", [name for name in MAKE_LOGS if name in context["logs"]]))
    parts.append(html_links(
        "Gradle output",
        [name for name in GRADLE_LOGS if name in context["logs"]],
        "These files are the Gradle console captured by make, including the version banner and the runtime classpath.",
    ))
    parts.append(html_links("Container build", [name for name in CONTAINER_LOGS if name in context["logs"]]))
    parts.append(html_links("Publish results", [name for name in RELEASE_LOGS if name in context["logs"]]))
    parts.append(html_extra_logs(context["logs"]))
    parts.append(html_list("Artifacts in this run", context["artifact_names"]))
    parts.append(html_list("Artifacts not uploaded", context["absent"]))
    parts.append(html_list("Download errors", context["errors"]))
    if context["setup_log"]:
        parts.append("<h2>Gradle version</h2>")
        parts.append("<pre>" + escape(context["setup_log"]) + "</pre>")
    if context["release_log"]:
        parts.append("<h2>GitHub release check</h2>")
        parts.append("<pre>" + escape(context["release_log"]) + "</pre>")
    parts.append("<h2>Plain summary</h2>")
    parts.append('<p><a href="summary.md">summary.md</a></p>')
    parts.append("<pre>" + escape(summary) + "</pre>")
    parts.append("</body></html>")
    return "\n".join(parts) + "\n"


def html_run(context):
    run = context["run"]
    image = context["image"]
    runtime = image.get("runtime") or "docker.io/library/eclipse-temurin:25-jre"
    startup = image.get("startup") or "java -jar /opt/erechnung/erechnung.jar"
    rows = [
        ("Image runtime", runtime),
        ("Image command", startup),
        ("Native binary", "not in this image; entrypoint uses /opt/erechnung/erechnung when it is present"),
    ]
    if run:
        server = run.get("server", "").rstrip("/")
        repository = run.get("repository", "")
        run_id = run.get("run_id", "")
        if server and repository and run_id:
            url = f"{server}/{repository}/actions/runs/{run_id}"
            rows.append(("Actions run", url))
        for key in (
            "repository",
            "ref",
            "sha",
            "commit_subject",
            "event",
            "workflow",
            "run_attempt",
            "actor",
            "version",
            "image",
            "selected_job",
            "release_tag_input",
        ):
            if run.get(key):
                rows.append((key, run[key]))
    else:
        rows.append(("Run metadata", "not recorded; assembled from the local build directory"))
    return "<h2>Run</h2>" + table(rows)


def html_jobs(jobs):
    if not jobs:
        return "<h2>Jobs</h2><p>Job results were not recorded.</p>"
    body = ["<h2>Jobs</h2>", "<table>", "<tr><th>Job</th><th>Result</th></tr>"]
    notes = []
    for name, result in jobs:
        css = status_class(result)
        body.append(
            "<tr><td>" + escape(name) + "</td><td class=\"" + css + "\">" + escape(result) + "</td></tr>"
        )
    body.append("</table>")
    if job_result(jobs, "publish-container") == "skipped":
        notes.append("publish-container was skipped. This run did not build or push an image.")
    if job_result(jobs, "publish-github") == "skipped":
        notes.append("publish-github was skipped. This run did not attach a GitHub release asset.")
    for note in notes:
        body.append("<p>" + escape(note) + "</p>")
    return "\n".join(body)


def html_tests(context):
    junit = context["junit"]
    rows = []
    if junit["files"] == 0 and not junit["problems"]:
        rows.append(("JUnit XML", "not collected"))
    else:
        rows.extend(
            [
                ("Files", str(junit["files"])),
                ("Tests", str(junit["tests"])),
                ("Failures", str(junit["failures"])),
                ("Errors", str(junit["errors"])),
                ("Skipped", str(junit["skipped"])),
                ("Duration", f"{junit['time']:.3f}s"),
            ]
        )
    parts = ["<h2>Tests</h2>", table(rows)]
    if context["tests_html"]:
        parts.append('<p><a href="tests/test/index.html">JUnit HTML report</a></p>')
    if junit["files"]:
        parts.append('<p><a href="test-results/">JUnit XML</a></p>')
    if junit["failed"]:
        parts.append("<h3>Failed tests</h3><ul>")
        for label, message in junit["failed"][:30]:
            detail = f"{label}: {message}" if message else label
            parts.append("<li>" + escape(detail) + "</li>")
        parts.append("</ul>")
        if len(junit["failed"]) > 30:
            parts.append("<p>" + escape(f"{len(junit['failed']) - 30} more failures are in the XML.") + "</p>")
    for problem in junit["problems"]:
        parts.append("<p class=\"failure\">" + escape(problem) + "</p>")
    return "\n".join(parts)


def html_coverage(context):
    coverage = context["coverage"]
    parts = ["<h2>Coverage</h2>"]
    if not coverage:
        parts.append("<p>No JaCoCo XML was collected.</p>")
        return "\n".join(parts)
    if "_error" in coverage:
        parts.append("<p class=\"failure\">" + escape(coverage["_error"]) + "</p>")
        return "\n".join(parts)
    rows = []
    for kind in ("INSTRUCTION", "LINE", "BRANCH", "METHOD"):
        if kind not in coverage:
            continue
        covered, missed = coverage[kind]
        rows.append((kind.title(), f"{percent(covered, missed)} ({covered} covered, {missed} missed)"))
    parts.append(table(rows))
    if context["coverage_html"]:
        parts.append('<p><a href="' + escape(context["coverage_html"]) + '">JaCoCo HTML report</a></p>')
    return "\n".join(parts)


def html_jars(jars):
    parts = ["<h2>Shadow JAR</h2>"]
    if not jars:
        parts.append("<p>No shadow JAR was collected.</p>")
        return "\n".join(parts)
    for jar in jars:
        rows = [
            ("File", jar["name"]),
            ("Size", human_size(jar["size"])),
            ("SHA-256", jar["sha256"]),
        ]
        if jar["main_class"]:
            rows.append(("Main-Class", jar["main_class"]))
        parts.append(table(rows))
        parts.append('<p><a href="artifacts/' + escape(jar["name"]) + '">' + escape(jar["name"]) + "</a></p>")
    return "\n".join(parts)


def html_container(context):
    image = context["image"]
    result = job_result(context["jobs"], "publish-container")
    parts = ["<h2>Container</h2>"]
    if result == "skipped":
        parts.append("<p>Container build did not run because publish-container was skipped.</p>")
        return "\n".join(parts)
    if not image:
        message = "No container build was recorded for this run."
        if result == "failure":
            message = "publish-container failed before image metadata was written."
        parts.append("<p>" + escape(message) + "</p>")
        return "\n".join(parts)
    rows = [(key, image[key]) for key in (
        "runtime",
        "startup",
        "native_slot",
        "image",
        "version",
        "tags",
        "id",
        "base_id",
        "digest",
        "smoke",
        "push",
    ) if image.get(key)]
    parts.append(table(rows))
    return "\n".join(parts)


def html_release(context):
    result = job_result(context["jobs"], "publish-github")
    tag = context["release_tag"].get("release_tag", "")
    parts = ["<h2>GitHub release</h2>"]
    if result == "skipped":
        parts.append("<p>GitHub release upload did not run because publish-github was skipped.</p>")
        return "\n".join(parts)
    rows = []
    if tag:
        rows.append(("Release tag", tag))
    if result:
        rows.append(("publish-github", result))
    if rows:
        parts.append(table(rows))
    elif not tag:
        parts.append("<p>No GitHub release upload was recorded for this run.</p>")
    return "\n".join(parts)


def html_links(title, names, note=""):
    parts = ["<h2>" + escape(title) + "</h2>"]
    if note:
        parts.append("<p>" + escape(note) + "</p>")
    if not names:
        parts.append("<p>None recorded.</p>")
        return "\n".join(parts)
    parts.append("<ul>")
    for name in names:
        parts.append('<li><a href="logs/' + escape(name) + '">' + escape(name) + "</a></li>")
    parts.append("</ul>")
    return "\n".join(parts)


def html_extra_logs(names):
    known = set(MAKE_LOGS + CONTAINER_LOGS + RELEASE_LOGS)
    extra = [name for name in names if name not in known]
    if not extra:
        return ""
    return html_links("Other logs", extra)


def html_list(title, values):
    if not values:
        return ""
    parts = ["<h2>" + escape(title) + "</h2>", "<ul>"]
    for value in values:
        parts.append("<li>" + escape(value) + "</li>")
    parts.append("</ul>")
    return "\n".join(parts)


def table(rows):
    body = ["<table>"]
    for key, value in rows:
        body.append("<tr><td>" + escape(key) + "</td><td>" + escape(value) + "</td></tr>")
    body.append("</table>")
    return "\n".join(body)


def status_class(result):
    if result == "success":
        return "success"
    if result in ("failure", "cancelled"):
        return "failure"
    return "skipped"


def escape(value):
    return html.escape(str(value), quote=True)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
