---
id: H-2026-12-22-java-default-format
title: The Java files use the default style of google-java-format
status: closed
adrs: []
skills: [r-develop, r-review, r-jvm, r-record]
roadmap: []
proposals: []
---

# The Java files use the default style of google-java-format

## Plan

The owner chose the default style on 2026-12-22, so the divergence in `docs/pipeline-rules.md` goes. Declined: a style setting in RalfSkills, because it allows two Java styles.

## Develop

`build.gradle.kts` calls `googleJavaFormat()` without `aosp()`. `make format-fix` reformatted 84 files in a commit of its own. `.git-blame-ignore-revs` names that commit, so `git blame` skips it. No test was added, because no behaviour changed.

## Review

The 98 class files, compiled without debug data, are identical before and after. `make gates` passed.

## Release

The merge of the branch `claude/project-thread-4ocdh8` into `master` ships this slice.
