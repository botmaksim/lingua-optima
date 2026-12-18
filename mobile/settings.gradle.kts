/**
 * @file settings.gradle.kts
 * @brief Multi-module Gradle configuration linking the Android Kotlin app to the shared-client core library.
 */

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "lingua-optima-mobile"
include(":app")
include(":shared-client")
project(":shared-client").projectDir = file("../shared-client")
