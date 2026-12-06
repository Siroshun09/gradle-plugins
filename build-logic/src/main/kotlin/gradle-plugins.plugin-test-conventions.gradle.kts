// Tests of a plugin module: JUnit Platform, the TestKit harness, and the Gradle versions the sample projects run on.
plugins {
    java
}

dependencies {
    "testImplementation"(project(":testkit"))
    "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // Comma separated. Defaults to the Gradle running this build (the wrapper, updated by Renovate); add the oldest
    // supported version with -Ptestkit.gradleVersions=9.0.0,<current>.
    systemProperty("testkit.gradleVersions", providers.gradleProperty("testkit.gradleVersions").getOrElse(gradle.gradleVersion))
}
