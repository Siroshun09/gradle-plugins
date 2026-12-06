plugins {
    id("gradle-plugins.common-conventions")
    id("gradle-plugins.plugin-test-conventions")
}

gradlePlugin {
    setupPlugin(
        project.group,
        "maven-central-portal",
        "Siro's Gradle shared build logic, for deployment to Maven Central Portal"
    )
}

dependencies {
    // The staging contract (the attribute of centralStaging) is defined there.
    implementation(projects.gradlePluginsMavenPublication)
}

kotlin {
    jvmToolchain(21)
}
