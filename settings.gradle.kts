pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "netypact"

include(":netypact-core")
include(":netypact-ksp")
include(":netypact-ktor-server")
include(":netypact-ktor-client")
