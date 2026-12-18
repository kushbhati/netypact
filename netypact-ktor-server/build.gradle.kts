plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(21)

    // Records the public API in api/ and fails `check` on any change to it
    // that was not recorded on purpose with `updateKotlinAbi`.
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation { }
}

dependencies {
    api(project(":netypact-core"))
    // `api`: mountRoute extends Route, and configureRejections extends
    // StatusPagesConfig, so both types are in this module's signatures.
    api(libs.ktor.server.core)
    api(libs.ktor.server.status.pages)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(kotlin("test"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
