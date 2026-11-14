#!/usr/bin/env python3
"""Write build/summaries/coverage.md from Gradle's JaCoCo XML.

JacocoReport writes jacocoTestReport.xml. A file named jacoco.xml is not the report.
"""

import xml.etree.ElementTree as ET
from pathlib import Path

REPORTS = Path("build/reports/jacoco")
SUMMARY = Path("build/summaries/coverage.md")
COUNTERS = ("INSTRUCTION", "LINE", "BRANCH", "METHOD")


def main():
    matches = sorted(REPORTS.rglob("jacocoTestReport.xml")) if REPORTS.is_dir() else []
    if not matches:
        SUMMARY.unlink(missing_ok=True)
        return
    SUMMARY.parent.mkdir(parents=True, exist_ok=True)
    try:
        root = ET.parse(matches[0]).getroot()
    except ET.ParseError as exc:
        SUMMARY.write_text(
            "# Coverage\n\nJaCoCo XML could not be parsed: %s\n" % exc,
            encoding="utf-8",
        )
        return
    lines = ["# Coverage", ""]
    for counter in root.findall("counter"):
        kind = counter.attrib.get("type", "")
        if kind not in COUNTERS:
            continue
        covered = integer(counter.attrib.get("covered"))
        missed = integer(counter.attrib.get("missed"))
        lines.append("- %s: %s (%s covered, %s missed)" % (kind.title(), percent(covered, missed), covered, missed))
    lines.append("")
    SUMMARY.write_text("\n".join(lines) + "\n", encoding="utf-8")


def integer(value):
    try:
        return int(value or 0)
    except ValueError:
        return 0


def percent(covered, missed):
    total = covered + missed
    if total == 0:
        return "n/a"
    return "%.1f%%" % (100.0 * covered / total)


if __name__ == "__main__":
    main()
