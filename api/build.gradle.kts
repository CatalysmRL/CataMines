// The API other plugins compile against: only interfaces, events and enums, no internals.
// Shaded into the plugin jar. Published through JitPack from the release tags (see jitpack.yml).
plugins {
    `java-library`
    `maven-publish`
}

// JitPack serves it as com.github.<user>.<repo>:catamines-api:<tag>
group = System.getenv("GROUP")?.let { "$it.${System.getenv("ARTIFACT")}" } ?: "me.catalysmrl"
version = System.getenv("VERSION") ?: rootProject.version

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    withSourcesJar()
    withJavadocJar()
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:${rootProject.extra["paperApiVersion"]}")
    compileOnly("org.jetbrains:annotations:26.0.2-1")
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release.set(21)
    }
    javadoc {
        options.encoding = "UTF-8"
        (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "catamines-api"
            from(components["java"])
        }
    }
}
