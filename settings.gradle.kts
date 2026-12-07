// Vantage builds one jar per Minecraft version from a single source tree, using Stonecutter.
// Versions are listed below; each has its own versions/<version>/gradle.properties.
// Code that differs between versions is marked with //? if comments (see src/main/java/vantage/compat).

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")          // Fabric Loom
        maven("https://maven.kikugie.dev/releases")   // Stonecutter, loom-back-compat
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.9.8"
    id("dev.kikugie.loom-back-compat") version "0.4.3"
}

rootProject.name = "vantage"

stonecutter {
    kotlinController = true
    create(rootProject) {
        version("1.21.11", "1.21.11")
        version("26.2", "26.2")
        vcsVersion = "26.2"
    }
}
