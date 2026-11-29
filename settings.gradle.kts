plugins {
    // Lets Gradle download the JDK required by the toolchain if it isn't installed locally.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "catamines"
