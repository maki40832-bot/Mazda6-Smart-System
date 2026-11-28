plugins {
    id("org.jetbrains.kotlin.jvm")
}

// Pure-Kotlin vehicle logic: OBD-II protocol, parsers, safety policy, analyzers.
// No Android dependency → fully unit-testable on any JVM.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
