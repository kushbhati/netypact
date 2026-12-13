plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.ksp.api)

    // The annotations the processor reads, on the classpath of the sources each
    // test compiles.
    testImplementation(project(":netypact-core"))
    testImplementation(libs.kctfork.ksp)
    testImplementation(kotlin("test"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
