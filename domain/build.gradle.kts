import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin on purpose: no Android types can leak into the editing logic,
// and its tests run on any JVM without an emulator.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}
