import com.vanniktech.maven.publish.MavenPublishBaseExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.maven.publish) apply false
}

// A release passes its version in from the tag (-Pnetypact.version=0.1.0-experimental.1);
// every other build is a snapshot.
val netypactVersion = providers.gradleProperty("netypact.version").getOrElse("0.1.0-SNAPSHOT")

subprojects {
    group = "io.github.kushbhati"
    version = netypactVersion

    repositories {
        mavenCentral()
    }
}

// A library compiled at the newest language level can only be read by consumers
// on that compiler or newer. Pinning an older level keeps Netypact usable from
// projects that have not caught up, at no cost to those that have.
subprojects {
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions {
            apiVersion.set(KotlinVersion.KOTLIN_2_2)
            languageVersion.set(KotlinVersion.KOTLIN_2_2)
        }
    }

    // Without this the published POM asks for the stdlib of the compiler that
    // built Netypact, which would drag every consumer's stdlib up to it. JVM-only:
    // the JS and wasm compilers insist on a stdlib of their own version.
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinProjectExtension> { coreLibrariesVersion = "2.2.0" }
    }
}

val descriptions = mapOf(
    "netypact-core" to "Typed HTTP contracts: the @ApiContract annotations, endpoints and error shapes.",
    "netypact-ksp" to "KSP processor that binds each @ApiContract contract to a server route and a client call.",
    "netypact-ktor-server" to "Mounts Netypact contracts as Ktor server routes and maps rejections to error responses.",
    "netypact-ktor-client" to "Calls Netypact contracts through a Ktor HttpClient.",
)

subprojects {
    plugins.withId("com.vanniktech.maven.publish") {
        extensions.configure<MavenPublishBaseExtension> {
            // Uploads to the Central Portal; the release itself is pressed by
            // hand there, so a bad upload can still be dropped.
            publishToMavenCentral()
            signAllPublications()

            pom {
                name.set(project.name)
                description.set(descriptions.getValue(project.name))
                inceptionYear.set("2026")
                url.set("https://github.com/kushbhati/netypact")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("kushbhati")
                        name.set("Kushāgra Bhātī")
                        url.set("https://github.com/kushbhati")
                    }
                }
                scm {
                    url.set("https://github.com/kushbhati/netypact")
                    connection.set("scm:git:git://github.com/kushbhati/netypact.git")
                    developerConnection.set("scm:git:ssh://git@github.com/kushbhati/netypact.git")
                }
            }
        }
    }
}
