plugins {
    id("gradle-plugins.common-conventions")
    id("gradle-plugins.plugin-test-conventions")
}

gradlePlugin {
    setupPlugin(
        project.group,
        "maven-publication",
        "Siro's Gradle shared build logic, for publishing artifacts to the Maven repository."
    )
}

kotlin {
    jvmToolchain(21)
}
