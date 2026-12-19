plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.maven.publish)
}

kotlin {
    jvmToolchain(21)

    // Records the public API in api/ and fails `check` on any change to it
    // that was not recorded on purpose with `updateKotlinAbi`.
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation { }

    jvm()
    iosX64()
    iosArm64()
    iosSimulatorArm64()
    js {
        browser()
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":netypact-core"))
            // `api`: bindCall extends HttpClient and hands failures over as an
            // HttpResponse, so both are in this module's signatures.
            api(libs.ktor.client.core)
        }
        // JVM only: the module's logic is common, and the JVM runs it without a
        // browser or a simulator.
        jvmTest.dependencies {
            implementation(libs.ktor.client.mock)
            implementation(kotlin("test"))
        }
    }
}
