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
    id("gradle-plugins.plugin-test-conventions")
}

gradlePlugin {
    setupPlugin(project.group, "java-lib", "Siro's Gradle shared build logic, for a Java library.") {
        implementationClass = "dev.siroshun.gradle.plugins.java.lib.JavaLibPlugin"
    }
}

dependencies {
    api(projects.gradlePluginsJcommon)
    implementation(projects.gradlePluginsMavenPublication)
    implementation(projects.gradlePluginsMavenCentralPortal)
}

tasks.test {
    systemProperty("testkit.junitVersion", libs.versions.junit.get())
}

kotlin {
    jvmToolchain(21)
}
