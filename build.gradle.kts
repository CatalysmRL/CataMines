plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

group = "me.catalysmrl"
version = "3.4.2"
description = "Mines management plugin"

// Supported range follows FastAsyncWorldEdit: 2.16.3 supports Minecraft 1.21 - 26.3.
// Compile against the newest API that still targets Java 21 (1.21.11). Paper 26.x needs Java 25,
// so building against it would drop 1.21.x servers. Java 21 bytecode runs on both.
val paperApiVersion = "1.21.11-R0.1-SNAPSHOT"
extra["paperApiVersion"] = paperApiVersion // the api project compiles against the same

// Compile against the plain WorldEdit API so one jar runs on WorldEdit and FAWE (FAWE implements the
// WorldEdit API; a jar compiled against FAWE can break on WorldEdit). 7.3.x is the last line that
// targets Java 21; 7.4.x requires Java 25.
val worldEditVersion = "7.3.19"

java {
    toolchain {
        // Build with JDK 25, but emit Java 21 bytecode (see compileJava `release`) so 1.21.x servers can run it.
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.enginehub.org/repo/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://jitpack.io") { content { includeGroup("com.github.MilkBowl"); includeGroup("com.github.LoneDev6") } }
    maven("https://repo.oraxen.com/releases") { content { includeGroup("io.th0rgal") } }
    maven("https://repo.nexomc.com/releases") { content { includeGroup("com.nexomc") } }
    maven("https://nexus.phoenixdevt.fr/repository/maven-public/") {
        content { includeGroup("net.Indyuce"); includeGroup("io.lumine") }
    }
    maven("https://mvn.lumine.io/repository/maven-public/") { content { includeModule("io.lumine", "Mythic-Dist") } }
    maven("https://repo.skriptlang.org/releases") { content { includeGroup("com.github.SkriptLang") } }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    // First on the classpath: Mythic-Dist bundles an old copy that lacks type-use @Nullable
    compileOnly("org.jetbrains:annotations:26.0.2-1")

    compileOnly("com.sk89q.worldedit:worldedit-core:$worldEditVersion")
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:$worldEditVersion") { isTransitive = false }

    // Optional: creates WorldGuard regions for mines (/cm worldguard)
    compileOnly("com.sk89q.worldguard:worldguard-bukkit:7.0.17") { isTransitive = false }
    compileOnly("com.sk89q.worldguard:worldguard-core:7.0.17") { isTransitive = false }

    compileOnly("me.clip:placeholderapi:2.12.3")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") { isTransitive = false }
    compileOnly("com.github.SkriptLang:Skript:2.17.2") { isTransitive = false }
    // Custom item plugins (items/hooks), only used when installed
    compileOnly("com.github.LoneDev6:API-ItemsAdder:3.6.3-beta-14") { isTransitive = false }
    compileOnly("io.th0rgal:oraxen:1.222.1") { isTransitive = false }
    compileOnly("com.nexomc:nexo:1.31.0") { isTransitive = false }
    compileOnly("net.Indyuce:MMOItems-API:6.10.1-SNAPSHOT") { isTransitive = false }
    compileOnly("io.lumine:MythicLib-dist:1.7.1-SNAPSHOT") { isTransitive = false }
    compileOnly("io.lumine:Mythic-Dist:5.14.0") { isTransitive = false }

    // The API for other plugins (api/), shaded in
    implementation(project(":api"))
    implementation("org.bstats:bstats-bukkit:3.2.1")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.yaml:snakeyaml:2.2") // the version Paper ships at runtime
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion") // Adventure/MiniMessage for lang tests
    // NBT (lin-bus, what WorldEdit uses) for the block string tests
    testImplementation("org.enginehub.lin-bus:lin-bus-tree:0.2.0")
    testImplementation("org.enginehub.lin-bus.format:lin-bus-format-snbt:0.2.0")
}

tasks {
    processResources {
        filteringCharset = "UTF-8"

        // Resolve values at configuration time (accessing `project` during execution is deprecated).
        val props = mapOf(
            "pluginName" to "CataMines",
            "version" to project.version.toString(),
            "description" to (project.description ?: ""),
            "main" to "me.catalysmrl.catamines.CataMines",
        )
        inputs.properties(props)

        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    compileJava {
        options.encoding = "UTF-8"
        options.release.set(21)
    }

    shadowJar {
        archiveBaseName.set("catamines")
        archiveVersion.set(project.version.toString())
        archiveClassifier.set("")

        relocate("org.bstats", "me.catalysmrl.catamines.shaded.metrics")
    }

    test {
        useJUnitPlatform()
    }

    jar {
        enabled = false // only ship the shaded jar
    }

    build {
        dependsOn(shadowJar)
    }
}
