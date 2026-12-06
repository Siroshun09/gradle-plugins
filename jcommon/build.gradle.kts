plugins {
    id("gradle-plugins.common-conventions")
    id("gradle-plugins.plugin-test-conventions")
}

gradlePlugin {
    setupPlugin(project.group, "jcommon", "Siro's Gradle shared build logic, for setting up as a basic Java project.") {
        implementationClass = "dev.siroshun.gradle.plugins.jcommon.JCommonPlugin"
    }
}

dependencies {
    implementation(libs.spotless)
}

tasks.test {
    systemProperty("testkit.junitVersion", libs.versions.junit.get())
}

kotlin {
    jvmToolchain(21)
}
