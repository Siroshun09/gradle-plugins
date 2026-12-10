# gradle-plugins

![GitHub Workflow Status](https://img.shields.io/github/actions/workflow/status/Siroshun09/gradle-plugins/gradle.yml)
![License](https://img.shields.io/github/license/Siroshun09/gradle-plugins)


A repository for managing Gradle shared build logic to setup projects.

## Setup

Version 2 is a rewrite (see the plugins below); versions 1.x are on the `1.x` branch.

- Gradle 9 running on Java 21 or later. The plugins compile for Java 21.
- The plugins are published to Maven Central. A project (or `settings.gradle.kts`) resolves them with

  ```kotlin
  pluginManagement {
      repositories {
          mavenCentral()
          gradlePluginPortal() // run-task and paperweight-userdev, which the server plugins use
      }
  }
  ```

- The plugins do not declare repositories for your dependencies: declare `mavenCentral()` yourself.
- A multi-module build declares the plugins its modules apply in the root project with `apply false` (`alias(libs.plugins.javaLib) apply false`). Without it each module loads its own copy of the plugin classes, and Spotless' build service is shared between sibling classloaders, which Gradle rejects ("...loaded with another class loader").
- A project that applies `paper-plugin` / `velocity-plugin` / `paper-nms` declares `repositories { mavenCentral() }` itself: those plugins add the PaperMC repository to the project, and Gradle then ignores repositories declared in `settings.gradle.kts` (`PREFER_PROJECT`).
- The versions of the plugins (and of the libraries you give to `paper(...)`, `tests { junit(...) }`) live in your own version catalog.

## List of plugins

### jcommon

Base plugin for Java projects (v2).

This applies the Java plugin and the JDK model:

```kotlin
jdk { release = 21; testOn(21, 25) }
```

`release` is passed to javac as `--release`. The tests run on the build JDK (`max(release, testOn)`); every JDK in `testOn` gets a `testOn<N>` task, and `check` depends on those other than the build JDK (whose task is the same as `test`). `quick` runs only the default `test`.

`fix` applies the deterministic fixes: unused imports are removed, imports are ordered like IntelliJ's default (others, `javax`/`java`, static), trailing whitespace is trimmed and files end with a newline. `check` verifies them, so a build fails on import-order or whitespace drift; run `./gradlew fix`. Lines are never re-wrapped, and files use LF line endings. The fixes use Spotless, which downloads google-java-format from the project's repositories, so the project must declare a repository such as `mavenCentral()`.

`tests { junit(libs.junit.bom) }` adds JUnit Jupiter (versions from the BOM) and the launcher that Gradle 9 requires. The project must declare a repository (e.g. `mavenCentral()`) to resolve them.

`tests { mockito(libs.mockito) }` adds `mockito-core` (5.14 or later) as a test dependency and as a `-javaagent` of the test JVM.

### java-lib

Plugin for a Java library: `jcommon`, the `api` / `compileOnlyApi` configurations, and `maven-publication` (so `publication { }` is required, and `check` fails without it). In the root project it also applies `maven-central-portal`, so a single-module repository needs nothing else. A multi-module repository whose root is not a module applies `maven-central-portal` in its root instead (see below).

```kotlin
plugins { id("dev.siroshun.gradle.plugins.java-lib") }
jdk { release = 21 }
tests { junit(libs.junit.bom) }
publication {
    description = "A library that does X."
    github("owner/name")
    apache2()
    developer("someone")
}
```

### maven-publication

Plugin for publishing a Java project to Maven Central (v2).

```kotlin
publication {
    description = "A library that does X."
    github("owner/name")   // URL, SCM and issue tracker of the POM
    apache2()              // or mit(), gplV3(), license(name, url)
    developer("someone")   // developer(id, name) for a display name
}
```

It publishes the jar with its sources and javadoc jars and a POM made from the block to `build/publication/staging` (emptied before each publish), and exposes that directory as the `centralStaging` configuration. Artifacts are signed when `signing.gnupg.keyName` is set (with `signing.gnupg.*`); otherwise they stay unsigned. `verifyPublication` (part of `check` and of every publish to staging) lists what Maven Central requires but the block does not set.

Each Java subproject needs its own `publication { }` block (there is no root-level sharing). In a Gradle plugin project (`java-gradle-plugin`), the plugin's own publications (the jar and one marker per plugin id) are staged with the same POM, instead of a `maven` publication.

v1's `mavenPublication { }` (arbitrary `pom` actions, repositories) is removed.

### maven-central-portal

Plugin for uploading what `maven-publication` staged to the Maven Central Portal (v2).

```kotlin
plugins {
    id("dev.siroshun.gradle.plugins.maven-publication")   // a single-module repository
    id("dev.siroshun.gradle.plugins.maven-central-portal")
}
// several modules: apply maven-publication in each of them and, in the root,
centralPortal { modules(":api", ":io-gson") }
```

- `bundleForCentral` zips the modules' staging directories. `verifyCentralBundle` runs first and refuses what Central's validation would reject: a missing jar, sources jar, javadoc jar or POM, unsigned files, and snapshots.
- `uploadToMavenCentralPortal` uploads the bundle and waits for the Portal (a rejected deployment fails the build with the Portal's reasons; with `AUTOMATIC` until it is published, otherwise until it is validated). It refuses snapshots and runs only with `-Prelease` or in CI.
- Credentials are Gradle properties: `mavenCentralPortal.username`, `mavenCentralPortal.password`, and optionally `mavenCentralPortal.publishingType` (`AUTOMATIC` or `USER_MANAGED`).

v1's `mavenCentralPortal { }` (`stagingDirectory`, `bundledZipFile`, `publishSnapshot`) is removed.

### maven-repository

Plugin for collecting what `maven-publication` staged into one directory in the Maven repository layout, for example the source of a static site that serves a repository (v2).

```kotlin
plugins { id("dev.siroshun.gradle.plugins.maven-repository") }

mavenRepository {
    modules(":api", ":io-gson")                         // each applies maven-publication
    directory = layout.projectDirectory.dir("repository")
}
```

`copyToMavenRepository` copies the modules' staging directories into `directory`. Earlier versions already there are kept and listed in `maven-metadata.xml`; a version that is collected again is replaced as a whole. `maven-metadata.xml` (with md5 and sha1 checksums) of the collected artifacts is regenerated from the version directories. `checkMavenRepository` (run first) reports unset modules or directory and modules that do not publish. Artifacts are signed only when `signing.gnupg.keyName` is set, as for any staging.

### paper-plugin

Plugin for a Paper / Folia plugin (v2): `jcommon` with `jdk.release` defaulting to 25, the Paper API, the descriptor and a jar that bundles the `implementation` dependencies.

```kotlin
plugins { id("dev.siroshun.gradle.plugins.paper-plugin") }
paperPlugin {
    paper(libs.paper)               // compileOnly and test dependency; the Minecraft version is derived from it
    runWithLuckPerms()              // runServer also loads the latest LuckPerms
    // paperDescriptor()            // use paper-plugin.yml instead of plugin.yml
    // jarName = "NoPhantom-${project.version}"
}
```

`paperPlugin.minecraftVersion` can be read (e.g. for a jar name). In a multi-module build every module's plugin jar is also copied to the `build/libs` next to `settings.gradle.kts`, where a CI run picks them up (so `jarName` must differ between modules, and a module's `clean` removes its copy).

`run-paper` is applied by this plugin (do not apply it yourself; remove `alias(libs.plugins.run.paper)` and its version, which would fail with "already on the classpath"; `xyz.jpenilla:run-task` comes from the Gradle Plugin Portal, which `pluginManagement` has by default): `runServer` gets its Minecraft version from `paper(...)`, and `downloadLuckPerms` (run before `runServer` with `runWithLuckPerms()`) fetches the latest LuckPerms for Bukkit from LuckPerms' metadata API.

- `${projectVersion}` and `${minecraftVersion}` in the descriptor are replaced; any other placeholder fails the build, naming it. `verifyPluginDescriptor` (part of `check`) fails when the descriptor is missing.
- The plugin jar is `build/libs/<jarName>.jar` (the shadow jar; the plain `jar` task is disabled), and its manifest has `Implementation-Version` (the project version). The PaperMC repository is added to the project's repositories for `io.papermc`, `com.velocitypowered`, `net.kyori`, `com.mojang` and `net.md-5` only; declare `mavenCentral()` (and the rest) yourself.
- `jdk.release` defaults to 25 (what Paper's current API needs); set it for an older Paper API that runs on Java 21.

### paper-nms

Plugin for a Paper plugin that uses the server's internals (NMS): `paper-plugin` plus `paperweight-userdev` with the dev bundle of the Paper version given to `paper(...)` (do not apply paperweight yourself).

```kotlin
plugins { id("dev.siroshun.gradle.plugins.paper-nms") }   // instead of paper-plugin
paperPlugin { paper(libs.paper) }
paperNms { inTestsOnly() }      // optional: the server's internals in the tests only
// paperNms { folia(libs.versions.folia) } // optional: Folia's internals (the dev bundle of that Folia version); paper(...) is still needed and runServer still runs Paper
```

paperweight is applied after the build script is evaluated (run-paper resolves the dev bundle at configuration time, so even `help` downloads it the first time), so its `paperweight { }` block and tasks such as `reobfJar` do not exist in the script: configure them with `plugins.withId("io.papermc.paperweight.userdev") { ... }`.

### velocity-plugin

Plugin for a Velocity plugin (v2): like `paper-plugin` (`jdk.release` defaults to 25), with `velocityPlugin { velocity(libs.velocity.api) }` and `velocity-plugin.json` (`${projectVersion}` is replaced). `run-velocity` is applied by this plugin (do not apply it yourself): `runVelocity` runs the Velocity API version given to `velocity(...)` (`runVelocity { version = ... }` overrides it).

```kotlin
plugins { id("dev.siroshun.gradle.plugins.velocity-plugin") }
velocityPlugin {
    velocity(libs.velocity.api)
    // jarName = "WarnActions-${project.version}"
}
```

### settings

Plugin for `settings.gradle(.kts)`.

At the end of the build it prints a compact test summary (one line on success, the failing tests with their expected and actual values on failure) and writes `build/reports/summary/summary.json`.

## License

This project is under the Apache License version 2.0. Please see [LICENSE](LICENSE) for more info.

Copyright © 2025-2026, Siroshun09
