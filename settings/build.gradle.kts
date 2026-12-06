/*
 *    Copyright 2026 Siroshun09
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 *
 */
plugins {
    id("gradle-plugins.common-conventions")
}

gradlePlugin {
    setupPlugin(project.group, "settings", "Siro's Gradle shared build logic, for settings.gradle(.kts): the build summary and shared defaults.") {
        implementationClass = "dev.siroshun.gradle.plugins.settings.SettingsPlugin"
    }
}

dependencies {
    testImplementation(project(":testkit"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    systemProperty("testkit.gradleVersions", providers.gradleProperty("testkit.gradleVersions").getOrElse(gradle.gradleVersion))
    // The JUnit version the sample projects use (kept in the version catalog, so that Renovate updates it).
    systemProperty("testkit.junitVersion", libs.versions.junit.get())
}

kotlin {
    jvmToolchain(21)
}
