# Migrating from 1.x to 2

Version 2 is a rewrite: the plugins hold the conventions, your repository holds only what is its own. Versions of everything stay in your version catalog.

## Which plugin

| v1 | v2 |
| --- | --- |
| `jcommon` + `maven-publication` + `maven-central-portal` (a library) | `java-lib` (`publication { }` is part of it; a root that applies `java-lib` also gets `maven-central-portal`; a root that only lists the modules applies it itself) |
| `jcommon` for a module that is not published | `jcommon` |
| `jcommon` + `bundler` + `run-paper` (a Paper plugin) | `paper-plugin` (`paper-nms` when it uses the server's internals; `paperweight-userdev` is applied by it) |
| `jcommon` + `bundler` + `run-velocity` (a Velocity plugin) | `velocity-plugin` |
| `aggregated-javadoc`, `aggregated-javadoc-collector` | removed (Central's javadoc jars are on javadoc.io) |

## Settings

| v1 | v2 |
| --- | --- |
| `jcommon { javaVersion = JavaVersion.VERSION_25 }` | `jdk { release = 25 }` (`paper-plugin` / `velocity-plugin` default to 25); `jdk { testOn(21, 25) }` for more JDKs |
| `jcommon { setupJUnit(libs.junit.bom) }` | `tests { junit(libs.junit.bom) }` (the Jupiter dependency is part of it) |
| `jcommon { setupMockito(libs.mockito) }` | `tests { mockito(libs.mockito) }` |
| `jcommon { setupPaperRepository() }` | not needed: `paper-plugin` / `velocity-plugin` add the PaperMC repository for their groups |
| `jcommon { commonRepositories { ... } }` | `repositories { ... }` in the project. `mavenCentral()` is no longer added: declare it (in the project for Paper / Velocity plugins, otherwise also possible in `settings.gradle.kts`) |
| `jcommon { commonDependencies { ... } }` | `dependencies { ... }` |
| `jcommon { jarTask { ... } }`, `javadocTask { ... }` | `tasks.jar { ... }`, `tasks.javadoc { ... }` (the plugin jar is the shadow jar, which inherits the manifest of `jar`) |
| `bundler { copyToRootBuildDirectory("X-${project.version}") }` | `paperPlugin { jarName = "X-${project.version}" }` (or `velocityPlugin`); the jar is also copied to the `build/libs` next to `settings.gradle.kts` (use a different `jarName` per module) |
| `bundler { replacePluginVersionForBukkit(version) }` | nothing: `${projectVersion}` and (Paper) `${minecraftVersion}` in `plugin.yml` / `paper-plugin.yml` / `velocity-plugin.json` are replaced. Rename other placeholders (`${apiVersion}`) to `${minecraftVersion}` |
| `runServer { minecraftVersion(...) }`, `downloadPlugins { url(LuckPerms) }` | `paper(...)` sets it; `paperPlugin { runWithLuckPerms() }` runs the latest LuckPerms |
| `alias(libs.plugins.paperweight.userdev)` + `paperweight.paperDevBundle(...)` | `paper-nms` (the dev bundle is the Paper version); `paperNms { inTestsOnly() }`, `folia(libs.versions.folia)`; `reobfArtifactConfiguration = MOJANG_PRODUCTION` is paperweight-userdev's default now, so drop it |
| `mavenPublication { description(...); apacheLicense(); developer("x"); github("o/n"); localRepository(...) }` | `publication { description = "..."; apache2(); developer("x"); github("o/n") }` (no repository to configure) |
| `mavenCentralPortal { stagingDirectory = ... }` | nothing; a multi-module root lists its modules: `centralPortal { modules(":a", ":b") }` |

## Things that change

- `check` includes `fix`'s checks: unused imports, the IntelliJ import order, trailing whitespace and a final newline. Run `./gradlew fix` once and commit its output separately.
- `./gradlew describe` prints what the project is; `quick` runs the tests on the build JDK, `check` runs everything (all `testOn` JDKs).
- A multi-module build declares the plugins its modules use in the root with `apply false`; modules share nothing else: repeat the small `jdk`, `tests` and `publication` blocks, or put them in a convention plugin of your own.
- v1's root `jcommon { }` configuration was inherited by every module; v2 has no inheritance (it is not compatible with Isolated Projects).
- The DSL takes version catalog entries only (`libs.x`), no `"group:name:version"` strings.
