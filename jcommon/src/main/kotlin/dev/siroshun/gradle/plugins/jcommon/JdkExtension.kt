package dev.siroshun.gradle.plugins.jcommon

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

/** The `jdk { }` block. See [JdkPlan] for the meaning of each value. */
abstract class JdkExtension {

    /** `--release` of javac: the lowest Java version the artifact supports. Required. */
    abstract val release: Property<Int>

    /** JDKs to run the tests on. Empty means only [release]. Use [testOn] to set. */
    abstract val testJdks: ListProperty<Int>

    /** Adds JDKs to run the tests on; calls add up, they do not replace earlier ones. */
    fun testOn(vararg versions: Int) {
        testJdks.addAll(versions.toList())
    }
}
