buildscript {
    dependencies {
        // Align AGP 9.0.1's built-in Kotlin Gradle Plugin to 2.3.10
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
