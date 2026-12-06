# gradle-plugins

![GitHub Workflow Status](https://img.shields.io/github/actions/workflow/status/Siroshun09/gradle-plugins/gradle.yml)
![License](https://img.shields.io/github/license/Siroshun09/gradle-plugins)


A repository for managing Gradle shared build logic to setup projects.

## List of plugins

### jcommon

Plugin for setup project as Java project.

This can configure Java version shared repositories/dependencies, and more.

### maven-publication

Plugin for setting up Maven publication.

This also have utilities of basic pom configuration.

### maven-central-portal

Plugin for uploading artifacts to Maven Central Portal. 

### settings

Plugin for `settings.gradle(.kts)`.

At the end of the build it prints a compact test summary (one line on success, the failing tests with their expected and actual values on failure) and writes `build/reports/summary/summary.json`.

## License

This project is under the Apache License version 2.0. Please see [LICENSE](LICENSE) for more info.

Copyright © 2025-2026, Siroshun09
