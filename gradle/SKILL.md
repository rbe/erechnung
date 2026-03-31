# Gradle DevOps Skills

This document outlines the skills for a Gradle DevOps developer responsible for the build and CI/CD pipeline.

## Build and Automation

- **G001: Gradle Build System (Kotlin DSL)**:
    - **Deep Expertise**: Advanced proficiency in Gradle, specifically using the Kotlin DSL (`build.gradle.kts`).
    - **Custom Tasks**: Ability to write custom Gradle tasks for automating repetitive processes (e.g., code generation, file manipulation).
    - **Plugin Development**: Skill in developing custom Gradle plugins to encapsulate and reuse build logic.
- **G002: Dependency Management**:
    - **Best Practices**: Strong understanding of Gradle's dependency management, including version catalogs, platforms (BOMs), and dependency resolution strategies.
- **G003: Shadow JAR (Fat JAR) Creation**:
    - **`shadowJar` Plugin**: Expertise in using the `shadowJar` plugin to create executable JARs with all dependencies included.
    - **Configuration**: Ability to configure the plugin to handle resource transformations and other advanced packaging requirements.
- **G004: CI/CD Integration**:
    - **GitHub Actions**: Skill in integrating Gradle builds with GitHub Actions, including caching dependencies and build outputs to optimize pipeline speed.
    - **Automated Testing and Publishing**: Configuring the CI pipeline to automatically run tests, build artifacts, and publish releases.
- **G005: Build Performance Optimization**:
    - **Build Scans and Caching**: Ability to analyze Gradle build scans to identify performance bottlenecks and implement optimizations like build caching.
- **G006: Scripting for Automation**:
    - **`scripts/` Directory**:
        - **Purpose**: This directory can contain helper scripts (e.g., Shell, Groovy, or Kotlin scripts) to automate common DevOps tasks.
        - **Examples**:
            - A script to automate the release process (e.g., tagging, updating version numbers).
            - A script to run local integration tests against a specific environment.
