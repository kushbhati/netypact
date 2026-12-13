plugins {
    alias(libs.plugins.kotlin.serialization)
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
            // `api`: ErrorResponse is @Serializable, so consumers deserializing one
            // need the runtime on their compile classpath. No format is chosen
            // here: which one goes on the wire is the server's business.
            api(libs.kotlinx.serialization.core)
        }
    }
}
