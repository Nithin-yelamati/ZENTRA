import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.okhttp)
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}

tasks.test {
    // Shared conformance vectors live in the repository's protocol folder.
    systemProperty("zentra.vectors", rootProject.file("../communication/protocol/test-vectors.json").absolutePath)
    // Interop settings are passed through from CI when a zentra-link server is running.
    listOf("ZENTRA_INTEROP_PORT", "ZENTRA_INTEROP_FP", "ZENTRA_CLIENT_P12").forEach { k ->
        System.getenv(k)?.let { environment(k, it) }
    }
    testLogging { events("passed", "skipped", "failed"); showStandardStreams = true }
}
