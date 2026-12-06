/*
 *     Copyright 2025 Siroshun09
 *
 *     Licensed under the Apache License, Version 2.0 (the "License");
 *     you may not use this file except in compliance with the License.
 *     You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 *     Unless required by applicable law or agreed to in writing, software
 *     distributed under the License is distributed on an "AS IS" BASIS,
 *     WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *     See the License for the specific language governing permissions and
 *     limitations under the License.
 */

plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    // Gradle expects exactly its own version of the kotlin-dsl plugin (it warns about any other), so take the version
    // from Gradle instead of pinning it: it then follows the Gradle wrapper.
    val kotlinDslPlugins = org.gradle.kotlin.dsl.support.expectedKotlinDslPluginsVersion
    implementation("org.gradle.kotlin.embedded-kotlin:org.gradle.kotlin.embedded-kotlin.gradle.plugin:$kotlinDslPlugins")
    implementation("org.gradle.kotlin.kotlin-dsl:org.gradle.kotlin.kotlin-dsl.gradle.plugin:$kotlinDslPlugins")
    implementation("com.gradle.plugin-publish:com.gradle.plugin-publish.gradle.plugin:2.2.1")
}

kotlin {
    jvmToolchain(21)
}
