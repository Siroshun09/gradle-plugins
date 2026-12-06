plugins {
    id("gradle-plugins.common-conventions")
}

gradlePlugin {
    setupPlugin(project.group, "jcommon", "Siro's Gradle shared build logic, for setting up as a basic Java project.") {
        implementationClass = "dev.siroshun.gradle.plugins.jcommon.JCommonPlugin"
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
}

kotlin {
    jvmToolchain(21)
}
