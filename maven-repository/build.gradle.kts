plugins {
    id("gradle-plugins.common-conventions")
    id("gradle-plugins.plugin-test-conventions")
}

gradlePlugin {
    setupPlugin(
        project.group,
        "maven-repository",
        "Siro's Gradle shared build logic, for collecting published modules into a Maven repository directory"
    )
}

dependencies {
    // The staging contract (the attribute of centralStaging) is defined there.
    implementation(projects.gradlePluginsMavenPublication)
}
